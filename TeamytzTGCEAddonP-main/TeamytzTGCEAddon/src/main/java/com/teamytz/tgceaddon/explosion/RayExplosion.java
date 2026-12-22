package com.teamytz.tgceaddon.explosion;

import java.util.List;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;

import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * 自研爆炸体系（docs/19）：{@link Explosion} 的自定义子类。
 *
 * <p>覆盖 {@link #doExplosionA()}：</p>
 * <ul>
 *   <li><b>方块破坏列表</b>（开关 {@code includeBlocks}，安全模式关闭时传 false）：用
 *       {@link RayBlastCalculator}（自研球面射线 + 方块成本预算）算出要破坏的方块，写入
 *       {@code getAffectedBlockPositions()}，<b>不再</b>使用原版的 16³ 立方体表面采样；</li>
 *   <li><b>实体伤害/击退</b>：与原版 {@code Explosion.doExplosionA} 公式逐行等价（distance、getBlockDensity、
 *       {@code DamageSource.causeExplosionDamage(this)}、{@code EnchantmentProtection.getBlastDamageReduction}、
 *       玩家击退表），随后触发 {@code ForgeEventFactory.onExplosionDetonate}（保护类 mod 可裁剪方块列表）；</li>
 *   <li>不调用原版 {@code doExplosionB}，方块破坏仍由 {@code NukeDetonation.breakBlocks} 逐块
 *       {@code onBlockExploded}（保留掉落/粒子策略）。</li>
 * </ul>
 *
 * <p>开关关闭时 {@code NukeDetonation} 直接构造原版 {@link Explosion} 走原版方块计算（威力/行为完全回退）。</p>
 */
public class RayExplosion extends Explosion {

    private final World world;
    private final double cx;
    private final double cy;
    private final double cz;
    private final float explosionSize;
    private final Entity exploder;
    private final boolean includeBlocks;
    private final float rayEnergy;
    private final double rayRadius;
    private final float rayDensity;

    private RayBlastCalculator.Result rayResult;

    public RayExplosion(World world, Entity exploder, double x, double y, double z, float size,
                        boolean includeBlocks, float rayEnergy, double rayRadius, float rayDensity) {
        super(world, exploder, x, y, z, size, false, true);
        this.world = world;
        this.cx = x;
        this.cy = y;
        this.cz = z;
        this.explosionSize = size;
        this.exploder = exploder;
        this.includeBlocks = includeBlocks;
        this.rayEnergy = rayEnergy;
        this.rayRadius = rayRadius;
        this.rayDensity = rayDensity;
    }

    /** 最近一次 {@link #doExplosionA()} 的射线计算结果（调试用；未执行射线计算时为 null） */
    public RayBlastCalculator.Result getRayResult() {
        return rayResult;
    }

    @Override
    public void doExplosionA() {
        // ===== 1) 方块破坏列表：自研射线爆炸 =====
        if (includeBlocks) {
            BlockCostTable costTable = new BlockCostTable(world, exploder, this);
            RayBlastCalculator.Result result = RayBlastCalculator.compute(world, cx, cy, cz,
                    rayEnergy, rayRadius, rayDensity, costTable);
            this.rayResult = result;
            List<BlockPos> affected = getAffectedBlockPositions();
            affected.clear();
            affected.addAll(result.destroyed);
            if (ConfigHandler.nukeDebug) {
                TGCEAddon.getLogger().info("[核弹][射线爆炸] rays={} visits={} destroyed={} time={}ms (E={}, R={}, density={})",
                        result.rayCount, result.blockVisits, result.destroyed.size(),
                        String.format("%.2f", result.elapsedNanos / 1000000.0D),
                        rayEnergy, rayRadius, rayDensity);
            }
        }

        // ===== 2) 实体伤害/击退：与原版 Explosion.doExplosionA 等价 =====
        float f3 = this.explosionSize * 2.0F;
        int i = MathHelper.floor(this.cx - (double) f3 - 1.0D);
        int j = MathHelper.floor(this.cx + (double) f3 + 1.0D);
        int k = MathHelper.floor(this.cy - (double) f3 - 1.0D);
        int l = MathHelper.floor(this.cy + (double) f3 + 1.0D);
        int i1 = MathHelper.floor(this.cz - (double) f3 - 1.0D);
        int j1 = MathHelper.floor(this.cz + (double) f3 + 1.0D);
        List<Entity> list = this.world.getEntitiesWithinAABBExcludingEntity(this.exploder,
                new AxisAlignedBB((double) i, (double) k, (double) i1, (double) j, (double) l, (double) j1));
        ForgeEventFactory.onExplosionDetonate(this.world, this, list, (double) f3);
        Vec3d vec3d = new Vec3d(this.cx, this.cy, this.cz);

        for (int k1 = 0; k1 < list.size(); ++k1) {
            Entity entity = list.get(k1);
            if (!entity.isImmuneToExplosions()) {
                double d12 = entity.getDistance(this.cx, this.cy, this.cz) / (double) f3;
                if (d12 <= 1.0D) {
                    double d5 = entity.posX - this.cx;
                    double d7 = entity.posY + (double) entity.getEyeHeight() - this.cy;
                    double d10 = entity.posZ - this.cz;
                    double d13 = (double) MathHelper.sqrt(d5 * d5 + d7 * d7 + d10 * d10);
                    if (d13 != 0.0D) {
                        d5 = d5 / d13;
                        d7 = d7 / d13;
                        d10 = d10 / d13;
                        double d14 = (double) this.world.getBlockDensity(vec3d, entity.getEntityBoundingBox());
                        double d11 = (1.0D - d12) * d14;
                        entity.attackEntityFrom(DamageSource.causeExplosionDamage(this),
                                (float) ((int) ((d11 * d11 + d11) / 2.0D * 7.0D * (double) f3 + 1.0D)));
                        double d15 = d11;
                        if (entity instanceof EntityLivingBase) {
                            d15 = EnchantmentProtection.getBlastDamageReduction((EntityLivingBase) entity, d11);
                        }
                        entity.motionX += d5 * d15;
                        entity.motionY += d7 * d15;
                        entity.motionZ += d10 * d15;
                        if (entity instanceof EntityPlayer) {
                            EntityPlayer player = (EntityPlayer) entity;
                            if (!player.isSpectator() && (!player.isCreative() || !player.capabilities.isFlying)) {
                                getPlayerKnockbackMap().put(player, new Vec3d(d5 * d11, d7 * d11, d10 * d11));
                            }
                        }
                    }
                }
            }
        }
    }
}
