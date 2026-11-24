package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

/**
 * 下半身 / 移动模块（v2 重建，M3 / 0.62.0 简化版）。
 *
 * <h3>0.62.0：去掉"转身时清路径 + 冷却"</h3>
 * <p>旧实现：角度超阈值 → 清路径、速度归零、原地转 → 到位/超时 → 恢复移动 →
 * 寻路又把朝向拉走 → 再次超阈值 → 又停下。<b>这个"停-走-停"循环就是"抽回去"的来源。</b></p>
 *
 * <p>现在是一条连续曲线：</p>
 * <ul>
 *   <li>朝向：每 tick 朝"主人方位"平滑逼近（1°/tick），<b>单调收敛，绝不回退</b></li>
 *   <li>移动：该走就走（不清路径），走路与转向同时进行</li>
 *   <li>动画：|偏差| &gt; 12° 时播 turn / turn_step，否则按移动状态播 walk</li>
 * </ul>
 * <p>朝向目标永远是"主人方位"这个稳定值，不会被寻路方向/速度方向反复拉扯。</p>
 */
public class PartnerLowerBody {

    private final EntityDreadnoughtPartner entity;

    /** 是否处于"转向动画"状态（只影响动画选择，不再影响移动） */
    private boolean turning;

    public PartnerLowerBody(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    public boolean isTurning() {
        return this.turning;
    }

    /** 转身起始阶段（播 turn 一次性动画）：进入转向后的前 20 tick */
    public boolean isTurnStartPhase() {
        return this.turning && this.turnPhaseTicks > 0;
    }

    private int turnPhaseTicks;

    /** 每 tick（服务端） */
    public void tick(EntityPlayer owner, EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;

        // ===== 1. 交战：立定（只停走，不改朝向；瞄准全交给上半身）=====
        if (target != null) {
            this.turning = false;
            this.turnPhaseTicks = 0;
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
            return;
        }

        // ===== 2. 想去方向 = 主人方位（稳定目标，不用速度/寻路方向）=====
        boolean wantMove = false;
        float desiredYaw = e.rotationYaw;
        if (e.getMode() == EntityDreadnoughtPartner.MODE_FOLLOW && owner != null) {
            if (e.getDistance(owner) > DreadnoughtRig.FOLLOW_START) {
                desiredYaw = (float) (Math.atan2(owner.posZ - e.posZ, owner.posX - e.posX)
                        * 180.0D / Math.PI) - 90.0F;
                wantMove = true;
            }
        }

        float delta = MathHelper.wrapDegrees(desiredYaw - e.rotationYaw);

        // ===== 3. 朝向：单调平滑逼近，绝不回退 =====
        if (wantMove || Math.abs(delta) > DreadnoughtRig.TURN_DONE_DEG) {
            e.rotationYaw = approachAngle(e.rotationYaw, desiredYaw, DreadnoughtRig.BODY_TURN_SPEED);
            e.renderYawOffset = e.rotationYaw;
        }

        // ===== 4. 转向动画状态（只影响动画，不影响移动）=====
        if (Math.abs(delta) > DreadnoughtRig.TURN_TRIGGER_DEG) {
            if (!this.turning) {
                this.turning = true;
                this.turnPhaseTicks = 20;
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

        // ===== 5. 移动（与转向并行，不再清路径/停车）=====
        if (wantMove) {
            if (e.ticksExisted % 20 == 0 || e.getNavigator().noPath()) {
                e.getNavigator().tryMoveToEntityLiving(owner, 1.0D);
            }
        } else {
            e.getNavigator().clearPath();
        }

        // ===== 6. 诊断（每 20 tick 一条）=====
        if (DreadnoughtRig.DEBUG_AIM && e.ticksExisted % 20 == 0) {
            TGCEAddon.getLogger().info(
                    "[机甲][下半身] id={} 身体yaw={} 目标方向={} 偏差={} 转向中={} 走动={} motion=({},{})",
                    e.getEntityId(),
                    String.format("%.1f", e.rotationYaw),
                    String.format("%.1f", desiredYaw),
                    String.format("%.1f", delta),
                    this.turning, wantMove,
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
