package com.teamytz.tgceaddon.util;

import com.teamytz.tgceaddon.entities.projectiles.OverloadGuidedMissileProjectile;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.Vec3d;
import techguns.entities.projectiles.GenericProjectile;
import techguns.entities.projectiles.RocketProjectile;

import java.util.WeakHashMap;

/**
 * 玩家投射物速度继承 / 导弹动力段加速（1.10.0）。
 *
 * <p>玩家在飞行中发射投射物时，弹体初速必须带上玩家当前速度矢量：</p>
 * <ul>
 *   <li><b>子弹/炮弹等普通投射物</b>：初速 = 原本的枪口速度矢量 + 玩家当前速度矢量（完整 3D 向量叠加）；</li>
 *   <li><b>导弹/火箭</b>：初速 = 玩家当前速度矢量（不再额外加“枪口初速”）；
 *       随后由导弹动力端加速：Overload 保留自己的 BOOST_ACCELERATION，其余导弹在
 *       {@link #MISSILE_BOOST_TICKS} tick 内把原 speed 参数的 delta-v 逐步加到速度上
 *       （即最终速度 ≈ 玩家速度 + 导弹动力段加速）。</li>
 * </ul>
 *
 * <p>实现挂点：`MixinGenericProjectileVelocity` 在 techguns {@code GenericProjectile} 的
 * 玩家构造函数 RETURN 调用 {@link #onPlayerProjectileCreated}，并在其 onUpdate HEAD 调用
 * {@link #tickMissileBoost}。这样所有玩家发射的科技枪/本模组/其它基于 GenericProjectile 的
 * 投射物都统一生效，而炮塔/随从等非玩家射手保持不变。</p>
 */
public final class ProjectileUtil {

    /** 通用导弹动力段时长（tick）；1 秒内把原 speed 参数逐步加到速度上 */
    public static final int MISSILE_BOOST_TICKS = 20;
    /** 玩家速度近似为零时，导弹用于确定发动机方向的极小种子速度（格/tick） */
    private static final double MIN_SEED_SPEED = 0.01D;

    private static final WeakHashMap<GenericProjectile, MissileBoost> MISSILE_BOOSTS = new WeakHashMap<>();

    private ProjectileUtil() {
    }

    private static final class MissileBoost {
        final double baseSpeed;
        final int totalTicks;
        int ticksLeft;

        MissileBoost(double baseSpeed, int totalTicks) {
            this.baseSpeed = baseSpeed;
            this.totalTicks = Math.max(1, totalTicks);
            this.ticksLeft = this.totalTicks;
        }
    }

    /**
     * 玩家投射物构造完成（GenericProjectile 构造器 RETURN）时调用。
     * 只处理服务端（客户端实体由服务端 spawn 数据同步）。
     */
    public static void onPlayerProjectileCreated(GenericProjectile projectile, EntityLivingBase shooter) {
        if (projectile == null || projectile.world == null || projectile.world.isRemote) {
            return;
        }
        if (!(shooter instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) shooter;
        Vec3d playerVel = PlayerVelocityTracker.getVelocity(player);

        if (projectile instanceof RocketProjectile) {
            // 导弹/火箭：初速 = 玩家当前速度矢量（不含枪口速度）
            if (playerVel.lengthVector() < MIN_SEED_SPEED) {
                // 静止时导弹初速为 0 会导致制导/镜头无法判断方向，这里给一个极小的瞄准方向种子；
                // 真正的速度由后续动力段加速建立。
                Vec3d aim = projectile.getLookVec();
                if (aim.lengthVector() < 1.0E-4D) {
                    aim = new Vec3d(0.0D, 0.0D, 1.0D);
                }
                aim = aim.normalize();
                projectile.motionX = aim.x * MIN_SEED_SPEED;
                projectile.motionY = aim.y * MIN_SEED_SPEED;
                projectile.motionZ = aim.z * MIN_SEED_SPEED;
            } else {
                projectile.motionX = playerVel.x;
                projectile.motionY = playerVel.y;
                projectile.motionZ = playerVel.z;
            }
            // Overload 自带 BOOST_ACCELERATION 动力段；其它导弹使用通用动力段
            if (!(projectile instanceof OverloadGuidedMissileProjectile)) {
                MISSILE_BOOSTS.put(projectile, new MissileBoost(projectile.speed, MISSILE_BOOST_TICKS));
            }
        } else {
            // 子弹/炮弹等：完整 3D 叠加玩家当前速度矢量
            projectile.motionX += playerVel.x;
            projectile.motionY += playerVel.y;
            projectile.motionZ += playerVel.z;
        }
    }

    /**
     * 导弹通用动力段：每 tick 沿当前运动方向加速，直到把原 speed 参数的 delta-v 加完。
     * 在 GenericProjectile.onUpdate HEAD 调用（服务器侧）。
     */
    public static void tickMissileBoost(GenericProjectile projectile) {
        if (projectile == null || projectile.world == null || projectile.world.isRemote) {
            return;
        }
        MissileBoost boost = MISSILE_BOOSTS.get(projectile);
        if (boost == null) {
            return;
        }
        if (projectile.isDead || boost.ticksLeft <= 0) {
            MISSILE_BOOSTS.remove(projectile);
            return;
        }
        double accel = boost.baseSpeed / (double) boost.totalTicks;
        double speed = Math.sqrt(projectile.motionX * projectile.motionX
                + projectile.motionY * projectile.motionY
                + projectile.motionZ * projectile.motionZ);
        if (speed > 1.0E-4D) {
            double factor = (speed + accel) / speed;
            projectile.motionX *= factor;
            projectile.motionY *= factor;
            projectile.motionZ *= factor;
        } else {
            Vec3d dir = projectile.getLookVec();
            if (dir.lengthVector() < 1.0E-4D) {
                dir = new Vec3d(0.0D, 0.0D, 1.0D);
            }
            dir = dir.normalize();
            projectile.motionX = dir.x * accel;
            projectile.motionY = dir.y * accel;
            projectile.motionZ = dir.z * accel;
        }
        boost.ticksLeft--;
        if (boost.ticksLeft <= 0) {
            MISSILE_BOOSTS.remove(projectile);
        }
    }
}
