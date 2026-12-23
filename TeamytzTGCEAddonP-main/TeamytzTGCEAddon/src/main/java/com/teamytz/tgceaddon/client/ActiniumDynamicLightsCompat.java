package com.teamytz.tgceaddon.client;

import com.dhj.actinium.api.dynamiclights.DynamicLightHandler;
import com.dhj.actinium.api.dynamiclights.DynamicLightHandlers;
import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.EntityMuzzleLight;

/**
 * 1.24.4：Actinium 动态光源适配（无 OptiFine 环境下的替代方案）。
 *
 * <p>背景：本模组的动态光源全部通过 {@link EntityMuzzleLight} 实现。此前它只依赖 OptiFine 的动态光源：
 * OptiFine 每 50ms 扫描世界实体，按实体主手手持物品的光值重算亮度。Actinium（modid {@code actinium}）
 * 自带一套动态光源系统（{@code com.dhj.actinium.render.dynamiclights}），其 {@code DynamicLights} 同样遍历
 * 客户端世界 {@code loadedEntityList}，对每个实体调用 {@code DynamicLightRules.entity}，其中会查询
 * {@link DynamicLightHandlers#registerEntityDynamicLightHandler} 注册的实体处理器。</p>
 *
 * <p>因此在 Actinium 环境下注册一个 {@code EntityMuzzleLight} 专属的 {@link DynamicLightHandler}：
 * <ul>
 *   <li>{@code getLuminance} 直接返回 {@link EntityMuzzleLight#getLightLevel()}（0..15；Actinium 内部按 0..14 截断）；</li>
 *   <li>{@code isWaterSensitive} 返回 false：枪口闪光/曳光/导弹尾焰在水中也保持光照，与 OptiFine 路线一致。</li>
 * </ul>
 * 该处理器只在 {@code Loader.isModLoaded("actinium")} 为真时由 {@code ClientProxy.preInit} 加载并注册；
 * 未安装 Actinium 时本类不会被类加载，对 OptiFine 路线零影响。</p>
 *
 * <p>Actinium 侧开关（config/actinium/… 的 Dynamic Lights）：{@code dynamicLightsMode}（默认 REALTIME）、
 * {@code entitiesLightSource}（默认 true）。只要实体动态光源开启，本模组的全部光源自动生效。</p>
 */
public final class ActiniumDynamicLightsCompat {

    private static boolean registered = false;
    /** 1.24.5：诊断计数 —— Actinium 动态光源系统查询本模组光源载体的次数 / 其中光强>0 的次数 */
    private static final java.util.concurrent.atomic.AtomicLong QUERY_CALLS =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong QUERY_NONZERO =
            new java.util.concurrent.atomic.AtomicLong();
    private static volatile boolean firstQueryLogged = false;
    private static volatile boolean firstNonzeroLogged = false;

    private ActiniumDynamicLightsCompat() {
    }

    /** 由 ClientProxy.preInit 在检测到 Actinium 已加载时调用；重复调用无副作用。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        DynamicLightHandlers.registerEntityDynamicLightHandler(EntityMuzzleLight.class,
                new DynamicLightHandler<EntityMuzzleLight>() {
                    @Override
                    public int getLuminance(EntityMuzzleLight light) {
                        int level = light == null ? 0 : light.getLightLevel();
                        // 1.24.5：诊断日志 —— 首次被 Actinium 查询 / 首次返回非零光强 / 每 2000 次汇总一条
                        long calls = QUERY_CALLS.incrementAndGet();
                        if (!firstQueryLogged) {
                            firstQueryLogged = true;
                            TGCEAddon.getLogger().info(
                                    "[动态光源] Actinium 动态光源系统已查询 EntityMuzzleLight（首次 level={}）", level);
                        }
                        if (level > 0) {
                            long nz = QUERY_NONZERO.incrementAndGet();
                            if (!firstNonzeroLogged) {
                                firstNonzeroLogged = true;
                                TGCEAddon.getLogger().info(
                                        "[动态光源] Actinium 已读取到非零光强 level={}（累计查询 {} 次）", level, calls);
                            }
                            if (nz % 2000 == 0) {
                                TGCEAddon.getLogger().info(
                                        "[动态光源][DEBUG] Actinium 查询汇总: 累计={} 非零={} 最近 level={}", calls, nz, level);
                            }
                        }
                        return level;
                    }

                    @Override
                    public boolean isWaterSensitive(EntityMuzzleLight light) {
                        // 枪口闪光/曳光/导弹尾焰在水下也保持照亮（不因水敏感检查被清零）
                        return false;
                    }
                });
        TGCEAddon.getLogger().info("[动态光源] 已注册 Actinium 实体动态光源处理器：EntityMuzzleLight → lightLevel（0..15）");
    }
}
