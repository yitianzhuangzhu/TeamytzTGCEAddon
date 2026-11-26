package com.teamytz.tgceaddon.entities.projectiles;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import techguns.entities.projectiles.AdvancedBulletProjectile;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * 会穿过树叶等方块的**高级子弹**（蓝色弹头，0.71.4 / 0.71.6 补齐击中特效）。
 *
 * <p>与 {@link PenetratingBulletProjectile} 成对存在，按源类型分派以保持外观：
 * 源是 {@code AdvancedBulletProjectile}（蓝色高级弹）→ 本类。</p>
 *
 * <h3>0.71.6：穿透时也播击中特效</h3>
 * <p>旧实现遇到玻璃/白名单方块直接 {@code return}，跳过了父类 {@code onHit} ——
 * 也就跳过了 {@link AdvancedBulletProjectile#doImpactEffects}（火花/声音）。
 * 现在手动补一次特效，保证"穿透"与"视觉效果"并存。</p>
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

    /** onHit 诊断（只打印前若干条，定位"蓝色弹无击中特效"） */
    private static int hitLogCount = 0;

    @Override
    protected void onHit(RayTraceResult raytraceResultIn) {
        boolean remote = this.world.isRemote;
        if (hitLogCount < 10) {
            hitLogCount++;
            String type = raytraceResultIn == null ? "null" : raytraceResultIn.typeOfHit.name();
            String block = "?";
            String soundType = "?";
            if (raytraceResultIn != null && raytraceResultIn.typeOfHit == RayTraceResult.Type.BLOCK) {
                BlockPos p0 = raytraceResultIn.getBlockPos();
                IBlockState s0 = this.world.getBlockState(p0);
                block = String.valueOf(s0.getBlock().getRegistryName());
                soundType = String.valueOf(s0.getBlock().getSoundType(s0, this.world, p0, this));
            }
            TGCEAddon.getLogger().info("[穿透][高级] onHit remote={} type={} block={} soundType={}",
                    remote, type, block, soundType);
        }
        if (raytraceResultIn != null && raytraceResultIn.typeOfHit == RayTraceResult.Type.BLOCK) {
            BlockPos pos = raytraceResultIn.getBlockPos();
            IBlockState state = this.world.getBlockState(pos);
            boolean glass = BlockPenetration.isGlass(state);
            boolean soft = BlockPenetration.isPenetrable(state);
            if (glass || soft) {
                // 先做穿透/击碎（仅服务端），再补一次击中特效，最后跳过父类（父类会让子弹停下）
                if (!this.world.isRemote) {
                    if (glass) {
                        BlockPenetration.shatterGlass(this.world, pos);
                    }
                }
                try {
                    this.doImpactEffects(state.getMaterial(), raytraceResultIn, state.getBlock().getSoundType(
                            state, this.world, pos, this));
                } catch (Throwable t) {
                    TGCEAddon.getLogger().debug("[穿透] 高级子弹穿透特效失败", t);
                }
                return;
            }
        }
        super.onHit(raytraceResultIn);
    }

    /** 诊断：确认特效方法是否真的被父类调用（只打印前 10 条） */
    private static int fxLogCount = 0;

    @Override
    protected void doImpactEffects(net.minecraft.block.material.Material material,
                                  RayTraceResult raytrace, net.minecraft.block.SoundType soundType) {
        if (fxLogCount < 10) {
            fxLogCount++;
            TGCEAddon.getLogger().info("[穿透][高级][特效] doImpactEffects remote={} material={} sound={}",
                    this.world.isRemote, material, soundType);
        }
        super.doImpactEffects(material, raytrace, soundType);
    }
}