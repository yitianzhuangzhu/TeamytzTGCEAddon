package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.flight.client.FlightPoseRenderer;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.05.0 客户端：CUSTOM 飞行时以原版鞘翅同样的横向姿态渲染玩家模型
 * （原版用 isElytraFlying()/flag7，本机制不依赖原版鞘翅 flag，所以在这里单独接管旋转）。
 */
@Mixin(RenderPlayer.class)
public class MixinRenderPlayerFlight {

    @Inject(method = "func_77043_a(Lnet/minecraft/client/entity/AbstractClientPlayer;FFF)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$applyFlightPose(AbstractClientPlayer player, float rotationYaw,
                                           float rotationPitch, float partialTicks, CallbackInfo ci) {
        if (FlightPoseRenderer.applyCustomPose(player, rotationYaw, rotationPitch, partialTicks)) {
            ci.cancel();
        }
    }
}
