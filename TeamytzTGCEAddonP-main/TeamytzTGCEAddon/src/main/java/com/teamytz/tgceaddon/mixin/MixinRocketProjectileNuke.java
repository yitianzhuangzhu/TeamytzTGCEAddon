package com.teamytz.tgceaddon.mixin;

import java.lang.reflect.Field;

import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.nuke.NukeDetonation;

import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import techguns.entities.projectiles.GenericProjectile;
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
 *
 * <p><b>1.18.2 修复</b>：原先用 {@code @Shadow protected EntityLivingBase shooter;} 取射手，
 * 但 Mixin 的 {@code @Shadow} 只在目标类自身查找字段——{@code shooter} 在父类
 * {@link GenericProjectile} 上，导致启动时 {@code InvalidMixinException: @Shadow field shooter was not
 * located in the target class} 崩溃。改为反射读父类字段（与 {@code IRMissileProjectile} 同款做法）。</p>
 */
@Mixin(RocketProjectileNuke.class)
public abstract class MixinRocketProjectileNuke {

    /** 缓存的 GenericProjectile.shooter 字段（反射读；失败一次后不再尝试） */
    private static Field tgceaddon$shooterField;
    private static boolean tgceaddon$shooterFieldFailed;

    @Inject(method = "explodeRocket", at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$nukeExplode(CallbackInfo ci) {
        if (!ConfigHandler.nukeEnabled) {
            return; // 回落旧逻辑
        }
        RocketProjectileNuke self = (RocketProjectileNuke) (Object) this;
        if (!self.world.isRemote) {
            NukeDetonation.detonate(self.world, tgceaddon$getShooter(self), self,
                    self.posX, self.posY, self.posZ);
        }
        // 客户端不发光脉冲（原实现依赖 Albedo，本整合包无效）；核爆视觉改由 NukeEventMessage 驱动
        self.setDead();
        ci.cancel();
    }

    /**
     * 反射读取 {@code GenericProjectile.shooter}（父类 protected 字段）。
     * 读不到/异常时返回 null —— NukeDetonation 会退化为无射手（exploder = 弹丸本身）。
     */
    private static EntityLivingBase tgceaddon$getShooter(RocketProjectileNuke projectile) {
        if (tgceaddon$shooterFieldFailed) {
            return null;
        }
        try {
            if (tgceaddon$shooterField == null) {
                tgceaddon$shooterField = GenericProjectile.class.getDeclaredField("shooter");
                tgceaddon$shooterField.setAccessible(true);
            }
            Object value = tgceaddon$shooterField.get(projectile);
            return value instanceof EntityLivingBase ? (EntityLivingBase) value : null;
        } catch (Throwable t) {
            tgceaddon$shooterFieldFailed = true;
            return null;
        }
    }
}
