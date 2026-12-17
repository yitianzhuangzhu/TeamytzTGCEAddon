package com.teamytz.tgceaddon.radar;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.network.PacketHandler;
import com.teamytz.tgceaddon.network.RadarContactsMessage;
import com.teamytz.tgceaddon.util.AirborneTargetUtil;
import com.teamytz.tgceaddon.util.HeadDisplayAccessories;
import com.teamytz.tgceaddon.util.PlayerVelocityTracker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 玩家空对空雷达 + 火控锁定（1.13.0，服务端）。
 *
 * <ul>
 *   <li>探测：以玩家视线为轴，300 格 / 120° 锥体（半角 60°）；只探测空中单位；每 5 tick 发送一次
 *       {@link RadarContactsMessage}（最多 16 个接触点）。</li>
 *   <li>雷达升级：提供探测和客户端的方形雷达页（不需要火控）。</li>
 *   <li>火控升级：独立于雷达升级，可在探测到的空中目标之间按准星接近度循环锁定
 *       （客户端按火控锁定键 {@code FireControlLockMessage} 发起）。</li>
 *   <li>不加入玩家雷达制导导弹；锁定状态只用于 HUD 锁定框与提前量计算。</li>
 * </ul>
 *
 * <p>目标速度：玩家优先用 {@link PlayerVelocityTracker}（服务端按 tick 位置差平滑），
 * 其它实体用 motion；单位格/tick。客户端 HUD 提前量计算需要该速度。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class PlayerRadarProvider {

    /** 玩家空对空雷达探测距离（格） */
    public static final double RADAR_RANGE = 300.0D;
    /** 120° 锥体 → 半角 60° */
    public static final double HALF_CONE_DEG = 60.0D;
    private static final double COS_HALF_CONE = Math.cos(Math.toRadians(HALF_CONE_DEG));
    /** 扫描/发包间隔（tick） */
    public static final int SCAN_INTERVAL = 5;

    private static final WeakHashMap<EntityPlayer, Integer> LOCKS = new WeakHashMap<>();
    private static final WeakHashMap<EntityPlayer, Boolean> ACTIVE = new WeakHashMap<>();

    private PlayerRadarProvider() {
    }

    private static final class Candidate {
        final EntityLivingBase entity;
        final int id;
        final double x, y, z;
        final double vx, vy, vz;
        final double dot;

        Candidate(EntityLivingBase entity, int id, double x, double y, double z,
                  double vx, double vy, double vz, double dot) {
            this.entity = entity;
            this.id = id;
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.dot = dot;
        }
    }

    private static boolean isAirTarget(EntityLivingBase e) {
        if (e == null || e.isDead) {
            return false;
        }
        if (AirborneTargetUtil.isAirborne(e)) {
            return true;
        }
        return e instanceof EntityPlayer && FlightManager.isCustomFlying(e);
    }

    private static Vec3d velocityOf(EntityLivingBase e) {
        if (e instanceof EntityPlayer) {
            Vec3d v = PlayerVelocityTracker.getVelocity((EntityPlayer) e);
            if (v.lengthVector() > 1.0E-4D) {
                return v;
            }
        }
        return new Vec3d(e.motionX, e.motionY, e.motionZ);
    }

    /** 扫描以玩家视线为轴的 300 格 / 120° 空中目标，按准星角度接近度排序。 */
    public static List<Candidate> scan(EntityPlayer player) {
        List<Candidate> list = new ArrayList<>();
        if (player == null || player.world == null) {
            return list;
        }
        Vec3d eye = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3d look = player.getLookVec();
        if (look.lengthVector() < 1.0E-4D) {
            return list;
        }
        look = look.normalize();
        for (Entity obj : new ArrayList<>(player.world.loadedEntityList)) {
            if (!(obj instanceof EntityLivingBase) || obj == player) {
                continue;
            }
            EntityLivingBase e = (EntityLivingBase) obj;
            if (!isAirTarget(e)) {
                continue;
            }
            Vec3d center = new Vec3d(e.posX, e.posY + e.height * 0.5D, e.posZ);
            Vec3d delta = center.subtract(eye);
            double dist = delta.lengthVector();
            if (dist > RADAR_RANGE || dist < 0.1D) {
                continue;
            }
            Vec3d dir = delta.scale(1.0D / dist);
            double dot = look.dotProduct(dir);
            if (dot < COS_HALF_CONE) {
                continue;
            }
            // 1.13.1：雷达被方块/液体遮挡 —— 目标在水里/岩浆里不探测；
            // 从雷达到目标中心的视线被方块或液面挡住（地下、洞穴深处、海面下）同样不探测。
            if (e.isInWater() || e.isInLava()) {
                continue;
            }
            if (e.world.getBlockState(new BlockPos(e.posX, e.posY + e.getEyeHeight(), e.posZ))
                    .getMaterial().isLiquid()) {
                continue;
            }
            RayTraceResult blocked = player.world.rayTraceBlocks(eye, center, true, false, false);
            if (blocked != null && blocked.typeOfHit == RayTraceResult.Type.BLOCK) {
                continue;
            }
            Vec3d vel = velocityOf(e);
            list.add(new Candidate(e, e.getEntityId(), e.posX, e.posY, e.posZ,
                    vel.x, vel.y, vel.z, dot));
        }
        list.sort(Comparator.comparingDouble((Candidate c) -> -c.dot)
                .thenComparingDouble(c -> c.entity.getDistance(player.posX, player.posY, player.posZ)));
        if (list.size() > RadarContactsMessage.MAX_CONTACTS) {
            list = new ArrayList<>(list.subList(0, RadarContactsMessage.MAX_CONTACTS));
        }
        return list;
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world == null || event.world.isRemote) {
            return;
        }
        World world = event.world;
        if (world.getTotalWorldTime() % SCAN_INTERVAL != 0L) {
            return;
        }
        for (EntityPlayer p : new ArrayList<>(world.playerEntities)) {
            if (p instanceof EntityPlayerMP) {
                scanAndSend((EntityPlayerMP) p);
            }
        }
    }

    /** 根据当前饰品扫描并给玩家发送雷达/锁定数据包。 */
    public static void scanAndSend(EntityPlayerMP player) {
        if (player == null || player.world == null) {
            return;
        }
        boolean radar = HeadDisplayAccessories.canUseRadar(player);
        boolean fc = HeadDisplayAccessories.canUseFireControl(player);
        if (!radar && !fc) {
            LOCKS.remove(player);
            if (ACTIVE.remove(player) != null) {
                PacketHandler.sendTo(RadarContactsMessage.empty(), player);
            }
            return;
        }
        List<Candidate> list = scan(player);
        Integer locked = LOCKS.get(player);
        if (locked != null) {
            boolean found = false;
            if (fc) {
                for (Candidate c : list) {
                    if (c.id == locked) {
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                LOCKS.remove(player);
                locked = null;
            }
        }
        if (!fc) {
            LOCKS.remove(player);
            locked = null;
        }
        int n = list.size();
        int[] ids = new int[n];
        float[] px = new float[n];
        float[] py = new float[n];
        float[] pz = new float[n];
        float[] vx = new float[n];
        float[] vy = new float[n];
        float[] vz = new float[n];
        for (int i = 0; i < n; i++) {
            Candidate c = list.get(i);
            ids[i] = c.id;
            px[i] = (float) c.x;
            py[i] = (float) c.y;
            pz[i] = (float) c.z;
            vx[i] = (float) c.vx;
            vy[i] = (float) c.vy;
            vz[i] = (float) c.vz;
        }
        ACTIVE.put(player, Boolean.TRUE);
        PacketHandler.sendTo(new RadarContactsMessage(ids, px, py, pz, vx, vy, vz,
                locked != null ? locked : -1), player);
    }

    /** 火控锁定键：在准星接近度排序的空中目标中循环选择；没有目标则清除锁定。 */
    public static void cycleLock(EntityPlayerMP player) {
        if (player == null || !HeadDisplayAccessories.canUseFireControl(player)) {
            return;
        }
        List<Candidate> list = scan(player);
        if (list.isEmpty()) {
            LOCKS.remove(player);
            scanAndSend(player);
            return;
        }
        Integer current = LOCKS.get(player);
        int next = 0;
        if (current != null) {
            int idx = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).id == current) {
                    idx = i;
                    break;
                }
            }
            if (idx >= 0) {
                next = (idx + 1) % list.size();
            }
        }
        LOCKS.put(player, list.get(next).id);
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[Radar] {} 锁定目标 entityId={} ({}), 候选={}",
                    player.getName(), list.get(next).id, list.get(next).entity.getName(), list.size());
        }
        scanAndSend(player);
    }

    /** 1.14.3：查询玩家当前火控锁定的目标（供 FB 在被玩家雷达锁定时获知玩家位置）。 */
    public static boolean isLockedOn(EntityPlayer player, Entity target) {
        if (player == null || target == null) {
            return false;
        }
        Integer id = LOCKS.get(player);
        return id != null && id.intValue() == target.getEntityId();
    }
}
