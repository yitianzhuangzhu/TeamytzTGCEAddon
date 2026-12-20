package com.teamytz.tgceaddon.client;

import com.teamytz.tgceaddon.TGCEAddon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 核弹重做（docs/18）阶段 7：白闪（全屏白色叠加）+ 相机震动。
 *
 * <p>震动注入用 {@link EventPriority#LOWEST}，在 {@code ClientFlightHandler.onCameraSetup} 之后执行，
 * 并且只做 {@code setRoll(getRoll() + roll)} 叠加，不覆盖飞行滚转。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class NukeScreenFx {

    private NukeScreenFx() {
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            return;
        }
        Entity view = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        float a = NukeClientState.flashAlpha(view);
        if (a <= 0.001F) {
            return;
        }
        int alpha = (int) (255.0F * Math.min(1.0F, Math.max(0.0F, a)));
        if (alpha <= 0) {
            return;
        }
        int color = (alpha << 24) | 0xFFFFFF;
        ScaledResolution res = event.getResolution();
        Gui.drawRect(0, 0, res.getScaledWidth(), res.getScaledHeight(), color);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Entity cam = event.getEntity();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null || cam == null) {
            return;
        }
        float amp = NukeClientState.shakeAmplitude(cam);
        if (amp <= 0.0001F) {
            return;
        }
        float t = (float) (mc.world.getTotalWorldTime() + event.getRenderPartialTicks());
        float yawOff = (float) (Math.sin(t * 1.9F) * amp);
        float pitchOff = (float) (Math.sin(t * 2.7F + 0.7F) * amp * 0.7D);
        float rollOff = (float) (Math.sin(t * 2.3F + 1.4F) * amp * 0.8D);
        event.setYaw(event.getYaw() + yawOff);
        event.setPitch(event.getPitch() + pitchOff);
        event.setRoll(event.getRoll() + rollOff);
    }
}
