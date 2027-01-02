package com.teamytz.tgceaddon.compat;

import java.util.Collections;
import java.util.List;

import zone.rong.mixinbooter.Context;
import zone.rong.mixinbooter.ILateMixinLoader;

/**
 * 1.24.5：Actinium（Iris / Sodium 系渲染后端）适配的延迟 Mixin 加载器。
 *
 * <p>在 Actinium 环境下，方块地形由 Actinium 自己的渲染管线生成：区块顶点光照不再经过
 * {@code World.getCombinedLight} / {@code ChunkCache.getCombinedLight}（旧 OptiFine/原版路径），
 * 而是由 {@code com.dhj.actinium.render.terrain.compile.light.LightDataCache} 对
 * {@code com.dhj.actinium.world.WorldSlice}（实现了 IBlockAccess）调用
 * {@code IBlockState.getPackedLightmapCoords → IBlockAccess.getCombinedLight}。
 * 因此热成像的温度亮度接管在 Actinium 下必须额外 hook {@code WorldSlice.func_175626_b(BlockPos,int)}。</p>
 *
 * <p>{@code mixins.tgceaddon.actinium.json} 只在检测到 {@code actinium} 模组时才排队加载
 * （由 MixinBooter 的 ILateMixinLoader 机制自动发现）；未安装 Actinium 时不会加载，
 * 不会出现目标类缺失的问题。</p>
 */
public class ActiniumMixinLoader implements ILateMixinLoader {

    private static final String MIXIN_CONFIG = "mixins.tgceaddon.actinium.json";

    @Override
    public List<String> getMixinConfigs() {
        return Collections.singletonList(MIXIN_CONFIG);
    }

    @Override
    public boolean shouldMixinConfigQueue(Context context) {
        return context != null && context.isModPresent("actinium");
    }
}
