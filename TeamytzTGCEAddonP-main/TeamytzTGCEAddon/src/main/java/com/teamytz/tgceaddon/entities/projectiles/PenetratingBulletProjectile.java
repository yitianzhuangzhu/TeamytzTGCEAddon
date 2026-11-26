package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.GenericProjectile;

/**
 * 会穿过树叶等方块的**普通子弹**（黄色弹头，0.36.0 / 0.71.4 修正）。
 *
 * <p>必须继承 <b>{@code GenericProjectile}</b>（不是 AdvancedBulletProjectile）：
 * 科技枪按实体类分配渲染器 —— 普通子弹用 {@code RenderGenericProjectile}（黄色），
 * 高级子弹才用 {@code RenderAdvancedBulletProjectile}（蓝色）。
 * 如果让普通子弹继承高级子弹，外观就会变成蓝色的高级弹。</p>
 *
 * <p>除了穿透判定，其余（伤害/特效/弹道）完全走父类。</p>
 */
public class PenetratingBulletProjectile extends GenericProjectile {

    public PenetratingBulletProjectile(World worldIn) {
        super(worldIn);
    }

    public PenetratingBulletProjectile(World worldIn, double posX, double posY, double posZ,
                                       float yaw, float pitch, float damage, float speed, int TTL,
                                       float spread, float dmgDropStart, float dmgDropEnd, float dmgMin,
                                       float penetration, boolean blockdamage, EnumBulletFirePos firePos) {
        super(worldIn, posX, posY, posZ, yaw, pitch, damage, speed, TTL, spread,
                dmgDropStart, dmgDropEnd, dmgMin, penetration, blockdamage, firePos);
    }

    public PenetratingBulletProjectile(World world, EntityLivingBase shooter, float damage, float speed,
                                       int TTL, float spread, float dmgDropStart, float dmgDropEnd,
                                       float dmgMin, float penetration, boolean blockdamage,
                                       EnumBulletFirePos firePos) {
        super(world, shooter, damage, speed, TTL, spread, dmgDropStart, dmgDropEnd, dmgMin,
                penetration, blockdamage, firePos);
    }

    @Override
    protected void onHit(RayTraceResult raytraceResultIn) {
        // 0.72.1：**客户端也要判断**。旧版只在服务端 return，客户端仍走父类
        // → 子弹穿过树叶时树叶表面会冒命中特效（观感错误）。
        if (raytraceResultIn != null && raytraceResultIn.typeOfHit == RayTraceResult.Type.BLOCK) {
            BlockPos pos = raytraceResultIn.getBlockPos();
            IBlockState state = this.world.getBlockState(pos);
            boolean glass = BlockPenetration.isGlass(state);
            boolean soft = BlockPenetration.isPenetrable(state);
            if (glass || soft) {
                // 玻璃由服务端击碎（原版破坏粒子即效果），其余什么都不做 → 两端都不播命中特效
                if (!this.world.isRemote && glass) {
                    BlockPenetration.shatterGlass(this.world, pos);
                }
                return;
            }
        }
        super.onHit(raytraceResultIn);
    }
}
