package com.teamytz.tgceaddon.mixin.actinium;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalLightCache;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.24.5：Actinium 环境下热成像的温度光照接管（对应旧环境里的 MixinWorld / MixinChunkCache）。
 *
 * <h3>为什么旧 hook 在 Actinium 下无效</h3>
 * <p>Outlands 等 Actinium（内嵌 emb / Iris 系渲染）实例里，区块网格由
 * {@code ChunkBuilderMeshingTask} 在后台线程用 {@code WorldSlice}（实现 IBlockAccess）构建：
 * <pre>
 *   LightDataCache.compute → IBlockState.getPackedLightmapCoords(WorldSlice, pos)
 *                          → Block.getPackedLightmapCoords → WorldSlice.getCombinedLight(pos, lightValue)
 *                          → WorldSlice.func_175626_b(BlockPos, int)
 * </pre>
 * 它<b>不调用</b> {@code World.getCombinedLight} 也不经过 {@code ChunkCache}，所以 MixinWorld /
 * MixinChunkCache 在 Actinium 实例里一次都不会被触发（日志表现为 cache=0、只有 MixinEntity 被调用，
 * 方块的“热成像亮度”仍按原版天光/方块光渲染——主世界白天过亮、下界偏暗）。</p>
 *
 * <p>这里 hook {@code WorldSlice.func_175626_b(BlockPos, int)} 的 HEAD：热成像作用域内
 * （{@link ThermalRenderScope#shouldApplyTemperatureLight()}）直接用温度算出的亮度档位
 * 替换 sky/block 两个 lightmap 坐标 nibble（与 MixinChunkCache 完全相同的打包格式
 * {@code (bright << 20) | (bright << 4)}），并走同一份 {@link ThermalLightCache}（线程安全缓存）。
 * 真实世界对象由 {@code WorldSlice.getWorld()} 取得（用于维度/群系环境温度与 getBlockState）。</p>
 *
 * <p>该 mixin 只由 {@code ActiniumMixinLoader} 在 actinium 模组存在时排队加载。</p>
 */
@Mixin(targets = "com.dhj.actinium.world.WorldSlice", remap = false)
public abstract class MixinActiniumWorldSlice {

    /**
     * WorldSlice 自己的 public World getWorld()（Actinium 类，非 MC 混淆名）。
     * 用 @Shadow 而不是直接引用 WorldSlice 类型：WorldSlice 的方法签名带有 fluidlogged API 等
     * 其它模组类型，直接编译期引用会要求这些可选依赖也在编译 classpath 上。
     */
    @Shadow(remap = false)
    public abstract World getWorld();

    /** 接管次数（诊断用；第一次/每 50000 次打印一条） */
    private static int tgceaddon$applyCount = 0;
    private static int tgceaddon$enterCount = 0;
    private static int tgceaddon$worldFailLogged = 0;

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
        int enter = ++tgceaddon$enterCount;
        if (enter <= 3) {
            TGCEAddon.getLogger().info("[热成像][DEBUG] Actinium WorldSlice 接管进入 #{} pos={}", enter, pos);
        }
        World realWorld;
        try {
            realWorld = this.getWorld();
        } catch (Throwable t) {
            if (tgceaddon$worldFailLogged++ < 3) {
                TGCEAddon.getLogger().warn("[热成像][DEBUG] Actinium WorldSlice.getWorld 调用失败: {}", t.toString());
            }
            return;
        }
        if (realWorld == null || pos == null) {
            if (tgceaddon$worldFailLogged++ < 3) {
                TGCEAddon.getLogger().warn("[热成像][DEBUG] Actinium WorldSlice.getWorld 返回 null（pos={}）", pos);
            }
            return;
        }
        int bright = ThermalLightCache.brightnessAt(realWorld, pos);
        if (bright < 0) {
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

        int n = ++tgceaddon$applyCount;
        if (n <= 3 || n % 50000 == 0) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] Actinium WorldSlice 温度接管 pos={} bright={} packed=0x{}（第 {} 次）",
                    pos, bright, Integer.toHexString(packed), n);
        }
    }
}
