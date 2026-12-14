package com.teamytz.tgceaddon.mixinloader;

import com.teamytz.tgceaddon.TGCEAddon;
import zone.rong.mixinbooter.Context;
import zone.rong.mixinbooter.ILateMixinLoader;

import java.util.Collections;
import java.util.List;

/**
 * MixinBooter 的加载入口（1.02.1）。
 *
 * <h3>为什么需要这个类</h3>
 * <p>1.02.0 只在 jar 的 {@code MANIFEST.MF} 里写了 {@code MixinConfigs}，
 * 但 MixinBooter 12.3 的实际扫描路径是「查找实现了 {@link ILateMixinLoader}
 * 的类并调用 {@link #getMixinConfigs()}」—— manifest 那条路对第三方 mod 不一定生效，
 * 结果就是 mixin 被静默跳过、温度接管完全没生效（表现为"还是个滤镜"）。</p>
 *
 * <p><b>必须放在 mixin 包外面</b>：Mixin 会把 {@code "package"} 声明里的整个包视为它独占的，
 * 任何直接引用该包下类的行为都会抛 {@code IllegalClassLoadError}\n * （1.02.1 就因为这个崩溃了）。所以本类放在 {@code com.teamytz.tgceaddon.mixinloader}。</p>\n *\n * <p>在 latest.log 里搜「Mixin 配置已入队」就能确认配置有没有被 MixinBooter 接住。</p>
 */
public class TGCEAddonMixinLoader implements ILateMixinLoader {

    /** 配置文件在 jar 根，与 manifest 的 MixinConfigs 保持一致 */
    public static final String CONFIG = "mixins.tgceaddon.json";

    @Override
    public List<String> getMixinConfigs() {
        return Collections.singletonList(CONFIG);
    }

    @Override
    public boolean shouldMixinConfigQueue(Context context) {
        return true;
    }

    @Override
    public boolean shouldMixinConfigQueue(String mixinConfig) {
        return true;
    }

    @Override
    public void onMixinConfigQueued(Context context) {
        TGCEAddon.getLogger().info("[热成像] Mixin 配置已入队: {}", context);
    }

    @Override
    public void onMixinConfigQueued(String mixinConfig) {
        TGCEAddon.getLogger().info("[热成像] Mixin 配置已入队: {}", mixinConfig);
    }
}
