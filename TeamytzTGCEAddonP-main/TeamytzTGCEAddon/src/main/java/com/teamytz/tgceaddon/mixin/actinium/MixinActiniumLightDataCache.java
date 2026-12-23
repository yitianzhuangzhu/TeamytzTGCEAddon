package com.teamytz.tgceaddon.mixin.actinium;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalLightCache;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Method;

/**
 * 1.24.6：Actinium 快方块渲染器的光照数据接管（热成像）。
 *
 * <h3>为什么还需要这一层</h3>
 * <p>1.24.5 已 hook {@code WorldSlice.getCombinedLight}（func_175626_b），日志确认 mixin 成功注入
 * WorldSlice，但 Outlands 实测中它从未被调用（cache=0，无“WorldSlice 温度接管”日志）。
 * Actinium 快方块渲染（{@code VintageBlockRenderer}）的顶点光照实际由
 * {@code com.dhj.actinium.render.terrain.compile.light.LightDataCache.compute(x,y,z)}
 * 产出：它把方块光照打包成 embeddium 的 {@code LightDataAccess} 32 位格式
 * （bit0-3 = block light，bit4-7 = sky light，bit8-11 = luminance，bit12-27 = AO，
 * bit28 EM / bit29 OP / bit30 FO / bit31 FC）。对不透明且自身不发光的方块它直接短路为 0 光照，
 * 邻居取样路径也可能因各类快路径而不走 {@code getCombinedLight}。</p>
 *
 * <p>这里直接在该方法 RETURN 处重写结果里的 BL/SL 两个 nibble 为温度亮度
 * （{@code (bright << 4) | bright}），保留 Actinium 自己算出的 AO/朝向/遮挡标志位，
 * 因此无论 Actinium 内部走哪条取样路径，热成像都能拿到温度亮度。</p>
 *
 * <p>同时无条件计数 {@code compute} 调用（前 3 次与每 50 万次打印一条日志），
 * 用于确认 Actinium 区块重建时确实执行了本路径。</p>
 */
@Mixin(targets = "com.dhj.actinium.render.terrain.compile.light.LightDataCache", remap = false)
public abstract class MixinActiniumLightDataCache {

    /** LightDataCache 持有的 IBlockAccess（实际是 WorldSlice） */
    @Shadow(remap = false)
    private IBlockAccess world;

    private static int tgceaddon$computeCalls = 0;
    private static int tgceaddon$applyCalls = 0;
    private static Method tgceaddon$getWorldMethod;
    private static boolean tgceaddon$getWorldResolved;
    private static int tgceaddon$noWorldLogged = 0;

    @Inject(method = "compute(III)I", at = @At("RETURN"), cancellable = true, remap = false)
    private void tgceaddon$temperatureCompute(int x, int y, int z, CallbackInfoReturnable<Integer> cir) {
        int n = ++tgceaddon$computeCalls;
        if (n <= 3 || n % 500000 == 0) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] Actinium LightDataCache.compute 调用 #{} pos=({},{},{}) thermal={}",
                    n, x, y, z, ThermalRenderScope.shouldApplyTemperatureLight());
        }

        boolean apply = ThermalRenderScope.shouldApplyTemperatureLight();
        if (!apply) {
            return;
        }
        World realWorld = tgceaddon$realWorld(this.world);
        if (realWorld == null) {
            if (tgceaddon$noWorldLogged++ < 3) {
                TGCEAddon.getLogger().warn(
                        "[热成像][DEBUG] Actinium LightDataCache 无法取得真实 World（access={}）",
                        this.world == null ? "null" : this.world.getClass().getName());
            }
            return;
        }
        int bright;
        try {
            bright = ThermalLightCache.brightnessAt(realWorld, new BlockPos(x, y, z));
        } catch (Throwable t) {
            return;
        }
        if (bright < 0) {
            return;
        }
        int dbg = com.teamytz.tgceaddon.config.ConfigHandler.thermalDebugMode;
        if (dbg == 1) {
            bright = 0;
        } else if (dbg == 2) {
            bright = 15;
        }
        Integer ret = cir.getReturnValue();
        int oldValue = ret == null ? 0 : ret.intValue();
        // 清除并重写 BL(bit0-3)/SL(bit4-7) 两个 lightmap nibble，保留 AO/EM/OP/FO/FC 等其它位
        int newValue = (oldValue & ~0xFF) | ((bright & 15) << 4) | (bright & 15);
        cir.setReturnValue(newValue);

        int a = ++tgceaddon$applyCalls;
        if (a <= 3 || a % 20000 == 0) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] Actinium LightDataCache 温度接管 pos=({},{},{}) bright={} old=0x{} new=0x{}（第 {} 次）",
                    x, y, z, bright, Integer.toHexString(oldValue), Integer.toHexString(newValue), a);
        }
    }

    /** 从 Actinium 的 WorldSlice（或其它 IBlockAccess）取得真实 World（用于维度/群系环境温度与方块状态）。 */
    private static World tgceaddon$realWorld(IBlockAccess access) {
        if (access == null) {
            return null;
        }
        if (access instanceof World) {
            return (World) access;
        }
        try {
            if (!tgceaddon$getWorldResolved) {
                tgceaddon$getWorldResolved = true;
                tgceaddon$getWorldMethod = access.getClass().getMethod("getWorld");
            }
            if (tgceaddon$getWorldMethod == null) {
                return null;
            }
            Object r = tgceaddon$getWorldMethod.invoke(access);
            return r instanceof World ? (World) r : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
