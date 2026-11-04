package com.teamytz.tgceaddon.entities.projectiles;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.entities.projectiles.GenericProjectile;

/**
 * 会穿过树叶等方块的普通子弹（0.36.0）。
 *
 * <p>科技枪的 {@code GenericProjectile} 打到任何方块就停；这个子类在 {@link #onHit} 里先做一次
 * 方块判定：白名单方块（config「弹丸穿透」）直接穿过继续飞，玻璃则击碎后继续飞，
 * 其余情况完全走父类逻辑（伤害/特效/跳弹都不变）。</p>
 *
 * <p>M1 机枪用的就是它（原来直接用科技枪的子弹，见 {@code EntityM1Turret.tryFireMachineGun}）。</p>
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
        // 只由服务端做方块修改；客户端按父类逻辑走（特效）
        if (!this.world.isRemote && raytraceResultIn != null
                && raytraceResultIn.typeOfHit == RayTraceResult.Type.BLOCK) {
            BlockPos pos = raytraceResultIn.getBlockPos();
            IBlockState state = this.world.getBlockState(pos);
            if (BlockPenetration.isGlass(state)) {
                BlockPenetration.shatterGlass(this.world, pos);
                return;             // 玻璃击碎，子弹继续飞
            }
            if (BlockPenetration.isPenetrable(state)) {
                return;             // 白名单方块（树叶等）：直接穿过去
            }
        }
        super.onHit(raytraceResultIn);
    }
}
