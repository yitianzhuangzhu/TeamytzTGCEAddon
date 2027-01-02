package com.teamytz.tgceaddon.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * HUD 元素接口（0.34.0 起，HUD 系统的基础单元）。
 *
 * <p>以后要加新的 HUD 内容（准星、轮盘、状态条、击杀提示……）只需：</p>
 * <ol>
 *   <li>写一个实现类，实现 {@link #shouldRender} 与 {@link #render}</li>
 *   <li>在 {@link HudManager#registerDefaults()} 里注册一行</li>
 * </ol>
 *
 * <p>所有元素共用一次 {@code RenderGameOverlayEvent.Post(ALL)} 绘制时机，按 {@link #getPriority()}
 * 从小到大依次绘制（先画的在下面）。渲染时坐标系已经是 GUI 缩放后的坐标
 * （与 {@code ScaledResolution} 一致，左上角原点）。</p>
 *
 * <p>需要"把世界坐标投影到屏幕"的元素（如落点标记），用
 * {@link HudProjection#project(net.minecraft.util.math.Vec3d)} 即可，不用自己算矩阵。</p>
 */
public interface HudElement {

    /** 唯一标识（调试/配置用，建议与小写类名一致） */
    String getId();

    /** 绘制顺序，小的先画（默认 100） */
    default int getPriority() {
        return 100;
    }

    /** 元素总开关（以后可由配置文件驱动） */
    default boolean isEnabled() {
        return true;
    }

    /** 这一帧是否要画（检查玩家/世界是否存在、游戏状态等） */
    boolean shouldRender(Minecraft mc, float partialTicks);

    /** 实际绘制。坐标系为 GUI 缩放坐标，原点左上角 */
    void render(Minecraft mc, float partialTicks, ScaledResolution resolution);
}
