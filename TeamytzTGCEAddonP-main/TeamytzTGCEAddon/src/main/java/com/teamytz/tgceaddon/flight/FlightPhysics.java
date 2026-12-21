package com.teamytz.tgceaddon.flight;

import net.minecraft.util.math.Vec3d;

/**
 * 简化刚体 + 气动飞行物理（docs/13 v5 Phase 1）。
 *
 * <p>不含失速/撞墙伤害；位移由调用方通过 Entity.move 做 MC 碰撞。</p>
 */
public final class FlightPhysics {

    private static final Vec3d GRAVITY = new Vec3d(0.0D, -FlightConfig.G0, 0.0D);

    private FlightPhysics() {
    }

    /**
     * 推进 tickSeconds（拆 SUBSTEPS 子步），返回本 tick 世界位移（单位：格 = 米）。
     * 调用方负责用 MC move() 做碰撞，并在碰撞后修正 FlightState.velocity。
     */
    public static Vec3d step(FlightState s, FlightProfile p, double tickSeconds, int substeps) {
        int n = Math.max(1, substeps);
        double dt = tickSeconds / n;
        Vec3d displacement = new Vec3d(0.0D, 0.0D, 0.0D);

        for (int i = 0; i < n; i++) {
            Vec3d v = s.velocity;
            double V = v.lengthVector();
            Vec3d vhat = V > 1.0E-4D ? v.scale(1.0D / V) : s.forward;

            Vec3d down = s.up.scale(-1.0D);
            double u = v.dotProduct(s.forward);
            double vRight = v.dotProduct(s.right);
            double wDown = v.dotProduct(down);
            double alpha = Math.atan2(wDown, u);
            double beta = V > 1.0E-4D ? Math.asin(FlightMath.clamp(vRight / V, -1.0D, 1.0D)) : 0.0D;

            double qbar = 0.5D * p.rho * V * V;
            double cl = FlightMath.clamp(p.cl0 + p.clAlpha * alpha, -p.clMax, p.clMax);
            double cd = p.cd0 + p.kInduced * cl * cl;

            Vec3d liftDir = s.right.crossProduct(vhat);
            if (liftDir.lengthVector() < 1.0E-5D) {
                liftDir = s.up;
            }
            liftDir = liftDir.normalize();

            double thrust = s.throttle * p.thrustMax;
            if (s.afterburner) {
                // 1.16.0：AI 加力脱离。使用“目标速度下的平飞阻力”作为固定加力推力：
                // 低于目标速度时自然加速，高于目标速度时阻力增大自然减速；没有速度反馈环，避免推重振荡。
                double targetSpeed = Math.max(p.vMaxTarget + 5.0D, s.afterburnerTargetSpeed);
                double qT = 0.5D * p.rho * targetSpeed * targetSpeed;
                double clLevel = FlightMath.clamp(p.mass * FlightConfig.G0 / Math.max(1.0D, qT * p.wingArea),
                        -p.clMax, p.clMax);
                double cdLevel = p.cd0 + p.kInduced * clLevel * clLevel;
                // 1.35：补偿大速度/机动时的诱导阻力与实际姿态偏差，确保加力能真正超过目标速度。
                double dragAtTarget = (qT * p.wingArea * cdLevel + p.extraDragK * targetSpeed * targetSpeed) * 1.35D;
                thrust = FlightMath.clamp(dragAtTarget, 0.0D, p.thrustMax * 10.0D);
            }
            Vec3d force = s.forward.scale(thrust)
                    .add(liftDir.scale(qbar * p.wingArea * cl))
                    .add(vhat.scale(-qbar * p.wingArea * cd))
                    .add(s.right.scale(-qbar * p.wingArea * p.cyBeta * beta))
                    .add(vhat.scale(-p.extraDragK * V * V))
                    .add(new Vec3d(0.0D, -p.mass * FlightConfig.G0, 0.0D));

            // 力矩（机体轴 x=滚转, y=俯仰, z=偏航）
            double Vdamp = Math.max(V, 5.0D);
            double qS = qbar * p.wingArea;
            double mRoll = qS * p.span
                    * (p.clDeltaA * s.aileron + p.clP * (s.rollRate * p.span / (2.0D * Vdamp)));
            double mPitch = qS * p.chord
                    * (p.cm0 + p.cmAlpha * alpha + p.cmDeltaE * s.elevator
                    + p.cmQ * (s.pitchRate * p.chord / (2.0D * Vdamp)));
            double mYaw = qS * p.span
                    * (p.cnBeta * beta + p.cnDeltaR * s.rudder
                    + p.cnR * (s.yawRate * p.span / (2.0D * Vdamp)));

            // Euler 方程（对角惯量）
            double hx = p.inertiaRoll * s.rollRate;
            double hy = p.inertiaPitch * s.pitchRate;
            double hz = p.inertiaYaw * s.yawRate;
            double gx = s.pitchRate * hz - s.yawRate * hy;
            double gy = s.yawRate * hx - s.rollRate * hz;
            double gz = s.rollRate * hy - s.pitchRate * hx;

            s.rollRate += ((mRoll - gx) / p.inertiaRoll) * dt;
            s.pitchRate += ((mPitch - gy) / p.inertiaPitch) * dt;
            s.yawRate += ((mYaw - gz) / p.inertiaYaw) * dt;

            double maxRoll = p.maxRollRateRad;
            if (s.rollRate > maxRoll) {
                s.rollRate = maxRoll;
            } else if (s.rollRate < -maxRoll) {
                s.rollRate = -maxRoll;
            }

            // 姿态：用机体角速度（世界矢量）转动正交基
            Vec3d omegaWorld = s.forward.scale(s.rollRate)
                    .add(s.right.scale(s.pitchRate))
                    .add(s.up.scale(-s.yawRate));
            double angle = omegaWorld.lengthVector() * dt;
            if (angle > 1.0E-9D) {
                Vec3d axis = omegaWorld.normalize();
                s.forward = FlightMath.rotateAroundAxis(s.forward, axis, angle);
                s.right = FlightMath.rotateAroundAxis(s.right, axis, angle);
                s.up = FlightMath.rotateAroundAxis(s.up, axis, angle);
                FlightMath.orthonormalize(s);
            }

            // 平移 + G 力（真实速度矢量增量 → 比力）
            Vec3d oldV = s.velocity;
            Vec3d accel = force.scale(1.0D / p.mass);
            Vec3d newV = oldV.add(accel.scale(dt));
            Vec3d gVec = newV.subtract(oldV).scale(1.0D / dt).subtract(GRAVITY).scale(1.0D / FlightConfig.G0);
            s.lastGz = gVec.dotProduct(s.up);
            s.velocity = newV;
            displacement = displacement.add(newV.scale(dt));
        }
        return displacement;
    }

    /** 碰撞后的速度修正（水平撞墙清水平速度；撞顶清向上速度）。 */
    public static void resolveCollisionVelocity(FlightState s, boolean horizontal, boolean vertical) {
        if (horizontal) {
            s.velocity = new Vec3d(0.0D, s.velocity.y, 0.0D);
        }
        if (vertical && s.velocity.y > 0.0D) {
            s.velocity = new Vec3d(s.velocity.x, 0.0D, s.velocity.z);
        }
    }
}
