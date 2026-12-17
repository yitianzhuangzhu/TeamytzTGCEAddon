package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * FB 战斗机发射的空对空雷达弹（1.14.0）。
 *
 * <p>复用 {@link RolandMissileProjectile}（半主动雷达制导、近炸、RWR MSL、速度矢量 39/notch 脱锁失导），
 * 仅作为 FB 的专用弹种：发射后由 FB 的雷达锁定保持制导，目标 39 脱锁后惯性飞行；
 * RWR 通过 {@code instanceof RolandMissileProjectile} 识别它为 MSL。</p>
 */
public class A2ARadarMissileProjectile extends RolandMissileProjectile {

    public A2ARadarMissileProjectile(World worldIn) {
        super(worldIn);
    }

    /**
     * @param shooter  发射者（EntityFB）
     * @param targetId 目标实体 ID
     * @param guided   发射瞬间是否满足引导（雷达锁定+LOS）
     */
    public A2ARadarMissileProjectile(World world, EntityLivingBase shooter, int targetId, boolean guided) {
        super(world, shooter, 60.0F, 5.0F, 800, 0.05F, 150, 300, 40.0F, 0.25F, false,
                EnumBulletFirePos.CENTER, 4.0F, 0.0D, targetId, guided,
                60.0F, 30.0F, 6.0F, 12.0F, false);
    }
}
