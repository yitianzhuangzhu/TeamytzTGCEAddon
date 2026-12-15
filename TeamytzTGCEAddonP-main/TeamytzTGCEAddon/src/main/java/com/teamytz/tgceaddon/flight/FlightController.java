package com.teamytz.tgceaddon.flight;

import net.minecraft.util.math.Vec3d;

/**
 * 飞行控制程序（FBW）：鼠标指向 → 路径误差 → 升力矢量/法向加速度 → 舵面；WASD 手动杆覆盖。
 */
public final class FlightController {

    private FlightController() {
    }

    /** 每 tick 调用（dt=0.05s）。 */
    public static void update(FlightState s, FlightProfile p, FlightInput in, double dt) {
        boolean locked = s.controlLocked;

        // 油门：G-LOC 失控时保持当前值，输入忽略
        if (!locked) {
            double throttleDelta = FlightConfig.THROTTLE_RATE * dt;
            if (in.throttleUp) {
                s.throttle += throttleDelta;
            }
            if (in.throttleDown) {
                s.throttle -= throttleDelta;
            }
            s.throttle = FlightMath.clamp(s.throttle, 0.0D, 1.0D);
        }

        Vec3d v = s.velocity;
        double V = v.lengthVector();
        Vec3d vhat = V > 1.0E-4D ? v.scale(1.0D / V) : s.forward;

        // 失控：玩家不进行任何操作 → 参考方向 = 当前飞行/速度方向，不主动机动
        Vec3d aim = locked ? vhat : s.aimDir;
        if (aim.lengthVector() < 1.0E-6D) {
            aim = s.forward;
        }
        aim = aim.normalize();

        double e = Math.acos(FlightMath.clamp(vhat.dotProduct(aim), -1.0D, 1.0D));
        Vec3d nCmd = aim.subtract(vhat.scale(vhat.dotProduct(aim)));
        boolean aligned = false;
        if (nCmd.lengthVector() < 1.0E-3D) {
            // 指向一致：把升力矢量朝“世界向上在垂直 V̂ 平面的投影”改平
            nCmd = FlightMath.WORLD_UP.subtract(vhat.scale(vhat.dotProduct(FlightMath.WORLD_UP)));
            if (nCmd.lengthVector() < 1.0E-3D) {
                nCmd = s.up;
            }
            aligned = true;
        }
        nCmd = nCmd.normalize();

        double manualPitch = locked ? 0.0D : in.manualPitch;
        double manualRoll = locked ? 0.0D : in.manualRoll;

        // 当前升力方向（滚转通道以它作为“机翼朝上”）
        Vec3d liftDir = s.right.crossProduct(vhat);
        if (liftDir.lengthVector() < 1.0E-5D) {
            liftDir = s.up;
        }
        liftDir = liftDir.normalize();

        // 外环：3D 法向加速度指令 = 路径转向项 + 重力垂直分量补偿
        //   -g_perp = g0 * (worldUp - (worldUp·vhat) vhat)（保持路径时不掉高）
        double aTurn = p.kPath * V * Math.sin(e);
        Vec3d upPerp = FlightMath.WORLD_UP.subtract(vhat.scale(FlightMath.WORLD_UP.dotProduct(vhat)));
        Vec3d aVec = nCmd.scale(aTurn).add(upPerp.scale(FlightConfig.G0));
        double aMag = aVec.lengthVector();
        aMag = FlightMath.clamp(aMag, 0.0D, 30.0D * FlightConfig.G0);
        Vec3d liftTarget = aMag > 1.0E-4D ? aVec.scale(1.0D / aMag) : s.up;
        // 滚转目标：朝所需升力方向倾斜机翼（给水平转弯提供升力分量）；
        // 需要向下加速度（liftTarget.y<0）时用负升力推杆，而不是滚转 180°；
        // 指向一致/倒飞时 liftTarget 指向世界向上，会自然滚转改平。
        Vec3d liftCmd = liftTarget;
        double liftSign = 1.0D;
        if (liftTarget.y < -0.02D) {
            liftCmd = liftTarget.scale(-1.0D);
            liftSign = -1.0D;
        }
        double rollErr = Math.atan2(vhat.dotProduct(liftDir.crossProduct(liftCmd)),
                liftDir.dotProduct(liftCmd));

        double aileronCmd;
        if (Math.abs(manualRoll) > 0.05D) {
            aileronCmd = FlightMath.clamp(manualRoll, -1.0D, 1.0D);
        } else {
            aileronCmd = FlightMath.clamp(p.kRoll * rollErr - p.kRollDamp * s.rollRate, -1.0D, 1.0D);
        }

        double elevatorCmd;
        if (Math.abs(manualPitch) > 0.05D) {
            elevatorCmd = FlightMath.clamp(manualPitch, -1.0D, 1.0D);
        } else {
            double qbar = 0.5D * p.rho * V * V;
            double clReq = qbar > 0.01D ? (p.mass * aMag * liftSign) / (qbar * p.wingArea) : 0.0D;
            clReq = FlightMath.clamp(clReq, -p.clMax, p.clMax);
            double alphaReq = (clReq - p.cl0) / p.clAlpha;
            Vec3d down = s.up.scale(-1.0D);
            double alpha = Math.atan2(v.dotProduct(down), v.dotProduct(s.forward));
            // 静态配平前馈：维持给定迎角所需的升降舵偏角（抵消 Cmα·α 的恢复力矩）
            double alphaTrim = p.cm0 == 0.0D ? 0.0D : -p.cm0 / Math.abs(p.cmAlpha);
            double deltaTrim = (alphaReq + alphaTrim) * Math.abs(p.cmAlpha)
                    / Math.max(0.05D, Math.abs(p.cmDeltaE));
            elevatorCmd = FlightMath.clamp(
                    deltaTrim + p.kAlpha * (alphaReq - alpha) - p.kPitchRateDamp * s.pitchRate,
                    -1.0D, 1.0D);
        }

        double beta = V > 1.0E-4D ? Math.asin(FlightMath.clamp(v.dotProduct(s.right) / V, -1.0D, 1.0D)) : 0.0D;
        // 自动协调转弯（方向舵）：消除侧滑 + 阻尼
        double rudderCmd = FlightMath.clamp(-p.kBeta * beta - p.kYawRateDamp * s.yawRate, -1.0D, 1.0D);

        // 作动器（速率限制，满行程时间 actuatorFullTime）
        double maxDelta = dt / Math.max(0.01D, p.actuatorFullTime);
        s.aileron = moveToward(s.aileron, aileronCmd, maxDelta);
        s.elevator = moveToward(s.elevator, elevatorCmd, maxDelta);
        s.rudder = moveToward(s.rudder, rudderCmd, maxDelta);
    }

    private static double moveToward(double from, double to, double maxDelta) {
        double d = to - from;
        if (d > maxDelta) {
            d = maxDelta;
        } else if (d < -maxDelta) {
            d = -maxDelta;
        }
        return from + d;
    }
}
