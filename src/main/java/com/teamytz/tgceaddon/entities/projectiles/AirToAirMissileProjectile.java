package com.teamytz.tgceaddon.entities.projectiles;

import com.teamytz.tgceaddon.util.ProjectileUtil;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import techguns.api.damagesystem.DamageType;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.items.guns.GenericGun;
import techguns.items.guns.IProjectileFactory;

/**
 * 空对空导弹（1.11.0，IR 发射器的 aam 弹药变种）。
 *
 * <p>寻的/制导行为沿用 {@link IRMissileProjectile}（红外热追踪、2°/tick 转向、可拦截导弹），
 * 区别是动力段：初速 = 玩家当前速度矢量，之后 5 秒(100 tick)内沿运动方向叠加
 * 150 m/s（7.5 格/tick）的 delta-v；即相对玩家发射时的速度从 0 线性涨到 +150 m/s，
 * 与玩家发射速度无关。通用动力段由 {@link ProjectileUtil} 执行，空气阻力仍被补偿。</p>
 *
 * <p>1.13.4：过载增强（最大转向 6°/tick，普通 IR 为 2°/tick），并采用比例制导——
 * 瞄准目标速度推算的未来交汇点，而不是一直尾追目标当前位置。</p>
 * <p>1.13.5：AAM 动力段总 Δv +100 → +150 m/s；导引头视场由 30° 锥体扩大到 90° 锥体
 * （半角 45°），以容纳比例制导提前量；并忽略同一射手发射的其它导弹，避免导弹群互相抢目标。</p>
 */
public class AirToAirMissileProjectile extends IRMissileProjectile {

    /** 动力段时长：5 秒 = 100 tick */
    public static final int BOOST_TICKS = 100;
    /** 动力段总 delta-v：150 m/s = 7.5 格/tick（1.13.5：原 100 m/s = 5.0 格/tick） */
    public static final double BOOST_TOTAL_DELTA_V = 7.5D;
    /** 1.13.5：AAM 导引头视场半角（普通 IR 15°；AAM 45° 以容纳比例制导提前量） */
    public static final double AAM_FOV_HALF_ANGLE_DEG = 45.0D;
    /** 1.13.4：AAM 过载增强 —— 最大转向 6°/tick（普通 IR 为 2°/tick） */
    public static final double AAM_MAX_TURN_ANGLE_DEG = 6.0D;

    @Override
    protected double getMaxTurnAngleRad() {
        return Math.toRadians(AAM_MAX_TURN_ANGLE_DEG);
    }

    @Override
    protected double getFovCos() {
        return Math.cos(Math.toRadians(AAM_FOV_HALF_ANGLE_DEG));
    }

    /** 1.13.4：比例制导 —— 朝目标未来交汇点飞，而不是简单尾追当前目标位置 */
    @Override
    protected boolean useProportionalGuidance() {
        return true;
    }

    public AirToAirMissileProjectile(World worldIn) {
        super(worldIn);
    }

    public AirToAirMissileProjectile(World par2World, EntityLivingBase p, float damage, float speed, int TTL,
            float spread, float dmgDropStart, float dmgDropEnd, float dmgMin, float penetration, boolean blockdamage,
            EnumBulletFirePos leftGun, float radius, double gravity, net.minecraft.entity.Entity target, boolean sun) {
        super(par2World, p, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration, blockdamage,
                leftGun, radius, gravity, target, sun);
        configurePoweredSegment();
    }

    public AirToAirMissileProjectile(World par2World, EntityLivingBase p, float damage, float speed, int TTL,
            float spread, float dmgDropStart, float dmgDropEnd, float dmgMin, float penetration, boolean blockdamage,
            EnumBulletFirePos leftGun, float radius, double tx, double ty, double tz) {
        super(par2World, p, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration, blockdamage,
                leftGun, radius, tx, ty, tz);
        configurePoweredSegment();
    }

    private void configurePoweredSegment() {
        if (world != null && !world.isRemote) {
            ProjectileUtil.overrideMissileBoost(this, BOOST_TICKS, BOOST_TOTAL_DELTA_V);
        }
    }

    public static class Factory implements IProjectileFactory<AirToAirMissileProjectile> {

        @Override
        public AirToAirMissileProjectile createProjectile(GenericGun gun, World world, EntityLivingBase p, float damage,
                float speed, int TTL, float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
                float penetration, boolean blockdamage, EnumBulletFirePos firePos, float radius, double gravity) {
            // IR 发射器锁定后手动创建（携带锁定目标），此处不直接调用
            return null;
        }

        @Override
        public DamageType getDamageType() {
            return DamageType.EXPLOSION;
        }
    }
}
