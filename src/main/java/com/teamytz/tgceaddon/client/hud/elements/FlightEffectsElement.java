package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;

/**
 * G 力视觉效果：正过载黑视（周边向中心覆盖）/ 负过载红视。
 * depth 0..1 由 FlightManager.updateGPhysiology 驱动。
 */
public class FlightEffectsElement implements HudElement {

    @Override
    public String getId() {
        return "flight_g_effects";
    }

    @Override
    public int getPriority() {
        return 800;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        if (mc.player == null || mc.gameSettings.hideGUI) {
            return false;
        }
        FlightState s = FlightManager.getClientState(mc.player);
        return s != null && (s.gPosDepth > 0.005D || s.gNegDepth > 0.005D);
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution res) {
        FlightState s = FlightManager.getClientState(mc.player);
        if (s == null) {
            return;
        }
        int w = res.getScaledWidth();
        int h = res.getScaledHeight();
        if (s.gNegDepth > 0.005D) {
            int a = (int) (FlightManagerClamp(s.gNegDepth) * 150.0D) & 0xFF;
            Gui.drawRect(0, 0, w, h, (a << 24) | 0xFF1515);
        }
        if (s.gPosDepth > 0.005D) {
            double d = FlightManagerClamp(s.gPosDepth);
            int a = (int) (d * 245.0D) & 0xFF;
            int color = a << 24;
            int bx = (int) (w * 0.5D * d);
            int by = (int) (h * 0.5D * d);
            // 从四周向中心覆盖的隧道式黑视
            Gui.drawRect(0, 0, bx, h, color);
            Gui.drawRect(w - bx, 0, w, h, color);
            if (bx < w / 2) {
                Gui.drawRect(bx, 0, w - bx, by, color);
                Gui.drawRect(bx, h - by, w - bx, h, color);
            }
        }
    }

    private static double FlightManagerClamp(double v) {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }
}
