package com.teamytz.tgceaddon.mixin.actinium;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalLightCache;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.24.5：Actinium 环境下热成像的温度光照接管（对应旧环境里的 MixinWorld / MixinChunkCache）。
 *
 * <p>hook {@code com.dhj.actinium.world.WorldSlice.func_175626_b(BlockPos, int)} 的 HEAD：
 * 热成像作用域内直接用温度算出的亮度档位替换 sky/block 两个 lightmap 坐标 nibble
 * （与 MixinChunkCache 相同打包格式 {@code (bright << 20) | (bright << 4)}），走同一份
 * {@link ThermalLightCache}（线程安全缓存）。</p>
 *
 * <p>1.24.7：Outlands 实测 {@code WorldSlice.getWorld()} 在运行时抛
 * {@code NoSuchMethodError}（生产环境 Actinium 类经降级/转换后该方法不可用），
 * 因此真实世界改用 {@code Minecraft.getMinecraft().world}（当前渲染的客户端世界）——
 * 仅用于取维度/群系环境温度与方块状态，和区块构建线程中正在渲染的世界一致。</p>
 *
 * <p>该 mixin 只由 {@code ActiniumMixinLoader} 在 actinium 模组存在时排队加载。</p>
 */
@Mixin(targets = "com.dhj.actinium.world.WorldSlice", remap = false)
public class MixinActiniumWorldSlice {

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
        if (pos == null) {
            return;
        }
        // 1.24.7：真实世界取当前客户端世界（不再调用运行时缺失的 WorldSlice.getWorld()）
        World realWorld = Minecraft.getMinecraft().world;
        if (realWorld == null) {
            if (tgceaddon$worldFailLogged++ < 3) {
                TGCEAddon.getLogger().warn("[热成像][DEBUG] Actinium WorldSlice 接管时 Minecraft.world 为 null（pos={}）", pos);
            }
            return;
        }
        int bright;
        try {
            bright = ThermalLightCache.brightnessAt(realWorld, pos);
        } catch (Throwable t) {
            if (tgceaddon$worldFailLogged++ < 3) {
                TGCEAddon.getLogger().warn("[热成像][DEBUG] Actinium WorldSlice 温度计算异常: {}", t.toString());
            }
            return;
        }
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
