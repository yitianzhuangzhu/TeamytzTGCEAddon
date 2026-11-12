package com.teamytz.tgceaddon.client;

/**
 * RWR（雷达告警接收机）的客户端状态（0.51.0）。
 *
 * <p>服务端每 10 tick 扫描一次并下发 {@code RadarWarningMessage}；这里保存最近一次的接触点。
 * 超过 {@link #STALE_TICKS} tick 没收到更新就视为"没有威胁"，HUD 自动隐藏。</p>
 */
public final class RwrClientState {

    /** 多久没更新就认为数据过期（tick） */
    public static final int STALE_TICKS = 40;

    private static float[] bearing = new float[0];
    private static float[] distance = new float[0];
    private static byte[] type = new byte[0];
    private static boolean[] incoming = new boolean[0];
    private static long lastUpdateTick = Long.MIN_VALUE;

    private RwrClientState() {
    }

    public static void update(float[] b, float[] d, byte[] t, boolean[] in) {
        bearing = b;
        distance = d;
        type = t;
        incoming = in;
        lastUpdateTick = tick();
    }

    /** 客户端认为还有效的时间戳（用系统毫秒换算成 tick 太麻烦，直接用 Minecraft 的世界时间） */
    private static long tick() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc.world == null) {
            return System.currentTimeMillis() / 50L;
        }
        return mc.world.getTotalWorldTime();
    }

    public static boolean isStale() {
        return tick() - lastUpdateTick > STALE_TICKS;
    }

    public static int count() {
        return isStale() ? 0 : bearing.length;
    }

    public static float bearing(int i) {
        return bearing[i];
    }

    public static float distance(int i) {
        return distance[i];
    }

    public static byte type(int i) {
        return type[i];
    }

    public static boolean incoming(int i) {
        return incoming[i];
    }

    /** 是否有导弹接触（用来点亮"敌导弹"提示框） */
    public static boolean hasMissile() {
        if (isStale()) {
            return false;
        }
        for (byte b : type) {
            if (b == com.teamytz.tgceaddon.network.RadarWarningMessage.TYPE_MISSILE) {
                return true;
            }
        }
        return false;
    }

    /** 清空（切换维度/退出世界时用） */
    public static void clear() {
        bearing = new float[0];
        distance = new float[0];
        type = new byte[0];
        incoming = new boolean[0];
        lastUpdateTick = Long.MIN_VALUE;
    }
}
