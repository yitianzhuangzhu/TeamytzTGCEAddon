package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.HitMarkerClientState;
import com.teamytz.tgceaddon.client.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 玩家弹药命中提示 HUD（1.13.9）：在屏幕中线、准星与航向之间显示“击中”1 秒。
 *
 * <p>航向文字在 FlightAssistHudElement 中位于 y = h - 90（tapeY = h - 70 再上移 20），
 * 准星在屏幕中心 h / 2；这里取两者中点。</p>
 */
@SideOnly(Side.CLIENT)
public class HitMarkerElement implements HudElement {

    /** 与飞行辅助 HUD 同色系 */
    private static final int COLOR = 0xFF7CFFB0;

    @Override
    public String getId() {
        return "hit_marker";
    }

    @Override
    public int getPriority() {
        return 225;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        return mc.player != null && mc.world != null && HitMarkerClientState.isActive();
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution res) {
        int w = res.getScaledWidth();
        int h = res.getScaledHeight();
        int centerX = w / 2;
        int headingTextY = h - 90;
        int crosshairY = h / 2;
        int y = (headingTextY + crosshairY) / 2;

        String text = "击中";
        int tw = mc.fontRenderer.getStringWidth(text);
        mc.fontRenderer.drawStringWithShadow(text, centerX - tw / 2, y - 4, COLOR);
    }
}
