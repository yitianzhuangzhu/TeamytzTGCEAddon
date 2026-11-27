package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.projectiles.GatlingBoltProjectile;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import techguns.TGSounds;
import techguns.entities.projectiles.EnumBulletFirePos;

/**
 * 无畏机甲武器模块（v2，M4 —— 左侧转管机炮）。
 *
 * <h3>实现完全照抄项目内已验证的 {@code EntityM1Turret#tryFireMachineGun}</h3>
 * <p>科技枪的 {@code GenericProjectile(World, shooter, ...)} 用<b>射手的
 * {@code rotationYaw}/{@code rotationPitch}</b> 计算弹道方向，所以正确做法是：</p>
 * <ol>
 *   <li>用枪口世界坐标 + 目标点算出 {@code {yaw, pitch}}（局部变量，不用实体朝向）</li>
 *   <li>临时把这两个值写到实体的 {@code rotationYaw}/{@code rotationPitch}</li>
 *   <li>构造弹丸（此刻弹道方向已定）</li>
 *   <li>立刻恢复实体朝向（不能污染下半身朝向）</li>
 *   <li>{@code setPosition(枪口)} + {@code spawnEntity}</li>
 * </ol>
 *
 * <h3>瞄准门控</h3>
 * <p>上半身未对准目标时不射 —— 否则会出现"弹道从侧面飞出去"的观感。
 * 门控用 {@code aimYaw}/{@code aimPitch}（渲染也在用同一对值），所以"看起来对准了"就一定会射。</p>
 */
public class PartnerWeapons {

    private final EntityDreadnoughtPartner entity;

    /** 机炮射击间隔计数 */
    private int gatlingCooldown;

    public PartnerWeapons(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    /** 每 tick（服务端） */
    public void tick(EntityLivingBase target) {
        if (this.entity.world.isRemote) {
            return;
        }
        if (target == null || !target.isEntityAlive()) {
            this.gatlingCooldown = 0;
            return;
        }
        if (this.gatlingCooldown > 0) {
            this.gatlingCooldown--;
            return;
        }
        this.tryFireGatling(target);
    }

    /** @return true = 打出了一发 */
    private boolean tryFireGatling(EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;

        // 枪口世界坐标：与渲染使用同一套变换（DreadnoughtRig.muzzleWorld）
        Vec3d muzzle = DreadnoughtRig.muzzleWorld(e,
                DreadnoughtRig.MUZZLE_GUN, DreadnoughtRig.PIVOT_MINIGUN, e.aimYaw, e.aimPitch);

        // 目标瞄准点：身体中段（与瞄准计算一致）
        Vec3d aim = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);

        double dx = aim.x - muzzle.x;
        double dy = aim.y - muzzle.y;
        double dz = aim.z - muzzle.z;
        double horiz = MathHelper.sqrt(dx * dx + dz * dz);
        float wantYaw = (float) (MathHelper.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
        // MC 约定：rotationPitch 负值 = 向上
        float wantPitch = (float) (-(MathHelper.atan2(dy, Math.max(horiz, 0.01D)) * 180.0D / Math.PI));

        // 瞄准门控：上半身还没转到目标方向就不射
        float aimPitchMc = -e.aimPitch;   // 我们的 aimPitch 正=抬，转成 MC 的负=上
        float dyaw = MathHelper.wrapDegrees(e.aimYaw - wantYaw);
        float dpitch = aimPitchMc - wantPitch;
        if (Math.abs(dyaw) > DreadnoughtRig.AIM_YAW_TOL || Math.abs(dpitch) > DreadnoughtRig.AIM_PITCH_TOL) {
            return false;
        }

        // 用射手的 rotationYaw/Pitch 决定弹道方向 → 临时设置、立刻恢复
        // 0.78.1：**必须改 rotationYawHead，不是 rotationYaw**。
        // 反编译 techguns GenericProjectile 确认：它的 initProjectile 读的是
        // EntityLivingBase.field_70759_as（= rotationYawHead，头部朝向），
        // 而不是 field_70177_z（rotationYaw）。改错字段 → 弹丸用旧朝向飞出去，
        // 表现为"枪口朝目标、子弹飞向别处"。项目里 M1 机枪也是改 rotationYawHead。
        float keepYawHead = e.rotationYawHead;
        float keepPitch = e.rotationPitch;
        GatlingBoltProjectile bullet;
        try {
            e.rotationYawHead = wantYaw;
            e.rotationPitch = wantPitch;
            bullet = new GatlingBoltProjectile(e.world, e,
                    DreadnoughtRig.GATLING_DAMAGE, DreadnoughtRig.GATLING_SPEED, DreadnoughtRig.GATLING_TTL,
                    DreadnoughtRig.GATLING_SPREAD, 0.0F, 0.0F, 0.0F, 0.5F, false, EnumBulletFirePos.CENTER);
        } finally {
            e.rotationYawHead = keepYawHead;
            e.rotationPitch = keepPitch;
        }

        // 0.80.0 调试：在枪口位置生成一小簇火粒子，用来目视确认"服务器计算的枪口"
        // 是否正好在机枪枪管上（粒子在枪管上=计算正确，在别处=坐标或骨骼有问题）
        if (DreadnoughtRig.DEBUG_AIM) {
            for (int i = 0; i < 4; i++) {
                e.world.spawnParticle(net.minecraft.util.EnumParticleTypes.FLAME,
                        muzzle.x, muzzle.y, muzzle.z,
                        (e.world.rand.nextDouble() - 0.5D) * 0.05D,
                        (e.world.rand.nextDouble() - 0.5D) * 0.05D,
                        (e.world.rand.nextDouble() - 0.5D) * 0.05D);
            }
        }
        bullet.setPosition(muzzle.x, muzzle.y, muzzle.z);
        e.world.spawnEntity(bullet);

        e.world.playSound(null, muzzle.x, muzzle.y, muzzle.z,
                TGSounds.LMG_FIRE, SoundCategory.HOSTILE, 1.6F, 1.0F + e.world.rand.nextFloat() * 0.1F);

        this.gatlingCooldown = DreadnoughtRig.GATLING_INTERVAL;
        if (DreadnoughtRig.DEBUG_AIM && e.ticksExisted % 20 == 0) {
            // 诊断：把枪口换算到**机体坐标系**，x>0 表示机体右侧，可直接对照模型判断左右手
            double mdx = muzzle.x - e.posX;
            double mdz = muzzle.z - e.posZ;
            double rad = Math.toRadians(e.rotationYaw);
            double bodyRight = mdx * Math.cos(rad) + mdz * Math.sin(rad);
            double bodyFwd = -mdx * Math.sin(rad) + mdz * Math.cos(rad);
            TGCEAddon.getLogger().info("[机甲][机炮] 开火 目标={} 机体=({},{},{}) 机体yaw={} 枪口相对=(右{} 前{} 高{}) yaw={} pitch={}",
                    target.getName(),
                    String.format("%.2f", e.posX), String.format("%.2f", e.posY), String.format("%.2f", e.posZ),
                    String.format("%.1f", e.rotationYaw),
                    String.format("%.2f", bodyRight), String.format("%.2f", bodyFwd),
                    String.format("%.2f", muzzle.y - e.posY),
                    String.format("%.1f", wantYaw), String.format("%.1f", wantPitch));
        }
        return true;
    }
}