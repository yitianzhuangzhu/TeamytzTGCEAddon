package com.teamytz.tgceaddon.entities;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.MoverType;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.util.PlayerVelocityTracker;

/**
 * 热诱弹(红外诱饵)
 *
 * - 温度 1500°C，远高于武装直升机(500°C)/加速玩家(800°C)/科技枪导弹(1200°C)，
 *   红外导弹会优先追踪它，从而被"骗走"脱离玩家
 * - 存在 5 秒(100 tick)后消失
 * - 生成时小幅上冲,随后缓慢下落;落地后停驻直到寿命结束
 * - 1.14.3：白烟尾迹（附着 TGCE_FLARE_SMOKE 粒子系统，白色烟雾贴图）+ 白色亮星头。
 *   不再使用岩浆粒子。
 */
public class EntityFlare extends Entity {

    /** 存在时长(tick):5 秒 */
    public static final int LIFETIME = 100;
    /** 温度(°C):与 TemperatureSystem.ENTITY_FLARE 一致，远高于直升机(500)/导弹(1200)，是红外导弹的首选诱饵 */
    public static final float HEAT = 1500.0f;

    private int lifetime = LIFETIME;
    /** 1.14.3：白烟粒子系统是否已附着（客户端） */
    private boolean smokeFxAttached = false;

    public EntityFlare(World worldIn) {
        super(worldIn);
        this.setSize(0.25F, 0.25F);
        // 1.14.3：强制渲染（不参与视锥/距离剔除）
        this.ignoreFrustumCheck = true;
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        return true;
    }

    @Override
    public boolean isInRangeToRender3d(double x, double y, double z) {
        return true;
    }

    /**
     * 1.13.0：热诱弹继承发射者当前速度矢量（含玩家自研飞行速度/惯性），
     * 再加少量向上抛射与随机散布；不再使用旧版“只有 50% 水平速度”的写法。
     */
    public static EntityFlare deployFrom(World world, EntityLivingBase shooter, double upOffset, double sideOffset) {
        EntityFlare flare = new EntityFlare(world);
        double rightX = -Math.cos(Math.toRadians(shooter.rotationYaw));
        double rightZ = -Math.sin(Math.toRadians(shooter.rotationYaw));
        flare.setPosition(shooter.posX + rightX * sideOffset,
                shooter.posY + 1.0D,
                shooter.posZ + rightZ * sideOffset);
        Vec3d vel;
        if (shooter instanceof EntityPlayer) {
            vel = PlayerVelocityTracker.getVelocity((EntityPlayer) shooter);
        } else {
            vel = new Vec3d(shooter.motionX, shooter.motionY, shooter.motionZ);
        }
        flare.motionX = vel.x + (flare.rand.nextDouble() - 0.5D) * 0.08D;
        flare.motionY = vel.y + upOffset;
        flare.motionZ = vel.z + (flare.rand.nextDouble() - 0.5D) * 0.08D;
        world.spawnEntity(flare);
        return flare;
    }

    @Override
    protected void entityInit() {
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        this.lifetime = compound.getInteger("FlareLifetime");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        compound.setInteger("FlareLifetime", this.lifetime);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();

        this.lifetime--;
        if (this.lifetime <= 0) {
            this.setDead();
            return;
        }

        // 缓慢下落:轻重力 + 终速限制(约正常重力的 1/4)
        this.motionY -= 0.018D;
        if (this.motionY < -0.12D) {
            this.motionY = -0.12D;
        }
        this.motionX *= 0.98D;
        this.motionZ *= 0.98D;
        this.move(MoverType.SELF, this.motionX, this.motionY, this.motionZ);
        if (this.onGround) {
            this.motionX *= 0.6D;
            this.motionZ *= 0.6D;
            this.motionY = 0.0D;
        }

        // 1.14.3：客户端外观 = 白色烟雾拖尾（TGCE_FLARE_SMOKE）+ 白色亮星头
        if (this.world.isRemote) {
            if (!this.smokeFxAttached) {
                this.smokeFxAttached = true;
                try {
                    com.teamytz.tgceaddon.client.fx.TracerHelper.attach(this, "tgce_flare_smoke");
                } catch (Throwable t) {
                    TGCEAddon.getLogger().error("[热诱弹] 白烟粒子附着失败", t);
                }
            }
            // 白色亮星头（对应参考图里烟迹前端的亮点）
            if (this.ticksExisted % 2 == 0) {
                this.world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK,
                        this.posX, this.posY + 0.08D, this.posZ, 0.0D, 0.0D, 0.0D);
            }
        }
    }
}
