package com.teamytz.tgceaddon.damagesystem;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;

/**
 * 「相位」（phaser）——**独立伤害类型**（0.49.0）。
 *
 * <p>0.41.0 那一版继承科技枪的 {@code TGDamageSource} 并把底层类型设成 ENERGY，
 * 所以护甲/其它模组看到的仍然是**能量**伤害。现在改成真正的独立类型：</p>
 * <ul>
 *   <li>伤害类型字符串 = {@value #TYPE}（{@code tgceaddon.phaser}），
 *       死亡信息走 {@code death.attack.tgceaddon.phaser[.player]}，
 *       与火焰/爆炸/能量/弹道等全部区分开</li>
 *   <li>不再继承 {@code TGDamageSource} → 科技枪的护甲减伤**不适用**于相位伤害，
 *       这正是"相位穿透常规护甲"的设定；未来的相位抗性由本模组自己接管</li>
 *   <li>保留击杀归属（玩家击杀算玩家的），并穿透护甲、不吃魔法减伤</li>
 *   <li>对外提供 {@link #isPhaser(DamageSource)} 与 {@link #getTypeId()}，
 *       后续新机制（相位护盾/相位免疫/相位抗性）统一从这里判断</li>
 * </ul>
 */
public class PhaserDamage extends EntityDamageSourceIndirect {

    /** 伤害类型标识（唯一 ID，也是死亡信息的中间段） */
    public static final String TYPE = "tgceaddon.phaser";

    /**
     * @param direct  直接来源（光束/弹丸实体，可为 null）
     * @param shooter 实际来源（开枪的人/生物，可为 null）
     */
    public PhaserDamage(Entity direct, Entity shooter) {
        super(TYPE, direct, shooter);
        // 相位伤害穿透普通护甲（"分解"而不是"打击"）
        this.setDamageBypassesArmor();
        // 也不吃抗性提升药水那类魔法减伤
        this.setMagicDamage();
    }

    /** 便捷工厂 */
    public static PhaserDamage cause(Entity direct, Entity shooter) {
        return new PhaserDamage(direct, shooter);
    }

    /** 判定某次伤害是否属于相位类型（后续新机制统一用这个判断） */
    public static boolean isPhaser(DamageSource source) {
        return source != null && TYPE.equals(source.getDamageType());
    }

    /** 伤害类型 ID（未来做抗性表/免疫表时作为键） */
    public static String getTypeId() {
        return TYPE;
    }

    static {
        TGCEAddon.getLogger().info("[相位] 独立伤害类型已注册：{}（穿甲、不吃魔法减伤，与能量/弹道等完全区分）", TYPE);
    }
}
