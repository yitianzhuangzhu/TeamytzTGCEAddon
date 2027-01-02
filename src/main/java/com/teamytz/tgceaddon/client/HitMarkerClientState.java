package com.teamytz.tgceaddon.client;

/**
 * 客户端命中提示状态（1.13.9）：服务端收到玩家弹药命中后发 HitMarkerMessage，
 * 这里记录过期时间；HUD 在 1 秒内显示“击中”。
 */
public final class HitMarkerClientState {

    private static volatile long expireAtMs = 0L;

    private HitMarkerClientState() {
    }

    /** 命中一次：从当前时间起显示 1 秒（多次命中会刷新到期时间）。 */
    public static void trigger() {
        expireAtMs = System.currentTimeMillis() + 1000L;
    }

    public static boolean isActive() {
        return System.currentTimeMillis() < expireAtMs;
    }

    public static void clear() {
        expireAtMs = 0L;
    }
}
