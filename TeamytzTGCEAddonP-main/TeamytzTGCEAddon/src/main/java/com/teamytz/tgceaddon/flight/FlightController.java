package com.teamytz.tgceaddon.flight;

import net.minecraft.util.math.Vec3d;

/**
 * 飞行控制程序（FBW，1.06.3 改进版）：
 *
 * <p>不再把所有 3D 误差统一变成“升力矢量倾斜、先滚再拉”。改成：</p>
 * <ul>
 *   <li><b>水平瞄准误差 ≤ 20°</b>：只用方向舵偏航（垂直尾翼工作），机翼保持水平，不滚转；</li>
 *   <li><b>水平瞄准误差 &gt; 20°</b>：超出 20° 的部分才逐步转为坡度（bank-to-turn），无最大坡度限制；</li>
 *   <li><b>垂直瞄准误差</b>：独立走升降舵/迎角通道；下压 ≤ 60° 允许负 G 推杆；
 *       目标俯视超过 60° 时进入倒飞正 G（滚成倒飞后拉正 G）；</li>
 *   <li>鼠标视角仍是原始输入（不做灵敏度/平滑修改），由这里整形为舵面指令；WASD 手动杆仍可覆盖。</li>
 * </ul>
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
        if (vhat.lengthVector() < 1.0E-6D) {
            vhat = s.forward;
        }
        vhat = vhat.normalize();

        // 失控：玩家不进行任何操作 → 参考方向 = 当前速度方向，不主动机动
        Vec3d aim = locked ? vhat : s.aimDir;
        if (aim.lengthVector() < 1.0E-6D) {
            aim = s.forward;
        }
        aim = aim.normalize();

        // ===== 1. 分解瞄准误差：任意 3D 目标方向（支持越过天顶/整圈筋斗）=====
        // 水平右方向（垂直于速度的水平方向；竖直播时用机体右翼）
        Vec3d rightDir = vhat.crossProduct(FlightMath.WORLD_UP);
        if (rightDir.lengthVector() < 1.0E-3D) {
            rightDir = s.right.subtract(vhat.scale(s.right.dotProduct(vhat)));
            if (rightDir.lengthVector() < 1.0E-5D) {
                rightDir = new Vec3d(1.0D, 0.0D, 0.0D);
            }
        }
        rightDir = rightDir.normalize();

        // 垂直于速度的“上”方向（竖直播/垂直俯冲时退化到机体上方向）
        Vec3d upPerpRaw = FlightMath.WORLD_UP.subtract(vhat.scale(vhat.dotProduct(FlightMath.WORLD_UP)));
        Vec3d upPerp;
        if (upPerpRaw.lengthVector() > 1.0E-3D) {
            upPerp = upPerpRaw.normalize();
        } else {
            upPerp = s.up.subtract(vhat.scale(s.up.dotProduct(vhat)));
            if (upPerp.lengthVector() < 1.0E-5D) {
                upPerp = s.forward.subtract(vhat.scale(s.forward.dotProduct(vhat)));
            }
            if (upPerp.lengthVector() < 1.0E-5D) {
                upPerp = new Vec3d(0.0D, 1.0D, 0.0D);
            }
            upPerp = upPerp.normalize();
        }

        double aimElevDeg = Math.toDegrees(Math.asin(FlightMath.clamp(aim.y, -1.0D, 1.0D)));
        double dotVA = FlightMath.clamp(vhat.dotProduct(aim), -1.0D, 1.0D);
        double totalErr = Math.acos(dotVA);
        Vec3d errAxis = vhat.crossProduct(aim);
        double pitchComp = 0.0D;
        double sideComp = 0.0D;
        if (errAxis.lengthVector() > 1.0E-4D) {
            errAxis = errAxis.normalize();
            // 绕右翼轴转 = 俯仰（正=上仰）；绕 upPerp 轴反向 = 偏航（正=右转）
            pitchComp = errAxis.dotProduct(rightDir);
            sideComp = -errAxis.dotProduct(upPerp);
        } else if (totalErr > 1.0E-3D) {
            // 目标恰好正后方（180°）时旋转轴退化：默认向右转过去
            sideComp = 1.0D;
        }
        // 用旋转轴分量分配转向角：目标在头顶后方时 pitchComp 不再受 asin 折叠影响，
        // verticalAngle 可以 >90°，飞控会继续拉杆完成越顶/筋斗，而不是误判成 180° 掉头。
        double verticalAngle = totalErr * pitchComp;
        double lateralAngle = totalErr * sideComp;

        // ===== 1.13.7：后半球/后上方大角度改向（朝后机动）=====
        // 目标在后方（含机体朝天时瞄向后上方）时，采用“持续正 G 拉杆”的升力矢量追踪：
        // 先把升力矢量滚到目标修正方向 (aim - vhat 分量)，对准后锁住坡度拉正 G 沿大圆转过去；
        // 转到位（dotVA > 0.9）后再交回普通模式改平。避免越过天顶时基准翻号导致
        // “朝天时突然改平/推杆”。
        boolean manualActive = Math.abs(in.manualPitch) > 0.05D || Math.abs(in.manualRoll) > 0.05D;
        boolean loopPull = s.loopPull;
        if (locked || manualActive) {
            loopPull = false;
        } else {
            // 只要瞄准方向已超过 90°，或水平面上瞄准方向已明显在机头后方（例如机体朝天时
            // 瞄向后上方，此时点积可能仍为正），就进入正 G 拉杆改向；一旦进入保持到转到位，
            // 避免“朝天时突然改平/推杆”。
            Vec3d vh = new Vec3d(vhat.x, 0.0D, vhat.z);
            Vec3d ah = new Vec3d(aim.x, 0.0D, aim.z);
            boolean rearHorizontal = vh.lengthSquared() > 0.01D && ah.lengthSquared() > 0.01D
                    && vh.dotProduct(ah) < -0.15D * vh.lengthVector() * ah.lengthVector();
            if (!loopPull && (dotVA < 0.0D || rearHorizontal)) {
                loopPull = true;
            }
            // 转到位（剩余误差约 25° 内）后退出，交回普通模式改平
            if (loopPull && dotVA > 0.90D) {
                loopPull = false;
            }
        }
        // 1.14.10：AI（gLimit>0）不使用 loopPull。
        // loopPull 需要先滚到升力方向与目标修正方向夹角 >0.97 才拉杆；当目标是后方偏下/偏侧时，
        // 升力矢量滚转常停在 0.95 左右，pullScale=0，表现为机头几乎不转/继续直飞（FB 被锁后不回头）。
        // AI 改用普通 FBW（坡度转弯 + 倒飞正 G + 负 G 推杆）可稳定转向所有后半球目标；玩家仍保留 loopPull。
        if (in.gLimit > 0.0D) {
            loopPull = false;
        }
        s.loopPull = loopPull;
        if (loopPull) {
            s.invertedMode = false;
        }

        // 倒飞正 G 模式（滞回）：目标俯视超过 60° 且确实需要向下转
        if (locked) {
            s.invertedMode = false;
        } else if (!s.invertedMode
                && aimElevDeg < -FlightConfig.INVERTED_DOWN_ENTER_DEG
                && Math.toDegrees(verticalAngle) < -2.0D) {
            s.invertedMode = true;
        } else if (s.invertedMode && aimElevDeg > -FlightConfig.INVERTED_DOWN_EXIT_DEG) {
            s.invertedMode = false;
        }
        // 1.15.0：AI 始终使用正 G（目标偏低时滚成倒飞再拉），不再用负 G 推杆在正/负过载间切换。
        // 目标明显偏低时强制进入倒飞；目标回到水平以上后退出。
        if (in.gLimit > 0.0D) {
            if (!s.invertedMode && aimElevDeg < -5.0D) {
                s.invertedMode = true;
            } else if (s.invertedMode && aimElevDeg > 5.0D) {
                s.invertedMode = false;
            }
        }

        // ===== 2. 控制分配 =====
        // 水平：≤20° 只给方向舵；>20° 超出部分才转成坡度（bank-to-turn），不限制最大坡度
        double absYaw = Math.abs(lateralAngle);
        double yawThresholdRad = Math.toRadians(FlightConfig.YAW_RUDDER_THRESHOLD_DEG);
        double yawForBank = Math.signum(lateralAngle) * Math.max(0.0D, absYaw - yawThresholdRad);
        double aSide = p.kPath * V * satSin(yawForBank);

        // 垂直：独立走升降舵/迎角通道
        double aVert = p.kPath * V * satSin(verticalAngle);

        // 所需比力（升力相关加速度）：
        //   - 抵消重力在垂直速度方向的分量（保持航迹）
        //   - 加上转向所需的法向加速度（水平/垂直）
        Vec3d gravityVec = FlightMath.WORLD_UP.scale(FlightConfig.G0)
                .subtract(vhat.scale(vhat.dotProduct(FlightMath.WORLD_UP) * FlightConfig.G0));
        Vec3d aVec = gravityVec.add(upPerp.scale(aVert)).add(rightDir.scale(aSide));
        double aMag = aVec.lengthVector();
        aMag = FlightMath.clamp(aMag, 0.0D, 30.0D * FlightConfig.G0);
        Vec3d loopLiftDir = null;
        if (loopPull) {
            Vec3d turn = aim.subtract(vhat.scale(dotVA));
            loopLiftDir = turn.lengthVector() > 1.0E-4D ? turn.normalize() : upPerp;
            double loopAccel = p.kPath * V * satSin(totalErr);
            if (loopAccel > aMag) {
                aMag = Math.min(loopAccel, 30.0D * FlightConfig.G0);
            }
        }
        // 1.13.2：AI 的过载上限（FB 12G）。玩家 in.gLimit=0，行为完全不变。
        if (in.gLimit > 0.0D) {
            double maxAccel = in.gLimit * FlightConfig.G0;
            if (aMag > maxAccel && aMag > 1.0E-6D) {
                aVec = aVec.scale(maxAccel / aMag);
                aMag = maxAccel;
            }
        }
        // 1.15.2：调试输出用（控制器请求值，非物理最终结果）
        s.debugCmdG = aMag / FlightConfig.G0;
        s.debugAimErrDeg = Math.toDegrees(totalErr);
        s.debugLateralErrDeg = Math.toDegrees(lateralAngle);
        s.debugVerticalErrDeg = Math.toDegrees(verticalAngle);

        // 升力目标方向 + 升力符号：
        //  - 正常模式：需要向下加速（aVec 在 upPerp 上为负）→ 反转升力方向，用负 G 推杆（不滚 180°）；
        //  - 倒飞正 G 模式：保持正升力，直接把升力矢量滚到 aVec 方向（目标俯视 >60°）。
        Vec3d liftCmd;
        double liftSign = 1.0D;
        if (aMag < 1.0E-4D) {
            liftCmd = upPerp;
        } else {
            Vec3d target = aVec;
            if (!s.invertedMode) {
                double upComp = aVec.dotProduct(upPerp);
                if (upComp < -0.02D) {
                    if (in.gLimit > 0.0D) {
                        // AI：改走倒飞正 G，而不是负 G 推杆
                        s.invertedMode = true;
                    } else {
                        target = aVec.scale(-1.0D);
                        liftSign = -1.0D;
                    }
                }
            }
            liftCmd = target.lengthVector() > 1.0E-5D ? target.normalize() : upPerp;
        }

        // 当前升力方向
        Vec3d liftDir = s.right.crossProduct(vhat);
        if (liftDir.lengthVector() < 1.0E-5D) {
            liftDir = s.up;
        }
        liftDir = liftDir.normalize();
        double rollErr = Math.atan2(vhat.dotProduct(liftDir.crossProduct(liftCmd)),
                liftDir.dotProduct(liftCmd));
        // 倒飞正 G：先滚到升力方向对准目标再拉杆（升力方向还朝上时不拉，避免先拉反方向）
        double pullScale = 1.0D;
        if (s.invertedMode) {
            pullScale = FlightMath.clamp(liftDir.dotProduct(liftCmd), 0.0D, 1.0D);
        }
        // 后半球正 G 改向：强制正升力，升力矢量指向目标修正方向；转到位后自动回普通模式改平
        boolean loopRollHold = false;
        if (loopPull && loopLiftDir != null) {
            double loopAlign = liftDir.dotProduct(loopLiftDir);
            liftCmd = loopLiftDir;
            liftSign = 1.0D;
            // 先滚到正确升力方向再拉杆；已对准时锁住坡度、保持正 G 沿固定转弯平面转过去，
            // 避免边滚边拉把轨迹带成螺旋。
            pullScale = loopAlign > 0.97D ? 1.0D : 0.0D;
            loopRollHold = loopAlign > 0.97D;
        }

        double manualPitch = locked ? 0.0D : in.manualPitch;
        double manualRoll = locked ? 0.0D : in.manualRoll;
        // 手动拉杆/推杆（S/W）做筋斗或俯冲时，横滚只做机翼改平，不跟鼠标指向走，
        // 否则压杆转一圈的过程中飞控会按旧瞄准方向把飞机滚偏。
        boolean manualPitchOnly = Math.abs(manualPitch) > 0.05D && Math.abs(manualRoll) <= 0.05D;

        // ===== 3. 舵面指令 =====
        double aileronCmd;
        if (loopRollHold) {
            aileronCmd = FlightMath.clamp(-p.kRollDamp * s.rollRate, -1.0D, 1.0D);
        } else if (Math.abs(manualRoll) > 0.05D) {
            aileronCmd = FlightMath.clamp(manualRoll, -1.0D, 1.0D);
        } else if (manualPitchOnly) {
            // 纯手动拉杆做筋斗时不要用世界“上”自动改平：越顶后世界向上投影会翻转，
            // 会把飞机在筋斗顶部滚 180°。这里只做滚转阻尼，保持当前机翼水平。
            aileronCmd = FlightMath.clamp(-p.kRollDamp * s.rollRate, -1.0D, 1.0D);
        } else {
            aileronCmd = FlightMath.clamp(p.kRoll * rollErr - p.kRollDamp * s.rollRate,
                    -1.0D, 1.0D);
        }

        double elevatorCmd;
        if (Math.abs(manualPitch) > 0.05D) {
            elevatorCmd = FlightMath.clamp(manualPitch, -1.0D, 1.0D);
        } else {
            double qbar = 0.5D * p.rho * V * V;
            double clReq = qbar > 0.01D
                    ? (p.mass * aMag * pullScale * liftSign) / (qbar * p.wingArea) : 0.0D;
        clReq = FlightMath.clamp(clReq, -p.clMax, p.clMax);
        s.debugClReq = clReq;
        s.debugPullScale = pullScale;
        s.debugLiftSign = liftSign;
            double alphaReq = (clReq - p.cl0) / p.clAlpha;
            Vec3d down = s.up.scale(-1.0D);
            double alpha = Math.atan2(v.dotProduct(down), v.dotProduct(s.forward));
            double alphaTrim = p.cm0 == 0.0D ? 0.0D : -p.cm0 / Math.abs(p.cmAlpha);
            double deltaTrim = (alphaReq + alphaTrim) * Math.abs(p.cmAlpha)
                    / Math.max(0.05D, Math.abs(p.cmDeltaE));
            elevatorCmd = FlightMath.clamp(
                    deltaTrim + p.kAlpha * (alphaReq - alpha) - p.kPitchRateDamp * s.pitchRate,
                    -1.0D, 1.0D);
        }

        // 方向舵：小误差直接朝目标航向偏航（垂直尾翼工作）；大误差时保留阈值的偏航辅助，
        // 同时用侧滑/偏航阻尼做协调。注意 beta 符号：+kBeta*beta 才是顺着气流把机头带回来。
        double beta = V > 1.0E-4D
                ? Math.asin(FlightMath.clamp(v.dotProduct(s.right) / V, -1.0D, 1.0D)) : 0.0D;
        double yawRudderErr = (manualPitchOnly || loopPull) ? 0.0D : (absYaw <= yawThresholdRad
                ? lateralAngle : Math.signum(lateralAngle) * yawThresholdRad);
        // 直接偏航指令 + 侧滑/偏航率阻尼（低舵权物理下不会振荡；20Hz 下比高增益速率环稳定）
        double yawAimCmd = FlightMath.clamp(FlightConfig.YAW_RUDDER_GAIN * yawRudderErr,
                -1.0D, 1.0D);
        double rudderCmd = FlightMath.clamp(
                yawAimCmd + p.kBeta * beta - p.kYawRateDamp * s.yawRate, -1.0D, 1.0D);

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

    /** sign(a)*sin(min(|a|, 90°))：小角用 sin，大角（含 180°）饱和为 ±1，不会在 180° 掉成 0 */
    private static double satSin(double a) {
        double s = Math.signum(a);
        return s * Math.sin(Math.min(Math.abs(a), Math.PI * 0.5D));
    }
}
