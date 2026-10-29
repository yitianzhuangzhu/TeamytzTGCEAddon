package com.teamytz.tgceaddon.entities;

import baubles.api.BaublesApi;
import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModItems;
import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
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
 * <p>目前只接管 {@link EntityBaseTurret} 系炮塔（普通炮塔 / 激光 / 激光 Mk.1 / 闪电 / M1）；
 * BMPT 与罗兰是独立实现（不继承 {@link EntityBaseTurret}），要接需要另写。</p>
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
    /** 重扫间隔（tick） */
    private static final int SCAN_INTERVAL = 5;

    private HeadTrackerControl() {
    }

    // ==================================================================
    // 状态
    // ==================================================================

    /** 玩家是否佩戴着头瞄控制器（Baubles 头部槽） */
    public static boolean isWearingTracker(EntityPlayer player) {
        return ModItems.headTracker != null && BaublesApi.isBaubleEquipped(player, ModItems.headTracker) != -1;
    }

    public static boolean isActive(EntityPlayer player) {
        return Boolean.TRUE.equals(ACTIVE.get(player.getUniqueID()));
    }

    /** 切换开/关，返回切换后的状态 */
    public static boolean toggle(EntityPlayer player) {
        if (!isWearingTracker(player)) {
            if (!player.world.isRemote) {
                player.sendStatusMessage(new TextComponentTranslation("tgceaddon.hmd.need_item"), true);
            }
            return false;
        }
        boolean on = !isActive(player);
        if (on) {
            ACTIVE.put(player.getUniqueID(), Boolean.TRUE);
        } else {
            clear(player);
        }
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
    }

    private static void releaseTurret(EntityPlayer player, Integer entityId) {
        Entity e = player.world.getEntityByID(entityId);
        if (e instanceof EntityBaseTurret) {
            ((EntityBaseTurret) e).clearManualAim();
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
        if (!isWearingTracker(player) || player.isDead) {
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
                if (turret instanceof EntityBaseTurret) {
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
            if (e instanceof EntityBaseTurret) {
                ((EntityBaseTurret) e).setManualAimTo(aimPoint);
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
     * 开火请求：从玩家眼睛沿视线找最近的生物，范围内受控炮塔一起开火。
     *
     * @return 是否有炮塔真的打出去了
     */
    public static boolean fire(EntityPlayerMP player) {
        if (!isActive(player) || !isWearingTracker(player)) {
            return false;
        }
        EntityLivingBase target = rayTraceTarget(player);
        if (target == null) {
            // 没瞄到生物：只给一个空响提示，不消耗弹药
            player.world.playSound(null, player.posX, player.posY, player.posZ,
                    SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.PLAYERS, 0.4F, 1.6F);
            return false;
        }
        Set<Integer> ids = CONTROLLED.get(player.getUniqueID());
        if (ids == null || ids.isEmpty()) {
            return false;
        }
        boolean fired = false;
        for (Integer entityId : ids) {
            Entity e = player.world.getEntityByID(entityId);
            if (e instanceof EntityBaseTurret) {
                if (((EntityBaseTurret) e).manualFire(target)) {
                    fired = true;
                }
            }
        }
        return fired;
    }

    /** 视线上的第一个生物（比方块更近才算） */
    private static EntityLivingBase rayTraceTarget(EntityPlayer player) {
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d look = player.getLookVec();
        Vec3d end = eye.add(look.scale(LINK_RANGE));

        RayTraceResult blockHit = player.world.rayTraceBlocks(eye, end, false, true, false);
        double maxDist = blockHit != null ? eye.distanceTo(blockHit.hitVec) : LINK_RANGE;
        Vec3d endClipped = eye.add(look.scale(maxDist));

        AxisAlignedBB box = new AxisAlignedBB(eye.x, eye.y, eye.z, endClipped.x, endClipped.y, endClipped.z)
                .grow(1.0D);
        EntityLivingBase best = null;
        double bestDist = maxDist;
        for (Entity e : player.world.getEntitiesWithinAABBExcludingEntity(player, box)) {
            if (!(e instanceof EntityLivingBase) || !e.isEntityAlive() || e == player) {
                continue;
            }
            RayTraceResult r = e.getEntityBoundingBox().calculateIntercept(eye, endClipped);
            if (r == null) {
                continue;
            }
            double d = eye.distanceTo(r.hitVec);
            if (d < bestDist) {
                bestDist = d;
                best = (EntityLivingBase) e;
            }
        }
        return best;
    }

    /** 玩家退出/换维度时清状态（由事件调用） */
    public static void onLogout(UUID playerId) {
        ACTIVE.remove(playerId);
        CONTROLLED.remove(playerId);
        SCAN_TIMER.remove(playerId);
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
