package com.teamytz.tgceaddon.damagesystem;

import net.minecraft.entity.Entity;
import techguns.api.damagesystem.DamageType;
import techguns.damagesystem.TGDamageSource;
import techguns.deatheffects.EntityDeathUtils.DeathType;

/**
 * 「相位」（phaser）伤害类型（0.41.0）。
 *
 * <p>把相位武器的伤害从科技枪的 energy 里**单独拉出来**：</p>
 * <ul>
 *   <li>伤害类型字符串是 {@value #TYPE}，死亡信息走
 *       {@code death.attack.tgceaddon.phaser}（见 lang），和其它伤害完全区分开</li>
 *   <li>底层穿甲仍是科技枪的体系（{@link DamageType#ENERGY}），但
 *       {@code armorPenetration} 拉满 —— 相位武器按设定穿透护甲</li>
 *   <li>击退压到 0：相位光束是"分解"而不是"撞击"</li>
 * </ul>
 *
 * <p>为什么继承 {@link TGDamageSource} 而不是自造 {@code DamageSource}：
 * 科技枪的护甲/减伤只认 {@code TGDamageSource}，自己造一个会让伤害绕过整套护甲计算；
 * 继承之后仍然保留"伤害类型字符串"这一层可识别标识，两边的诉求都能满足。</p>
 */
public class PhaserDamage extends TGDamageSource {

    /** 伤害类型字符串（死亡信息键的中间段） */
    public static final String TYPE = "tgceaddon.phaser";

    /**
     * @param direct  直接来源（光束弹丸实体）
     * @param shooter 发射者
     */
    public PhaserDamage(Entity direct, Entity shooter) {
        super(TYPE, direct, shooter, DamageType.ENERGY, DeathType.LASER);
        // 相位武器：穿甲拉满、不击退、高气化概率
        this.armorPenetration = 1.0F;
        this.knockbackMultiplier = 0.0F;
        this.goreChance = 0.75F;
    }

    /** 便捷工厂 */
    public static PhaserDamage cause(Entity direct, Entity shooter) {
        return new PhaserDamage(direct, shooter);
    }
}
