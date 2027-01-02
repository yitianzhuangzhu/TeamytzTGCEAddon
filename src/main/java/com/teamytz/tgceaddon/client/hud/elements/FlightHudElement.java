package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.ThermalClientState;
import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightPhase;
import com.teamytz.tgceaddon.flight.FlightState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.text.TextFormatting;

/**
 * 全新飞行机制 HUD（docs/13 v5 Phase 1）：阶段/油门/燃料/空速/高度/G/黑红视/G-LOC/自由观察。
 */
public class FlightHudElement implements HudElement {

    @Override
    public String getId() {
        return "flight";
    }

    @Override
    public int getPriority() {
        return 210;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        if (mc.player == null || mc.gameSettings.hideGUI) {
            return false;
        }
        FlightState s = FlightManager.getClientState(mc.player);
        return s != null && (s.phase != FlightPhase.OFF || s.gliding);
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution resolution) {
        EntityPlayer player = mc.player;
        FlightState s = FlightManager.getClientState(player);
        if (s == null) {
            return;
        }
        int x = 6;
        int y = ThermalClientState.isActive() ? 70 : 6;
        int line = 10;
        int color = 0xE0E0E0;

        String phaseName;
        switch (s.phase) {
            case JETPACK_ASCENT:
                phaseName = "喷气上升";
                break;
            case CUSTOM_POWERED:
                phaseName = "飞行";
                break;
            case CUSTOM_GLIDE:
                phaseName = "滑翔";
                break;
            case VANILLA_FALLBACK:
                phaseName = "原版保底";
                break;
            default:
                phaseName = s.gliding ? "潜行滑翔" : "OFF";
                break;
        }

        mc.fontRenderer.drawStringWithShadow(
                TextFormatting.AQUA + "飞行 " + TextFormatting.GREEN + phaseName, x, y, color);
        y += line;

        int fuelMax = FlightManager.getFuelMax(player);
        int fuelDamage = FlightManager.getClientFuelDamage(player);
        int fuelPct = fuelMax > 0 ? Math.max(0, Math.min(100, (int) Math.round(100.0D * (fuelMax - fuelDamage) / fuelMax))) : 0;
        mc.fontRenderer.drawStringWithShadow(
                TextFormatting.GRAY + "油门 " + TextFormatting.WHITE + (int) Math.round(s.throttle * 100.0D)
                        + "%  " + TextFormatting.GRAY + "燃料 " + TextFormatting.WHITE + fuelPct + "%",
                x, y, color);
        y += line;

        double speed = s.velocity.lengthVector();
        mc.fontRenderer.drawStringWithShadow(
                TextFormatting.GRAY + "空速 " + TextFormatting.WHITE + String.format("%.1f", speed) + " m/s"
                        + TextFormatting.GRAY + "  高度 " + TextFormatting.WHITE + String.format("%.1f", player.posY),
                x, y, color);
        y += line;

        mc.fontRenderer.drawStringWithShadow(
                TextFormatting.GRAY + "G " + TextFormatting.WHITE + String.format("%.2f", s.lastGz)
                        + TextFormatting.GRAY + "  黑视 " + String.format("%.0f", s.gPosDepth * 100.0D) + "%"
                        + TextFormatting.GRAY + "  红视 " + String.format("%.0f", s.gNegDepth * 100.0D) + "%",
                x, y, color);
        y += line;

        if (s.controlLocked) {
            mc.fontRenderer.drawStringWithShadow(
                    TextFormatting.DARK_RED + "G-LOC 失去操控（保持油门/当前方向）", x, y, 0xFF5555);
            y += line;
        }
        if (s.freeLook) {
            mc.fontRenderer.drawStringWithShadow(
                    TextFormatting.YELLOW + "自由观察中（不更新飞行指向）", x, y, 0xFFFF55);
        }
    }
}
