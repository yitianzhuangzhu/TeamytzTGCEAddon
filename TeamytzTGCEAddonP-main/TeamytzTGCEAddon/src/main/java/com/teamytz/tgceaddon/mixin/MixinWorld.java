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
            if (dbgCount <= 3) {
                TGCEAddon.getLogger().info(
                        "[热成像][DEBUG] MixinWorld 被调用但作用域关闭（thermalActive={}, screen={}）pos={}",
                        ThermalRenderScope.isThermalActive(),
                        net.minecraft.client.Minecraft.getMinecraft().currentScreen,
                        pos);
            }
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
        cir.setReturnValue(packed);

        // 诊断：累计每 2000 次打一条，另外专门记录高亮方块（热源）前 5 次
        if (bright >= 10 && dbgHighCount < 5) {
            dbgHighCount++;
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] 热源方块 pos={} 温度档={} packed=0x{}（这里必须是岩浆/火/荧石）",
                    pos, bright, Integer.toHexString(packed));
        }
        if (dbgCount % 2000 == 0) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] MixinWorld 累计={} 最近一次 pos={} bright={} packed=0x{}",
                    dbgCount, pos, bright, Integer.toHexString(packed));
        }
    }
}
