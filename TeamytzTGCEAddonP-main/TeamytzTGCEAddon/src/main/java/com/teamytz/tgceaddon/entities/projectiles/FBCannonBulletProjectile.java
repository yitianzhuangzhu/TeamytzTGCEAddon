package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import techguns.entities.projectiles.AdvancedBulletProjectile;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * FB 战斗机机炮子弹（1.14.4）。
 *
 * <p>复用 Techguns {@link AdvancedBulletProjectile} 的弹道/伤害/渲染；补充：
 * 显式设置 shooter=EntityFB（直接坐标构造不会自带 shooter），并在客户端挂上粗曳光尾迹。</p>
 */
public class FBCannonBulletProjectile extends AdvancedBulletProjectile {

    public FBCannonBulletProjectile(World worldIn) {
        super(worldIn);
    }

    public FBCannonBulletProjectile(World world, EntityLivingBase shooter,
            double x, double y, double z, double dirX, double dirY, double dirZ,
            float damage, float speed, int ttl, float spread,
            float dmgDropStart, float dmgDropEnd, float dmgMin, float penetration,
            boolean blockdamage, EnumBulletFirePos firePos) {
        super(world, shooter, damage, speed, ttl, spread,
                dmgDropStart, dmgDropEnd, dmgMin, penetration, blockdamage, firePos);
        // 1.14.4：用 shooter 构造以保留 shooter=FB / 伤害归属；再覆盖出生点与方向为机炮提前量方向
        this.setPosition(x, y, z);
        this.rotationYaw = (float) Math.toDegrees(Math.atan2(-dirX, dirZ));
        this.rotationPitch = (float) Math.toDegrees(-Math.asin(Math.max(-1.0D, Math.min(1.0D, dirY))));
        this.motionX = dirX * speed;
        this.motionY = dirY * speed;
        this.motionZ = dirZ * speed;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.world.isRemote && !this.isDead) {
            com.teamytz.tgceaddon.client.fx.TracerHelper.attach(
                    this, com.teamytz.tgceaddon.client.fx.TracerHelper.FX_THICK);
        }
    }
}
