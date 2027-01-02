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

    /**
     * 1.07.0 第一人称相机滚转：机体右翼相对当前鼠标视角平面的滚转角（度，右滚为正）。
     *
     * <p>不直接用 {@link #bankDegrees(FlightState)}：后者以世界向上为基准，机头接近垂直时
     * 世界向上投影会翻转，导致筋斗/越顶时相机瞬间滚 180°。这里把机体右翼投影到垂直于
     * 视角方向的平面上，和视角右方向比较 —— 滚转/筋斗都连续，且正常前视时与 bank 一致
     * （滚转 45° 相机就倾斜 45°）。</p>
     */
    public static double cameraRollDegrees(FlightState s, double viewYawDeg, double viewPitchDeg) {
        Vec3d viewForward = lookVec((float) viewYawDeg, (float) viewPitchDeg);
        double yawRad = Math.toRadians(viewYawDeg);
        Vec3d viewRight = new Vec3d(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));
        Vec3d proj = s.right.subtract(viewForward.scale(viewForward.dotProduct(s.right)));
        if (proj.lengthVector() < 1.0E-4D) {
            return 0.0D;
        }
        proj = proj.normalize();
        double sin = viewForward.dotProduct(viewRight.crossProduct(proj));
        double cos = viewRight.dotProduct(proj);
        return Math.toDegrees(Math.atan2(sin, cos));
    }

    /**
     * 1.07.0：把可能越过 ±90 天顶的相机视角 (yaw, pitch 未夹取) + 相机 roll
     * 归一化成 MC 约定的 [-90,90] 俯仰和等效滚转，供 HUD 俯仰梯使用。
     * 返回 {pitchNormDeg（MC：负=抬头）, rollNormDeg（右滚为正）}。
     */
    public static double[] normalizedViewAttitude(double viewYawDeg, double viewPitchDeg,
                                                   double cameraRollDeg) {
        Vec3d forward = lookVec((float) viewYawDeg, (float) viewPitchDeg);
        double yawRad = Math.toRadians(viewYawDeg);
        Vec3d rightBase = new Vec3d(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));
        Vec3d upBase = rightBase.crossProduct(forward);
        if (upBase.lengthVector() < 1.0E-5D) {
            upBase = WORLD_UP;
        }
        upBase = upBase.normalize();
        double rollRad = Math.toRadians(cameraRollDeg);
        Vec3d rightCam = rightBase.scale(Math.cos(rollRad)).subtract(upBase.scale(Math.sin(rollRad)));
        Vec3d upCam = upBase.scale(Math.cos(rollRad)).add(rightBase.scale(Math.sin(rollRad)));
        double pitchNorm = -Math.toDegrees(Math.asin(clamp(forward.y, -1.0D, 1.0D)));
        double rollNorm = cameraRollDeg;
        Vec3d upPerp = WORLD_UP.subtract(forward.scale(WORLD_UP.dotProduct(forward)));
        if (upPerp.lengthVector() > 1.0E-4D) {
            upPerp = upPerp.normalize();
            rollNorm = Math.toDegrees(Math.atan2(-rightCam.dotProduct(upPerp), upCam.dotProduct(upPerp)));
        }
        return new double[]{pitchNorm, rollNorm};
    }

    /** 机体机头俯仰（度）：抬头为正。 */
    public static double forwardPitchDegrees(FlightState s) {
        return Math.toDegrees(Math.asin(clamp(s.forward.y, -1.0D, 1.0D)));
    }

    /** 机体航向角（MC yaw，度）：0=南、90=西、180=北、-90=东。 */
    public static double forwardYawDegrees(FlightState s) {
        return Math.toDegrees(Math.atan2(-s.forward.x, s.forward.z));
    }

    /** 罗盘航向（度，0=N,90=E,180=S,270=W）。 */
    public static double compassHeadingDegrees(FlightState s) {
        double d = forwardYawDegrees(s) + 180.0D;
        d %= 360.0D;
        if (d < 0.0D) {
            d += 360.0D;
        }
        return d;
    }

    /**
     * 实际飞行轨迹（速度矢量水平分量）的罗盘航向。
     * 直飞时比机头 forward 航向更稳，避免机头小幅偏航修正让 HUD 航向带抽动。
     */
    public static double velocityHeadingDegrees(FlightState s) {
        Vec3d v = s.velocity;
        if (v != null && Math.sqrt(v.x * v.x + v.z * v.z) > 0.5D) {
            double d = Math.toDegrees(Math.atan2(-v.x, v.z)) + 180.0D;
            d %= 360.0D;
            if (d < 0.0D) {
                d += 360.0D;
            }
            return d;
        }
        return compassHeadingDegrees(s);
    }
}
