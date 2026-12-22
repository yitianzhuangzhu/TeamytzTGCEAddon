package com.teamytz.tgceaddon.explosion;

import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 自研爆炸体系（docs/19）：球面射线 + 方块成本预算的方块破坏计算器（纯计算，不改世界）。
 *
 * <p>算法：</p>
 * <ol>
 *   <li>方向：Fibonacci 球面均匀采样（黄金角螺旋），射线数 N = clamp(round(density × 4πR²), 16, 100000)；</li>
 *   <li>步进：3D DDA（Amanatides &amp; Woo）逐格访问射线穿过的方块（与方块网格对齐，无 0.3 步长重复/遗漏）；</li>
 *   <li>能量：每条射线独立持有 rayEnergy；遇到可破坏方块时若能量 ≥ 成本则破坏并扣除成本，
 *       能量不足则射线停在该方块前；空气/液体（默认）不扣能量；黑名单/不可破坏方块直接终止射线；</li>
 *   <li>快照语义：所有射线都在同一份世界状态上计算（计算过程不改世界），结果取并集；
 *       同一方块被多条射线命中会多次扣各自射线能量，但只记入一次破坏集合；与射线处理顺序无关。</li>
 * </ol>
 */
public final class RayBlastCalculator {

    private static final int MIN_RAYS = 16;
    private static final int MAX_RAYS = 100000;

    private RayBlastCalculator() {
    }

    /** 计算结果 */
    public static final class Result {
        /** 要破坏的方块集合（唯一，按射线处理顺序） */
        public final Set<BlockPos> destroyed;
        public final int rayCount;
        public final long blockVisits;
        public final long elapsedNanos;

        Result(Set<BlockPos> destroyed, int rayCount, long blockVisits, long elapsedNanos) {
            this.destroyed = destroyed;
            this.rayCount = rayCount;
            this.blockVisits = blockVisits;
            this.elapsedNanos = elapsedNanos;
        }
    }

    /**
     * @param energy      每条射线的能量预算（如 20）
     * @param maxDistance 单条射线最大射程（格），与能量互相独立
     * @param rayDensity  射线密度（条 / 格² 球面），N = round(density × 4πR²)
     */
    public static Result compute(World world, double cx, double cy, double cz,
                                 float energy, double maxDistance, double rayDensity,
                                 BlockCostTable costs) {
        long start = System.nanoTime();
        Set<BlockPos> destroyed = new LinkedHashSet<>();
        if (world == null || costs == null || energy <= 0.0F || maxDistance <= 0.0D || rayDensity <= 0.0D) {
            return new Result(destroyed, 0, 0L, System.nanoTime() - start);
        }
        int rays = (int) Math.round(rayDensity * 4.0D * Math.PI * maxDistance * maxDistance);
        if (rays < MIN_RAYS) {
            rays = MIN_RAYS;
        }
        if (rays > MAX_RAYS) {
            rays = MAX_RAYS;
        }
        long[] visits = new long[1];
        double goldenAngle = Math.PI * (3.0D - Math.sqrt(5.0D));
        for (int i = 0; i < rays; i++) {
            // Fibonacci 球面均匀采样：z ∈ (-1,1)，经度按黄金角递增
            double z = 1.0D - (2.0D * (double) i + 1.0D) / (double) rays;
            double r = Math.sqrt(Math.max(0.0D, 1.0D - z * z));
            double phi = goldenAngle * (double) i;
            double dx = Math.cos(phi) * r;
            double dy = z;
            double dz = Math.sin(phi) * r;
            castRay(cx, cy, cz, dx, dy, dz, maxDistance, (double) energy, costs, destroyed, visits);
        }
        return new Result(destroyed, rays, visits[0], System.nanoTime() - start);
    }

    /** 沿方向逐格 DDA 前进，按预算扣除方块成本。 */
    private static void castRay(double sx, double sy, double sz,
                                double dx, double dy, double dz,
                                double maxDist, double energy,
                                BlockCostTable costs, Set<BlockPos> destroyed, long[] visits) {
        int bx = (int) Math.floor(sx);
        int by = (int) Math.floor(sy);
        int bz = (int) Math.floor(sz);

        int stepX = dx > 0.0D ? 1 : (dx < 0.0D ? -1 : 0);
        int stepY = dy > 0.0D ? 1 : (dy < 0.0D ? -1 : 0);
        int stepZ = dz > 0.0D ? 1 : (dz < 0.0D ? -1 : 0);

        double tDeltaX = dx == 0.0D ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dx);
        double tDeltaY = dy == 0.0D ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dy);
        double tDeltaZ = dz == 0.0D ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dz);
        double tMaxX = dx == 0.0D ? Double.POSITIVE_INFINITY
                : (((dx > 0.0D ? (double) (bx + 1) : (double) bx) - sx) / dx);
        double tMaxY = dy == 0.0D ? Double.POSITIVE_INFINITY
                : (((dy > 0.0D ? (double) (by + 1) : (double) by) - sy) / dy);
        double tMaxZ = dz == 0.0D ? Double.POSITIVE_INFINITY
                : (((dz > 0.0D ? (double) (bz + 1) : (double) bz) - sz) / dz);

        double t = 0.0D; // 当前方块入口处的射线参数（起点方块为 0）
        double remaining = energy;
        while (t <= maxDist) {
            visits[0]++;
            int cost = costs.costOf(bx, by, bz);
            if (cost == BlockCostTable.STOP) {
                return;
            }
            if (cost > 0) {
                if (remaining < (double) cost) {
                    return; // 打不动当前方块：射线停在这里
                }
                remaining -= (double) cost;
                destroyed.add(new BlockPos(bx, by, bz));
            }
            // 前进到下一个穿过的方块
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                t = tMaxX;
                tMaxX += tDeltaX;
                bx += stepX;
            } else if (tMaxY <= tMaxZ) {
                t = tMaxY;
                tMaxY += tDeltaY;
                by += stepY;
            } else {
                t = tMaxZ;
                tMaxZ += tDeltaZ;
                bz += stepZ;
            }
        }
    }
}
