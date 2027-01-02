package com.teamytz.tgceaddon.mixin;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalLightCache;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 接管**方块渲染**真正使用的光照输入（1.02.6）。
 *
 * <h3>这是前几版一直无效的真正根因</h3>
 * <p>{@code RenderChunk.rebuildChunk()} 里渲染方块时，传给
 * {@code BlockRendererDispatcher.renderBlock(state, pos, blockAccess, buffer)} 的
 * <b>不是 {@code World}，而是 {@code ChunkCache}</b>（字段 {@code worldView}）。</p>
 *
 * <pre>
 *   RenderChunk.worldView : ChunkCache        ← 我们 1.02.0 起一直注在 World 上
 *       └─ ChunkCache.getCombinedLight()      ← 自己被覆写了，从不调用 World 的
 * </pre>
 *
 * <p>所以 Mixin 到 {@code World.getCombinedLight} 虽然日志里调用次数几十万，
 * 全部来自光照引擎 / 实体 / 其他查询 —— <b>方块 VBO 一个字节都没变</b>。
 * 这就是「日志全对，画面不动」的最终原因。</p>
 *
 * <h3>线程安全</h3>
 * <p>{@code rebuildChunk} 跑在 {@code ChunkRenderDispatcher} 的线程池里，
 * 会与主线程并发调用缓存。{@code ThermalLightCache} 内部已加 synchronized。</p>
 *
 * <p>srg 名 {@code func_175626_b}（同一个接口方法，与 World 的相同）。</p>
 */
@Mixin(ChunkCache.class)
public class MixinChunkCache {

    private static int dbgCount = 0;
    private static int dbgAppliedCount = 0;
    private static int dbgLavaCount = 0;

    /** ChunkCache.world 的反射字段（尝试 MCP 名与 srg 名两种） */
    private static final java.lang.reflect.Field WORLD_FIELD = findWorldField();

    private static java.lang.reflect.Field findWorldField() {
        for (String name : new String[]{"field_72815_e", "world"}) {
            try {
                java.lang.reflect.Field f = net.minecraft.world.ChunkCache.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static net.minecraft.world.World worldOf(net.minecraft.world.ChunkCache cache) {
        if (WORLD_FIELD == null) {
            return null;
        }
        try {
            return (net.minecraft.world.World) WORLD_FIELD.get(cache);
        } catch (Throwable t) {
            return null;
        }
    }

    @Inject(
            method = "func_175626_b(Lnet/minecraft/util/math/BlockPos;I)I",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void tgceaddon$temperatureLight(BlockPos pos, int lightValue,
                                            CallbackInfoReturnable<Integer> cir) {
        boolean apply = ThermalRenderScope.shouldApplyTemperatureLight();
        ThermalRenderScope.noteCall(apply);

        dbgCount++;
        if (dbgCount <= 5) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] MixinChunkCache() 被调用 pos={} apply={}（方块渲染走这里！）",
                    pos, apply);
        }
        if (!apply) {
            return;
        }

        // 拿到 ChunkCache 持有的真实 World（反射：没有 refmap 时 @Shadow 字段名不会被转换）
        net.minecraft.world.World w = worldOf((net.minecraft.world.ChunkCache) (Object) this);
        if (w == null) {
            return;
        }
        int bright = ThermalLightCache.brightnessAt(w, pos);
        if (bright < 0) {
            return;
        }

        int packed = (bright << 20) | (bright << 4);
        int mode = com.teamytz.tgceaddon.config.ConfigHandler.thermalDebugMode;
        if (mode == 1) {
            packed = 0;
        } else if (mode == 2) {
            packed = (15 << 20) | (15 << 4);
        }
        cir.setReturnValue(packed);

        // 1.03.1: 岩浆阶段重点诊断
        if (bright == 15 && dbgLavaCount < 5) {
            dbgLavaCount++;
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] MixinChunkCache 岩浆/热源接管 pos={} bright={} packed=0x{}",
                    pos, bright, Integer.toHexString(packed));
        }
        // 关键诊断：apply=true 时的前 10 次 —— 必须看到这些行，否则说明方块渲染没被接管
        if (++dbgAppliedCount <= 10) {
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] MixinChunkCache 接管成功 pos={} bright={} packed=0x{} (第 {} 次)",
                    pos, bright, Integer.toHexString(packed), dbgAppliedCount);
        }
    }
}
