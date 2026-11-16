package com.teamytz.tgceaddon.radar;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.TurretSensors;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 一座炮塔的雷达（0.55.0）—— **波束扫描式**，而不是"每 N tick 全量查询"。
 *
 * <h3>模型</h3>
 * <ul>
 *   <li>天线以 {@link #SPIN_DEG_PER_TICK} 度/tick 旋转（与罗兰雷达动画同速：10°/tick，
 *       一圈 {@value #TICKS_PER_REVOLUTION} tick ≈ 1.8 秒）</li>
 *   <li>波束宽度 {@link #BEAM_HALF_WIDTH_DEG}×2 = 30°：只有方位角落在波束内的目标才被"照射"</li>
 *   <li>波束**中心**扫过目标时（±{@code SPIN/2}）压入一个距离采样 → 每圈恰好一次</li>
 *   <li>由多个采样的距离变化拟合出**水平径向速度**（接近速度），而不是估三维速度点乘</li>
 *   <li>航迹状态机：TENTATIVE → CONFIRMED →（漏扫）COASTING →（久不更新）LOST</li>
 * </ul>
 *
 * <h3>照射 vs 锁定</h3>
 * <ul>
 *   <li>{@link #isIlluminated} —— 这一刻有没有被雷达波束照到（RWR 用这个，会随天线扫过而闪）</li>
 *   <li>{@link #isLocked} —— 航迹已确认且满足空中/接近条件（炮塔索敌与开火用这个）</li>
 * </ul>
 */
public final class RadarSystem {

    /** 天线转速（度/tick）—— 与 {@code EntityRolandTurret.RADAR_SPIN_SPEED} 保持一致 */
    public static final float SPIN_DEG_PER_TICK = 10.0F;
    /** 一圈需要多少 tick（10°/tick → 36 tick = 1.8 秒） */
    public static final int TICKS_PER_REVOLUTION = (int) (360.0F / SPIN_DEG_PER_TICK);
    /** 波束半宽（度）：总宽度 30° */
    public static final float BEAM_HALF_WIDTH_DEG = 15.0F;
    /** 确认航迹所需的采样数（每次波束中心扫过算一个采样） */
    public static final int CONFIRM_SAMPLES = 2;
    /** 锁定所需的最小接近速度（格/tick）：0.15 = 3 格/秒 */
    public static final double MIN_CLOSING_SPEED = 0.15D;
    /** 漏扫几个"圈"后进入滑行 */
    public static final int COAST_REVOLUTIONS = 2;
    /** 漏扫几个"圈"后判定丢失 */
    public static final int LOST_REVOLUTIONS = 3;
    /** 候选缓存刷新间隔（tick）：减少每 tick 的世界查询开销 */
    private static final int CANDIDATE_REFRESH = 10;

    private float angle;
    private int candidateTimer;
    private final List<EntityLivingBase> candidates = new ArrayList<>();
    private final Map<Integer, RadarTrack> tracks = new HashMap<>();

    /** 天线当前角度（度，0~360） */
    public float getAngle() {
        return this.angle;
    }

    /** 每 tick 由炮塔驱动 */
    public void tick(World world, EntityLivingBase owner, boolean working, double range) {
        if (world == null || owner == null) {
            return;
        }
        if (!working) {
            // 断电/关机：天线停转，航迹自然衰减到 LOST
            decay(world.getTotalWorldTime());
            return;
        }
        this.angle = (this.angle + SPIN_DEG_PER_TICK) % 360.0F;

        long now = world.getTotalWorldTime();
        if (--this.candidateTimer <= 0) {
            this.candidateTimer = CANDIDATE_REFRESH;
            refreshCandidates(world, owner, range);
        }

        // 波束扫过：判断方位角是否落在波束内
        for (EntityLivingBase e : this.candidates) {
            if (e == null || e.isDead || e == owner) {
                continue;
            }
            double dx = e.posX - owner.posX;
            double dz = e.posZ - owner.posZ;
            double rangeH = Math.sqrt(dx * dx + dz * dz);
            if (rangeH > range || rangeH < 0.5D) {
                continue;
            }
            double az = Math.toDegrees(Math.atan2(dx, dz));
            double delta = Math.abs(MathHelper.wrapDegrees((float) az - this.angle));
            if (delta > BEAM_HALF_WIDTH_DEG) {
                continue;
            }
            RadarTrack track = this.tracks.get(e.getEntityId());
            if (track == null) {
                track = new RadarTrack(e);
                this.tracks.put(track.entityId, track);
                // 刚建立航迹这一次也算一个采样（波束中心掠过才算，这里用半宽的一半做门限）
                if (delta <= SPIN_DEG_PER_TICK * 0.5F) {
                    track.sample(rangeH, now);
                }
                track.azimuth = Math.toRadians(az);
                track.elevation = Math.atan2(e.posY - owner.posY, rangeH);
            } else {
                track.azimuth = Math.toRadians(az);
                track.elevation = Math.atan2(e.posY - owner.posY, rangeH);
                // 只有波束**中心**掠过时才取样，保证每圈一个采样点
                if (delta <= SPIN_DEG_PER_TICK * 0.5F && now > track.lastIlluminatedTick) {
                    track.sample(rangeH, now);
                }
            }
        }
        decay(now);
    }

    /** 刷新候选（400 格立方体内的生物） */
    private void refreshCandidates(World world, EntityLivingBase owner, double range) {
        this.candidates.clear();
        AxisAlignedBB box = new AxisAlignedBB(
                owner.posX - range, owner.posY - range, owner.posZ - range,
                owner.posX + range, owner.posY + range, owner.posZ + range);
        this.candidates.addAll(world.getEntitiesWithinAABB(EntityLivingBase.class, box,
                e -> e != null && e.isEntityAlive() && !(e instanceof com.teamytz.tgceaddon.entities.ITurretEntity)));
    }

    /** 淘汰过期航迹 */
    private void decay(long now) {
        Iterator<Map.Entry<Integer, RadarTrack>> it = this.tracks.entrySet().iterator();
        while (it.hasNext()) {
            RadarTrack t = it.next().getValue();
            t.miss(now, TICKS_PER_REVOLUTION, COAST_REVOLUTIONS, LOST_REVOLUTIONS);
            if (t.state == RadarTrack.State.LOST || t.entity == null || t.entity.isDead) {
                it.remove();
            }
        }
    }

    /** 这一刻是否被雷达波束照到（RWR 用；会随天线旋转周期性为 true） */
    public boolean isIlluminated(EntityLivingBase target) {
        RadarTrack track = this.tracks.get(target.getEntityId());
        if (track == null) {
            return false;
        }
        double delta = Math.abs(MathHelper.wrapDegrees((float) Math.toDegrees(track.azimuth) - this.angle));
        return delta <= BEAM_HALF_WIDTH_DEG;
    }

    /**
     * 是否可以被锁定：航迹已确认 + 仍在接近门槛之上 + 目标处于空中（罗兰的防空语义）。
     *
     * @param now 当前 tick
     */
    public boolean isLocked(EntityLivingBase target, long now) {
        RadarTrack track = this.tracks.get(target.getEntityId());
        if (track == null || !track.isLockable(now, TICKS_PER_REVOLUTION * LOST_REVOLUTIONS)) {
            return false;
        }
        if (target.isDead || !TurretSensors.isAirTarget(target.world, target)) {
            return false;
        }
        return track.closingSpeed > MIN_CLOSING_SPEED;
    }

    /** 所有可锁定的航迹（供索敌 AI 选目标） */
    public List<RadarTrack> lockableTracks(long now) {
        List<RadarTrack> out = new ArrayList<>();
        for (RadarTrack t : this.tracks.values()) {
            if (isLocked(t.entity, now)) {
                out.add(t);
            }
        }
        return out;
    }

    /** 最近的锁定目标（同一时刻距离最短者） */
    public EntityLivingBase pickNearest(EntityLivingBase owner, long now) {
        EntityLivingBase best = null;
        double bestDist = Double.MAX_VALUE;
        for (RadarTrack t : lockableTracks(now)) {
            double d = t.entity.getDistanceSq(owner);
            if (d < bestDist) {
                bestDist = d;
                best = t.entity;
            }
        }
        return best;
    }

    public int trackCount() {
        return this.tracks.size();
    }

    /** 调试用：当前航迹摘要 */
    public String describe(long now) {
        StringBuilder sb = new StringBuilder();
        sb.append("angle=").append(String.format("%.0f", this.angle)).append("°");
        sb.append(" tracks=").append(this.tracks.size());
        for (RadarTrack t : this.tracks.values()) {
            sb.append(" [").append(t.entity.getName())
              .append(' ').append(t.state)
              .append(" v=").append(String.format("%.2f", t.closingSpeed))
              .append(" r=").append(String.format("%.0f", t.rangeH)).append(']');
        }
        return sb.toString();
    }
}
