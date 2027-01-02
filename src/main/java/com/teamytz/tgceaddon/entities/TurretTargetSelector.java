package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.EntityLivingBase;

import java.util.List;

/**
 * 炮塔的**目标选择器**（0.40.0）—— 探测与攻击之间的第二层。
 *
 * <p>传感器只负责"我看到了谁"（{@link TurretSensorScan}）；由这里决定"打谁"。
 * 默认策略（可被子类覆写）：</p>
 * <ol>
 *   <li><b>锁死不乱跳</b>：当前目标只要还在名单里、还活着、还在火炮射程内，就继续打它
 *       —— 避免两个目标来回抢权重导致炮塔抖动。</li>
 *   <li>否则按**威胁分**从低到高挑：
 *       <ul>
 *         <li>探测它的传感器优先级：红外（有热源，最危险/最该优先）&gt; 雷达 &gt; 视觉</li>
 *         <li>能进入本炮塔**火炮射程**的优先（打得到的先打）</li>
 *         <li>同等条件下距离越近越优先</li>
 *       </ul>
 *   </li>
 * </ol>
 *
 * <p>将来要加"优先打带核弹的""优先打正在攻击自己的"之类的策略，只改这一个类。</p>
 */
public final class TurretTargetSelector {

    private TurretTargetSelector() {
    }

    /**
     * 从扫描结果里挑一个目标。
     *
     * @param turret       炮塔实体（用来算距离）
     * @param scan         本轮扫描结果
     * @param current      当前正在打的目标（可为 null）
     * @param attackRange  火炮射程（格）；≤0 表示不限
     */
    public static EntityLivingBase pick(EntityLivingBase turret, TurretSensorScan scan,
                                        EntityLivingBase current, double attackRange) {
        if (scan == null || turret == null) {
            return null;
        }
        List<EntityLivingBase> all = scan.all();
        if (all.isEmpty()) {
            return null;
        }
        double rangeSq = attackRange > 0.0D ? attackRange * attackRange : Double.MAX_VALUE;

        // 1) 保持当前目标（只要它还活着、还在名单里、还能打到）
        if (current != null && current.isEntityAlive() && all.contains(current)
                && current.getDistanceSq(turret) <= rangeSq) {
            return current;
        }

        // 2) 按威胁分挑
        EntityLivingBase best = null;
        double bestScore = Double.MAX_VALUE;
        for (EntityLivingBase e : all) {
            if (!e.isEntityAlive()) {
                continue;
            }
            double distSq = e.getDistanceSq(turret);
            TurretSensorType sensor = scan.sensorOf(e);
            double sensorRank = sensorRank(sensor);
            boolean inRange = distSq <= rangeSq;
            // 分数越小越优先：传感器优先级 >> 能否打到 >> 距离
            double score = sensorRank * 1_000_000.0D + (inRange ? 0.0D : 100_000.0D) + Math.min(distSq, 99_999.0D);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    /** 传感器优先级（数字越小越优先）：红外 &gt; 雷达 &gt; 视觉 */
    private static double sensorRank(TurretSensorType sensor) {
        if (sensor == null) {
            return 3.0D;
        }
        switch (sensor) {
            case INFRARED:
                return 0.0D;
            case RADAR:
                return 1.0D;
            case RADAR_SIGNAL:
            case PLAYER_GUIDED:
                return 1.5D;
            case VISUAL:
            default:
                return 2.0D;
        }
    }
}
