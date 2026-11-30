package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * M1 机枪专用弹药（0.94.0）。
 *
 * <p>与科技枪普通子弹共享 {@link PenetratingBulletProjectile} 的全部弹道行为（可穿树叶），
 * 唯一区别是使用**粗版曳光**并额外生成飞行光源 —— 因为 M1 是固定炮塔、玩家在远处观察，
 * 需要比手持枪械更醒目的弹道指示。</p>
 *
 * <p>为什么单独建类而不是加同步字段：客户端实体由实体注册表走空构造反射创建，
 * 不执行服务端的 shooter 构造，构造期字段无法跨端保持；而 techguns 的
 * {@code GenericProjectile} 以 srg 名实现 {@code entityInit}，编译期无法注册
 * DataParameter。用子类覆写 {@link #thickTracer()} 是双端都确定的做法。</p>
 */
public class M1BulletProjectile extends PenetratingBulletProjectile {

    public M1BulletProjectile(World worldIn) {
        super(worldIn);
    }

    public M1BulletProjectile(World world, EntityLivingBase shooter, float damage, float speed, int TTL,
                              float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
                              float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(world, shooter, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin,
                penetration, blockdamage, firePos);
    }

    /** M1 弹药：粗版曳光 + 飞行光源 */
    @Override
    protected boolean thickTracer() {
        return true;
    }
}
