package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import com.teamytz.tgceaddon.tracking.HeatSourceManager;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 炮塔侦测系统（0.35.0）—— 三种主动索敌方式的判定规则集中在这里。
 *
 * <table border="1">
 *   <tr><th>方式</th><th>范围</th><th>探测条件</th><th>目标优先级</th></tr>
 *   <tr><td>视觉 VISUAL</td><td>100 格</td><td>视线可达（原版 {@code canEntityBeSeen}）</td><td>最近</td></tr>
 *   <tr><td>红外 INFRARED</td><td>100 格</td><td>有热信号（{@link HeatSourceManager#getEntityHeat} &gt; 0）+ 热信号未被不透明方块/液体挡住（玻璃、树叶可穿透）</td><td><b>热源最大</b></td></tr>
 *   <tr><td>雷达 RADAR</td><td>400 格</td><td>空中目标（脚下 4 格内无方块）+ <b>对炮塔有接近率</b>，不需要视线</td><td>最近</td></tr>
 * </table>
 *
 * <p><b>敌我识别不在这里</b>：所有者/友军/动物开关等由炮塔的 {@code isSuitableTarget} 统一判定，
 * 传感器只负责"能不能感知到这个目标"，两者复合使用。</p>
 *
 * <p><b>雷达接近率</b>：目标速度方向与"目标→炮塔"方向的夹角余弦必须大于
 * {@link #RADAR_MIN_CLOSING}。所以炮塔摆在目标行进路线的正侧方（速度几乎垂直于连线）、
 * 或者目标垂直起降/垂直下落时，雷达探不到；只有朝炮塔靠近时才可能被锁定。</p>
 */
public final class TurretSensors {

    /** 视觉探测范围（格） */
    public static final double VISUAL_RANGE = 100.0D;
    /** 红外探测范围（格） */
    public static final double INFRARED_RANGE = 100.0D;
    /** 雷达探测范围（格） */
    public static final double RADAR_RANGE = 400.0D;
    /** 雷达：目标脚下多少格内没有方块/液体 → 视为空中目标（0.53.2：4 → 3 格，液体也算地面） */
    public static final int RADAR_AIR_CLEARANCE = 3;
    /** 雷达：最小**接近速度**（格/tick，0.15 = 3 格/秒）。0.54.1 起不再用夹角余弦 */
    public static final double RADAR_MIN_CLOSING = 0.15D;
    /** 目标轨迹缓存存活时间（tick），超过就重建 */
    private static final int TRACK_TTL = 200;
    /** 低于这个速度（格/tick）视为静止，静止目标没有接近率 → 雷达探不到 */
    private static final double MIN_TRACK_SPEED = 0.01D;

    /** 实体 id → {x, y, z, lastTick}：算速度用（服务端玩家的 motion 字段不可靠） */
    private static final Map<Integer, double[]> TRACKS = new HashMap<>();

    private TurretSensors() {
    }

    /**
     * 炮塔**实际生效**的索敌方式（仅用于显示/日志）。
     *
     * <p>0.39.0 起模块是**叠加**而不是替换，所以这只是"主传感器"：
     * 装了模块就以模块为准（雷达模块 &gt; 红外模块），否则用注册表里该类型的默认值。
     * 真正的探测判定请用 {@link #canDetectAny} / {@link #pickTargetAny}。</p>
     */
    public static TurretSensorType resolve(ITurretEntity turret) {
        if (turret == null) {
            return TurretSensorType.VISUAL;
        }
        TurretBaseTileEntMaster master = turret.getMasterTile();
        if (master != null) {
            if (master.hasModule(TurretModule.RADAR)) {
                return TurretSensorType.RADAR;
            }
            if (master.hasModule(TurretModule.INFRARED)) {
                return TurretSensorType.INFRARED;
            }
        }
        return TurretRegistry.sensorOf(turret.getTurretType());
    }

    /**
     * 该炮塔当前**同时生效**的全部传感器（0.39.0）。
     *
     * <p>顺序 = 优先级：红外 &gt; 雷达 &gt; 视觉。**视觉永远存在** ——
     * 装模块是"多一种感知手段"，不是"换掉眼睛"。装雷达模块的炮塔仍然看得见地面目标，
     * 同时还能用雷达锁定 400 格内的空中近飞目标。</p>
     */
    public static List<TurretSensorType> activeSensors(ITurretEntity turret) {
        List<TurretSensorType> list = new java.util.ArrayList<>(3);
        if (turret == null) {
            list.add(TurretSensorType.VISUAL);
            return list;
        }
        TurretBaseTileEntMaster master = turret.getMasterTile();
        if (master != null && master.hasModule(TurretModule.INFRARED)) {
            list.add(TurretSensorType.INFRARED);
        }
        if (master != null && master.hasModule(TurretModule.RADAR)) {
            list.add(TurretSensorType.RADAR);
        }
        // 注册表里默认就是雷达的炮塔（罗兰）即使没装模块也是雷达，但视觉依旧保留
        list.add(TurretSensorType.VISUAL);
        if (TurretRegistry.sensorOf(turret.getTurretType()) == TurretSensorType.RADAR
                && !list.contains(TurretSensorType.RADAR)) {
            list.add(0, TurretSensorType.RADAR);
        }
        return list;
    }

    /** 返回第一个能探测到该目标的传感器（按优先级顺序），都不行返回 null */
    public static TurretSensorType detectingSensor(ITurretEntity owner, EntityLivingBase turretEntity,
                                                  EntityLivingBase target, long tickNow) {
        if (turretEntity == null || target == null) {
            return null;
        }
        for (TurretSensorType t : activeSensors(owner)) {
            if (canDetect(t, turretEntity, target, tickNow)) {
                return t;
            }
        }
        return null;
    }
    /**
     * 执行一次完整扫描（0.40.0）：**每种传感器各自收集自己的名单**，合成一个
     * {@link TurretSensorScan} 交给炮塔。探测与目标选择从此是两步。
     *
     * @param owner      炮塔（读模块决定有哪些传感器）
     * @param turretEntity 炮塔实体（视觉射线用）
     * @param candidates 已通过敌我识别/俯仰等过滤的候选
     * @param tickNow    服务端 tick
     */
    public static TurretSensorScan scan(ITurretEntity owner, EntityLivingBase turretEntity,
                                        List<EntityLivingBase> candidates, long tickNow) {
        TurretSensorScan result = new TurretSensorScan(maxRangeOf(owner));
        if (turretEntity == null || candidates == null || candidates.isEmpty()) {
            return result;
        }
        for (TurretSensorType sensor : activeSensors(owner)) {
            double range = rangeOf(sensor);
            for (EntityLivingBase e : candidates) {
                if (e == null || !e.isEntityAlive()) {
                    continue;
                }
                if (e.getDistanceSq(turretEntity) > range * range) {
                    continue;   // 超出这一路自己的范围
                }
                if (canDetect(sensor, turretEntity, e, tickNow)) {
                    result.add(sensor, e);
                }
            }
        }
        return result;
    }
    /** 该炮塔当前的最大探测范围（多传感器叠加时取最远的） */
    public static double maxRangeOf(ITurretEntity turret) {
        double max = VISUAL_RANGE;
        for (TurretSensorType t : activeSensors(turret)) {
            max = Math.max(max, rangeOf(t));
        }
        return max;
    }

    /** 任意一路传感器能探测到即可（模块叠加语义） */
    public static boolean canDetectAny(ITurretEntity owner, EntityLivingBase turretEntity,
                                       EntityLivingBase target, long tickNow) {
        if (turretEntity == null || target == null) {
            return false;
        }
        for (TurretSensorType t : activeSensors(owner)) {
            if (canDetect(t, turretEntity, target, tickNow)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 从候选里挑目标：按传感器优先级（红外 → 雷达 → 视觉）逐个尝试，
     * 每个传感器只在自己能探测到的候选里按它的规则挑（红外取最热、其余取最近）。
     */
    public static EntityLivingBase pickTargetAny(ITurretEntity owner, EntityLivingBase turretEntity,
                                                List<EntityLivingBase> candidates, long tickNow) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        for (TurretSensorType t : activeSensors(owner)) {
            List<EntityLivingBase> subset = new java.util.ArrayList<>();
            for (EntityLivingBase e : candidates) {
                if (canDetect(t, turretEntity, e, tickNow)) {
                    subset.add(e);
                }
            }
            EntityLivingBase best = pickTarget(t, turretEntity, subset);
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    /** 该索敌方式的有效探测范围（格） */
    public static double rangeOf(TurretSensorType type) {
        if (type == null) {
            return VISUAL_RANGE;
        }
        switch (type) {
            case INFRARED:
                return INFRARED_RANGE;
            case RADAR:
                return RADAR_RANGE;
            case VISUAL:
            default:
                return VISUAL_RANGE;
        }
    }

    /**
     * 传感器能否探测到该目标（**不含**敌我识别与射程判定）。
     *
     * @param turret 炮塔实体（视觉需要它做视线射线）
     */
    public static boolean canDetect(TurretSensorType type, EntityLivingBase turret, EntityLivingBase target, long tickNow) {
        if (turret == null || target == null || !target.isEntityAlive()) {
            return false;
        }
        if (type == null) {
            type = TurretSensorType.VISUAL;
        }
        switch (type) {
            case INFRARED:
                // 红外：只认热信号。**隐身不影响热信号**（相对视觉的最大优势）；
                // 但热信号依然会被**不透明方块与液体**挡住，只有玻璃/树叶这类透明方块可以穿透。
                // 1.03.11：旧代码用 getEntityHeat(...) > 0 当"有热信号"，但 getEntityHeat 带导弹锁定门槛
                // （基础温度 ≤ 100°C 直接返回 0），温度体系改成摄氏度后普通生物(36°C)/玩家(37°C)
                // 全被当成没热信号 —— 红外炮塔对普通目标失效。改用温差判定（比环境热就有信号）。
                return HeatSourceManager.hasHeatSignature(target)
                        && hasHeatSight(turret, target);
            case RADAR:
                // 雷达：空中目标 + 有接近率；不受隐身、也不受方块遮挡影响
                return isAirTarget(target.world, target)
                        && getClosingRate(turret, target, tickNow) > RADAR_MIN_CLOSING;   // 0.53.2：严格大于 3 格/秒
            case VISUAL:
            default:
                // 视觉：原版方式 —— 隐身（隐身药水/效果）看不到，且必须视线可达
                return !target.isInvisible() && turret.canEntityBeSeen(target);
        }
    }

    /**
     * 从候选里挑一个目标（按该传感器的优先级）。候选应当已经过距离与敌我识别过滤。
     */
    public static EntityLivingBase pickTarget(TurretSensorType type, EntityLivingBase turret, List<EntityLivingBase> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        if (type == TurretSensorType.INFRARED) {
            // 红外：热源最大者优先；热值相同再取近的。
            // **热诱弹不参与优先级**：它是干扰弹，热值最高（200）会永远抢占锁定，必须排除。
            EntityLivingBase best = null;
            float bestHeat = -1.0F;
            double bestDist = Double.MAX_VALUE;
            for (EntityLivingBase e : candidates) {
                if (isDecoy(e)) {
                    continue;
                }
                float heat = HeatSourceManager.getEntityBaseHeat(e);
                double dist = e.getDistanceSq(turret);
                if (heat > bestHeat || (heat == bestHeat && dist < bestDist)) {
                    bestHeat = heat;
                    bestDist = dist;
                    best = e;
                }
            }
            return best;
        }
        // 视觉 / 雷达：取最近
        EntityLivingBase best = null;
        double bestDist = Double.MAX_VALUE;
        for (EntityLivingBase e : candidates) {
            double d = e.getDistanceSq(turret);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    // ==================================================================
    // 红外：热信号穿透规则
    // ==================================================================

    /** 红外射线最多跨过几层透明方块 */
    private static final int MAX_IR_RAY_STEPS = 16;

    /**
     * 红外的"热视线"：**不透明方块和液体挡住热信号，玻璃/树叶这类透明方块拦不住**。
     *
     * <p>实现上是一条会"跨过透明方块继续走"的射线：每命中一个方块，
     * 判断它是否可穿透，可穿透就把起点推到命中点之后继续投射，直到命中不透明方块/液体
     * （→ 挡热）或射线走完（→ 没挡）。</p>
     */
    public static boolean hasHeatSight(EntityLivingBase turret, EntityLivingBase target) {
        if (turret == null || target == null || target.world == null) {
            return false;
        }
        Vec3d from = new Vec3d(turret.posX, turret.posY + turret.getEyeHeight(), turret.posZ);
        Vec3d to = new Vec3d(target.posX, target.posY + target.getEyeHeight() * 0.5D, target.posZ);
        double total = from.distanceTo(to);
        if (total < 0.05D) {
            return true;
        }
        Vec3d dir = to.subtract(from).normalize();
        Vec3d start = from;
        for (int i = 0; i < MAX_IR_RAY_STEPS; i++) {
            // stopOnLiquid=true：让液体也被返回，才能判定"液体挡住"
            RayTraceResult hit = target.world.rayTraceBlocks(start, to, true, true, false);
            if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
                return true;    // 一路没挡住
            }
            IBlockState state = target.world.getBlockState(hit.getBlockPos());
            if (!isHeatSeeThrough(state)) {
                return false;   // 不透明方块 或 液体 → 挡住热信号
            }
            // 透明方块：跨过命中点继续往后走
            start = hit.hitVec.add(dir.scale(0.02D));
            if (start.distanceTo(from) >= total - 0.01D) {
                return true;
            }
        }
        return false;
    }

    /**
     * 热信号能否穿过该方块：空气、玻璃、树叶、草、栅栏、玻璃板等非实心方块可以；
     * 液体（水/岩浆）与不透明实心方块不行。
     */
    private static boolean isHeatSeeThrough(IBlockState state) {
        if (state == null) {
            return true;
        }
        if (state.getMaterial().isLiquid()) {
            return false;
        }
        return !state.isOpaqueCube();
    }

    // ==================================================================
    // 雷达：空中目标 + 接近率
    // ==================================================================

    /**
     * 是否是干扰弹（热诱弹）。红外优先级里必须排除：热诱弹热值最高（200），
     * 不排除的话每发诱饵都会把炮塔的锁定全部抢走。
     *
     * <p>注意：本模组的 {@link EntityFlare} 继承 {@code Entity} 而不是 {@code EntityLivingBase}，
     * 本来就进不了炮塔的候选列表；这里再挡一道，是为了将来诱饵变成 living 实体、
     * 或整合包里别的模组的诱饵也能被排除。</p>
     */
    private static boolean isDecoy(Entity entity) {
        if (entity == null) {
            return false;
        }
        return entity instanceof EntityFlare
                || entity.getClass().getSimpleName().toLowerCase().contains("flare");
    }

    /** 目标脚下 {@link #RADAR_AIR_CLEARANCE} 格内没有方块 → 空中目标 */
    public static boolean isAirTarget(World world, EntityLivingBase target) {
        if (world == null || target == null) {
            return false;
        }
        BlockPos base = new BlockPos(MathHelper.floor(target.posX), MathHelper.floor(target.posY), MathHelper.floor(target.posZ));
        for (int i = 1; i <= RADAR_AIR_CLEARANCE; i++) {
            BlockPos p = base.down(i);
            if (!world.isBlockLoaded(p)) {
                // 未加载区块：当作没有方块（高空目标常见）
                continue;
            }
            IBlockState state = world.getBlockState(p);
            // 0.53.2：**液体也算地面** —— 站在水面/水里不算空中目标
            if (!state.getMaterial().isReplaceable() || state.getMaterial().isLiquid()) {
                return false;   // 脚下 3 格内有方块或液体 → 不是空中目标
            }
        }
        return true;
    }

    /**
     * 目标对炮塔的接近率：速度方向与"目标 → 炮塔"方向的夹角余弦。
     *
     * <p>正数=在靠近，0≈垂直掠过，负数=在远离。低于 {@link #MIN_TRACK_SPEED} 视为静止 → 返回 0。</p>
     */
    public static double getClosingRate(EntityLivingBase turret, EntityLivingBase target, long tickNow) {
        double[] track = updateTrack(target, tickNow);
        if (track == null) {
            return 0.0D;
        }
        double vx = track[0];
        double vy = track[1];
        double vz = track[2];
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (speed < MIN_TRACK_SPEED) {
            return 0.0D;
        }
        double dx = turret.posX - target.posX;
        double dy = (turret.posY + turret.getEyeHeight()) - (target.posY + target.getEyeHeight() * 0.5D);
        double dz = turret.posZ - target.posZ;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4D) {
            return 1.0D;
        }
        // 0.54.1：返回**接近速度**（格/tick），而不是夹角余弦。
        // 旧实现除以 (speed*len) 得到归一化余弦：只要朝炮塔方向稍微漂一点，
        // 余弦就接近 1 → 悬停/微飘的目标也会被判定为"高速接近"并锁定。
        // 改成速度在"目标→炮塔"方向上的投影后，静止/悬停 ≈ 0，
        // 必须真正大于 3 格/秒（0.15 格/tick）才会被雷达锁定。
        return (vx * dx + vy * dy + vz * dz) / len;
    }

    /**
     * 更新并返回实体速度（格/tick）。第一次见到某个实体时只记录位置，返回 null。
     */
    private static double[] updateTrack(EntityLivingBase target, long tickNow) {
        int id = target.getEntityId();
        double[] last = TRACKS.get(id);
        double[] result = null;
        if (last != null) {
            double dt = Math.max(1.0D, tickNow - last[3]);
            if (tickNow - last[3] > TRACK_TTL) {
                result = null;      // 太久没见：重建轨迹
            } else {
                result = new double[]{
                        (target.posX - last[0]) / dt,
                        (target.posY - last[1]) / dt,
                        (target.posZ - last[2]) / dt
                };
            }
        }
        TRACKS.put(id, new double[]{target.posX, target.posY, target.posZ, tickNow});
        return result;
    }

    /** 清理过期轨迹（由炮塔扫描顺带调用，避免长期占用内存） */
    public static void pruneTracks(long tickNow) {
        Iterator<Map.Entry<Integer, double[]>> it = TRACKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, double[]> e = it.next();
            if (tickNow - e.getValue()[3] > TRACK_TTL) {
                it.remove();
            }
        }
    }

    /** 调试用：某目标当前速度（格/tick） */
    public static Vec3d getTrackedVelocity(Entity entity) {
        double[] t = TRACKS.get(entity.getEntityId());
        return t == null ? Vec3d.ZERO : new Vec3d(t[0], t[1], t[2]);
    }
}
