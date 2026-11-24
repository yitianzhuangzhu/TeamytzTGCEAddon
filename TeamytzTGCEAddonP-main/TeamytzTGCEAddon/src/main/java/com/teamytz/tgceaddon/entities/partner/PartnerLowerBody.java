package com.teamytz.tgceaddon.entities.partner;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

/**
 * 下半身 / 移动模块（v2 重建，M3 / 0.60.0 转身状态机）。
 *
 * <h3>职责边界（PLAN §1：上下半身是两个独立身体）</h3>
 * <ul>
 *   <li><b>本模块只管下半身</b>：{@code rotationYaw}（脚/腿朝向）+ 导航（走动）</li>
 *   <li>上半身瞄准由 {@link PartnerAim} 独立负责，本模块**绝不触碰 aimYaw/aimPitch**</li>
 * </ul>
 *
 * <h3>转身状态机（0.60.0）</h3>
 * <pre>
 *   需要转向（|delta| > TURN_TRIGGER_DEG）且没有目标/不交战时：
 *       进入 TURNING → 清路径、速度归零 → 播 turn(起始) → turn_step(循环)
 *       转动期间**绝不走路**（动画与位移同步：只转不走）
 *   转到 |delta| <= TURN_DONE_DEG → 退出 TURNING，恢复正常移动
 *
 *   有目标（交战）→ 立定：不移动、不转身（瞄准全交给上半身 ±179°）
 * </pre>
 */
public class PartnerLowerBody {

    private final EntityDreadnoughtPartner entity;

    /** 是否正在原地转身（动画状态机据此压制 walk、播 turn/turn_step） */
    private boolean turning;
    /** 转身起始动画剩余 tick */
    private int turnStartTicks;
    /** 转身超时（tick）：防止主人一直移动导致永远转不到位 */
    private int turnTimeoutTicks;
    /** 转身冷却（tick）：退出转身后短暂禁止重新进入，避免抖 */
    private int turnCooldown;

    public PartnerLowerBody(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    public boolean isTurning() {
        return this.turning;
    }

    public boolean isTurnStartPhase() {
        return this.turning && this.turnStartTicks > 0;
    }

    /** 每 tick（服务端） */
    public void tick(EntityPlayer owner, EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;

        // ===== 1. 交战：立定（不移动、不转身） =====
        if (target != null) {
            this.turning = false;
            this.turnStartTicks = 0;
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
            return;
        }

        // ===== 2. 决定想去的方向 =====
        boolean wantMove = false;
        float desiredYaw = e.rotationYaw;
        if (e.getMode() == EntityDreadnoughtPartner.MODE_FOLLOW && owner != null) {
            double dist = e.getDistance(owner);
            if (dist > DreadnoughtRig.FOLLOW_START) {
                // 目标方向 = 朝主人（不是朝"当前速度方向"，否则原地打转时永远转不过来）
                desiredYaw = (float) (Math.atan2(owner.posZ - e.posZ, owner.posX - e.posX)
                        * 180.0D / Math.PI) - 90.0F;
                wantMove = true;
            }
        }
        float delta = MathHelper.wrapDegrees(desiredYaw - e.rotationYaw);

        // ===== 3. 转身状态机（0.61.0：加超时与冷却，避免与"移动方向"打架来回抖）=====
        if (this.turnCooldown > 0) {
            this.turnCooldown--;
        }
        if (!this.turning && this.turnCooldown == 0 && wantMove
                && Math.abs(delta) > DreadnoughtRig.TURN_TRIGGER_DEG) {
            this.turning = true;
            this.turnStartTicks = DreadnoughtRig.TURN_START_TICKS;
            this.turnTimeoutTicks = 80;   // 最多转 4 秒，防止主人乱走时永远转不完
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
        }

        if (this.turning) {
            // 转身期间：只转不走
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
            e.rotationYaw = approachAngle(e.rotationYaw, desiredYaw, DreadnoughtRig.BODY_TURN_SPEED);
            e.renderYawOffset = e.rotationYaw;
            e.turnTicks = 6;
            if (this.turnStartTicks > 0) {
                this.turnStartTicks--;
            }
            this.turnTimeoutTicks--;
            if (Math.abs(MathHelper.wrapDegrees(desiredYaw - e.rotationYaw)) <= DreadnoughtRig.TURN_DONE_DEG
                    || this.turnTimeoutTicks <= 0) {
                this.turning = false;
                this.turnStartTicks = 0;
                this.turnCooldown = 15;   // 冷却，避免下 tick 立刻又进入转身
            }
            return;
        }

        // ===== 4. 正常移动 =====
        if (wantMove) {
            if (e.ticksExisted % 20 == 0 || e.getNavigator().noPath()) {
                e.getNavigator().tryMoveToEntityLiving(owner, 1.0D);
            }
            // 朝向**只朝主人方位**缓慢修正（不再用 motion 方向：那会和寻路绕行打架）
            e.rotationYaw = approachAngle(e.rotationYaw, desiredYaw, DreadnoughtRig.BODY_TURN_SPEED);
            e.renderYawOffset = e.rotationYaw;
        } else {
            e.getNavigator().clearPath();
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