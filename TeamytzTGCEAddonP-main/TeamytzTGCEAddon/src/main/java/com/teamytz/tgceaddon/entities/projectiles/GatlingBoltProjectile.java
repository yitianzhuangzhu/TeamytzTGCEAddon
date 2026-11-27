package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * 机炮弹丸（0.79.0）—— **爆弹外观的高射速弹**。
 *
 * <p>需求：无畏机炮打出来的应该是爆弹（用 {@code bolter_ammo} 模型渲染），
 * 而不是科技枪原版黄色子弹。</p>
 *
 * <p>但它不能像 {@link BoltProjectile} 那样命中就爆炸 —— 机炮 2 tick/发，
 * 每发都爆会把机甲自己炸飞。所以这里继承 {@code BoltProjectile} 复用
 * 渲染器与弹道，只把两个爆炸回调覆写成空：</p>
 * <ul>
 *   <li>{@link #onHitEffect} —— 命中实体时不再起爆（伤害由父类 {@code onHit} 正常结算）</li>
 *   <li>{@link #hitBlock} —— 命中方块时不再起爆</li>
 * </ul>
 */
public class GatlingBoltProjectile extends BoltProjectile {

    public GatlingBoltProjectile(World worldIn) {
        super(worldIn);
    }

    public GatlingBoltProjectile(World world, EntityLivingBase shooter, float damage, float speed, int TTL,
                                 float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
                                 float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(world, shooter, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin,
                penetration, blockdamage, firePos);
    }

    /** 命中实体：不爆炸（伤害已由父类 onHit 结算） */
    @Override
    protected void onHitEffect(EntityLivingBase ent, RayTraceResult raytraceResultIn) {
        // 故意留空：机炮弹不爆炸
    }

    /** 命中方块：不爆炸 */
    @Override
    protected void hitBlock(RayTraceResult raytraceResultIn) {
        if (!this.world.isRemote) {
            this.setDead();
        }
    }
}
