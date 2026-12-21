package com.teamytz.tgceaddon.flight;

import net.minecraft.util.math.Vec3d;

/** 单个飞行主体的运行状态（客户端完整物理 / 服务端轻量副本共用）。 */
public final class FlightState {

    public FlightPhase phase = FlightPhase.OFF;

    /** 世界速度矢量，m/s */
    public Vec3d velocity = new Vec3d(0.0D, 0.0D, 0.0D);

    /** 机体基：前/右/上（右手系；下 = -up） */
    public Vec3d forward = new Vec3d(0.0D, 0.0D, 1.0D);
    /** 客户端：上一 tick 的机体前向，用于第三人称姿态插值（不跟视角转动） */
    public Vec3d prevForward = new Vec3d(0.0D, 0.0D, 1.0D);
    public Vec3d right = new Vec3d(-1.0D, 0.0D, 0.0D);
    public Vec3d up = new Vec3d(0.0D, 1.0D, 0.0D);

    /** 机体角速度（rad/s）：绕 forward / right / down 轴 */
    public double rollRate;
    public double pitchRate;
    public double yawRate;

    /** 油门 0..1（百分比） */
    public double throttle;

    /** 三轴舵面实际偏角 -1..1 */
    public double elevator;
    public double aileron;
    public double rudder;

    /** 飞行指向（通常=视角方向；自由观察时冻结） */
    public Vec3d aimDir = new Vec3d(0.0D, 0.0D, 1.0D);

    /** 黑视/红视深度 0..1 */
    public double gPosDepth;
    public double gNegDepth;
    public boolean controlLocked;
    /** 目标俯视超过 60° 后进入的倒飞正 G 模式（滞回） */
    public boolean invertedMode;
    /**
     * 1.13.7：后半球大角度改向时的正 G 拉杆模式（滞回）。
     * 目标在后方且不在明显下方时，不提前改平/推杆，先绕升力方向做正 G 转弯，
     * 转到位后再回到普通模式改平。
     */
    public boolean loopPull;
    /** 物理层最近一次算出的法向载荷（G） */
    public double lastGz = 1.0D;
    /** 1.15.2：飞控调试 —— 控制器请求的法向加速度（G）与气动请求 */
    public double debugCmdG;
    public double debugClReq;
    public double debugPullScale;
    public double debugLiftSign;
    /** 1.15.2：飞控调试 —— 瞄准误差分解（度） */
    public double debugAimErrDeg;
    public double debugLateralErrDeg;
    public double debugVerticalErrDeg;
    /** 1.16.0：加力（脱离）状态；由 AI 控制，玩家默认 false */
    public boolean afterburner;
    public double afterburnerTargetSpeed;

    /** 客户端：上一 tick / 当前 tick 的机体滚转角（度），用于渲染插值，避免相机滚转 20Hz 卡顿 */
    public double prevBankDeg;
    public double bankDeg;
    /** 客户端：上一 tick / 当前 tick 的航向（0=N,90=E，度），供航向带平滑滚动 */
    public double prevHeadingDeg;
    public double headingDeg;

    /** 非 CUSTOM 的科技枪潜行滑翔标记（服务端温度/fallDistance 使用） */
    public boolean gliding;

    // ===== 客户端：自由观察（松开 War Thunder 式回正） =====
    public boolean freeLook;
    public boolean returningFromFreeLook;
    public float frozenYaw;
    public float frozenPitch;
    public Vec3d frozenAimDir = new Vec3d(0.0D, 0.0D, 1.0D);
    public int returnTicks;
    public float returnStartYaw;
    public float returnStartPitch;

    /** 客户端：进入 CUSTOM 时的维度（切换维度立即退出） */
    public int dimension = Integer.MIN_VALUE;
    /** 客户端：进入 CUSTOM 后的累计 tick（用于最低速度的起始加速宽限） */
    public int customTicks = 0;

    /** 服务端：状态包最近更新时间/燃料小数累计 */
    public long lastUpdateTick = -1L;
    public double fuelAccum;
    /** 服务端：上次同步给客户端的燃料/阶段（避免无变化重复发包） */
    public int lastSentFuelDamage = -1;
    public int lastSentPhase = -1;

    public FlightState() {
    }

    public void resetOff() {
        phase = FlightPhase.OFF;
        gliding = false;
        velocity = new Vec3d(0.0D, 0.0D, 0.0D);
        rollRate = 0.0D;
        pitchRate = 0.0D;
        yawRate = 0.0D;
        throttle = 0.0D;
        elevator = 0.0D;
        aileron = 0.0D;
        rudder = 0.0D;
        gPosDepth = 0.0D;
        gNegDepth = 0.0D;
        controlLocked = false;
        invertedMode = false;
        loopPull = false;
        lastGz = 1.0D;
        debugCmdG = 0.0D;
        debugClReq = 0.0D;
        debugPullScale = 0.0D;
        debugLiftSign = 0.0D;
        debugAimErrDeg = 0.0D;
        debugLateralErrDeg = 0.0D;
        debugVerticalErrDeg = 0.0D;
        afterburner = false;
        afterburnerTargetSpeed = 0.0D;
        prevForward = new Vec3d(0.0D, 0.0D, 1.0D);
        fuelAccum = 0.0D;
        prevBankDeg = 0.0D;
        bankDeg = 0.0D;
        prevHeadingDeg = 0.0D;
        headingDeg = 0.0D;
        freeLook = false;
        returningFromFreeLook = false;
        returnTicks = 0;
        customTicks = 0;
    }

    public boolean isCustomFlight() {
        return phase.isCustomFlight();
    }
}
