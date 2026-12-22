package com.teamytz.tgceaddon.compat;

import java.util.Collections;
import java.util.List;

import zone.rong.mixinbooter.Context;
import zone.rong.mixinbooter.ILateMixinLoader;

/**
 * 核弹重做（docs/18）：DynamicStealth 刺杀联动修复的延迟 Mixin 加载器。
 *
 * <p>DynamicStealth 会把「杀手看不见、目标没察觉」的击杀当作刺杀，给杀手发
 * soul sight / 隐身 / 夜视 等增益。核弹的范围爆炸伤害绑定射手（trueSource == immediateSource
 * == 玩家），被 DS 误判为近战隐蔽击杀 → 触发刺杀增益。我们的修复 mixin
 * ({@code mixin.ds.MixinDynamicStealthNuke}) 在核弹伤害结算窗口内跳过 DS 的近战/潜行攻击分支和刺杀增益。</p>
 *
 * <p>该 mixin 只有在 DynamicStealth 已加载时才排队（{@link #shouldMixinConfigQueue(Context)}），
 * 未安装 DS 时配置不会加载，不会出现目标类缺失问题——由 MixinBooter 的 ILateMixinLoader 机制自动发现。</p>
 */
public class DynamicStealthNukeCompat implements ILateMixinLoader {

    private static final String MIXIN_CONFIG = "mixins.tgceaddon.ds.json";

    @Override
    public List<String> getMixinConfigs() {
        return Collections.singletonList(MIXIN_CONFIG);
    }

    @Override
    public boolean shouldMixinConfigQueue(Context context) {
        return context != null && context.isModPresent("dynamicstealth");
    }
}
