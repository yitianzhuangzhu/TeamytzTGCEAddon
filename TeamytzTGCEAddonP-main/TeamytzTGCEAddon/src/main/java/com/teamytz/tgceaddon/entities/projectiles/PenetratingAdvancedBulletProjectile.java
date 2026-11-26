package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import techguns.entities.projectiles.AdvancedBulletProjectile;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * 会穿过树叶等方块的**高级子弹**（蓝色弹头，0.71.4）。
 *
 * <p>与 {@link PenetratingBulletProjectile} 成对存在：科技枪按实体类分配渲染器，
 * 所以穿透替换必须**分派到与源类型相同的子类**，外观才不会串味：</p>
 * <ul>
 *   <li>源是 {@code GenericProjectile}（黄色普通弹）→ {@link PenetratingBulletProjectile}</li>
 *   <li>源是 {@code AdvancedBulletProjectile}（蓝色高级弹）→ 本类</li>
 * </ul>
 */
public class PenetratingAdvancedBulletProjectile extends AdvancedBulletProjectile {

    public PenetratingAdvancedBulletProjectile(World worldIn) {
        super(worldIn);
    }

    public PenetratingAdvancedBulletProjectile(World world, EntityLivingBase shooter, float damage, float speed,
                                               int TTL, float spread, float dmgDropStart, float dmgDropEnd,
                                               float dmgMin, float penetration, boolean blockdamage,
                                               EnumBulletFirePos firePos) {
        super(world, shooter, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin,
                penetration, blockdamage, firePos);
    }

    @Override
    protected void onHit(RayTraceResult raytraceResultIn) {
        if (!this.world.isRemote && raytraceResultIn != null
                && raytraceResultIn.typeOfHit == RayTraceResult.Type.BLOCK) {
            BlockPos pos = raytraceResultIn.getBlockPos();
            IBlockState state = this.world.getBlockState(pos);
            if (BlockPenetration.isGlass(state)) {
                BlockPenetration.shatterGlass(this.world, pos);
                return;
            }
            if (BlockPenetration.isPenetrable(state)) {
                return;
            }
        }
        super.onHit(raytraceResultIn);
    }
}
