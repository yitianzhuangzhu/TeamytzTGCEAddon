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

    /**
     * 0.72.0：**显式补发命中特效**。
     *
     * <p>诊断结论：客户端确实调用了 {@code doImpactEffects}（日志 remote=true），
     * 特效资源 {@code Impact_Bullet*_Blue} 也都存在于 techguns 的 impactfx.txt 中，
     * 但玩家看不到 —— 说明父类走的那条 FX 链路在我们这个替换实体上没有落地。</p>
     *
     * <p>这里在客户端**额外**直接调用 {@code Techguns.proxy.createFX}，
     * 用命中点坐标创建蓝色命中特效，绕开父类链路。若父类链路其实也生效，
     * 最多是特效叠一层（观感可接受），但能保证"看得见"。</p>
     */
    /** 特效日志计数（避免刷屏） */
    private static int fxLogCount = 0;

    @Override
    protected void doImpactEffects(net.minecraft.block.material.Material material,
                                  RayTraceResult raytrace, net.minecraft.block.SoundType soundType) {
        super.doImpactEffects(material, raytrace, soundType);

        if (!this.world.isRemote || raytrace == null || raytrace.hitVec == null) {
            return;
        }
        try {
            net.minecraft.util.math.Vec3d hit = raytrace.hitVec;
            // 按命中面给出烟流方向（与科技枪内部算法一致）
            float dirX = 0.0F;
            float dirY = 0.0F;
            if (raytrace.typeOfHit == RayTraceResult.Type.BLOCK && raytrace.sideHit != null) {
                switch (raytrace.sideHit) {
                    case UP:
                        dirY = -90.0F;
                        break;
                    case DOWN:
                        dirY = 90.0F;
                        break;
                    default:
                        dirX = raytrace.sideHit.getHorizontalAngle();
                        break;
                }
            } else {
                dirY = -this.rotationPitch;
                dirX = -this.rotationYaw;
            }
            techguns.Techguns.proxy.createFX("Impact_BulletDefault_Blue", this.world,
                    hit.x, hit.y, hit.z, 0.0D, 0.0D, 0.0D, dirX, dirY);
            if (fxLogCount < 10) {
                fxLogCount++;
                TGCEAddon.getLogger().info("[穿透][高级][特效] 已显式 createFX @ ({},{},{})",
                        String.format("%.2f", hit.x), String.format("%.2f", hit.y), String.format("%.2f", hit.z));
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[穿透][高级] 显式击中特效失败", t);
        }
    }
}