package com.teamytz.tgceaddon.mixinloader;

import com.teamytz.tgceaddon.TGCEAddon;
import zone.rong.mixinbooter.Context;
import zone.rong.mixinbooter.IEarlyMixinLoader;

import java.util.Collections;
import java.util.List;

/**
 * MixinBooter 的加载入口（1.02.3）。
 *
 * <h3>为什么改成 IEarlyMixinLoader</h3>
 * <p>1.02.1/1.02.2 用的是 {@code ILateMixinLoader}（mod 加载阶段）。但 Mixin 必须
 * <b>在目标类被加载之前</b>注册，而 {@code net.minecraft.world.World} 在 FML 启动早期
 * 就已经被加载了 —— 等到 late 阶段再注册，mixin 已经没有机会应用到它身上，
 * 表现就是「配置被读到了，但完全没生效」（用户看到的"还是个滤镜"）。</p>
 *
 * <p>{@code IEarlyMixinLoader} 由 MixinBooter 在 <b>coremod 阶段</b>收集，
 * 早于任何 MC 类加载，这才是能真正生效的时机。</p>
 *
 * <h3>为什么放在 mixinloader 包</h3>
 * <p>mixin 配置的 {@code "package"} 会把整个包划给 Mixin 独占，任何直接引用
 * 该包下类的代码都会抛 {@code IllegalClassLoadError}（1.02.1 就是这么崩的）。
 * 所以 loader 必须待在 mixin 包外面。</p>
 */
public class TGCEAddonMixinLoader implements IEarlyMixinLoader {

    /** 配置文件在 jar 根，与 manifest 的 MixinConfigs 保持一致 */
    public static final String CONFIG = "mixins.tgceaddon.json";

    /** 是否已经打印过收集日志（避免重复） */
    private static boolean logged = false;

    @Override
    public List<String> getMixinConfigs() {
        if (!logged) {
            logged = true;
            TGCEAddon.getLogger().info(
                    "[热成像][DEBUG] MixinBooter 收集到 TGCEAddonMixinLoader（EARLY 阶段），返回配置: [{}]", CONFIG);
        }
        return Collections.singletonList(CONFIG);
    }

    @Override
    public boolean shouldMixinConfigQueue(Context context) {
        TGCEAddon.getLogger().info("[热成像][DEBUG] shouldMixinConfigQueue(Context) -> true | {}", context);
        return true;
    }

    @Override
    public boolean shouldMixinConfigQueue(String mixinConfig) {
        TGCEAddon.getLogger().info("[热成像][DEBUG] shouldMixinConfigQueue({}) -> true", mixinConfig);
        return true;
    }

    @Override
    public void onMixinConfigQueued(Context context) {
        TGCEAddon.getLogger().info("[热成像][DEBUG] onMixinConfigQueued(Context) | {}", context);
    }

    @Override
    public void onMixinConfigQueued(String mixinConfig) {
        TGCEAddon.getLogger().info("[热成像][DEBUG] onMixinConfigQueued({}) —— 配置已交给 Mixin", mixinConfig);
    }
}
