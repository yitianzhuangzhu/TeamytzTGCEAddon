package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.LaserProjectile;

/**
 * 会爆炸的激光光束（激光炮塔 Mk.1 专用，0.25.3 新增）。
 *
 * 与科技枪原版激光弹完全相同（贴图/特效/渲染全部沿用科技枪 {@link LaserProjectile}），
 * 唯一区别：**命中方块或实体时，在命中点产生一个小型爆炸**。
 *
 * 爆炸参数：强度 {@link #HIT_EXPLOSION_STRENGTH}，**不破坏方块**（isSmashing=false）、不点火；
 * 伤害与击退由原版爆炸结算，爆炸源传入射手（炮塔）以保证击杀归属正确。
 * 炮塔实体本身是 invulnerable 的，不会被自己的爆炸伤到。
 *
 * ⚠ 实现注意：科技枪激光是"构造即命中"（{@code AbstractBeamProjectile.trace()} 在
 * {@code GenericProjectile} 的构造器里就执行并回调 {@link #onHit}），
 * **因此本方法会在本类字段初始化之前被调用** —— 只允许使用 super 已就绪的状态
 * （{@code world} / {@code shooter} / {@code posX..}）与 static 常量，不要读实例字段。
 */
public class TurretLaserBeamProjectile extends LaserProjectile {

    /** 命中爆炸强度（原版语义：半径约 2×strength 格的小爆炸；不破坏方块） */
    public static final float HIT_EXPLOSION_STRENGTH = 1.5F;

    public TurretLaserBeamProjectile(World worldIn) {
        super(worldIn);
    }

    public TurretLaserBeamProjectile(World world, EntityLivingBase shooter, float damage, float speed, int TTL,
                                     float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
                                     float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(world, shooter, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration,
                blockdamage, firePos);
    }

    @Override
    protected void onHit(RayTraceResult result) {
        // 先走科技枪原逻辑：直击伤害（能量伤害）+ 命中特效
        super.onHit(result);

        if (this.world == null || this.world.isRemote || result == null) {
            return;
        }
        Vec3d hit = result.hitVec != null
                ? result.hitVec
                : new Vec3d(this.posX, this.posY, this.posZ);
        this.world.newExplosion(this.shooter, hit.x, hit.y, hit.z, HIT_EXPLOSION_STRENGTH, false, false);
    }
}
