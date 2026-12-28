package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModItems;
import com.teamytz.tgceaddon.network.PacketHandler;
import com.teamytz.tgceaddon.network.RadarWarningMessage;
import com.teamytz.tgceaddon.util.HeadDisplayAccessories;

import baubles.api.BaublesApi;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * RWR 雷达告警的**服务端扫描器**（0.51.0）。
 *
 * <p>每 {@value #INTERVAL} tick 对每个玩家扫描一次：</p>
 * <ol>
 *   <li>**前置条件**：玩家必须同时佩戴 **RWR 天线**（CHARM 栏）与 **头瞄模块**（HEAD 栏）。
 *       任一缺失 → 不发送任何接触点，客户端会因数据过期而自动隐藏告警盘。</li>
 *   <li>**RLD（雷达）**：{@link TurretSensors} 判定该炮塔的雷达**正在照射**该玩家的炮塔，
 *       距离 ≤ {@value #MAX_RANGE}。方位用世界角度 atan2(dx,dz)。</li>
 *   <li>**MSL（导弹）**：距离 ≤ {@value #MAX_RANGE} 的导弹类实体；
 *       速度朝向玩家时标记为"接近中"，HUD 会用这个点闪"敌导弹"。</li>
 * </ol>
 *
 * <p>为什么用"被雷达照射"而不是"炮塔存在"：RWR 是被动接收机，
 * 只有真的被雷达波扫到才会响 —— 视觉/红外索敌的炮塔不会触发告警。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class RadarWarningProvider {

    /** 扫描间隔（tick） */
    public static final int INTERVAL = 10;
    /** RWR 最大接收距离（格） */
    public static final float MAX_RANGE = 500.0F;
    /** 单次最多发送的接触点数 */
    private static final int MAX_CONTACTS = 16;

    private static long lastScan = Long.MIN_VALUE;
    /** 下次打印诊断的 tick（独立节流，避免 now%100 因为扫描间隔漂移而永远命中不了） */
    private static long nextDiag = 0L;
    /** 每个玩家上次的接触点数量（诊断日志用） */
    private static final java.util.Map<String, Integer> lastCounts = new java.util.HashMap<>();

    /** 玩家是否装备了 RWR 天线 */
    public static boolean hasReceiver(EntityPlayer player) {
        return ModItems.rwrAntenna != null && BaublesApi.isBaubleEquipped(player, ModItems.rwrAntenna) != -1;
    }

    /** 玩家是否装备了头显模块（RWR 的依赖，1.05.0 起替代原头瞄控制器） */
    public static boolean hasHeadDisplay(EntityPlayer player) {
        return HeadDisplayAccessories.hasHeadDisplay(player);
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        World world = event.world;
        long now = world.getTotalWorldTime();
        // 0.52.1 修复：lastScan 初值是 Long.MIN_VALUE，直接 now - lastScan 会**整数溢出**成负数，
        // 于是"距离上次扫描多久"永远算成很小 → 扫描一次都不会执行（RWR 完全没反应）。
        if (lastScan != Long.MIN_VALUE && now - lastScan < INTERVAL) {
            return;
        }
        lastScan = now;
        if (world.playerEntities.isEmpty()) {
            return;
        }
        for (EntityPlayer player : new ArrayList<>(world.playerEntities)) {
            if (!(player instanceof EntityPlayerMP)) {
                continue;
            }
            if (!hasReceiver(player) || !hasHeadDisplay(player)) {
                // 条件不满足：发一个空包，客户端立刻清空（不用等过期）
                PacketHandler.sendTo(RadarWarningMessage.empty(), (EntityPlayerMP) player);
                continue;
            }
            if (now >= nextDiag) {
                nextDiag = now + 100L;
                // 诊断：每 5 秒说明一次"为什么有/没有告警"
                int turrets = 0, radarOn = 0, los = 0;
                double closest = -1;
                // 修复：进入存档时其他 mod/实体系统可能在同一 tick 改动 loadedEntityList，
                // 直接 foreach 会抛 ConcurrentModificationException 导致服务端崩溃
                for (Entity e : new ArrayList<>(world.loadedEntityList)) {
                    if (!(e instanceof ITurretEntity)) continue;
                    turrets++;
                    double d = e.getDistance(player.posX, player.posY, player.posZ);
                    if (closest < 0 || d < closest) closest = d;
                    if (!TurretSensors.activeSensors((ITurretEntity) e).contains(TurretSensorType.RADAR)) continue;
                    radarOn++;
                    if (d <= TurretSensors.rangeOf(TurretSensorType.RADAR) && e instanceof EntityLivingBase
                            && ((EntityLivingBase) e).canEntityBeSeen(player)) los++;
                }
                TGCEAddon.getLogger().info("[RWR][诊断] {} 装备:天线={} 头显={} | 炮塔={} 其中雷达={} 视线内={} 最近={}"
                        + "格 | 接收上限={}格 雷达距离={}格",
                        player.getName(), hasReceiver(player), hasHeadDisplay(player),
                        turrets, radarOn, los, String.format("%.1f", closest),
                        (int) MAX_RANGE, (int) TurretSensors.rangeOf(TurretSensorType.RADAR));
            }
            RadarWarningMessage msg = scan(world, player, now);
            if (msg != null) {
                PacketHandler.sendTo(msg, (EntityPlayerMP) player);
                // 诊断（0.51.2）：接触点数量变化时打一行，方便确认"为什么没显示"
                Integer prev = lastCounts.get(player.getName());
                if (prev == null || prev.intValue() != msg.bearing.length) {
                    lastCounts.put(player.getName(), msg.bearing.length);
                    TGCEAddon.getLogger().info("[RWR] {} 接触点={}（RLD=雷达照射 / MSL=雷达制导导弹）",
                            player.getName(), msg.bearing.length);
                }
            }
        }
    }

    /** 扫描一次，收集所有接触点 */
    private static RadarWarningMessage scan(World world, EntityPlayer player, long now) {
        List<Float> bearings = new ArrayList<>();
        List<Float> distances = new ArrayList<>();
        List<Byte> types = new ArrayList<>();
        List<Boolean> incomingFlags = new ArrayList<>();
        List<Boolean> trackingFlags = new ArrayList<>();
        List<Integer> sourceIds = new ArrayList<>();
        // 去重集合（0.53.0）
        java.util.Set<String> seenKeys = new java.util.HashSet<>();

        Vec3d ppos = new Vec3d(player.posX, player.posY, player.posZ);

        for (Entity e : new ArrayList<>(world.loadedEntityList)) {
            if (e == player || e.isDead) {
                continue;
            }
            double dist = e.getDistance(player.posX, player.posY, player.posZ);
            if (dist > MAX_RANGE || dist < 0.5D) {
                continue;
            }
            byte type = -1;
            boolean incoming = false;
            boolean trackingFlag = false;

            // ===== 1.14.0：FB 战斗机机载雷达（120° / 500 格）=====
            if (e instanceof com.teamytz.tgceaddon.entities.EntityFB) {
                com.teamytz.tgceaddon.entities.EntityFB fb =
                        (com.teamytz.tgceaddon.entities.EntityFB) e;
                if (fb.canRadarSee(player)) {
                    type = RadarWarningMessage.TYPE_FB_RADAR;
                    trackingFlag = fb.isRadarLockedOn(player);
                }
            }

            // ===== 1.30.3：FB 无人僚机同款机载火控雷达（氛围用）=====
            // 作用距离与 FB 相同（外层已按 MAX_RANGE=500 格过滤）；RWR 显示同款“？”雷达源。
            // 僚机进入攻击航路时标记 tracking（“敌跟踪”闪烁），只为增强氛围，不参与任何实际索敌/火控逻辑。
            if (type < 0 && e instanceof com.teamytz.tgceaddon.entities.EntityWingman) {
                com.teamytz.tgceaddon.entities.EntityWingman wm =
                        (com.teamytz.tgceaddon.entities.EntityWingman) e;
                if (wm.getHealth() > 0.0F) {
                    type = RadarWarningMessage.TYPE_FB_RADAR;
                    trackingFlag = wm.isRadarTrackingPlayer(player);
                }
            }

            // ===== 0.55.0：带**波束扫描雷达**的炮塔（罗兰）→ 直接读它的雷达照射/航迹 =====
            if (e instanceof EntityRolandTurret) {
                EntityRolandTurret roland = (EntityRolandTurret) e;
                com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster m = roland.getMasterTile();
                boolean working = m != null && m.getEnergyStorage().getEnergyStored() > 0
                        && roland.isRedstoneAllowed();
                // 0.55.2：只要"在雷达上"就显示（航迹存在且最近 2 圈被扫到过）。
                // 这样**远离雷达的玩家同样会收到告警**（建立航迹只要求被波束扫到，不要求接近）。
                // 之前用 isIlluminated 当门槛，而它只在 4 tick 的照射窗口内为 true，
                // 而 RWR 每 10 tick 才轮询一次 → 很难撞上 → 告警忽隐忽现。
                if (working && roland.radar.hasContact(player, now)) {
                    type = RadarWarningMessage.TYPE_RADAR;
                    trackingFlag = roland.radar.isLocked(player, now)
                            && roland.getAttackTarget() == player;
                }
            }

            // ===== 雷达照射（旧路径：装了雷达模块的普通炮塔）=====
            // 雷达本质上是"探测距离更远的大号视觉"：不隐身、但**必须视线可达**。
            // 这里也不能用 TurretSensors.canDetect(RADAR,...)（那是索敌规则，要求空中目标+接近率，
            // 站地上的玩家永远不满足），只用"雷达在工作 + 在雷达作用距离内 + 视线可达"。
            if (type < 0 && e instanceof ITurretEntity && e instanceof EntityLivingBase) {
                ITurretEntity turret = (ITurretEntity) e;
                EntityLivingBase turretEntity = (EntityLivingBase) e;
                boolean radarActive = TurretSensors.activeSensors(turret)
                        .contains(TurretSensorType.RADAR);
                double radarRange = TurretSensors.rangeOf(TurretSensorType.RADAR);
                // 0.53.1：**没电 / 红石不允许的炮塔不执行任何索敌**，自然也不该发出雷达信号
                com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster master = turret.getMasterTile();
                boolean powered = master != null && master.getEnergyStorage().getEnergyStored() > 0;
                boolean redstoneOk = turret.isRedstoneAllowed();
                if (radarActive && powered && redstoneOk
                        && dist <= Math.min(radarRange, MAX_RANGE)
                        && turretEntity.canEntityBeSeen(player)) {
                    type = RadarWarningMessage.TYPE_AI_RADAR;
                    // 已被该炮塔锁定 → "敌跟踪"（EntityLiving 才有 getAttackTarget）
                    trackingFlag = turretEntity instanceof net.minecraft.entity.EntityLiving
                            && ((net.minecraft.entity.EntityLiving) turretEntity).getAttackTarget() == player;
                }
            }

            // ===== 导弹（0.51.1：**只认雷达制导**的）=====
            // RWR 是雷达告警接收机：只有被雷达照射 / 雷达制导的威胁才会响。
            //   罗兰导弹（RolandMissileProjectile / RolandMissileProjectileNuke）雷达制导 → 触发
            //   红外热追踪导弹（IRMissileProjectile 等）→ 不触发（以后由红外感应模块负责）
            if (type < 0) {
                String cls = e.getClass().getSimpleName();
                boolean radarGuided = e instanceof com.teamytz.tgceaddon.entities.projectiles.RolandMissileProjectile
                        || cls.startsWith("RolandMissile");
                boolean irGuided = cls.startsWith("IRMissile") || cls.contains("HeatSeek");
                if (radarGuided && !irGuided) {
                    // 1.13.0：39/脱锁后失导的雷达弹不再持续报 MSL
                    if (e instanceof com.teamytz.tgceaddon.entities.projectiles.RolandMissileProjectile
                            && !((com.teamytz.tgceaddon.entities.projectiles.RolandMissileProjectile) e).isGuided()) {
                        continue;
                    }
                    Vec3d toPlayer = ppos.subtract(new Vec3d(e.posX, e.posY, e.posZ));
                    Vec3d vel = new Vec3d(e.motionX, e.motionY, e.motionZ);
                    // 0.55.2：**只显示正在逼近的导弹**。已掠过/正在远离的导弹不再报"敌导弹"，
                    // 否则导弹从你身边飞过之后 RWR 还会一直亮着。
                    incoming = vel.dotProduct(toPlayer) > 0.0D;
                    if (incoming) {
                        type = RadarWarningMessage.TYPE_MISSILE;
                    }
                }
            }

            if (type < 0) {
                continue;
            }

            // ===== 去重（0.53.0）=====
            // 一座炮塔可能由多个实体组成（基座/炮塔/配件），同一部雷达会被重复扫到；
            // 这里按"基座坐标 + 类型"归并，避免一圈信号其实来自同一部雷达。
            String key;
            int sourceId;
            if (e instanceof com.teamytz.tgceaddon.entities.EntityFB
                    || e instanceof com.teamytz.tgceaddon.entities.EntityWingman) {
                // 1.30.3：僚机使用独立 “W:” 键（与 FB 的 “F:” 区分），各自作为独立雷达源显示
                key = (e instanceof com.teamytz.tgceaddon.entities.EntityWingman ? "W:" : "F:") + e.getEntityId();
                sourceId = e.getEntityId();
            } else if (e instanceof ITurretEntity) {
                com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster master =                        ((ITurretEntity) e).getMasterTile();
                key = "T:" + (master != null ? master.getPos().toString() : ("E" + e.getEntityId()));
                // 炮塔信号源用基座坐标哈希，保证同一部雷达跨扫描 ID 稳定
                sourceId = master != null ? master.getPos().hashCode() : e.getEntityId();
            } else {
                key = "M:" + Math.round(e.posX / 2.0D) + "," + Math.round(e.posZ / 2.0D);
                // 导弹信号源用实体 ID（同一枚导弹在飞行过程中保持稳定）
                sourceId = e.getEntityId();
            }
            if (!seenKeys.add(key + "#" + type)) {
                continue;
            }

            // 世界方位：atan2(dx, dz)（+Z 为 0，顺时针增加）
            double dx = e.posX - player.posX;
            double dz = e.posZ - player.posZ;
            bearings.add((float) Math.atan2(dx, dz));
            distances.add((float) dist);
            types.add(type);
            incomingFlags.add(incoming);
            trackingFlags.add(trackingFlag);
            sourceIds.add(sourceId);

            if (bearings.size() >= MAX_CONTACTS) {
                break;
            }
        }

        int n = bearings.size();
        float[] b = new float[n];
        float[] d = new float[n];
        byte[] t = new byte[n];
        boolean[] in = new boolean[n];
        boolean[] tr = new boolean[n];
        int[] sid = new int[n];
        for (int i = 0; i < n; i++) {
            b[i] = bearings.get(i);
            d[i] = distances.get(i);
            t[i] = types.get(i);
            in[i] = incomingFlags.get(i);
            // 0.54.0 修复：之前漏了这行 → tracking 数组恒为 false，"敌跟踪"永远不显示
            tr[i] = trackingFlags.get(i);
            sid[i] = sourceIds.get(i);
        }
        return new RadarWarningMessage(b, d, t, in, tr, sid);
    }
}
