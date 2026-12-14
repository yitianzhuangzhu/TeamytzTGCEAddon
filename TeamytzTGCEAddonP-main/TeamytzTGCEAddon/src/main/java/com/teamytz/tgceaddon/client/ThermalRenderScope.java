package com.teamytz.tgceaddon.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 热成像的「渲染期作用域」开关（1.02.1）。
 *
 * <h3>为什么需要它</h3>
 * <p>温度接管是通过覆写 {@code World.getCombinedLight} 和
 * {@code Entity.getBrightnessForRender} 实现的，这两个方法是<b>全局</b>的 ——
 * 方块、物品栏图标、手持物品、GUI 预览全部会调用。</p>
 *
 * <p>如果不管作用域，玩家在物品栏里看到的方块也会按温度变亮，非常怪。</p>
 *
 * <h3>1.02.1：不再依赖事件时序</h3>
 * <p>1.02.0 用 {@code RenderGameOverlayEvent.Pre/Post} 切换开关，
 * 但那个时序并不可靠（部分情况下 Post 不触发 → 开关永远是 false →
 * 整个温度接管静默失效，表现就是"还是个滤镜"）。</p>
 *
 * <p>现在改成直接判断 {@code Minecraft.currentScreen == null}：
 * 没有打开任何界面就是正在看世界。简单、无时序依赖、必定正确。</p>
 *
 * <h3>调试计数</h3>
 * <p>Mixin 每被调用一次就 {@link #noteCall()} 一次。开热成像后如果日志里
 * {@code calls=0}，说明 mixin 根本没注入 —— 一眼定位问题在哪一层。</p>
 */
@SideOnly(Side.CLIENT)
public final class ThermalRenderScope {

    /**
     * 热成像仪是否处于开启状态。
     *
     * <p><b>必须 volatile</b>：方块 VBO 在 {@code ChunkRenderDispatcher} 的
     * 后台线程（日志里的 Chunk Batcher）里重建，主线程写入的普通 boolean
     * 对后台线程不可见 —— 哪怕开了热成像，重建线程仍读到 false，
     * 于是 VBO 里仍然是旧亮度（表现就是「还是一个滤镜」）。</p>
     */
    private static volatile boolean thermalActive = false;

    /** 是否有界面打开（由主线程 tick 更新，volatile 供后台线程可见） */
    private static volatile boolean screenOpen = false;

    /** Mixin 调用计数（诊断用） */
    private static long callCount = 0;
    private static long hitCount = 0;
    private static int lastLoggedCalls = 0;

    private ThermalRenderScope() {
    }

    /**
     * 是否应该用温度替代光照。
     *
     * <p>Mixin 侧每帧调用几十万次，必须极轻量：两次 boolean 读 + 一次 null 判断。</p>
     */
    public static boolean shouldApplyTemperatureLight() {
        // 只读两个 volatile，不再在后台线程读 Minecraft.currentScreen
        return thermalActive && !screenOpen;
    }

    /** Mixin 每接管一次就读一下（诊断用，避免日志刷屏靠节流） */
    public static void noteCall(boolean applied) {
        callCount++;
        if (applied) {
            hitCount++;
        }
    }

    /** 每秒（20 tick）由 ThermalVisionHandler 调一次，打印诊断信息 */
    public static void logDiagnostics() {
        if (!thermalActive) {
            lastLoggedCalls = 0;
            return;
        }
        long calls = callCount;
        if (calls == lastLoggedCalls) {
            // 整秒内一次都没被调用 → mixin 没生效，这是最有价值的信号
            if (calls == 0) {
                com.teamytz.tgceaddon.TGCEAddon.getLogger().warn(
                        "[热成像] 诊断: Mixin 一次都没被调用 —— 温度接管未生效（检查 mixin 是否被 MixinBooter 加载）");
            }
            return;
        }
        lastLoggedCalls = (int) calls;
        Minecraft mc = Minecraft.getMinecraft();
        com.teamytz.tgceaddon.TGCEAddon.getLogger().info(
                "[热成像][DEBUG] 诊断: thermalActive={} screen={} 累计调用={} 已接管={} | {}",
                thermalActive, (mc == null ? "null" : mc.currentScreen),
                calls, hitCount,
                com.teamytz.tgceaddon.client.ThermalLightCache.stats());
    }

    /** 主线程每 tick 调用：同步“界面是否打开”到 volatile 标志 */
    public static void updateScreenState(boolean open) {
        screenOpen = open;
    }

    public static void setThermalActive(boolean active) {
        thermalActive = active;
        if (active) {
            callCount = 0;
            hitCount = 0;
            lastLoggedCalls = 0;
        }
        com.teamytz.tgceaddon.TGCEAddon.getLogger().info(
                "[热成像][DEBUG] ThermalRenderScope.setThermalActive({}) -> thermalActive={}",
                active, thermalActive);
    }

    public static boolean isThermalActive() {
        return thermalActive;
    }

    /** 兼容旧调用点（1.02.0 的事件路径已废弃，保留空实现避免改多处） */
    @Deprecated
    public static void beginGuiPhase() {
        // no-op：作用域改由 currentScreen 判断
    }

    @Deprecated
    public static void endGuiPhase() {
        // no-op
    }

    public static long getCallCount() {
        return callCount;
    }
}
