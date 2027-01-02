package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * 机炮弹丸（0.79.0 引入，0.89.0 修正命中表现）—— **爆弹外观的高射速弹**。
 *
 * <p>需求：无畏机炮打出来的应该是爆弹（用 {@code bolter_ammo} 模型渲染），
 * 而不是科技枪原版黄色子弹。</p>
 *
 * <h3>0.89.0：命中方块也要有爆炸</h3>
 * <p>0.79.0 时把 {@code onHitEffect} 与 {@code hitBlock} 都覆写成空（担心高射速爆炸），
 * 结果<b>命中实体和命中方块都没有任何特效</b>。用户反馈"只有命中目标才有爆炸，
 * 打普通方块什么都没有"——现在两个回调都交还父类 {@link BoltProjectile}，
 * 命中实体/方块一律起爆（尺寸 1.0 的小爆炸，不破坏地形）。</p>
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

    /**
     * 命中实体：走父类的爆炸（{@link BoltProjectile#onHitEffect}）。
     *
     * <p>父类 {@code BoltProjectile#onHitEffect} 会调用 {@code explode(...)}，
     * 尺寸 1.0、不破坏方块，仅提供爆炸粒子与闪光。</p>
     */
    @Override
    protected void onHitEffect(EntityLivingBase ent, RayTraceResult raytraceResultIn) {
        super.onHitEffect(ent, raytraceResultIn);
    }

    /**
     * 命中方块：走父类的爆炸（{@link BoltProjectile#hitBlock}）。
     *
     * <p>这是 0.89.0 的关键修复点 —— 之前这里只 {@code setDead()}，
     * 所以打墙/打地面完全没有爆炸特效。</p>
     */
    @Override
    protected void hitBlock(RayTraceResult raytraceResultIn) {
        super.hitBlock(raytraceResultIn);
    }
    
    /**
     * 机炮是高射速武器 —— **每一发都挂曳光**（覆盖父类的 1/4 概率）。
     */
    @Override
    protected boolean shouldAttachTracer() {
        return true;
    }

}
