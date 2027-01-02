package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.util.ProjectileUtil;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.GenericProjectile;

/**
 * 1.10.0：所有基于科技枪 {@link GenericProjectile} 的玩家投射物统一做速度继承。
 *
 * <p>构造器 RETURN：普通子弹/炮弹初速叠加玩家当前速度矢量；导弹/火箭初速改为玩家当前速度，
 * 并登记通用导弹动力段（Overload 保留自己的动力段）。<br>
 * onUpdate HEAD：为登记过的导弹逐 tick 施加动力段加速。</p>
 *
 * <p>只处理服务端玩家射手；炮塔/随从/客户端同步实体不受影响。目标类为科技枪模组类，
 * 方法名/构造器直接用原始名，remap=false。</p>
 */
@Mixin(GenericProjectile.class)
public class MixinGenericProjectileVelocity {

    @Inject(method = "<init>(Lnet/minecraft/world/World;Lnet/minecraft/entity/EntityLivingBase;FFIFFFFFZLtechguns/entities/projectiles/EnumBulletFirePos;)V",
            at = @At("RETURN"), remap = false)
    private void tgceaddon$onPlayerProjectileCreated(World world, EntityLivingBase shooter,
                                                     float damage, float speed, int ttl, float spread,
                                                     float dmgDropStart, float dmgDropEnd, float dmgMin,
                                                     float penetration, boolean blockdamage,
                                                     EnumBulletFirePos firePos, CallbackInfo ci) {
        ProjectileUtil.onPlayerProjectileCreated((GenericProjectile) (Object) this, shooter);
    }

    @Inject(method = "func_70071_h_()V", at = @At("HEAD"), remap = false)
    private void tgceaddon$tickMissileBoost(CallbackInfo ci) {
        ProjectileUtil.tickMissileBoost((GenericProjectile) (Object) this);
    }
}
