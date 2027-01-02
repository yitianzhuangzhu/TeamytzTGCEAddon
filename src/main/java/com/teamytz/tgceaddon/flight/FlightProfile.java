package com.teamytz.tgceaddon.flight;

/**
 * 飞行器参数集（每个 Host 一份）。
 *
 * <p>坐标系：机体 x=前、y=右、z=下（右手系）。所有单位 SI（m/s、N、kg、rad）。</p>
 */
public final class FlightProfile {

    public final String id;

    // 质量/几何/推进
    public final double mass;
    public final double wingArea;
    public final double span;
    public final double chord;
    public final double thrustMax;
    public final double rho;

    // 气动系数
    public final double cl0;
    public final double clAlpha;
    public final double clMax;
    public final double cd0;
    public final double kInduced;
    public final double cyBeta;

    // 转动惯量（kg·m²）
    public final double inertiaRoll;
    public final double inertiaPitch;
    public final double inertiaYaw;

    // 三轴力矩系数
    public final double clDeltaA;
    public final double clP;
    public final double cm0;
    public final double cmAlpha;
    public final double cmDeltaE;
    public final double cmQ;
    public final double cnBeta;
    public final double cnDeltaR;
    public final double cnR;

    // 飞控/作动器
    public final double kPath;
    public final double kRoll;
    public final double kRollDamp;
    public final double kAlpha;
    public final double kPitchRateDamp;
    public final double kBeta;
    public final double kYawRateDamp;
    public final double maxRollRateRad;
    public final double actuatorFullTime;

    // 最大速度目标（满油门平飞）
    public final double vMaxTarget;
    /** 最小飞行速度（m/s）：CUSTOM_POWERED 低于它退出、CUSTOM_GLIDE 低于它立即退出 */
    public final double vMinSpeed;
    public final double extraDragK;

    public FlightProfile(String id,
                         double mass, double wingArea, double span, double chord, double thrustMax, double rho,
                         double cl0, double clAlpha, double clMax, double cd0, double kInduced, double cyBeta,
                         double inertiaRoll, double inertiaPitch, double inertiaYaw,
                         double clDeltaA, double clP, double cm0, double cmAlpha, double cmDeltaE, double cmQ,
                         double cnBeta, double cnDeltaR, double cnR,
                         double kPath, double kRoll, double kRollDamp, double kAlpha, double kPitchRateDamp,
                         double kBeta, double kYawRateDamp,
                         double maxRollRateDeg, double actuatorFullTime, double vMaxTarget,
                         double vMinSpeed) {
        this.id = id;
        this.mass = mass;
        this.wingArea = wingArea;
        this.span = span;
        this.chord = chord;
        this.thrustMax = thrustMax;
        this.rho = rho;
        this.cl0 = cl0;
        this.clAlpha = clAlpha;
        this.clMax = clMax;
        this.cd0 = cd0;
        this.kInduced = kInduced;
        this.cyBeta = cyBeta;
        this.inertiaRoll = inertiaRoll;
        this.inertiaPitch = inertiaPitch;
        this.inertiaYaw = inertiaYaw;
        this.clDeltaA = clDeltaA;
        this.clP = clP;
        this.cm0 = cm0;
        this.cmAlpha = cmAlpha;
        this.cmDeltaE = cmDeltaE;
        this.cmQ = cmQ;
        this.cnBeta = cnBeta;
        this.cnDeltaR = cnDeltaR;
        this.cnR = cnR;
        this.kPath = kPath;
        this.kRoll = kRoll;
        this.kRollDamp = kRollDamp;
        this.kAlpha = kAlpha;
        this.kPitchRateDamp = kPitchRateDamp;
        this.kBeta = kBeta;
        this.kYawRateDamp = kYawRateDamp;
        this.maxRollRateRad = Math.toRadians(maxRollRateDeg);
        this.actuatorFullTime = actuatorFullTime;
        this.vMaxTarget = vMaxTarget;
        this.vMinSpeed = vMinSpeed;
        // 满油门平飞时推力 = 气动阻力 + k_v·V²；反算 k_v 让满油门渐近 V_MAX
        double q = 0.5D * rho * vMaxTarget * vMaxTarget;
        double clLevel = mass * FlightConfig.G0 / Math.max(1.0D, q * wingArea);
        clLevel = Math.max(-clMax, Math.min(clMax, clLevel));
        double cdLevel = cd0 + kInduced * clLevel * clLevel;
        double dragAero = q * wingArea * cdLevel;
        double kv = (thrustMax - dragAero) / (vMaxTarget * vMaxTarget);
        this.extraDragK = Math.max(0.0D, kv);
    }

