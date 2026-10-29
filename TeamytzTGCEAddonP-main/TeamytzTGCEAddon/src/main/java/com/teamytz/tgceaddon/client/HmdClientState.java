package com.teamytz.tgceaddon.client;

/**
 * 客户端侧的头瞄控制状态（0.34.0）。
 *
 * <p>状态真值在服务端（{@code HeadTrackerControl}），服务端通过 {@code HMDStateMessage}
 * 同步到这里；HUD 元素（落点标记等）读这个标记决定是否显示。</p>
 *
 * <p>以后其它"需要客户端知道的服务端状态"也可以照这个模式加：服务端状态变化时发包 → 这里存字段。</p>
 */
public final class HmdClientState {

    private static volatile boolean active = false;

    private HmdClientState() {
    }

    public static boolean isActive() {
        return active;
    }

    public static void set(boolean value) {
        active = value;
    }
}
