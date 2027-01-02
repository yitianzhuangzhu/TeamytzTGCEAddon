package com.teamytz.tgceaddon.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import techguns.TGRadiationSystem;

/**
 * 核弹重做（docs/18）阶段 8：修复科技枪辐射场「内半径外强度反向」的问题。
 *
 * <p>原实现 {@code TGRadiationSystem.applyRadToEntities(World, x,y,z, radius, duration, strength,
 * inner_radius, strength_outer)} 里，内半径外一段的插值方向写反了（内半径处 strength_outer、外半径处 strength），
 * 而且 AABB 构造的坐标也错位（漏了 posX/posZ 偏移）。这里整段替换为：</p>
 * <ul>
 *   <li>AABB = 爆心 ± radius；</li>
 *   <li>距离 ≤ inner_radius → 强度 = {@code strength}（内圈强）；</li>
 *   <li>inner_radius &lt; 距离 &lt; radius → 从 {@code strength} 线性降到 {@code strength_outer}（外圈弱）；</li>
 *   <li>距离 ≥ radius → 无效果。</li>
 * </ul>
 * <p>目标方法为科技枪 mod 的类（非 MC 混淆名），方法名直接写描述符并 {@code remap = false}。</p>
 */
@Mixin(TGRadiationSystem.class)
public class MixinTGRadiationSystem {

    @Inject(
            method = "applyRadToEntities(Lnet/minecraft/world/World;DDDDIIDI)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void tgceaddon$fixedRadiationField(World world, double posX, double posY, double posZ,
                                                      double radius, int duration, int strength,
                                                      double inner_radius, int strength_outer,
                                                      CallbackInfo ci) {
        ci.cancel();
        if (world == null || world.isRemote || radius <= 0.0D) {
            return;
        }
        AxisAlignedBB bb = new AxisAlignedBB(posX - radius, posY - radius, posZ - radius,
                posX + radius, posY + radius, posZ + radius);
        Vec3d center = new Vec3d(posX, posY, posZ);
        double inner = Math.min(inner_radius, radius);
        double span = radius - inner;
        List<EntityLivingBase> targets = world.getEntitiesWithinAABB(EntityLivingBase.class, bb);
        if (targets.isEmpty()) {
            return;
        }
        if (TGRadiationSystem.radiation_effect == null) {
            return;
        }
        for (EntityLivingBase e : targets) {
            if (e == null || e.isDead) {
                continue;
            }
            // 1.24.3：FB 免疫辐射 —— 不施加科技枪辐射药水效果
            if (e instanceof com.teamytz.tgceaddon.entities.EntityFB) {
                continue;
            }
            double distance = center.distanceTo(new Vec3d(e.posX, e.posY, e.posZ));
            if (distance >= radius) {
                continue;
            }
            int str = strength;
            if (distance > inner && span > 1.0E-6D) {
                // factor: 内半径处 = 1（强度 strength）→ 外半径处 = 0（强度 strength_outer）
                double factor = (radius - distance) / span;
                str = (int) Math.round((double) strength_outer
                        + ((double) strength - (double) strength_outer) * factor);
            }
            e.addPotionEffect(new PotionEffect(TGRadiationSystem.radiation_effect, duration, str, true, true));
        }
    }
}
