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
    /** 本次转身已持续 tick（超时后放弃原地转，改为边转边走） */
    private int turningTicks;
    /** 转身结束后的冷却（tick），避免立刻又进入转身 */
    private int turnCooldown;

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

        // ===== 2. 想去方向 =====
        // 站住时用"主人方位"（决定往哪转），
        // 走起来后用**实际移动方向**（否则寻路绕障碍时模型会横着平移 = 螃蟹走）。
        boolean wantMove = false;
        float desiredYaw = e.rotationYaw;
        float ownerYaw = e.rotationYaw;
        if (e.getMode() == EntityDreadnoughtPartner.MODE_FOLLOW && owner != null) {
            ownerYaw = (float) (Math.atan2(owner.posZ - e.posZ, owner.posX - e.posX)
                    * 180.0D / Math.PI) - 90.0F;
            if (e.getDistance(owner) > DreadnoughtRig.FOLLOW_START) {
                wantMove = true;
            }
        }

        double speedSq = e.motionX * e.motionX + e.motionZ * e.motionZ;
        boolean reallyMoving = speedSq > 1.0E-5D;   // 已经在动了
        if (wantMove && reallyMoving) {
            // 跟实际移动方向（模型朝行进方向，不会横移）
            desiredYaw = (float) (Math.atan2(e.motionZ, e.motionX) * 180.0D / Math.PI) - 90.0F;
        } else if (wantMove) {
            // 还没起步：朝主人方位（准备起步）
            desiredYaw = ownerYaw;
        }

        float delta = MathHelper.wrapDegrees(desiredYaw - e.rotationYaw);

        // ===== 3. 转向状态：只在**近静止**时原地转（走路中边走边微调）=====
        if (!this.turning && wantMove && !reallyMoving
                && Math.abs(MathHelper.wrapDegrees(ownerYaw - e.rotationYaw)) > DreadnoughtRig.TURN_TRIGGER_DEG
                && this.turnCooldown == 0) {
            this.turning = true;
            this.turnPhaseTicks = 20;
            this.turningTicks = 0;
            e.turnTicks = DreadnoughtRig.TURN_START_TICKS;
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
        }

        if (this.turning) {
            // 原地：只转不走
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
            e.rotationYaw = approachAngle(e.rotationYaw, desiredYaw, DreadnoughtRig.BODY_TURN_SPEED);
                e.bodyYaw = e.rotationYaw;
            
            e.turnTicks = Math.max(e.turnTicks, 6);
            this.turningTicks++;
            if (this.turnPhaseTicks > 0) {
                this.turnPhaseTicks--;
            }
            // 转到位，或转太久（主人一直绕圈）就放弃原地转、直接开走
            if (Math.abs(MathHelper.wrapDegrees(ownerYaw - e.rotationYaw)) <= DreadnoughtRig.TURN_DONE_DEG
                    || this.turningTicks > 70) {
                this.turning = false;
                this.turnPhaseTicks = 0;
                this.turnCooldown = 8;
                e.turnTicks = 0;
            }
            return;
        }

        if (this.turnCooldown > 0) {
            this.turnCooldown--;
        }

        // ===== 4. 移动（不在转身中时）=====
        if (wantMove) {
            // 边走边微调朝向（小步，保持平滑）
            if (Math.abs(delta) > DreadnoughtRig.TURN_DONE_DEG) {
                e.rotationYaw = approachAngle(e.rotationYaw, desiredYaw, DreadnoughtRig.BODY_TURN_SPEED);
                e.bodyYaw = e.rotationYaw;
                
            }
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
