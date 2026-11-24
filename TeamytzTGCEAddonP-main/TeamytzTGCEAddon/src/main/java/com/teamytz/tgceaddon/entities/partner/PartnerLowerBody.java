package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

/**
 * 下半身 / 移动模块（v2，0.68.0 —— 回到设计案）。
 *
 * <h3>设计案（PLAN.md §1）</h3>
 * <p>上半身与下半身是<b>两个独立身体</b>：下半身只管「腿/朝向/走动」，朝向只跟<b>移动方向</b>有关；
 * 上半身绝对瞄准目标。两者互不影响。</p>
 *
 * <h3>为什么不用原版 navigator / MoveHelper（血泪总结）</h3>
 * <p>1.12.2 的 {@code EntityMoveHelper.onUpdateMoveHelper()} 每 tick 会做
 * {@code rotationYaw = limitAngle(rotationYaw, 移动方向, 90°)}，而
 * {@code EntityLivingBase.travel()} 又用 {@code rotationYaw} 决定 {@code motionX/Z}。
 * 也就是说 <b>原版导航把"朝向"和"移动"绑死在同一个 yaw 上，而且以 90°/tick 硬拉</b>。</p>
 * <p>结果就是我前面踩的全部坑：想平滑转动就会破坏移动，想修移动就会得到 90°/tick 的瞬转
 * （用户看到的"漂移 + 旋转极快 + 没有走路动画"）。</p>
 *
 * <h3>本模块的做法：自己驱动</h3>
 * <ul>
 *   <li><b>不用 navigator</b>（不调用 tryMoveToEntityLiving），只清路径防止它插手</li>
 *   <li><b>朝向</b>：以 {@link DreadnoughtRig#BODY_TURN_SPEED} 限速转向主人方位（唯一控制者）</li>
 *   <li><b>移动</b>：直接写 {@code motionX/Z} 朝当前朝向前进，速度 = 常量 × 正对程度
 *       （角度差大时减速，天然不会横移）</li>
 *   <li><b>卡住检测</b>：连续 20 tick 位移过小且想走 → 跳一下（翻越单格台阶）</li>
 * </ul>
 */
public class PartnerLowerBody {

    private final EntityDreadnoughtPartner entity;

    /** 转身动画状态（纯观感） */
    private boolean turning;
    /** 转身起始阶段剩余 tick */
    private int turnPhaseTicks;
    /** 卡住检测：连续多少 tick 几乎没位移 */
    private int stuckTicks;
    /** 上一 tick 位置（卡住检测用） */
    private double lastX;
    private double lastZ;
    private boolean hasLast;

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

        // 原版导航只清不用（它会以 90°/tick 抢 rotationYaw）
        e.getNavigator().clearPath();

        // ===== 1. 交战：立定 =====
        if (target != null) {
            this.stopMoving(e);
            this.clearTurn();
            e.bodyYaw = e.rotationYaw;
            this.hasLast = false;
            return;
        }

        // ===== 2. 目标方向 = 主人方位 =====
        float ownerYaw = e.rotationYaw;
        double dist = -1.0D;
        if (owner != null) {
            ownerYaw = (float) (Math.atan2(owner.posZ - e.posZ, owner.posX - e.posX)
                    * 180.0D / Math.PI) - 90.0F;
            dist = e.getDistance(owner);
        }
        boolean wantMove = e.getMode() == EntityDreadnoughtPartner.MODE_FOLLOW
                && owner != null && dist > DreadnoughtRig.FOLLOW_START;

        // ===== 3. 朝向：限速转向（唯一控制者）=====
        float speedDeg = wantMove ? DreadnoughtRig.BODY_TURN_SPEED : DreadnoughtRig.TURN_TO_OWNER_SPEED;
        e.rotationYaw = approachAngle(e.rotationYaw, ownerYaw, speedDeg);

        // ===== 4. 移动：先原地转、再走 =====
        if (wantMove) {
            // 0.68.1：**原地转身**。
            // 之前是"边走边转"（速度 × cos 角度差），轨迹是弧线 = 用户说的"围着某个点转"。
            // 现在角度差超过 IN_PLACE_TURN_DEG 时速度直接为 0，站住转；转到位才起步。
            float off = Math.abs(MathHelper.wrapDegrees(ownerYaw - e.rotationYaw));
            if (off > DreadnoughtRig.IN_PLACE_TURN_DEG) {
                this.stopMoving(e);   // 只转不走
            } else {
                double align = Math.cos(Math.toRadians(off));
                double speed = DreadnoughtRig.MOVE_SPEED_TICKS * align;
                e.motionX = -MathHelper.sin(e.rotationYaw * 0.017453292F) * speed;
                e.motionZ = MathHelper.cos(e.rotationYaw * 0.017453292F) * speed;
                this.stuckCheck(e);
            }
        } else {
            this.stopMoving(e);
            this.stuckTicks = 0;
        }

        // ===== 5. 转身动画状态（纯观感）=====
        float delta = MathHelper.wrapDegrees(ownerYaw - e.rotationYaw);
        if (Math.abs(delta) > DreadnoughtRig.TURN_TRIGGER_DEG) {
            if (!this.turning) {
                this.turning = true;
                this.turnPhaseTicks = 20;
                e.turnTicks = DreadnoughtRig.TURN_START_TICKS;
            }
            e.turnTicks = Math.max(e.turnTicks, 6);
        } else if (this.turning) {
            this.clearTurn();
        }
        if (this.turnPhaseTicks > 0) {
            this.turnPhaseTicks--;
        }

        // ===== 6. 渲染基准 =====
        e.bodyYaw = e.rotationYaw;

        // ===== 7. 诊断 =====
        if (DreadnoughtRig.DEBUG_AIM && e.ticksExisted % 20 == 0) {
            TGCEAddon.getLogger().info(
                    "[机甲][下半身] id={} 身体yaw={} 主人方向={} 偏差={} 走动={} 距离={} motion=({},{}) 转向动画={}",
                    e.getEntityId(),
                    String.format("%.1f", e.rotationYaw),
                    String.format("%.1f", ownerYaw),
                    String.format("%.1f", delta),
                    wantMove,
                    dist < 0 ? "-" : String.format("%.1f", dist),
                    String.format("%.3f", e.motionX), String.format("%.3f", e.motionZ),
                    this.turning);
        }
    }

    // ==================== 内部 ====================

    private void stopMoving(EntityDreadnoughtPartner e) {
        e.motionX *= 0.5D;
        e.motionZ *= 0.5D;
    }

    private void clearTurn() {
        this.turning = false;
        this.turnPhaseTicks = 0;
        this.entity.turnTicks = 0;
    }

    /** 卡住检测：连续 20 tick 位移过小就跳一下（翻单格台阶/脱困） */
    private void stuckCheck(EntityDreadnoughtPartner e) {
        if (!this.hasLast) {
            this.lastX = e.posX;
            this.lastZ = e.posZ;
            this.hasLast = true;
            return;
        }
        double dx = e.posX - this.lastX;
        double dz = e.posZ - this.lastZ;
        this.lastX = e.posX;
        this.lastZ = e.posZ;
        if (dx * dx + dz * dz < 1.0E-4D) {
            if (++this.stuckTicks > 20) {
                if (e.onGround) {
                    e.motionY = 0.42D;   // 跳
                }
                this.stuckTicks = 0;
            }
        } else {
            this.stuckTicks = 0;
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
