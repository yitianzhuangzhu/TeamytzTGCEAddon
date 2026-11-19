package com.teamytz.tgceaddon.client.hud;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 伙伴状态提示 HUD（v2 重建沿用）。
 *
 * <p>照 TeamytzViewPoint 的 ViewpointHudRenderer：{@code RenderGameOverlayEvent.Post} +
 * {@code drawStringWithShadow} 居中，底部偏移 70 避让物品栏/血量。</p>
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public class PartnerHintHud {

    private static final int BOTTOM_OFFSET = 70;

    private static String textKey = "";
    private static long hideAt = 0L;

    public static void show(String translateKey, int durationMs) {
        if (translateKey == null || translateKey.isEmpty()) {
            return;
        }
        textKey = translateKey;
        hideAt = System.currentTimeMillis() + Math.max(500, durationMs);
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        if (textKey.isEmpty() || System.currentTimeMillis() > hideAt) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRenderer == null || mc.gameSettings.hideGUI || mc.currentScreen != null) {
            return;
        }
        ScaledResolution res = event.getResolution();
        if (res == null) {
            return;
        }
        String text = I18n.format(textKey);
        FontRenderer fr = mc.fontRenderer;
        int x = (res.getScaledWidth() - fr.getStringWidth(text)) / 2;
        int y = res.getScaledHeight() - BOTTOM_OFFSET;
        fr.drawStringWithShadow(text, (float) x, (float) y, 0xFFFFFF);
    }
}
