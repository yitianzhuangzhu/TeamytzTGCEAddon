package com.teamytz.tgceaddon.api.flight;

import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 抗过载/恢复能力公开 API（docs/13 v5）。
 *
 * <p>默认：tolerance=1.0、recovery=1.0；没有任何 Provider 时结果就是 1.0。</p>
 */
public final class FlightResistanceApi {

    private static final List<IGResistanceProvider> PROVIDERS = new ArrayList<>();

    private FlightResistanceApi() {
    }

    public static synchronized void registerProvider(IGResistanceProvider provider) {
        if (provider == null || provider.getId() == null) {
            return;
        }
        for (int i = 0; i < PROVIDERS.size(); i++) {
            if (PROVIDERS.get(i).getId().equals(provider.getId())) {
                PROVIDERS.set(i, provider);
                sort();
                return;
            }
        }
        PROVIDERS.add(provider);
        sort();
    }

    public static synchronized void unregisterProvider(String id) {
        if (id == null) {
            return;
        }
        PROVIDERS.removeIf(p -> id.equals(p.getId()));
    }

    private static void sort() {
        PROVIDERS.sort(Comparator.comparingInt(IGResistanceProvider::priority));
    }

    /** 当前有效抗过载能力倍率（默认 1.0） */
    public static synchronized double tolerance(Entity pilot, Entity host) {
        double value = 1.0D;
        for (IGResistanceProvider provider : PROVIDERS) {
            try {
                value = provider.modifyTolerance(pilot, host, value);
            } catch (Throwable ignored) {
                // 外部 Provider 异常不能破坏飞行
            }
        }
        return Math.max(0.05D, value);
    }

    /** 当前有效恢复能力倍率（默认 1.0） */
    public static synchronized double recovery(Entity pilot, Entity host) {
        double value = 1.0D;
        for (IGResistanceProvider provider : PROVIDERS) {
            try {
                value = provider.modifyRecovery(pilot, host, value);
            } catch (Throwable ignored) {
            }
        }
        return Math.max(0.05D, value);
    }
}
