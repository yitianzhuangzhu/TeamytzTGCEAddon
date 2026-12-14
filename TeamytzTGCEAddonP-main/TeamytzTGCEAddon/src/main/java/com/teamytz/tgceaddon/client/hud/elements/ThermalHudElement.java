package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.hud.HudElement;

import com.teamytz.tgceaddon.client.ThermalClientState;
import com.teamytz.tgceaddon.client.fx.ThermalVisionHandler;
import com.teamytz.tgceaddon.util.TemperatureSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.text.TextFormatting;

/**
 * 热成像 HUD（0.96.0）。
 *
 * <p>显示两块信息：</p>
 * <ol>
 *   <li>屏幕左上：当前热成像状态 + 玩家所在位置的环境温度、自己体温</li>
 *   <li>准星下方：准星指向目标的温度与相对环境的温差</li>
 * </ol>
 *
 * <p>复用 {@link HudManager} 总线，不单独 hook 事件。</p>
 */
public class ThermalHudElement implements HudElement {

    @Override
    public String getId() {
        return "thermal";
    }

    /** 画在较上层（数值不要被别的提示盖住） */
    @Override
    public int getPriority() {
        return 200;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        return ThermalClientState.isActive() && mc.player != null && !mc.gameSettings.hideGUI;
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution resolution) {
        int x = 6;
        int y = 6;
        int line = 10;
        int color = 0xE0E0E0;

        double ambient = TemperatureSystem.ambientAt(mc.player);
        double self = TemperatureSystem.entity(mc.player);

        mc.fontRenderer.drawStringWithShadow(
                TextFormatting.AQUA + "热成像 " + TextFormatting.GREEN + "开启", x, y, color);
        y += line;
        mc.fontRenderer.drawStringWithShadow(
                TextFormatting.GRAY + "环境 " + TemperatureSystem.format(ambient), x, y, color);
        y += line;
        mc.fontRenderer.drawStringWithShadow(
                TextFormatting.GRAY + "自身 " + TemperatureSystem.format(self)
                        + " (" + TemperatureSystem.formatDelta(self - ambient) + ")", x, y, color);
        y += line;

        // 准星目标读数
        EntityLivingBase target = ThermalVisionHandler.pickTarget();
        if (target != null) {
            double temp = TemperatureSystem.entity(target);
            double delta = temp - ambient;
            // 1.03.11：屏幕实际亮度走 toLightLevel(绝对温度)（ThermalLightCache），
            // 这里的条也要用同一映射，否则显示的档位和看到的亮暗不一致。
            int bright = TemperatureSystem.toLightLevel(temp);
            String name = target.getName();
            String heat = TextFormatting.WHITE + TemperatureSystem.format(temp)
                    + " " + TextFormatting.YELLOW + "(" + TemperatureSystem.formatDelta(delta) + ")";
            String bar = TextFormatting.DARK_GRAY + "[" + TextFormatting.WHITE
                    + repeat('#', Math.max(0, bright)) + TextFormatting.DARK_GRAY
                    + repeat('-', 15 - Math.max(0, bright)) + "]";
            mc.fontRenderer.drawStringWithShadow(TextFormatting.GRAY + name + " " + heat, x, y, color);
            y += line;
            mc.fontRenderer.drawStringWithShadow(bar, x, y, color);
        } else {
            mc.fontRenderer.drawStringWithShadow(
                    TextFormatting.DARK_GRAY + "准星无目标", x, y, color);
        }
    }

    private static String repeat(char c, int n) {
        if (n <= 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}
