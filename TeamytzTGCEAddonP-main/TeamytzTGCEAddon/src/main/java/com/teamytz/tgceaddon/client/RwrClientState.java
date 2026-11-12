package com.teamytz.tgceaddon.client;

/**
 * RWR（雷达告警接收机）的客户端状态（0.51.0 / 0.52.0 加 tracking）。
 *
 * <p>服务端每 10 tick 扫描一次并下发 {@code RadarWarningMessage}；这里保存最近一次的接触点。
 * 超过 {@link #STALE_TICKS} tick 没收到更新就视为"没有威胁"，HUD 自动隐藏。</p>
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.teamytz.tgceaddon.TGCEAddon.MODID, value = net.minecraftforge.fml.relauncher.Side.CLIENT)
public final class RwrClientState {

    /** 多久没更新就认为数据过期（tick） */
    public static final int STALE_TICKS = 40;

    private static float[] bearing = new float[0];
    private static float[] distance = new float[0];
    private static byte[] type = new byte[0];
    private static boolean[] incoming = new boolean[0];
    private static boolean[] tracking = new boolean[0];
    private static long lastUpdateTick = Long.MIN_VALUE;

    private RwrClientState() {
    }

    public static void update(float[] b, float[] d, byte[] t, boolean[] in, boolean[] tr) {
        bearing = b;
        distance = d;
        type = t;
        incoming = in;
        tracking = tr;
        lastUpdateTick = tick();
    }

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
        return i < incoming.length && incoming[i];
    }

    /** 该接触点是否已经"锁定玩家"（用来显示"敌跟踪"） */
    public static boolean tracking(int i) {
        return i < tracking.length && tracking[i];
    }

    /** 是否有雷达制导导弹（点亮"敌导弹"） */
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

    /** 是否有炮塔已经锁定玩家（点亮"敌跟踪"） */
    public static boolean hasTracking() {
        if (isStale()) {
            return false;
        }
        for (int i = 0; i < tracking.length; i++) {
            if (tracking[i]) {
                return true;
            }
        }
        return false;
    }

    /** 切换/退出存档时清空，避免上个存档的告警残留在 HUD 上（0.53.0） */
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public static void onWorldUnload(net.minecraftforge.event.world.WorldEvent.Unload event) {
        if (event.getWorld() != null && event.getWorld().isRemote) {
            clear();
        }
    }

    /** 断线/退出服务器时也清空 */
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public static void onDisconnect(net.minecraftforge.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        clear();
    }

    public static void clear() {
        bearing = new float[0];
        distance = new float[0];
        type = new byte[0];
        incoming = new boolean[0];
        tracking = new boolean[0];
        lastUpdateTick = Long.MIN_VALUE;
    }
}
