package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.LaserProjectile;

/**
 * 1.30.0：FB 无人僚机机背激光弹。
 *
 * <p>与科技枪原版 {@link LaserProjectile} 完全一致（构造即射线结算、能量伤害、命中特效、光柱贴图），
 * 仅作为独立子类注册，以便给僚机激光绑定放大版渲染器
 * {@code RenderWingmanLaser}（把科技枪光柱的 laserWidth 从 3 放大到 12 → 约 4 倍粗细），
 * 不影响科技枪原版激光枪/激光炮塔的光柱。</p>
 */
public class WingmanLaserProjectile extends LaserProjectile {

    public WingmanLaserProjectile(World worldIn) {
        super(worldIn);
    }

    public WingmanLaserProjectile(World world, EntityLivingBase shooter, float damage, float speed, int TTL,
                                  float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
                                  float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(world, shooter, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin, penetration,
                blockdamage, firePos);
    }
}
