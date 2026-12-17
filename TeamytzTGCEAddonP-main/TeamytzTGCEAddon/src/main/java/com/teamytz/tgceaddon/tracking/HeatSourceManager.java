package com.teamytz.tgceaddon.tracking;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.Mod;
import techguns.entities.projectiles.RocketProjectile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 红外热源管理器（1.03.12 清理）
 *
 * <p>所有"热"判定统一由 {@code TemperatureSystem} 的摄氏温度给出；旧的 HEAT_LEVELS
 * 衰减表、静态热值常量、entityHeatValues 配置已全部移除（它们与摄氏度体系冲突）。
 * 查询接口：</p>
 *   - getEntityBaseHeat(entity) / getEntityHeat(entity, obs...) : 实体温度及随距离衰减后的热值
 *   - hasHeatSignature(entity) : 目标是否高于所在环境（供炮塔红外传感器）
 *   - findHottestInCone(...)   : 锥体内最热目标（实体或高温方块，方块需视线可达）
 *   - getHeatBlocks(world)     : 已注册的热源测试方块坐标
 *
 * 仅在服务端维护(热追踪导弹在服务端工作)。
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class HeatSourceManager {

    private static int dbgLosFail = 0;

    /** 方块热源条目有效时长(tick):超过则视为失效(方块被卸载/破坏后自动过期) */
    public static final long BLOCK_HEAT_TIMEOUT = 100;

    // ===== 热值模型(导弹/发射器观感) =====
    /** 每格距离热值衰减(°C/格) */
    public static final float HEAT_DROP_PER_BLOCK = 3.0f;
    /** 可锁定最低热值(°C)。额外还要求高于目标所在环境 MIN_LOCK_HEAT 以上（见 findHottestInCone） */
    public static final float MIN_LOCK_HEAT = 100.0f;
    /** 方块热源恒定热值(热源测试方块,不随距离衰减) */
    public static final float BLOCK_HEAT = 1100.0f;

    /** 方块热源:World(弱引用) -> (方块坐标 -> 最后刷新 tick) */
    private static final WeakHashMap<World, Map<BlockPos, Long>> HEAT_BLOCKS = new WeakHashMap<>();

    private HeatSourceManager() {
    }

    /** 实体基础热值(未随距离衰减):统一由 TemperatureSystem 的摄氏温度给出 */
    public static float getEntityBaseHeat(Entity entity) {
        if (entity == null) {
            return 0.0f;
        }
        return (float) com.teamytz.tgceaddon.util.TemperatureSystem.entity(entity);
    }

    /**
     * 实体热源在观察者眼中的可见热值:
     * - 玩家:剩余信号 × (100 − 距离 × 0.5)
     * - 末影水晶/科技枪导弹:基础热值 − 距离 × 0.5(恒定,不随时间衰减)
     * 非热源返回 0。
     */
    public static float getEntityHeat(Entity entity, double obsX, double obsY, double obsZ) {
        if (entity == null) {
            return 0.0f;
        }
        // 1.03.2: 统一用温度体系
        float base = getEntityBaseHeat(entity);
        if (base <= MIN_LOCK_HEAT) {
            return 0.0f;
        }
        double dx = entity.posX - obsX;
        double dy = entity.posY - obsY;
        double dz = entity.posZ - obsZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double heat = base - dist * HEAT_DROP_PER_BLOCK;
        return (float) Math.max(0.0, heat);
    }

    /**
     * 目标是否有红外热信号（1.03.11，供炮塔红外传感器判定用）。
     *
     * <p>旧实现直接拿 {@link #getEntityHeat} 是否 >0 当"有没有热"。但这个方法同时承担了
     * 导弹锁定门槛：基础温度 ≤ {@link #MIN_LOCK_HEAT}（100°C）直接返回 0。把热值改成摄氏度后，
     * 普通生物（36°C）和普通玩家（37°C）都被判为"没有热信号"，炮塔的红外传感器实际上废了
     * （只有直升机/烈焰人这类超过 100°C 的才看得到）。</p>
     *
     * <p>这里按"相对环境的温差"判定：只要目标温度高于它所在环境，就有热信号。与
     * {@code TemperatureSystem} 的设计（红外看热对比度）一致；沙漠里 37°C 的人比 45°C 环境冷，
     * 红外就看不到他 —— 这是设计上的物理行为。</p>
     */
    public static boolean hasHeatSignature(Entity entity) {
        if (entity == null) {
            return false;
        }
        double temp = com.teamytz.tgceaddon.util.TemperatureSystem.entity(entity);
        double ambient = com.teamytz.tgceaddon.util.TemperatureSystem.ambientAt(entity);
        return temp > ambient;
    }

    // ===== 统一锥体扫描 =====

    // ===== 热方块缓存扫描（1.03.10）=====

    /** 扫描半径（格） */
    private static final int HOT_SCAN_RADIUS = 32;   // 与旧扫描半径一致，保留远处岩浆可见性
    /** 扫描结果缓存有效时长（tick） */
    private static final long HOT_SCAN_TTL = 10;

    private static class HotScanCache {
        final double x, y, z;
        final long tick;
        final java.util.List<BlockPos> blocks;
        HotScanCache(double x, double y, double z, long tick, java.util.List<BlockPos> blocks) {
            this.x = x; this.y = y; this.z = z; this.tick = tick; this.blocks = blocks;
        }
    }

    /** World (弱引用) -> 缓存列表（最多 16 个观察点） */
    private static final java.util.WeakHashMap<World, java.util.List<HotScanCache>> HOT_SCAN =
            new java.util.WeakHashMap<>();

    /** 取观察者附近的高温方块（带缓存） */
    private static java.util.List<BlockPos> getHotBlocksNear(World world, double x, double y, double z) {
        long now = world.getTotalWorldTime();
        java.util.List<HotScanCache> list = HOT_SCAN.get(world);
        if (list != null) {
            for (HotScanCache c : list) {
                if (now - c.tick < HOT_SCAN_TTL
                        && Math.abs(c.x - x) < HOT_SCAN_RADIUS * 0.5D
                        && Math.abs(c.y - y) < HOT_SCAN_RADIUS * 0.5D
                        && Math.abs(c.z - z) < HOT_SCAN_RADIUS * 0.5D) {
                    return c.blocks;
                }
            }
        } else {
            list = new java.util.ArrayList<>();
            HOT_SCAN.put(world, list);
        }
        java.util.List<BlockPos> hot = scanHotBlocks(world, x, y, z);
        list.add(new HotScanCache(x, y, z, now, hot));
        if (list.size() > 16) {
            list.remove(0);
        }
        return hot;
    }

    /**
     * 全解析度扫描：x / y / z 步长均为 1。
     *
     * <h3>1.03.11：x/z 步长 2 -> 1（垂直下落岩浆柱锁不上的根因）</h3>
     * <p>旧扫描只在 dx/dz 同为偶数的网格上采样（相对观察者 floor 坐标）。水平岩浆湖面积大，
     * 总能盖住若干采样点；但<b>垂直下落的岩浆柱在 x/z 上只有 1×1</b>，它是否被采到完全取决于
     * 它和观察者坐标的奇偶性 —— 有 3/4 的情况整个岩浆柱一个采样点都没有，于是永远扫不到、
     * 也就永远锁不上。把 x/z 也改成步长 1 才能覆盖所有 1 格宽的热源。</p>
     *
     * <h3>性能</h3>
     * <p>体积变成 65×65×65≈27.5 万方块，所以不再逐方块调 {@code world.getBlockState} +
     * {@code TemperatureSystem.block}（普通方块还会去算生态群系环境温度）。改为直接遍历已加载区块的
     * {@link ExtendedBlockStorage} 并只判定固定高温方块：普通方块的环境温度最高只有下界 60°C，
     * 不可能达到 {@link #MIN_LOCK_HEAT}（100°C），所以只需认岩浆/火/光源那几种方块类型。</p>
     */
    private static java.util.List<BlockPos> scanHotBlocks(World world, double x, double y, double z) {
        java.util.List<BlockPos> result = new java.util.ArrayList<>();
        int cx = (int) Math.floor(x);
        int cy = (int) Math.floor(y);
        int cz = (int) Math.floor(z);
        int minX = cx - HOT_SCAN_RADIUS;
        int maxX = cx + HOT_SCAN_RADIUS;
        int minZ = cz - HOT_SCAN_RADIUS;
        int maxZ = cz + HOT_SCAN_RADIUS;
        int minY = Math.max(0, cy - HOT_SCAN_RADIUS);
        int maxY = Math.min(255, cy + HOT_SCAN_RADIUS);

        IChunkProvider provider = world.getChunkProvider();
        for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
            for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
                Chunk chunk = provider.getLoadedChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
                int x0 = Math.max(minX, chunkX << 4);
                int x1 = Math.min(maxX, (chunkX << 4) + 15);
                int z0 = Math.max(minZ, chunkZ << 4);
                int z1 = Math.min(maxZ, (chunkZ << 4) + 15);
                for (int sectionY = minY >> 4; sectionY <= (maxY >> 4); sectionY++) {
                    if (sectionY < 0 || sectionY >= sections.length) {
                        continue;
                    }
                    ExtendedBlockStorage section = sections[sectionY];
                    if (section == null || section.isEmpty()) {
                        continue;
                    }
                    int y0 = Math.max(minY, sectionY << 4);
                    int y1 = Math.min(maxY, (sectionY << 4) + 15);
                    for (int wy = y0; wy <= y1; wy++) {
                        int ly = wy & 15;
                        for (int wx = x0; wx <= x1; wx++) {
                            int lx = wx & 15;
                            for (int wz = z0; wz <= z1; wz++) {
                                IBlockState state = section.get(lx, ly, wz & 15);
                                if (state == null) {
                                    continue;
                                }
                                double temp = com.teamytz.tgceaddon.util.TemperatureSystem
                                        .specialBlockTemperature(state.getBlock());
                                if (temp > MIN_LOCK_HEAT) {
                                    result.add(new BlockPos(wx, wy, wz));
                                }
                            }
                        }
                    }
                }
            }
        }
        return result;
    }

    /** 热源扫描结果:实体(玩家/末影水晶/导弹)或热源方块(二者其一为 null) */
    public static class HeatTarget {
        public final Entity entity;
        public final BlockPos block;
        public final double heat;
        public final double dist;

        public HeatTarget(Entity entity, BlockPos block, double heat, double dist) {
            this.entity = entity;
            this.block = block;
            this.heat = heat;
            this.dist = dist;
        }

        public boolean isBlock() {
            return this.block != null;
        }
    }

    /**
     * 在观察者前方锥体内扫描热值最高的热源(玩家/末影水晶/科技枪导弹/热源方块)。
     * 热值必须"超过" MIN_LOCK_HEAT;同热值取更近者。
     *
     * @param obsX/obsY/obsZ 观察者位置(发射器持枪者眼睛 / 导弹弹体)
     * @param coneDir        锥体轴线(已归一化)
     * @param cosLimit       锥体半角余弦
     * @param maxRange       距离预筛上限(热值检查为最终判定)
     * @param ignoreEntity   忽略的实体(如导弹自身)
     * @param excludeShooter 排除的玩家(如射手自己,可为 null)
     * @param requireLOS     实体目标是否需要视线可达(发射器 true / 导弹寻的 false)
     */
    public static HeatTarget findHottestInCone(World world, double obsX, double obsY, double obsZ,
            Vec3d coneDir, double cosLimit, double maxRange, Entity ignoreEntity, EntityPlayer excludeShooter,
            boolean requireLOS) {
        return findHottestInCone(world, obsX, obsY, obsZ, coneDir, cosLimit, maxRange,
                ignoreEntity, excludeShooter, requireLOS, null);
    }

    /**
     * 1.13.5：带实体过滤器的锥体扫描（热追踪导弹用于排除自己刚发射的其它导弹等）。
     * entityFilter 为 null 时不过滤；只过滤实体目标，方块热源仍照常参与。
     */
    public static HeatTarget findHottestInCone(World world, double obsX, double obsY, double obsZ,
            Vec3d coneDir, double cosLimit, double maxRange, Entity ignoreEntity, EntityPlayer excludeShooter,
            boolean requireLOS, java.util.function.Predicate<Entity> entityFilter) {
        HeatTarget best = null;

        // 1. 所有实体（统一走温度体系，1.03.2）
        //    之前只扫「热源玩家」和「有配置热值的实体」，现在一律用
        //    TemperatureSystem 的摄氏温度判定：温度 > MIN_LOCK_HEAT(100°C) 才能被锁定。
        //    覆盖：加速玩家(800°C)、末影水晶(120°C)、导弹(1200°C)、热诱弹(1500°C)、
        //    烈焰人/岩浆怪等高温生物。
        for (Entity e : world.loadedEntityList) {
            if (e == ignoreEntity || e == excludeShooter || e.isDead) {
                continue;
            }
            if (entityFilter != null && !entityFilter.test(e)) {
                continue;
            }
            double temp = com.teamytz.tgceaddon.util.TemperatureSystem.entity(e);
            // 1.03.12：温度下限是双重的 —— 绝对温度与"高于所在环境的温差"都要 > MIN_LOCK_HEAT；
            // 下界/沙漠等高温环境下，普通地面方块与其上的普通生物都不足以形成 100°C 以上的热对比度。
            double ambient = com.teamytz.tgceaddon.util.TemperatureSystem.ambientAt(e);
            if (temp <= MIN_LOCK_HEAT || temp - ambient <= MIN_LOCK_HEAT) {
                continue;
            }
            double tx = e.posX;
            double ty = e.posY + e.height * 0.5D;
            double tz = e.posZ;
            Vec3d to = new Vec3d(tx - obsX, ty - obsY, tz - obsZ);
            double dist = to.lengthVector();
            if (dist > maxRange) {
                continue;
            }
            to = to.normalize();
            if (coneDir.dotProduct(to) < cosLimit) {
                continue;
            }
            if (requireLOS && !isLineOfSight(world, obsX, obsY, obsZ, tx, ty, tz)) {
                if (dbgLosFail < 5) {
                    dbgLosFail++;
                    TGCEAddon.getLogger().info(
                            "[IR][DEBUG] 实体 {} 温度={} 距={} 但视线被遮挡(reject)",
                            e.getName(), String.format("%.0f", temp), String.format("%.0f", dist));
                }
                continue;
            }
            double heat = temp - dist * HEAT_DROP_PER_BLOCK;
            if (heat > MIN_LOCK_HEAT && isBetter(best, heat, dist)) {
                best = new HeatTarget(e, null, heat, dist);
            }
        }

        // 3. 方块热源（注册方块 + 附近高温块）
        //    1.03.10：新增带缓存的热方块扫描。
        //    旧实现每 tick 在玩家周围用步长 4 的网格重新采样：
        //    - y 轴同样步长 4 → 薄薄一层岩浆洲会被跳过（没采到就是无目标）
        //    - 网格锚点随玩家移动，每移动一格采样点完全变了
        //    于是目标时有时无 → lockTicks 不断被清零 → 乖乖凐不到 15 tick 。
        //    现在改为：每 10 tick 做一次全解析度（y 步长 1）扫描，结果缓存 10 tick。
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        for (BlockPos bp : getHotBlocksNear(world, obsX, obsY, obsZ)) {
            double tx = bp.getX() + 0.5D;
            double ty = bp.getY() + 0.5D;
            double tz = bp.getZ() + 0.5D;
            Vec3d to = new Vec3d(tx - obsX, ty - obsY, tz - obsZ);
            double dist = to.lengthVector();
            if (dist > maxRange) {
                continue;
            }
            to = to.normalize();
            if (coneDir.dotProduct(to) < cosLimit) {
                continue;
            }
            // 1.03.12：方块目标必须真被看到。之前方块分支完全没有 LOS 检测，
            // 在下界对着脚下的下界岩就能把岩层下方/墙后的岩浆锁进来（表现为"随便一块下界岩也能锁"）。
            if (requireLOS && !isBlockVisible(world, obsX, obsY, obsZ, bp)) {
                continue;
            }
            double temp = com.teamytz.tgceaddon.util.TemperatureSystem.block(world, bp);
            // 温度下限：绝对温度与"高于环境"都要超过门槛；环境温度本身（如下界 60°C）永远不够。
            double ambient = com.teamytz.tgceaddon.util.TemperatureSystem.ambient(world, bp);
            if (temp <= MIN_LOCK_HEAT || temp - ambient <= MIN_LOCK_HEAT) {
                continue;
            }
            double heat = temp - dist * HEAT_DROP_PER_BLOCK;
            if (heat > MIN_LOCK_HEAT && isBetter(best, heat, dist)) {
                best = new HeatTarget(null, bp, heat, dist);
            }
        }
        // 3b. 注册的测试热源方块
        for (BlockPos bp : getHeatBlocks(world)) {
            if (!seen.add(bp)) {
                continue;
            }
            double tx = bp.getX() + 0.5D;
            double ty = bp.getY() + 0.5D;
            double tz = bp.getZ() + 0.5D;
            Vec3d to = new Vec3d(tx - obsX, ty - obsY, tz - obsZ);
            double dist = to.lengthVector();
            if (dist > maxRange) {
                continue;
            }
            to = to.normalize();
            if (coneDir.dotProduct(to) < cosLimit) {
                continue;
            }
            if (requireLOS && !isBlockVisible(world, obsX, obsY, obsZ, bp)) {
                continue;
            }
            double ambient = com.teamytz.tgceaddon.util.TemperatureSystem.ambient(world, bp);
            if (BLOCK_HEAT - ambient <= MIN_LOCK_HEAT) {
                continue;
            }
            double heat = BLOCK_HEAT;
            if (heat > MIN_LOCK_HEAT && isBetter(best, heat, dist)) {
                best = new HeatTarget(null, bp, heat, dist);
            }
        }

        return best;
    }

    private static boolean isBetter(HeatTarget current, double heat, double dist) {
        if (current == null) {
            return true;
        }
        if (heat > current.heat + 0.001D) {
            return true;
        }
        return Math.abs(heat - current.heat) <= 0.001D && dist < current.dist;
    }

    private static boolean isLineOfSight(World world, double x1, double y1, double z1,
            double x2, double y2, double z2) {
        RayTraceResult rtr = world.rayTraceBlocks(new Vec3d(x1, y1, z1), new Vec3d(x2, y2, z2), false, true, false);
        return rtr == null || rtr.typeOfHit != RayTraceResult.Type.BLOCK;
    }

    /**
     * 方块目标是否真的可见（1.03.12）。
     *
     * <p>对看目标方块本身的射线：如果先命中的就是它（射线到达其碰撞箱），算可见；
     * 命中别的方块（例如挡在岩浆前面的下界岩）算被遮挡。液体/无碰撞箱方块（岩浆/火）本身
     * 不会挡住射线，所以暴露的岩浆依然可见。</p>
     */
    public static boolean isBlockVisible(World world, double obsX, double obsY, double obsZ, BlockPos bp) {
        double tx = bp.getX() + 0.5D;
        double ty = bp.getY() + 0.5D;
        double tz = bp.getZ() + 0.5D;
        RayTraceResult rtr = world.rayTraceBlocks(new Vec3d(obsX, obsY, obsZ), new Vec3d(tx, ty, tz),
                false, true, false);
        if (rtr == null || rtr.typeOfHit != RayTraceResult.Type.BLOCK) {
            return true;
        }
        return bp.equals(rtr.getBlockPos());
    }


    // ===== 方块热源 =====

    /** 注册方块热源(由热源方块的 TileEntity 每 tick 刷新,服务端) */
    public static void registerHeatBlock(World world, BlockPos pos) {
        if (world == null || pos == null) {
            return;
        }
        Map<BlockPos, Long> map = HEAT_BLOCKS.get(world);
        if (map == null) {
            map = new HashMap<>();
            HEAT_BLOCKS.put(world, map);
        }
        boolean first = map.isEmpty();
        map.put(pos, world.getTotalWorldTime());
        if (TGCEAddon.DEBUG_IR && first) {
            TGCEAddon.getLogger().info("[IR] 热源方块注册 @ (" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")");
        }
    }

    /** 注销方块热源(方块破坏/卸载时,服务端) */
    public static void unregisterHeatBlock(World world, BlockPos pos) {
        if (world == null || pos == null) {
            return;
        }
        Map<BlockPos, Long> map = HEAT_BLOCKS.get(world);
        if (map != null) {
            boolean contained = map.remove(pos) != null;
            if (map.isEmpty()) {
                HEAT_BLOCKS.remove(world);
            }
            if (TGCEAddon.DEBUG_IR && contained) {
                TGCEAddon.getLogger().info("[IR] 热源方块注销 @ (" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")");
            }
        }
    }

    /** 获取指定世界的所有方块热源坐标(仅存活期内,即方块仍被加载刷新) */
    public static List<BlockPos> getHeatBlocks(World world) {
        Map<BlockPos, Long> map = HEAT_BLOCKS.get(world);
        if (map == null || map.isEmpty()) {
            return Collections.emptyList();
        }
        long now = world.getTotalWorldTime();
        List<BlockPos> result = new ArrayList<>();
        for (Map.Entry<BlockPos, Long> entry : map.entrySet()) {
            if (now - entry.getValue() < BLOCK_HEAT_TIMEOUT) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

}
