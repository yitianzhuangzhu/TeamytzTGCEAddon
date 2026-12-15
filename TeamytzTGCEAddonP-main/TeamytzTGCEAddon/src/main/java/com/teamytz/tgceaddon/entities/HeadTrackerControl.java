package com.teamytz.tgceaddon.entities;

import baubles.api.BaublesApi;
import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModItems;
import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import com.teamytz.tgceaddon.util.HeadDisplayAccessories;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 头瞄控制器（0.33.0）的服务端逻辑。
 *
 * <p>规则：</p>
 * <ul>
 *   <li>玩家必须佩戴头瞄控制器（Baubles 头部槽）。</li>
 *   <li>按「头瞄控制开关」键位开启后才生效；关掉、摘下饰品、退出游戏都会立刻释放炮塔。</li>
 *   <li>只接管**属于该玩家**、**装了头瞄模块**、**已成形**、且在 {@link #LINK_RANGE} 格内的炮塔。</li>
 *   <li>接管期间这些炮塔不自动索敌，朝向跟随玩家视线（炮塔从自身位置看向玩家视线落点，会相向汇聚）。</li>
 *   <li>按「头瞄开火」键位：从玩家眼睛沿视线找最近的生物，范围内的受控炮塔各自对它开火（各炮塔冷却独立）。</li>
 * </ul>
 *
 * <p>可接管的炮塔：实现了 {@link IManualAimTurret} 的那些 ——
 * 普通炮塔 / 激光 / 激光 Mk.1 / 闪电 / M1 / <b>BMPT</b>。
 * <b>罗兰（{@code EntityRolandTurret}）故意不实现该接口，不受头瞄控制</b>（用户要求）。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class HeadTrackerControl {

    /** 接管范围（格）：玩家周围的直径 */
    public static final double LINK_RANGE = 96.0D;
    /** 视线落点最远距离：再远就按这个距离取一点当作瞄准点 */
    private static final double AIM_POINT_MAX = 64.0D;

    /** 已开启头瞄控制的玩家 */
    private static final Map<UUID, Boolean> ACTIVE = new HashMap<>();
    /** 玩家 → 当前被接管的炮塔实体 id（用于解除时恢复自动索敌） */
    private static final Map<UUID, Set<Integer>> CONTROLLED = new HashMap<>();
    /** 玩家 → 距离下次重扫炮塔列表还剩几 tick */
    private static final Map<UUID, Integer> SCAN_TIMER = new HashMap<>();
    /** 玩家 → 上次给提示的时间（50ms 为单位），用于限流 */
    private static final Map<UUID, Integer> WARN_AT = new HashMap<>();
    /** 提示最小间隔（tick） */
    private static final int WARN_INTERVAL = 60;
    /** 重扫间隔（tick） */
    private static final int SCAN_INTERVAL = 5;

    private HeadTrackerControl() {
    }

    // ==================================================================
    // 状态
    // ==================================================================

    /** 玩家是否佩戴着头显模块（Baubles 头部槽；1.05.0 起替代原头瞄控制器） */
    public static boolean isWearingTracker(EntityPlayer player) {
        return HeadDisplayAccessories.hasHeadDisplay(player);
    }

    /** 玩家是否佩戴着炮塔控制升级（任意饰品栏） */
    public static boolean hasTurretControlUpgrade(EntityPlayer player) {
        return HeadDisplayAccessories.hasTurretControlUpgrade(player);
    }

    /** 炮塔控制是否可用：头显模块 + 炮塔控制升级 */
    public static boolean canControlTurrets(EntityPlayer player) {
        return HeadDisplayAccessories.canUseTurretControl(player);
    }

    public static boolean isActive(EntityPlayer player) {
        return Boolean.TRUE.equals(ACTIVE.get(player.getUniqueID()));
    }

    /** 切换开/关，返回切换后的状态 */
    public static boolean toggle(EntityPlayer player) {
        if (!HeadDisplayAccessories.hasHeadDisplay(player)) {
            if (!player.world.isRemote) {
                player.sendStatusMessage(new TextComponentTranslation("tgceaddon.hmd.need_item"), true);
            }
            return false;
        }
        if (!HeadDisplayAccessories.hasTurretControlUpgrade(player)) {
            if (!player.world.isRemote) {
                player.sendStatusMessage(new TextComponentTranslation("tgceaddon.hmd.need_turret_upgrade"), true);
            }
            return false;
        }
        boolean on = !isActive(player);
        if (on) {
            ACTIVE.put(player.getUniqueID(), Boolean.TRUE);
        } else {
            clear(player);
        }
        syncState(player, on);
        return on;
    }

    /** 关闭并释放所有受控炮塔 */
    public static void clear(EntityPlayer player) {
        UUID id = player.getUniqueID();
        ACTIVE.remove(id);
        Set<Integer> ids = CONTROLLED.remove(id);
        if (ids != null) {
            for (Integer entityId : ids) {
                releaseTurret(player, entityId);
            }
        }
        syncState(player, false);
    }

    /** 把控制状态同步给客户端（HUD 落点标记等要用） */
    private static void syncState(EntityPlayer player, boolean active) {
        if (player instanceof EntityPlayerMP) {
            com.teamytz.tgceaddon.network.PacketHandler.sendTo(
                    new com.teamytz.tgceaddon.network.HMDStateMessage(active), (EntityPlayerMP) player);
        }
    }

    private static void releaseTurret(EntityPlayer player, Integer entityId) {
        Entity e = player.world.getEntityByID(entityId);
        if (e instanceof IManualAimTurret) {
            ((IManualAimTurret) e).clearManualAim();
        }
    }

    // ==================================================================
    // 每 tick：把玩家视线同步给受控炮塔
    // ==================================================================

    /** 服务端每 tick 调用。只处理"已开启"的玩家。 */
    public static void updateAim(EntityPlayerMP player) {
        UUID id = player.getUniqueID();
        if (!isActive(player)) {
            return;
        }
        // 饰品被摘掉 / 换维度 / 死亡 → 自动关闭
        if (!HeadDisplayAccessories.canUseTurretControl(player) || player.isDead) {
            clear(player);
            player.sendStatusMessage(new TextComponentTranslation("tgceaddon.hmd.toggle.off"), true);
            return;
        }

        Vec3d aimPoint = aimPointOf(player);

        // 炮塔列表每 SCAN_INTERVAL tick 重扫一次（遍历已加载方块实体不便宜），中间靠缓存的实体 id
        Integer timer = SCAN_TIMER.get(id);
        Set<Integer> current = CONTROLLED.get(id);
        if (current == null || timer == null || timer <= 0) {
            Set<Integer> previous = current;
            current = new HashSet<>();
            for (TurretBaseTileEntMaster master : findTurrets(player)) {
                Entity turret = master.getMountedTurret();
                if (turret instanceof IManualAimTurret) {
                    current.add(turret.getEntityId());
                }
            }
            // 掉出范围 / 模块被拔 / 结构损坏的炮塔：恢复自动索敌
            if (previous != null) {
                for (Integer oldId : previous) {
                    if (!current.contains(oldId)) {
                        releaseTurret(player, oldId);
                    }
                }
            }
            CONTROLLED.put(id, current);
            SCAN_TIMER.put(id, SCAN_INTERVAL);
        } else {
            SCAN_TIMER.put(id, timer - 1);
        }

        // 每 tick 把视线同步给受控炮塔
        for (Integer entityId : current) {
            Entity e = player.world.getEntityByID(entityId);
            if (e instanceof IManualAimTurret) {
                ((IManualAimTurret) e).setManualAimTo(aimPoint);
            } else if (e == null || !e.isEntityAlive()) {
                releaseTurret(player, entityId);
            }
        }
    }

    /** 玩家视线落点：沿视线取最近方块命中点，否则取 {@link #AIM_POINT_MAX} 格处 */
    private static Vec3d aimPointOf(EntityPlayer player) {
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d look = player.getLookVec();
        Vec3d far = eye.add(look.scale(AIM_POINT_MAX));
        RayTraceResult hit = player.world.rayTraceBlocks(eye, far, false, true, false);
        double dist = hit != null ? eye.distanceTo(hit.hitVec) : AIM_POINT_MAX;
        return eye.add(look.scale(dist));
    }

    /** 该玩家可接管的炮塔（属于他 + 装了头瞄模块 + 已成形 + 在范围内） */
    private static List<TurretBaseTileEntMaster> findTurrets(EntityPlayer player) {
        List<TurretBaseTileEntMaster> out = new ArrayList<>();
        double rangeSq = LINK_RANGE * LINK_RANGE;
        for (TileEntity te : player.world.loadedTileEntityList) {
            if (!(te instanceof TurretBaseTileEntMaster)) {
                continue;
            }
            TurretBaseTileEntMaster master = (TurretBaseTileEntMaster) te;
            if (!master.isFormed() || !master.hasModule(TurretModule.HMD)) {
                continue;
            }
            if (!master.isOwnedByPlayer(player)) {
                continue;
            }
            if (master.getDistanceSq(player.posX, player.posY, player.posZ) > rangeSq) {
                continue;
            }
            out.add(master);
        }
        return out;
    }

    // ==================================================================
    // 开火
    // ==================================================================

    /**
     * 开火请求：**按玩家视线方向射击**（不需要锁定生物）。
     *
     * <p>各受控炮塔朝玩家视线落点开火，飞出去的炮弹/光束命中谁由弹道碰撞决定。</p>
     *
     * @return 是否有炮塔真的打出去了
     */
    public static boolean fire(EntityPlayerMP player) {
        if (!isActive(player) || !HeadDisplayAccessories.canUseTurretControl(player)) {
            return false;
        }
        Set<Integer> ids = CONTROLLED.get(player.getUniqueID());
        if (ids == null || ids.isEmpty()) {
            // 控制模式开着但没有可用炮塔：给个空响提示（限流，避免按住开火时刷屏）
            if (canWarn(player.getUniqueID())) {
                player.world.playSound(null, player.posX, player.posY, player.posZ,
                        SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.PLAYERS, 0.4F, 1.6F);
                player.sendStatusMessage(new TextComponentTranslation("tgceaddon.hmd.no_turret"), true);
                TGCEAddon.getLogger().debug("[头瞄] 没有受控炮塔（需：自己的炮塔 + 头瞄模块 + 96 格内）");
            }
            return false;
        }
        Vec3d aimPoint = aimPointOf(player);
        int firedCount = 0;
        int cooldownCount = 0;
        int blockedCount = 0;
        for (Integer entityId : ids) {
            Entity e = player.world.getEntityByID(entityId);
            if (e instanceof IManualAimTurret) {
                IManualAimTurret.FireResult r = ((IManualAimTurret) e).manualFireAt(aimPoint);
                switch (r) {
                    case FIRED:
                        firedCount++;
                        break;
                    case COOLDOWN:
                        cooldownCount++;
                        break;
                    default:
                        blockedCount++;
                        break;
                }
            }
        }
        TGCEAddon.getLogger().debug("[头瞄] 开火: 受控={} 打出={} 冷却中={} 受阻={}",
                ids.size(), firedCount, cooldownCount, blockedCount);
        // 只有在"所有炮塔都是因为别的原因打不出去"时才提示；冷却中不报错
        if (firedCount == 0 && blockedCount > 0 && canWarn(player.getUniqueID())) {
            player.sendStatusMessage(new TextComponentTranslation("tgceaddon.hmd.fire_failed"), true);
        }
        return firedCount > 0;
    }

    /** 玩家提示限流（每 {@link #WARN_INTERVAL} tick 最多一条） */
    private static boolean canWarn(UUID playerId) {
        int now = (int) (System.currentTimeMillis() / 50L);
        Integer last = WARN_AT.get(playerId);
        if (last != null && now - last < WARN_INTERVAL) {
            return false;
        }
        WARN_AT.put(playerId, now);
        return true;
    }

    /** 玩家退出/换维度时清状态（由事件调用） */
    public static void onLogout(UUID playerId) {
        ACTIVE.remove(playerId);
        CONTROLLED.remove(playerId);
        SCAN_TIMER.remove(playerId);
        WARN_AT.remove(playerId);
    }

    // ==================================================================
    // 事件（服务端）
    // ==================================================================

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (event.player.world == null || event.player.world.isRemote) {
            return;
        }
        if (event.player instanceof EntityPlayerMP) {
            updateAim((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        onLogout(event.player.getUniqueID());
    }

    /** 调试用：当前受控炮塔数量 */
    public static int controlledCount(UUID playerId) {
        Set<Integer> ids = CONTROLLED.get(playerId);
        return ids == null ? 0 : ids.size();
    }

    static {
        // 占位：确保类加载时日志里能看到已启用（排查时确认版本）
        TGCEAddon.getLogger().debug("[头瞄] HeadTrackerControl 已加载，接管半径 {} 格", LINK_RANGE);
    }
}
