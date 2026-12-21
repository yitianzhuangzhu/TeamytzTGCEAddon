package com.teamytz.tgceaddon.util;

import com.teamytz.tgceaddon.entities.projectiles.OverloadGuidedMissileProjectile;
import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightPhase;
import com.teamytz.tgceaddon.flight.FlightState;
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
 * <p><b>1.21.0 限制</b>（用户要求）：速度继承设计<b>只在玩家处于飞行状态时生效</b>
 * （{@link #isPlayerFlying}：自定义飞行 CUSTOM_POWERED/CUSTOM_GLIDE、喷气上升 JETPACK_ASCENT、
 * 潜行滑翔 gliding、原版鞘翅飞行、创造飞行）。地面走路/跑跳/站立发射时不再叠加玩家速度、
 * 也不登记导弹动力段，恢复科技枪原版弹道（避免跳起/移动时导弹初速偏向移动方向造成偏移）。</p>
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
    private static final double MIN_SEED_SPEED = 0.05D;
    /** 玩家速度低于此值时，导弹初速方向改用准星/锁定时方向，避免速度追踪残留方向导致乱飞 */
    private static final double LOW_SPEED_AIM_THRESHOLD = 0.35D;
    /** 科技枪 GenericProjectile 每 tick 的空气阻力系数（onUpdate 末尾 *=0.99） */
    private static final double GENERIC_AIR_DRAG = 0.99D;

    private static final WeakHashMap<GenericProjectile, MissileBoost> MISSILE_BOOSTS = new WeakHashMap<>();

    private ProjectileUtil() {
    }

    /**
     * 玩家是否处于"飞行状态"——只有飞行状态才允许投射物继承玩家速度矢量。
     *
     * <p>判定（服务端可用）：</p>
     * <ul>
     *   <li>自定义飞行：{@code FlightManager.getServerState(player).phase} 为 CUSTOM_POWERED / CUSTOM_GLIDE；</li>
     *   <li>喷气上升 JETPACK_ASCENT 或非 CUSTOM 潜行滑翔（{@code gliding}）；</li>
     *   <li>原版鞘翅飞行（{@code isElytraFlying()}）；</li>
     *   <li>创造模式飞行（{@code capabilities.isFlying}）。</li>
     * </ul>
     */
    public static boolean isPlayerFlying(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        try {
            FlightState state = FlightManager.getServerState(player);
            if (state != null) {
                if (state.phase.isCustomFlight() || state.phase == FlightPhase.JETPACK_ASCENT || state.gliding) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        if (player.isElytraFlying()) {
            return true;
        }
        return player.capabilities != null && player.capabilities.isFlying;
    }

    private static final class MissileBoost {
        final double baseSpeed;
        final int totalTicks;
        final boolean genericBoost;
        int ticksLeft;

        MissileBoost(double baseSpeed, int totalTicks, boolean genericBoost) {
            this.baseSpeed = baseSpeed;
            this.totalTicks = Math.max(1, totalTicks);
            this.genericBoost = genericBoost;
            this.ticksLeft = genericBoost ? this.totalTicks : 0;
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

        // 1.21.0：速度继承只在玩家处于飞行状态时生效；地面走路/跑跳/站立发射 → 不继承、不登记动力段（恢复原版弹道）
        if (!isPlayerFlying(player)) {
            if (TGCEAddon.DEBUG_IR) {
                TGCEAddon.getLogger().info("[Projectile] {} 未在飞行状态，跳过初速继承({})，保持原版弹道",
                        player.getName(), projectile.getClass().getSimpleName());
            }
            return;
        }
        Vec3d playerVel = PlayerVelocityTracker.getVelocity(player);

        if (projectile instanceof RocketProjectile) {
            // 导弹/火箭：初速 = 玩家当前速度矢量（不含枪口速度）
            double playerSpeed = playerVel.lengthVector();
            if (playerSpeed < LOW_SPEED_AIM_THRESHOLD) {
                // 1.12.0：站定/低速发射时，速度追踪器即使已清零，导弹初始方向若沿随机残留方向
                // 就会乱飞。低速时统一用射手准星方向 + 极小种子（15 m/s 以下视为低速；
                // 玩家速度为 0 时种子 0.05 格/tick，随后由动力段建立速度）。
                Vec3d aim = shooter.getLookVec();
                if (aim.lengthVector() < 1.0E-4D) {
                    aim = projectile.getLookVec();
                }
                if (aim.lengthVector() < 1.0E-4D) {
                    aim = new Vec3d(0.0D, 0.0D, 1.0D);
                }
                aim = aim.normalize();
                double seed = Math.max(playerSpeed, MIN_SEED_SPEED);
                projectile.motionX = aim.x * seed;
                projectile.motionY = aim.y * seed;
                projectile.motionZ = aim.z * seed;
            } else {
                projectile.motionX = playerVel.x;
                projectile.motionY = playerVel.y;
                projectile.motionZ = playerVel.z;
            }
            // Overload 自带 BOOST_ACCELERATION 动力段；其它导弹使用通用动力段
            if (!(projectile instanceof OverloadGuidedMissileProjectile)) {
                MISSILE_BOOSTS.put(projectile, new MissileBoost(projectile.speed, MISSILE_BOOST_TICKS, true));
            } else {
                // 仍登记（genericBoost=false）以启用空气阻力补偿
                MISSILE_BOOSTS.put(projectile, new MissileBoost(0.0D, 1, false));
            }
            if (TGCEAddon.DEBUG_IR) {
                TGCEAddon.getLogger().info("[Projectile] {} 初速继承({}): playerVel=({},{},{}) blocks/tick"
                                + " ({} m/s) | initial=({},{},{}) baseSpeed={}",
                        player.getName(), projectile.getClass().getSimpleName(),
                        String.format("%.3f", playerVel.x), String.format("%.3f", playerVel.y),
                        String.format("%.3f", playerVel.z),
                        String.format("%.1f", playerVel.lengthVector() * 20.0D),
                        String.format("%.3f", projectile.motionX), String.format("%.3f", projectile.motionY),
                        String.format("%.3f", projectile.motionZ), projectile.speed);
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
        if (projectile.isDead) {
            MISSILE_BOOSTS.remove(projectile);
            return;
        }
        // 1.10.1：导弹继承玩家速度后，科技枪 GenericProjectile 每 tick ×0.99 的空气阻力会把
        // 继承来的速度很快吃掉（且动力段结束后继续衰减，最终比玩家还慢）。这里对玩家导弹
        // 补偿上一 tick 的 0.99 阻力（首 tick 尚未应用阻力，跳过），让导弹保持
        // “玩家发射时速度 + 动力段加速”的绝对速度；入水减速/重力/转向减速仍由原逻辑处理。
        if (projectile.ticksExisted > 0) {
            double inv = 1.0D / GENERIC_AIR_DRAG;
            projectile.motionX *= inv;
            projectile.motionY *= inv;
            projectile.motionZ *= inv;
        }
        if (!boost.genericBoost || boost.ticksLeft <= 0) {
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
        if (boost.ticksLeft <= 0 && TGCEAddon.DEBUG_IR) {
            double endSpeed = Math.sqrt(projectile.motionX * projectile.motionX
                    + projectile.motionY * projectile.motionY
                    + projectile.motionZ * projectile.motionZ);
            TGCEAddon.getLogger().info("[Projectile] {} 动力段结束: speed={} blocks/tick ({} m/s)",
                    projectile.getClass().getSimpleName(),
                    String.format("%.3f", endSpeed), String.format("%.1f", endSpeed * 20.0D));
        }
    }

    /**
     * 覆盖某个已构造导弹的动力段参数（1.11.0，空对空导弹用）。
     * 必须在 missiles 构造完成后（服务端）调用；会替换默认的“原 speed / 20 tick”动力段。
     *
     * @param ticks       动力段总 tick（5 秒 = 100）
     * @param totalDeltaV 动力段总 delta-v，单位格/tick（100 m/s = 5.0）
     */
    public static void overrideMissileBoost(GenericProjectile projectile, int ticks, double totalDeltaV) {
        if (projectile == null) {
            return;
        }
        MISSILE_BOOSTS.put(projectile, new MissileBoost(totalDeltaV, ticks, true));
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[Projectile] {} 动力段覆盖: ticks={} totalDeltaV={} blocks/tick"
                            + " ({} m/s) => {}/tick",
                    projectile.getClass().getSimpleName(), ticks,
                    String.format("%.2f", totalDeltaV), String.format("%.1f", totalDeltaV * 20.0D),
                    String.format("%.3f", totalDeltaV / (double) Math.max(1, ticks)));
        }
    }
}
