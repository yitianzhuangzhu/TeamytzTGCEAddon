package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.flight.FlightManager;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.07.0：CUSTOM 飞行时解除原版鼠标仰角 ±90° 的硬夹取（MC 的 Entity.turn 会 clamp rotationPitch）。
 *
 * <p>原版在看向头顶时到达 ±90° 后无法继续越过去，只能原地转 yaw，做筋斗/越顶机动时视角不自然。
 * 这里只在客户端本地玩家处于 CUSTOM 飞行时，用同样的鼠标增量更新 yaw/pitch 但跳过 clamp，
 * 让 pitch 可以连续越过天顶（得到超过 ±90° 的连续视角）。退出飞行时 FlightManager 会把
 * 视角归一化回原版 [-90,90] 等价方向。</p>
 *
 * <p>鼠标灵敏度倍率与 Entity.turn 原版一致（0.15），所以不改变原有灵敏度。</p>
 */
@Mixin(Entity.class)
public class MixinEntityFlightLook {

    @Inject(method = "func_70082_c(FF)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$unboundedFlightPitch(float yaw, float pitch, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.world == null || !self.world.isRemote) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || self != mc.player || !FlightManager.isCustomFlying(self)) {
            return;
        }
        // 1.10.2：第三人称相机仍按原版 [-90,90] 俯仰计算偏移；如果这里继续放开 ±90，
        // 越过天顶后 cos(pitch) 变负会把相机放到玩家前方/背后，玩家与前方导弹都会被
        // 视锥剔除（表现为“有时候不渲染”）。因此只有第一人称允许越过天顶，第三人称交回原版夹取。
        if (mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        float oldPitch = self.rotationPitch;
        float oldYaw = self.rotationYaw;
        self.rotationYaw = (float) ((double) self.rotationYaw + (double) yaw * 0.15D);
        self.rotationPitch = (float) ((double) self.rotationPitch - (double) pitch * 0.15D);
        // 与 Entity.turn 一样同步 prev 值，保证帧间插值连续；此处唯一区别是不 clamp pitch
        self.prevRotationPitch += self.rotationPitch - oldPitch;
        self.prevRotationYaw += self.rotationYaw - oldYaw;
        ci.cancel();
    }
}
