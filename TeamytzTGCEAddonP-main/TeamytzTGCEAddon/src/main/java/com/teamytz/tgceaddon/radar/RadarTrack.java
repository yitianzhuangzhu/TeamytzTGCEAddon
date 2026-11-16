package com.teamytz.tgceaddon.radar;

import net.minecraft.entity.EntityLivingBase;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 一条雷达航迹（0.55.0）。
 *
 * <p>一个目标在雷达里的一生：被波束扫到 → 建立航迹 → 累积距离采样 → 算出**水平径向速度**
 * → 确认 / 滑行 / 丢失。</p>
 *
 * <p>距离采样存的是 {@code {水平距离, tick}}，用最小二乘拟合斜率得到"接近速度"，
 * 而不是估算三维速度向量再点乘 —— 这样悬停、垂直起降、切向掠过都会自然得到 ≈0 的径向速度。</p>
 */
public final class RadarTrack {

    public enum State {
        /** 刚扫到一次，还不算数 */
        TENTATIVE,
        /** 已确认：可以被炮塔锁定 */
        CONFIRMED,
        /** 暂时没扫到（1~2 圈），保持锁定但这几圈不更新 */
        COASTING,
        /** 丢失（超过 3 圈没扫到） */
        LOST
    }

    /** 目标 */
    public final EntityLivingBase entity;
    public final int entityId;

    /** 最近一次被照射时的水平距离 / 方位角（弧度）/ 仰角（弧度） */
    public double rangeH;
    public double azimuth;
    public double elevation;

    /** 水平径向速度（格/tick，正数 = 正在接近） */
    public double closingSpeed;

    /** 已经有多少次"波束中心扫过"的采样 */
    public int samples;

    /** 最近一次被照射的 tick */
    public long lastIlluminatedTick;

    /** 最近一次压入采样的 tick（避免同一 tick 重复采样） */
    public long lastSampleTick = Long.MIN_VALUE;

    public State state = State.TENTATIVE;

    /** 距离采样历史：每个元素 {水平距离, tick} */
    private final Deque<double[]> history = new ArrayDeque<>();
    private static final int MAX_SAMPLES = 8;

    public RadarTrack(EntityLivingBase entity) {
        this.entity = entity;
        this.entityId = entity.getEntityId();
    }

    /**
     * 被波束照到（不一定压采样）。
     *
     * <p>0.55.1 修复：之前只有"波束中心掠过"才刷新 {@link #lastIlluminatedTick}，
     * 于是刚建立、还没采样的航迹（lastIlluminatedTick = 0）会被 {@code decay()} 当过期立刻删掉，
     * 表现为"笔直对着飞也不锁定、某些机动反而能锁"。</p>
     */
    public void markIlluminated(long now) {
        this.lastIlluminatedTick = now;
    }

    /** 波束内压入一个采样并更新径向速度 */
    public void sample(double rangeH, long now) {
        // 0.56.0：距上次采样已过大半圈 → 这是**新的一次掠过**，清空历史。
        // 否则"上一圈的接近段"与"这一圈的远离段"混在一起，最小二乘斜率被拉平，
        // 表现为飞掠时一会儿锁定一会儿丢失。
        if (this.lastSampleTick != Long.MIN_VALUE
                && now - this.lastSampleTick > RadarSystem.TICKS_PER_REVOLUTION / 2) {
            this.history.clear();
        }
        this.lastSampleTick = now;
        this.rangeH = rangeH;
        this.lastIlluminatedTick = now;
        this.samples++;
        this.history.addLast(new double[]{rangeH, (double) now});
        while (this.history.size() > MAX_SAMPLES) {
            this.history.removeFirst();
        }
        double instant = computeClosingSpeed();
        // 0.56.0：EMA 平滑（0.5/0.5），避免单次掠过里 1~2 个采样就把速度拉到 0
        this.closingSpeed = (this.samples <= 1) ? instant : (this.closingSpeed * 0.5D + instant * 0.5D);
        if (this.samples >= RadarSystem.CONFIRM_SAMPLES && this.closingSpeed > RadarSystem.MIN_CLOSING_SPEED) {
            this.state = State.CONFIRMED;
        }
    }

    /** 用最小二乘拟合 rangeH(t) 的斜率，取负得到"接近速度" */
    private double computeClosingSpeed() {
        int n = this.history.size();
        if (n < 2) {
            return 0.0D;
        }
        double sumT = 0, sumR = 0, sumTT = 0, sumTR = 0;
        for (double[] s : this.history) {
            double t = s[1];
            double r = s[0];
            sumT += t;
            sumR += r;
            sumTT += t * t;
            sumTR += t * r;
        }
        double denom = n * sumTT - sumT * sumT;
        if (Math.abs(denom) < 1.0E-6D) {
            return 0.0D;
        }
        double slope = (n * sumTR - sumT * sumR) / denom;   // dRange/dt
        return -slope;                                      // 距离在减小 → 接近速度为正
    }

    /** 这一圈没扫到：按丢失了几圈推进状态 */
    public void miss(long now, int ticksPerRevolution, int coastRevolutions, int lostRevolutions) {
        long since = now - this.lastIlluminatedTick;
        if (since > (long) ticksPerRevolution * lostRevolutions) {
            this.state = State.LOST;
        } else if (since > (long) ticksPerRevolution * coastRevolutions) {
            if (this.state == State.CONFIRMED) {
                this.state = State.COASTING;
            }
        }
    }

    /** 能否被炮塔锁定（已确认 + 仍在接近 + 目标活着） */
    public boolean isLockable(long now, int lostTicks) {
        return this.entity != null && !this.entity.isDead
                && this.state != State.LOST
                && this.state != State.TENTATIVE
                && (now - this.lastIlluminatedTick) <= lostTicks;
    }
}
