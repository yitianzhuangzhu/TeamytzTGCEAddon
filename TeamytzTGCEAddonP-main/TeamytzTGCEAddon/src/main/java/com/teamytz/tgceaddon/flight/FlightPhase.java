package com.teamytz.tgceaddon.flight;

/**
 * 玩家/飞行主体的飞行阶段（docs/13 v5）。
 *
 * <p>OFF 也包含非 CUSTOM 的潜行滑翔（由 FlightState.gliding 标记，温度/服务端逻辑使用）。</p>
 */
public enum FlightPhase {
    /** 走路/原版物理 */
    OFF(0),
    /** 非 CUSTOM：按住空格像科技枪喷气背包一样上升 */
    JETPACK_ASCENT(1),
    /** 自定义物理 + 鼠标飞控 */
    CUSTOM_POWERED(2),
    /** 燃油耗尽后的无动力滑翔 */
    CUSTOM_GLIDE(3),
    /** 原版鞘翅保底（Phase 1 不使用，保留枚举用于兼容/未来） */
    VANILLA_FALLBACK(4);

    public final int id;

    FlightPhase(int id) {
        this.id = id;
    }

    public static FlightPhase fromId(int id) {
        for (FlightPhase p : values()) {
            if (p.id == id) {
                return p;
            }
        }
        return OFF;
    }

    public boolean isCustomFlight() {
        return this == CUSTOM_POWERED || this == CUSTOM_GLIDE;
    }
}
