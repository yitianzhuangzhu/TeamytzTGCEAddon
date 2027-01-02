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

    /** 曳光是否已挂载（0.94.0） */
    private boolean tracerAttached = false;

    /**
     * 是否使用**粗版**曳光与飞行光源。
     *
     * <p>科技枪普通子弹：细版曳光、无光源（false）；M1 机枪弹药：粗版 + 光源（true）。</p>
     *
     * <p>不直接用字段而用可覆写方法：客户端实体走空构造反射创建、不执行服务端 shooter 构造，
     * 字段无法跨端保持；而 techguns 的 {@code GenericProjectile} 以 srg 名实现 {@code entityInit}，
     * 编译期无法 {@code super.entityInit()} 注册 DataParameter。用子类覆写最稳。</p>
     */
    protected boolean thickTracer() {
        return false;
    }

    /**
     * 客户端曳光：科技枪子弹用细版、M1 弹药用粗版（粗版才带飞行光源）。
     */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!this.world.isRemote || this.isDead) {
            return;
        }
        boolean thick = this.thickTracer();
        if (!this.tracerAttached) {
            this.tracerAttached = true;
            com.teamytz.tgceaddon.client.fx.TracerHelper.attach(this,
                    thick ? com.teamytz.tgceaddon.client.fx.TracerHelper.FX_THICK
                          : com.teamytz.tgceaddon.client.fx.TracerHelper.FX_NORMAL);
        }
        if (thick && (this.ticksExisted & 1) == 0) {
            com.teamytz.tgceaddon.client.fx.TracerHelper.light(this.world, this.posX, this.posY, this.posZ);
        }
    }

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
                // 0.94.2：玻璃击碎**遵循科技枪安全模式** —— 安全模式开启时不破坏方块，
                // 但子弹仍然穿过去（与穿透白名单同行为），避免安全模式下被玻璃挡死。
                if (!this.world.isRemote && glass && BlockPenetration.canBreakBlocks(this.shooter)) {
                    BlockPenetration.shatterGlass(this.world, pos);
                }
                return;
            }
        }
        super.onHit(raytraceResultIn);
    }
}