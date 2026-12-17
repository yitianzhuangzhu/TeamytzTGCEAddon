package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.client.ForceRenderHandler;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.math.AxisAlignedBB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.14.6：防止相机滚转/大幅机动/高空时，玩家和 FB 所在区块段被视锥剔除。
 *
 * <p>RenderGlobal 先对视锥内的区块段（RenderChunk）遍历实体；若玩家/FB 所在区块段
 * 被未滚转的视锥剔除，实体自身的 {@code ignoreFrustumCheck} 不会生效（根本不会被遍历）。
 * 这里在 Frustum 的两个判定入口前，对靠近玩家/FB/导弹/热诱弹的盒子直接返回 true。</p>
 */
@Mixin(value = Frustum.class, remap = false)
public class MixinFrustumForceNearby {

    @Inject(method = "func_78546_a(Lnet/minecraft/util/math/AxisAlignedBB;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$forceNearbyBoundingBox(AxisAlignedBB box,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (box != null && ForceRenderHandler.isNearForcedBox(
                box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)) {
            cir.setReturnValue(Boolean.TRUE);
        }
    }

    @Inject(method = "func_78548_b(DDDDDD)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void tgceaddon$forceNearbyBox(double x1, double y1, double z1,
                                          double x2, double y2, double z2,
                                          CallbackInfoReturnable<Boolean> cir) {
        double minX = Math.min(x1, x2);
        double minY = Math.min(y1, y2);
        double minZ = Math.min(z1, z2);
        double maxX = Math.max(x1, x2);
        double maxY = Math.max(y1, y2);
        double maxZ = Math.max(z1, z2);
        if (ForceRenderHandler.isNearForcedBox(minX, minY, minZ, maxX, maxY, maxZ)) {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
