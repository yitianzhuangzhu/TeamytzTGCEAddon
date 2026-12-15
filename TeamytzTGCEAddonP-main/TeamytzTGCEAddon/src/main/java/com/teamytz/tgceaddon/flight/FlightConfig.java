package com.teamytz.tgceaddon.flight;

/**
 * 全局飞行调参/开关（玩家背包 Host 第一版）。
 *
 * <p>数值是按 docs/13 v5 的街机向初始值；可逐项调。</p>
 */
public final class FlightConfig {

    private FlightConfig() {
    }

    /** 自定义飞行总开关（配置项；false 时退回旧验证版/原版逻辑——Phase 1 默认 true） */
    public static boolean customFlightEnabled = true;

    public static final double G0 = 9.80665D;
    public static final int SUBSTEPS = 4;
    public static final double TICK_SECONDS = 0.05D;

    // ===== G 力/黑视红视 =====
    /** 正过载开始黑视的阈值（G） */
    public static final double G_BLACKOUT = 8.0D;
    /** 负过载开始红视的阈值（G） */
    public static final double G_REDOUT = -6.0D;
    /** 阈值以上：每 G·s 的深度累积（秒^-1 / G） */
    public static final double G_DEPTH_PER_G_SECOND = 0.25D;
    /** 阈值以下：恢复能力=1 时的深度恢复速度（1/s） */
    public static final double G_RECOVERY_BASE = 0.25D;
    /** depth >= 1 完全覆盖 → 失去操控；降到这个值后解锁 */
    public static final double G_UNLOCK_DEPTH = 0.25D;

    // ===== 油门/燃料 =====
    /** 0..1 油门满行程时间（秒）——Shift/Z 同速 */
    public static final double THROTTLE_RATE = 1.0D;
    /** CUSTOM 满油门时每 tick 消耗的耐久（燃料）点数 */
    public static final double FULL_THROTTLE_FUEL_PER_TICK = 1.0D;
    /** 普通喷气上升每 tick 消耗的耐久点数（科技枪 ItemJetpack 参考） */
    public static final double ASCENT_FUEL_PER_TICK = 1.0D;

    // ===== 普通喷气上升（非 CUSTOM，科技枪 ItemJetpack.applyBoostToPlayer） =====
    public static final double ASCENT_ACCEL = 0.15D;
    public static final double ASCENT_MAX_RISE = 0.40D;

    // ===== 滑翔 =====
    /** 滑翔速度低于它退出飞行回走路（m/s） */
    public static final double V_GLIDE_EXIT = 20.0D;

    // ===== 1.06.3 飞控：方向舵优先 / 倒飞正 G =====
    /** 水平瞄准误差在此角度内：只用方向舵偏航，不滚转 */
    public static final double YAW_RUDDER_THRESHOLD_DEG = 20.0D;
    /** 方向舵朝向目标的增益（eYaw 弧度 → 方向舵量） */
    public static double YAW_RUDDER_GAIN = 8.0D;
    /** 目标向下（俯视）超过此角度：进入倒飞正 G 模式 */
    public static final double INVERTED_DOWN_ENTER_DEG = 60.0D;
    /** 倒飞模式下目标回到此角度以上：退出倒飞模式（滞回） */
    public static final double INVERTED_DOWN_EXIT_DEG = 50.0D;

    // ===== HUD/调试 =====
    /** 测试期打开飞行日志（阶段切换/退出原因/每秒状态）；稳定后改回 false */
    public static final boolean DEBUG_LOG = true;
}
