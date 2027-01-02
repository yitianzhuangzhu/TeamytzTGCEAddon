package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalLightCache;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 接管方块渲染的光照输入（1.02.3，带完整调试）。
 *
 * <h3>原理</h3>
 * <pre>
 *   MC: 方块颜色 = 纹理色 × AO × lightmap[skyLight][blockLight]
 *   我们: skyLight / blockLight 换成温度亮度
 * </pre>
 *
 * <p>srg 名 {@code func_175626_b} 取自 1.12.2 的 srg_to_snapshot_20171003-1.12.tsrg。
 * 用 {@code remap = false} 是因为项目关了注解处理器（ForgeGradle 3 没给 AP 喂 srg 映射表）。</p>
 */
@Mixin(World.class)
public class MixinWorld {

    /** 调试日志计数（前若干次打印，之后按间隔打印） */
    private static int dbgCount = 0;
    private static int dbgHighCount = 0;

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

        dbgCount++;

        if (!apply) {
            // 只在热成像开启但被作用域挡住时提示（前 3 次），用于区分"没注入"和"被作用域挡住"
            return;
        }

        World self = (World) (Object) this;
        int bright = ThermalLightCache.brightnessAt(self, pos);
        if (bright < 0) {
            if (dbgCount <= 3) {
                TGCEAddon.getLogger().warn("[热成像][DEBUG] MixinWorld: brightnessAt 返回 -1（温度计算出错）pos={}", pos);
            }
            return;
        }

        int packed = (bright << 20) | (bright << 4);

        // 调试模式：0=正常，1=恒全黑，2=恒全亮
        int dbg = com.teamytz.tgceaddon.config.ConfigHandler.thermalDebugMode;
        if (dbg == 1) {
            packed = 0;
        } else if (dbg == 2) {
            packed = (15 << 20) | (15 << 4);
        }

        cir.setReturnValue(packed);

        // 诊断：累计每 2000 次打一条，另外专门记录高亮方块（热源）前 5 次
        if (bright >= 10 && dbgHighCount < 5) {
            dbgHighCount++;
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] 热源方块 pos={} 温度档={} packed=0x{}（这里必须是岩浆/火/荧石）",
                    pos, bright, Integer.toHexString(packed));
        }
        if (dbgCount % 20000 == 0) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] MixinWorld 累计={} 最近一次 pos={} bright={} packed=0x{}",
                    dbgCount, pos, bright, Integer.toHexString(packed));
        }
    }

    /**
     * 方块变化时失效温度缓存（1.03.3）。
     *
     * <p>客户端收到 SPacketBlockChange 后调用
     * {@code World.setBlockState} —— 在这里清掉该坐标的缓存，
     * 新放置的岩浆下次 VBO 重建时就能立即变亮。</p>
     */
    @Inject(
            method = "func_180501_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;I)Z",
            at = @At("HEAD"),
            remap = false
    )
    private void tgceaddon$invalidateOnBlockChange(BlockPos pos, net.minecraft.block.state.IBlockState state,
                                                   int flags, CallbackInfoReturnable<Boolean> cir) {
        ThermalLightCache.invalidate(pos);
    }

    /**
     * 热成像下天空压暗（1.03.6）。
     *
     * <p>MC 的天空是一整块蓝色渐变，灰度化后亮度很高（~0.6），
     * 经后处理的提亮 + 过曝会变成一片刺眼的白。但真实热成像里天空是寒冷的黑色。</p>
     *
     * <p>这里直接把天空底色换成几乎全黑，太阳仍然由单独的太阳纹理画出
     * （不经过这个方法），所以只剩太阳附近一圈会亮。</p>
     */
    @Inject(
            method = "func_72833_a(Lnet/minecraft/entity/Entity;F)Lnet/minecraft/util/math/Vec3d;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void tgceaddon$darkSky(net.minecraft.entity.Entity cameraEntity, float partialTicks,
                                   CallbackInfoReturnable<net.minecraft.util.math.Vec3d> cir) {
        if (!ThermalRenderScope.shouldApplyTemperatureLight()) {
            return;
        }
        cir.setReturnValue(new net.minecraft.util.math.Vec3d(0.015D, 0.015D, 0.02D));
    }
}
