package com.teamytz.tgceaddon.flight;

import net.minecraft.util.math.Vec3d;

/** 飞行数学小工具（不依赖客户端类；Vec3d 仅作为普通三维向量）。 */
public final class FlightMath {

    public static final Vec3d WORLD_UP = new Vec3d(0.0D, 1.0D, 0.0D);

    private FlightMath() {
    }

    public static double clamp(double v, double min, double max) {
        return v < min ? min : (v > max ? max : v);
    }

    public static Vec3d normalizeOr(Vec3d v, Vec3d fallback) {
        if (v == null) {
            return fallback;
        }
        double len = v.lengthVector();
        if (len < 1.0E-6D) {
            return fallback;
        }
        return v.scale(1.0D / len);
    }

    /**
     * 与 Entity.getVectorForRotation(pitch, yaw) 一致的单位前向向量。
     * yaw=0,pitch=0 → (0,0,1)（南方）。
     */
    public static Vec3d lookVec(float yawDeg, float pitchDeg) {
        float f = (float) Math.cos(-yawDeg * 0.017453292F - (float) Math.PI);
        float f1 = (float) Math.sin(-yawDeg * 0.017453292F - (float) Math.PI);
        float f2 = (float) -Math.cos(-pitchDeg * 0.017453292F);
        float f3 = (float) Math.sin(-pitchDeg * 0.017453292F);
        return new Vec3d(f1 * f2, f3, f * f2);
    }

    /** 从玩家 yaw/pitch 构造机体基（roll=0）：forward/right/up。 */
    public static void basisFromYawPitch(double yawDeg, double pitchDeg,
                                         Vec3d[] outForwardRightUp) {
        Vec3d forward = lookVec((float) yawDeg, (float) pitchDeg);
        Vec3d right = forward.crossProduct(WORLD_UP);
        if (right.lengthVector() < 1.0E-4D) {
            right = new Vec3d(-1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        Vec3d up = right.crossProduct(forward);
        if (up.lengthVector() < 1.0E-4D) {
            up = WORLD_UP;
        } else {
            up = up.normalize();
        }
        outForwardRightUp[0] = forward;
        outForwardRightUp[1] = right;
        outForwardRightUp[2] = up;
    }

    /** Rodrigues 旋转：v 绕单位轴 axis 旋转 angle 弧度。 */
    public static Vec3d rotateAroundAxis(Vec3d v, Vec3d axis, double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        double d = axis.dotProduct(v) * (1.0D - c);
        Vec3d cross = axis.crossProduct(v);
        return new Vec3d(
                v.x * c + cross.x * s + axis.x * d,
                v.y * c + cross.y * s + axis.y * d,
                v.z * c + cross.z * s + axis.z * d);
    }

    /** 从当前速度/机体基重算正交基（消除浮点漂移）。 */
    public static void orthonormalize(FlightState s) {
        s.forward = normalizeOr(s.forward, new Vec3d(0.0D, 0.0D, 1.0D));
        Vec3d right = s.forward.crossProduct(s.up);
        if (right.lengthVector() < 1.0E-5D) {
            right = s.right;
        }
        s.right = normalizeOr(right, new Vec3d(-1.0D, 0.0D, 0.0D));
        s.up = normalizeOr(s.right.crossProduct(s.forward), WORLD_UP);
    }

    /** 取 yaw/pitch/roll（度）用于 HUD/调试（可选）。 */
    public static float[] yawPitchRoll(FlightState s) {
        Vec3d f = s.forward;
        float yaw = (float) Math.toDegrees(Math.atan2(-f.x, f.z));
        float pitch = (float) Math.toDegrees(-Math.asin(clamp(f.y, -1.0D, 1.0D)));
        // 用右翼向量在垂直于前向的“世界向上”平面上的倾角作为 roll
        Vec3d worldUpProj = WORLD_UP.subtract(f.scale(WORLD_UP.dotProduct(f)));
        float roll = 0.0F;
        if (worldUpProj.lengthVector() > 1.0E-4D) {
            worldUpProj = worldUpProj.normalize();
            double sin = s.right.dotProduct(worldUpProj); // 右翼朝上 → 负滚转
            double cos = s.up.dotProduct(worldUpProj);
            roll = (float) Math.toDegrees(Math.atan2(-sin, cos));
        }
        return new float[]{yaw, pitch, roll};
    }

    /**
     * 机体倾斜（滚转）角度（度）：右翼下沉为正。
     * 用机体右/上向量在世界竖直线上的投影计算，排除俯仰影响。
     */
    public static double bankDegrees(FlightState s) {
        Vec3d f = s.forward;
        Vec3d upPerp = WORLD_UP.subtract(f.scale(WORLD_UP.dotProduct(f)));
        if (upPerp.lengthVector() < 1.0E-4D) {
            return 0.0D;
        }
        upPerp = upPerp.normalize();
        double sin = s.right.dotProduct(upPerp);
        double cos = s.up.dotProduct(upPerp);
        return Math.toDegrees(Math.atan2(-sin, cos));
    }

    /** 机体机头俯仰（度）：抬头为正。 */
    public static double forwardPitchDegrees(FlightState s) {
        return Math.toDegrees(Math.asin(clamp(s.forward.y, -1.0D, 1.0D)));
    }

    /** 机体航向角（MC yaw，度）：0=南、90=西、180=北、-90=东。 */
    public static double forwardYawDegrees(FlightState s) {
        return Math.toDegrees(Math.atan2(-s.forward.x, s.forward.z));
    }
}