    /**
     * 玩家鞘翅喷气背包参数工厂（docs/13 v5 街机向初值；1.12.0 增加 T1/T2/T3 分级）。
     */
    /**
     * 1.15.1：喷气背包按等级配置升力/机动性。
     * 升力能力（wingArea × clMax）：T1 30 > T2 9 > T3 4；T3 参数保持 1.15.0 不变。
     * 额定最大速度下满杆转弯仿真：T1≈78°/s、T2≈72°/s、T3≈63°/s；
     * 转弯半径 T1≈18m < T2≈32m < T3≈72m（T3 未改动，其高速下最大 G 仍最高）。
     */
    private static FlightProfile makePlayerJetpack(String id, double vMaxTarget, double vMinSpeed,
                                                   double wingArea, double clMax, double kPath) {
        return new FlightProfile(
            id,
            120.0D,   // mass kg
            wingArea, // wing area（1.15.1：按等级提升低速升力；T3 仍为 2.0）
            2.2D,     // span
            0.55D,    // chord
            3000.0D,  // max thrust N
            1.225D,   // rho
            0.08D, 4.5D, clMax,       // cl0, clAlpha, clMax (no stall)
            0.05D, 0.045D, 3.0D,     // cd0, kInduced, cyBeta（加大垂直尾翼/侧向力，小角度方向舵修正更跟手）
            10.0D, 16.0D, 25.0D,     // inertia roll/pitch/yaw
            0.06D, -1.2D,            // clDeltaA, clP（滚转：降低权限+加大气动阻尼，消除释放后的左右晃动）
            0.0D, -1.2D, 0.5D, -20.0D, // cm0, cmAlpha, cmDeltaE, cmQ
            0.8D, 0.08D, -4.0D,      // cnBeta, cnDeltaR, cnR（低舵权+强偏航阻尼，避免20Hz振荡）
            kPath, 3.0D, 0.2D,      // kPath, kRoll, kRollDamp
            1.2D, 0.2D,              // kAlpha, kPitchRateDamp
            0.2D, 0.8D,              // kBeta, kYawRateDamp
            300.0D, 0.10D,           // max roll rate deg/s, actuator full time s
            vMaxTarget,
            vMinSpeed
        );
    }

    /** T1 背包：最大 25 m/s，最小 15 m/s */
    public static final FlightProfile PLAYER_JETPACK_T1 =
            makePlayerJetpack("player_jetpack_t1", 25.0D, 15.0D, 10.0D, 3.0D, 2.6D);
    /** T2 背包：最大 40 m/s，最小 20 m/s */
    public static final FlightProfile PLAYER_JETPACK_T2 =
            makePlayerJetpack("player_jetpack_t2", 40.0D, 20.0D, 4.0D, 2.25D, 1.85D);
    /**
     * T3 背包（当前原版背包）：最大 80 m/s，最小 20 m/s。
     * 保留 PLAYER_JETPACK 名称作为默认/旧公式兼容别名。
     */
    public static final FlightProfile PLAYER_JETPACK_T3 =
            makePlayerJetpack("player_jetpack", 80.0D, 20.0D, 2.0D, 2.0D, 1.5D);
    public static final FlightProfile PLAYER_JETPACK = PLAYER_JETPACK_T3;

    /**
     * FB 战斗机 Boss 初始飞行参数（docs/14 §5；用户要求参数暂不改，后续完整方案再调）。
     * mass 180 / wingArea 3.2 / clMax 2.2 / thrust 8000 / V_MAX 60 / V_MIN 30；
     * 实际过载由 AI FlightInput.gLimit=12 限制（1.13.5 用户要求最大速度 95→60，便于玩家攻击）。
     */
    public static final FlightProfile PLAYER_FB1 = new FlightProfile(
            "fb_fighter",
            180.0D,   // mass kg
            3.2D,     // wingArea m²
            4.2D,     // span
            0.8D,     // chord
            8000.0D,  // thrustMax N
            1.225D,   // rho
            0.08D, 4.5D, 2.2D,        // cl0, clAlpha, clMax
            0.05D, 0.045D, 3.0D,      // cd0, kInduced, cyBeta
            25.0D, 35.0D, 45.0D,      // inertia roll/pitch/yaw
            0.06D, -1.2D,             // clDeltaA, clP
            0.0D, -1.2D, 0.5D, -20.0D,// cm0, cmAlpha, cmDeltaE, cmQ
            0.8D, 0.08D, -4.0D,       // cnBeta, cnDeltaR, cnR
            1.5D, 3.0D, 0.2D,         // kPath, kRoll, kRollDamp
            1.2D, 0.2D,               // kAlpha, kPitchRateDamp
            0.2D, 0.8D,               // kBeta, kYawRateDamp
            300.0D, 0.10D,            // max roll rate deg/s, actuator full time s
            60.0D, 30.0D              // vMaxTarget, vMinSpeed（1.13.5：最大值 60）
    );

    /**
     * 1.29.0：FB 无人僚机飞行参数。
     * 比 FB 更轻、机翼更小但升力系数更高、转动惯量更低，格斗更灵活（最大约 8G @50m/s，AI 限制 10G）；
     * 最大速度 55 m/s（低于 FB 的 60），其余气动/控制系数与 FB 一致。
     */
    public static final FlightProfile WINGMAN = new FlightProfile(
            "wingman",
            120.0D,   // mass kg
            2.6D,     // wingArea m²
            3.4D,     // span
            0.76D,    // chord
            5500.0D,  // thrustMax N
            1.225D,   // rho
            0.08D, 4.5D, 2.4D,        // cl0, clAlpha, clMax
            0.05D, 0.045D, 3.0D,      // cd0, kInduced, cyBeta
            18.0D, 26.0D, 36.0D,      // inertia roll/pitch/yaw
            0.06D, -1.2D,             // clDeltaA, clP
            0.0D, -1.2D, 0.5D, -20.0D,// cm0, cmAlpha, cmDeltaE, cmQ
            0.8D, 0.08D, -4.0D,       // cnBeta, cnDeltaR, cnR
            1.5D, 3.0D, 0.2D,         // kPath, kRoll, kRollDamp
            1.2D, 0.2D,               // kAlpha, kPitchRateDamp
            0.2D, 0.8D,               // kBeta, kYawRateDamp
            300.0D, 0.10D,            // max roll rate deg/s, actuator full time s
            55.0D, 25.0D              // vMaxTarget, vMinSpeed
    );
}
