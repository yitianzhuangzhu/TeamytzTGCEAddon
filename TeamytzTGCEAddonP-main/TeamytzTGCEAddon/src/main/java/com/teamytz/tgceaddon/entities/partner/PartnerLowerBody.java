package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

/**
 * 下半身 / 移动模块（v2 重建，M3 / 0.67.0 定稿）。
 *
 * <h3>核心事实（踩了三次坑才确认）</h3>
 * <p>1.12.2 的 {@code EntityLivingBase.travel()} 用 <b>{@code rotationYaw}</b> 决定移动方向：</p>
 * <pre>
 *   motionX -= sin(rotationYaw) * accel;
 *   motionZ += cos(rotationYaw) * accel;
 * </pre>
 * <p>而 {@code EntityMoveHelper} 每 tick 会把 {@code rotationYaw} 拉向寻路方向（最多 90°/tick）。
 * 由此得出三条铁律：</p>
 * <ol>
 *   <li><b>绝不能冻结 rotationYaw</b> —— 冻结后移动方向被钉死（实测 motion≈0，原地蹭）</li>
 *   <li><b>绝不能自己以 1°/tick 慢慢写 rotationYaw</b> —— 会让"目标方向=移动方向=当前朝向"
 *       互相锁死，永远转不过去、也走不向玩家</li>
 *   <li><b>朝向与移动交给原版</b>（MoveHelper 拉 yaw + travel 前进），
 *       视觉平滑全部放到客户端渲染层（{@code DreadnoughtModel} 的 renderRotationYaw 帧插值）</li>
 * </ol>
 *
 * <p>因此本模块只做两件事：<b>决定走不走</b> + <b>维护转身动画状态</b>。</p>
 */
public class PartnerLowerBody {

    private final EntityDreadnoughtPartner entity;

    /** 是否处于"转身动画"状态（只影响动画选择） */
    private boolean turning;

    /** 转身起始阶段剩余 tick（播 turn 一次性动画） */
    private int turnPhaseTicks;

    public PartnerLowerBody(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    public boolean isTurning() {
        return this.turning;
    }

    public boolean isTurnStartPhase() {
        return this.turning && this.turnPhaseTicks > 0;
    }

    /** 每 tick（服务端） */
    public void tick(EntityPlayer owner, EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;

        // ===== 1. 交战：立定（不移动；朝向由上半身瞄准负责）=====
        if (target != null) {
            this.turning = false;
            this.turnPhaseTicks = 0;
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
            e.bodyYaw = e.rotationYaw;
            return;
        }

        // ===== 2. 跟随：完全交给原版导航 =====
        // （MoveHelper 会设置正确的 rotationYaw 与 moveForward，travel() 才能走对方向）
        boolean wantMove = false;
        float ownerYaw = e.rotationYaw;
        if (e.getMode() == EntityDreadnoughtPartner.MODE_FOLLOW && owner != null) {
            ownerYaw = (float) (Math.atan2(owner.posZ - e.posZ, owner.posX - e.posX)
                    * 180.0D / Math.PI) - 90.0F;
            if (e.getDistance(owner) > DreadnoughtRig.FOLLOW_START) {
                wantMove = true;
            }
        }

        if (wantMove) {
            // 每 10 tick 重下路径（玩家移动时旧路径容易过期）
            if (e.ticksExisted % 10 == 0 || e.getNavigator().noPath()) {
                e.getNavigator().tryMoveToEntityLiving(owner, 1.0D);
            }
        } else {
            e.getNavigator().clearPath();
            // 0.67.1：**静止时面向主人**
            // 之前停下就保持旧朝向（日志实证：距离已 3.5 格时仍偏 46°）。
            // 只在没有寻路路径时才自己写 rotationYaw，避免覆盖 MoveHelper 导致移动失效。
            if (owner != null && e.getNavigator().noPath()) {
                e.rotationYaw = approachAngle(e.rotationYaw, ownerYaw,
                        DreadnoughtRig.TURN_TO_OWNER_SPEED);
            }
        }

        // ===== 3. 转身动画状态（纯观感，不干预移动）=====
        float delta = MathHelper.wrapDegrees(ownerYaw - e.rotationYaw);
        if (wantMove && Math.abs(delta) > DreadnoughtRig.TURN_TRIGGER_DEG) {
            if (!this.turning) {
                this.turning = true;
                this.turnPhaseTicks = 20;
                e.turnTicks = DreadnoughtRig.TURN_START_TICKS;
            }
            e.turnTicks = Math.max(e.turnTicks, 6);
        } else if (this.turning) {
            this.turning = false;
            this.turnPhaseTicks = 0;
            e.turnTicks = 0;
        }
        if (this.turnPhaseTicks > 0) {
            this.turnPhaseTicks--;
        }

        // ===== 4. 渲染基准：bodyYaw 跟原版 rotationYaw（客户端再做 60fps 插值）=====
        e.bodyYaw = e.rotationYaw;

        // ===== 5. 诊断 =====
        if (DreadnoughtRig.DEBUG_AIM && e.ticksExisted % 20 == 0) {
            TGCEAddon.getLogger().info(
                    "[机甲][下半身] id={} 身体yaw={} 主人方向={} 偏差={} 走动={} 距离={} motion=({},{})",
                    e.getEntityId(),
                    String.format("%.1f", e.rotationYaw),
                    String.format("%.1f", ownerYaw),
                    String.format("%.1f", delta),
                    wantMove,
                    owner == null ? "-" : String.format("%.1f", e.getDistance(owner)),
                    String.format("%.3f", e.motionX), String.format("%.3f", e.motionZ));
        }
    }

    /** 角度限速逼近（-180/180 环绕安全） */
    private static float approachAngle(float current, float target, float maxDelta) {
        float diff = MathHelper.wrapDegrees(target - current);
        if (maxDelta <= 0.0F || Math.abs(diff) <= maxDelta) {
            return target;
        }
        return current + Math.signum(diff) * maxDelta;
    }
}
