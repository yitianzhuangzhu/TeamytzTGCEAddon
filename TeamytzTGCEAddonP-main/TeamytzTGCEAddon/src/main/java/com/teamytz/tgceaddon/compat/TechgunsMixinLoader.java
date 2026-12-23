package com.teamytz.tgceaddon.compat;

import java.util.Collections;
import java.util.List;

import zone.rong.mixinbooter.Context;
import zone.rong.mixinbooter.ILateMixinLoader;

/**
 * 1.24.8：针对科技枪（techguns）类的 Mixin 延迟加载器。
 *
 * <h3>为什么必须延后</h3>
 * <p>原先 {@code MixinEntityAIAttackTGMeleeGuard}、{@code MixinGenericProjectileVelocity}、
 * {@code MixinRocketProjectileNuke}、{@code MixinTGRadiationSystem} 写在早期配置
 * {@code mixins.tgceaddon.json} 里。在 Outlands / jwOutlands（Foundation 加载器）环境中，
 * 早期配置在启动最开始（techguns mod 的类还不可见）就被解析：日志出现
 * {@code @Mixin target techguns... was not found ... from mod (unknown)}，
 * 4 个针对科技枪的 mixin 全部被丢弃，导致：
 * <ul>
 *   <li>{@code MixinEntityAIAttackTGMeleeGuard} 失效 → 科技枪 NPC 近战 AI 在目标为 null 时
 *       {@code EntityAIAttackTGMelee.updateTask} NPE（Ticking entity，僵尸士兵/矿工等近战 NPC），
 *       击杀近战敌人时服务端崩溃；</li>
 *   <li>{@code MixinTGRadiationSystem} 失效 → 核爆辐射场修复与 FB 辐射免疫失效；</li>
 *   <li>其余两个弹种/核弹 compat mixin 同样失效。</li>
 * </ul>
 * 现在把这 4 个 mixin 移到 {@code mixins.tgceaddon.techguns.json}，由本加载器在科技枪已加载后
 * 通过 MixinBooter 的 ILateMixinLoader 机制排队（与 Actinium/DS 的适配同一套机制）。</p>
 */
public class TechgunsMixinLoader implements ILateMixinLoader {

    private static final String MIXIN_CONFIG = "mixins.tgceaddon.techguns.json";

    @Override
    public List<String> getMixinConfigs() {
        return Collections.singletonList(MIXIN_CONFIG);
    }

    @Override
    public boolean shouldMixinConfigQueue(Context context) {
        return context != null && context.isModPresent("techguns");
    }
}
