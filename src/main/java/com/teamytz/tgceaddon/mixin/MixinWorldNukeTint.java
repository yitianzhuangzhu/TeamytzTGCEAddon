package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.client.NukeClientState;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 核弹重做（docs/18）阶段 7：核爆后天空/雾变橙黄（客户端）。
 *
 * <p>1.12.2 没有「Boss 战场变色」现成 API，这里直接改颜色返回值：</p>
 * <ul>
 *   <li>天空：{@code World.getSkyColor(Entity,float)} = srg {@code func_72833_a}，
 *       {@code @At("RETURN")} 混色（现有 {@code MixinWorld} 的 HEAD 注入是热成像黑天，不受影响）；</li>
 *   <li>雾：{@code World.getFogColor(float)} = srg {@code func_72948_g}，同样 RETURN 混色。</li>
 * </ul>
 * <p>强度/距离衰减/淡出/热成像让位都在 {@link NukeClientState#tint} 内计算；返回 null 表示不改。</p>
 */
@Mixin(World.class)
public class MixinWorldNukeTint {

    @Inject(
            method = "func_72833_a(Lnet/minecraft/entity/Entity;F)Lnet/minecraft/util/math/Vec3d;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void tgceaddon$nukeSkyTint(Entity cameraEntity, float partialTicks,
                                       CallbackInfoReturnable<Vec3d> cir) {
        Vec3d base = cir.getReturnValue();
        Vec3d tinted = NukeClientState.tint(base, cameraEntity);
        if (tinted != null) {
            cir.setReturnValue(tinted);
        }
    }

    @Inject(
            method = "func_72948_g(F)Lnet/minecraft/util/math/Vec3d;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void tgceaddon$nukeFogTint(float partialTicks, CallbackInfoReturnable<Vec3d> cir) {
        Entity cam = Minecraft.getMinecraft().getRenderViewEntity();
        Vec3d tinted = NukeClientState.tint(cir.getReturnValue(), cam);
        if (tinted != null) {
            cir.setReturnValue(tinted);
        }
    }
}
