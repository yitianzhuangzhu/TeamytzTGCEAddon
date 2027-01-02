package com.teamytz.tgceaddon.client.hud;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 炮塔扩展的 HUD 总线（0.34.0）。
 *
 * <p>所有 HUD 元素注册到这里，统一在 {@code RenderGameOverlayEvent.Post(ALL)} 里绘制一次，
 * 避免每个功能各自 hook 事件、互相抢图层。新元素只要实现 {@link HudElement} 并在
 * {@link #registerDefaults()} 里加一行。</p>
 *
 * <p>全局开关 {@link #setHudEnabled(boolean)} 预留给以后的配置项 / 按键隐藏 HUD。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class HudManager {

    private static final List<HudElement> ELEMENTS = new ArrayList<>();
    private static boolean initialized = false;
    /** 全局 HUD 开关（以后接配置；F1 隐藏 GUI 由原版自己处理） */
    private static boolean hudEnabled = true;

    private HudManager() {
    }

    /** 注册一个 HUD 元素（重复 id 会覆盖旧的，方便热调试） */
    public static void register(HudElement element) {
        if (element == null) {
            return;
        }
        ELEMENTS.removeIf(e -> e.getId().equals(element.getId()));
        ELEMENTS.add(element);
        ELEMENTS.sort(Comparator.comparingInt(HudElement::getPriority));
    }

    public static void setHudEnabled(boolean enabled) {
        hudEnabled = enabled;
    }

    public static boolean isHudEnabled() {
        return hudEnabled;
    }

    /** 已注册元素（只读，调试用） */
    public static List<HudElement> getElements() {
        return Collections.unmodifiableList(ELEMENTS);
    }

    /**
     * 默认元素清单。**新功能在这里加一行即可。**
     * 在第一次绘制前调用一次（懒初始化，避免依赖加载顺序）。
     */
    private static void registerDefaults() {
        register(new com.teamytz.tgceaddon.client.hud.elements.LockOnReticleElement());
        register(new com.teamytz.tgceaddon.client.hud.elements.HmdImpactMarkerElement());
        register(new com.teamytz.tgceaddon.client.hud.elements.RwrElement());   // 0.51.0 RWR 告警盘
        register(new com.teamytz.tgceaddon.client.hud.elements.ThermalHudElement());   // 0.96.0 热成像读数
        register(new com.teamytz.tgceaddon.client.hud.elements.FlightHudElement());    // 1.04.0 全新飞行 HUD
        register(new com.teamytz.tgceaddon.client.hud.elements.FlightEffectsElement()); // 1.04.0 G 力黑视/红视
        register(new com.teamytz.tgceaddon.client.hud.elements.FlightAssistHudElement()); // 1.06.0 飞行辅助 HUD
        register(new com.teamytz.tgceaddon.client.hud.elements.AirRadarHudElement()); // 1.13.0 空对空雷达/火控 HUD
        register(new com.teamytz.tgceaddon.client.hud.elements.HitMarkerElement()); // 1.13.9 弹药命中“击中”
        register(new com.teamytz.tgceaddon.client.hud.elements.FBBossBarElement()); // 1.14.4 FB Boss 血条
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        if (!hudEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.gameSettings.hideGUI) {
            return;
        }
        if (!initialized) {
            initialized = true;
            registerDefaults();
        }
        float partialTicks = event.getPartialTicks();
        ScaledResolution res = new ScaledResolution(mc);
        for (HudElement element : ELEMENTS) {
            if (!element.isEnabled()) {
                continue;
            }
            try {
                if (element.shouldRender(mc, partialTicks)) {
                    element.render(mc, partialTicks, res);
                }
            } catch (Throwable t) {
                // HUD 出错绝不能把游戏带崩：打一条日志后跳过该元素
                TGCEAddon.getLogger().error("HUD 元素 " + element.getId() + " 绘制出错", t);
            }
        }
    }
}
