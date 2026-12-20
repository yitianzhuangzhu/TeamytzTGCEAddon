package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.nuke.NukeDetonation;

import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import techguns.entities.projectiles.RocketProjectileNuke;

/**
 * 核弹重做（docs/18）：拦截科技枪原版核火箭 {@link RocketProjectileNuke#explodeRocket()}。
 *
 * <p>用户定：本次只做科技枪原版核火箭（rocketlauncher + 核火箭弹药）；本仓库自己的
 * 指令线核弹/罗兰核弹等其它变体不动。</p>
 *
 * <p>目标类/方法是科技枪 mod 的类（非 MC 混淆名），因此直接用原始名并 {@code remap = false}，
 * 与 {@code MixinGenericProjectileVelocity} 的写法一致。</p>
 *
 * <p>{@code nukeEnabled = false} 时不取消注入 → 回落科技枪旧 {@code TGExplosion} 逻辑（A/B 回退用）。</p>
 */
@Mixin(RocketProjectileNuke.class)
public abstract class MixinRocketProjectileNuke {

    /** GenericProjectile 的 protected 字段（原版核爆代码也用它） */
    @Shadow
    protected EntityLivingBase shooter;

    @Inject(method = "explodeRocket", at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$nukeExplode(CallbackInfo ci) {
        if (!ConfigHandler.nukeEnabled) {
            return; // 回落旧逻辑
        }
        RocketProjectileNuke self = (RocketProjectileNuke) (Object) this;
        if (!self.world.isRemote) {
            NukeDetonation.detonate(self.world, this.shooter, self, self.posX, self.posY, self.posZ);
        }
        // 客户端不发光脉冲（原实现依赖 Albedo，本整合包无效）；核爆视觉改由 NukeEventMessage 驱动
        self.setDead();
        ci.cancel();
    }
}
