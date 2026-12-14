package com.teamytz.tgceaddon.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 热成像的「渲染期作用域」开关（1.02.0）。
 *
 * <h3>为什么需要它</h3>
 * <p>温度接管是通过覆写 {@code World.getCombinedLight} 和
 * {@code Entity.getBrightnessForRender} 实现的，这两个方法是<b>全局</b>的 ——
 * 方块、物品栏图标、手持物品、GUI 预览全部会调用。</p>
 *
 * <p>如果不管作用域，玩家在物品栏里看到的方块也会按温度变亮，非常怪。
 * 所以只在<b>世界渲染那一小段时间</b>内把开关打开。</p>
 *
 * <h3>时序</h3>
 * <pre>
 *   RenderGameOverlayEvent.Post(ALL)   → active = true    下一帧的世界渲染生效
 *        ↓
 *   EntityRenderer.renderWorld()       → 方块按温度取亮度 ✓
 *        ↓
 *   RenderWorldLastEvent               → 世界渲染结束
 *        ↓
 *   RenderGameOverlayEvent.Pre(ALL)    → active = false   GUI / 物品栏不受影响 ✓
 * </pre>
 *
 * <p>为什么不在 {@code RenderWorldLastEvent} 里打开：那里世界已经画完了，
 * 打开只对下一帧有效，而中间 GUI 阶段会把它关掉 —— 所以改在
 * {@code RenderGameOverlayEvent.Post} 打开，保证「上一帧 GUI 结束 → 这一帧世界开始」
 * 这段连续区间内开关是开的。</p>
 */
@SideOnly(Side.CLIENT)
public final class ThermalRenderScope {

    /** 热成像仪是否处于开启状态（由 ThermalClientState 维护） */
    private static boolean thermalActive = false;

    /** 当前是否处于世界渲染期（决定要不要接管光照） */
    private static boolean inWorldRender = false;

    /** Mixin 应用是否成功（启动时由 mixin 类回写，失败则整个机制降级） */
    private static boolean mixinApplied = false;

    private ThermalRenderScope() {
    }

    /**
     * 是否应该用温度替代光照。
     *
     * <p>Mixin 侧每帧调用几十万次，必须极轻量：两次 boolean 读 + 一次比较。</p>
     */
    public static boolean shouldApplyTemperatureLight() {
        return thermalActive && inWorldRender;
    }

    /** 由 ThermalClientState 在开关热成像时调用 */
    public static void setThermalActive(boolean active) {
        thermalActive = active;
    }

    public static boolean isThermalActive() {
        return thermalActive;
    }

    /** GUI 渲染开始 → 关闭世界渲染期 */
    public static void beginGuiPhase() {
        inWorldRender = false;
    }

    /** GUI 渲染结束 → 下一帧世界渲染期开始 */
    public static void endGuiPhase() {
        inWorldRender = true;
    }

    /** 由 Mixin 类在成功注入后调用（用于日志与降级判断） */
    public static void markMixinApplied(String which) {
        mixinApplied = true;
        com.teamytz.tgceaddon.TGCEAddon.getLogger().info("[热成像] Mixin 已应用: {}", which);
    }

    public static boolean isMixinApplied() {
        return mixinApplied;
    }

    /** 给 Mixin 侧用的 Minecraft 实例快捷方法（避免每次 getMinecraft 的 null 检查） */
    public static Minecraft mc() {
        return Minecraft.getMinecraft();
    }
}
