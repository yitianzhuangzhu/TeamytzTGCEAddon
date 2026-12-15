package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.flight.FlightManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 全新飞行机制的两个原版接管点（1.12.2 srg，remap=false）：
 * <ol>
 *   <li>{@code travel(FFF)}（func_191986_a）：CUSTOM_POWERED/CUSTOM_GLIDE 阶段取消原版物理，
 *       完全由自定义 FlightPhysics 接管；</li>
 *   <li>{@code updateElytra()}（func_184616_r）：穿戴本飞行背包时压制原版胸甲鞘翅，
 *       即使胸甲槽有鞘翅也不触发（docs/13 v5）。</li>
 * </ol>
 */
@Mixin(EntityLivingBase.class)
public class MixinEntityLivingBaseFlight {

    @Inject(method = "func_191986_a(FFF)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$cancelVanillaTravel(float strafe, float vertical, float forward, CallbackInfo ci) {
        if (FlightManager.shouldCancelVanillaTravel((EntityLivingBase) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "func_184616_r()V", at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$suppressVanillaElytra(CallbackInfo ci) {
        Object self = (Object) this;
        if (self instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) self;
            if (FlightManager.shouldSuppressVanillaElytra(player)) {
                FlightManager.clearElytraFlag(player);
                ci.cancel();
            }
        }
    }

    /**
     * 1.05.0 客户端渲染姿态：CUSTOM 飞行时让原版鞘翅渲染分支（RenderPlayer.applyRotations /
     * ModelBiped）拿到足够的 ticksElytraFlying，从而把玩家摆成横向滑翔姿态而不是站立。
     * 仅影响客户端的 getter（原版只在渲染里读取），不改变逻辑/命中箱。
     */
    @Inject(method = "func_184599_cB()I", at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$flightRenderPoseTicks(CallbackInfoReturnable<Integer> cir) {
        Object self = (Object) this;
        if (self instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) self;
            if (player.world != null && player.world.isRemote && FlightManager.isCustomFlying(player)) {
                cir.setReturnValue(100);
            }
        }
    }
}
