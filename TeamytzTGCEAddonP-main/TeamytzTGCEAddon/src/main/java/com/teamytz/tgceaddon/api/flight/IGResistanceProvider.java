package com.teamytz.tgceaddon.api.flight;

import net.minecraft.entity.Entity;

/**
 * 公开的抗过载扩展接口（docs/13 v5）。
 *
 * <p>抗 G 饰品（如 Baubles）或独立技能 mod 可注册 Provider：
 * 通过 {@link #modifyTolerance} 提高“抗过载能力”倍率（越大，超过 8G/-6G 后黑/红视加深越慢越浅）；
 * 通过 {@link #modifyRecovery} 提高“恢复能力”倍率（越大，过载回落/失控后恢复越快）。</p>
 */
public interface IGResistanceProvider {

    String getId();

    /** 链式调用顺序：数值小的先执行（可相同，按注册顺序） */
    int priority();

    /** 抗过载能力倍率；base 默认 1.0 */
    default double modifyTolerance(Entity pilot, Entity host, double base) {
        return base;
    }

    /** 恢复能力倍率；base 默认 1.0 */
    default double modifyRecovery(Entity pilot, Entity host, double base) {
        return base;
    }
}
