package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.flight.FlightManager;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.08.0：第三人称 CUSTOM 飞行时把玩家头部相对身体的旋转清零。
 *
 * <p>原版 ModelPlayer.setRotationAngles 会用 entity.rotationYawHead / rotationPitch 转动头部，
 * 飞行时视角朝向变化会让玩家头歪向一边。我们的飞行姿态由 FlightPoseRenderer 整体接管，
 * 头部应保持与机体/身体对齐，所以这里在模型旋转计算完成后把 head/headwear 的旋转角归零。</p>
 */
@Mixin(ModelPlayer.class)
public class MixinModelPlayerFlight {

    @Inject(method = "func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V",
            at = @At("RETURN"), remap = false)
    private void tgceaddon$alignFlightHead(float limbSwing, float limbSwingAmount, float ageInTicks,
                                           float netHeadYaw, float headPitch, float scaleFactor,
                                           Entity entity, CallbackInfo ci) {
        if (entity instanceof EntityPlayer && entity.world != null && entity.world.isRemote
                && FlightManager.isCustomFlying((EntityPlayer) entity)) {
            ModelPlayer self = (ModelPlayer) (Object) this;
            self.bipedHead.rotateAngleX = 0.0F;
            self.bipedHead.rotateAngleY = 0.0F;
            self.bipedHead.rotateAngleZ = 0.0F;
            if (self.bipedHeadwear != null) {
                self.bipedHeadwear.rotateAngleX = 0.0F;
                self.bipedHeadwear.rotateAngleY = 0.0F;
                self.bipedHeadwear.rotateAngleZ = 0.0F;
            }
        }
    }
}
