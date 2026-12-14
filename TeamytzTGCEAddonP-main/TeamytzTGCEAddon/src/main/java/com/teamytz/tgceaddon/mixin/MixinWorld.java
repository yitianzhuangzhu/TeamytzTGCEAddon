package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.client.ThermalLightCache;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 接管方块渲染的光照输入（1.02.0）。
 *
 * <h3>原理</h3>
 * <p>MC 渲染方块时，每个顶点最终的颜色是：</p>
 * <pre>
 *   颜色 = 纹理色 × 顶点色(AO) × lightmap[skyLight][blockLight]
 * </pre>
 * <p>而 {@code skyLight}/{@code blockLight} 就来自 {@code World.getCombinedLight(pos, lv)}。
 * 把它的返回值换成「温度对应的亮度」，方块亮度就直接由温度决定了 ——
 * 不需要任何额外几何、额外 draw call 或 FBO。</p>
 *
 * <h3>为什么用 srg 名</h3>
 * <p>项目没有生成 mixin refmap，直接对 srg 名注入最稳：</p>
 * <pre>
 *   World.getCombinedLight(BlockPos, int)  →  func_175626_b
 * </pre>
 * <p>（名字取自 1.12.2 的 srg_to_snapshot_20171003-1.12.tsrg）</p>
 *
 * <h3>作用域</h3>
 * <p>只有 {@link ThermalRenderScope#shouldApplyTemperatureLight()} 为 true
 * （热成像开启 + 正在渲染世界）时才接管，否则原样返回 —— 物品栏、GUI 不受影响。</p>
 */
@Mixin(World.class)
public class MixinWorld {

    /**
     * @param pos        方块坐标
     * @param lightValue 方块自身发光值（world.getCombinedLight 的第二个参数）
     */
    @Inject(
            method = "func_175626_b(Lnet/minecraft/util/math/BlockPos;I)I",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void tgceaddon$temperatureCombinedLight(BlockPos pos, int lightValue,
                                                    CallbackInfoReturnable<Integer> cir) {
        boolean apply = ThermalRenderScope.shouldApplyTemperatureLight();
        ThermalRenderScope.noteCall(apply);
        if (!apply) {
            return;
        }
        World self = (World) (Object) this;

        int bright = ThermalLightCache.brightnessAt(self, pos);
        if (bright < 0) {
            return;   // 缓存/温度计算出问题 → 用原版光照
        }

        // skyLight 在 bit 20~23，blockLight 在 bit 4~7，都填成温度亮度
        cir.setReturnValue((bright << 20) | (bright << 4));
    }
}
