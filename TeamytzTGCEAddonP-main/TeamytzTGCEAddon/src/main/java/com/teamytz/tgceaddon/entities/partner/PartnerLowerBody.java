package com.teamytz.tgceaddon.entities.partner;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

/**
 * 下半身 / 移动模块（v2 重建，M3）。
 *
 * <h3>职责边界（PLAN §1：上下半身是两个独立身体）</h3>
 * <ul>
 *   <li><b>本模块只管下半身</b>：{@code rotationYaw}（脚/腿朝向）+ 导航（走动）</li>
 *   <li>上半身瞄准由 {@link PartnerAim} 独立负责，本模块**绝不触碰 aimYaw/aimPitch**</li>
 *   <li>两者唯一的联系：无目标时 {@link PartnerAim} 会把上半身平滑回正到 {@code rotationYaw}</li>
 * </ul>
 *
 * <h3>规则</h3>
 * <ul>
 *   <li><b>交战中有目标</b> → 立定（清路径 + 速度归零）。厚重机甲不边打边走。</li>
 *   <li><b>跟随且距离 > FOLLOW_START</b> → 走向主人；朝向跟随**实际移动方向**，限速 BODY_TURN_SPEED</li>
 *   <li><b>留守 / 到位</b> → 清路径、保持朝向（不被任何原版 AI 改动：本实体没有 Wander/LookIdle AI）</li>
 * </ul>
 *
 * <p>上轮教训：原版 {@code EntityAIWander}/{@code EntityAILookIdle} 会每 tick 改写
 * {@code rotationYaw}，导致"身体自己转、上半身基准漂移"。v2 的 {@code initEntityAI} 已不挂这两个 AI。</p>
 */
public class PartnerLowerBody {

    private final EntityDreadnoughtPartner entity;

    public PartnerLowerBody(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    /** 每 tick（服务端） */
    public void tick(EntityPlayer owner, EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;

        // ===== 1. 决定移动意图 =====
        boolean wantFollow = false;
        if (target != null) {
            // 交战：立定射击
            e.getNavigator().clearPath();
            e.motionX = 0.0D;
            e.motionZ = 0.0D;
        } else if (e.getMode() == EntityDreadnoughtPartner.MODE_FOLLOW && owner != null) {
            double dist = e.getDistance(owner);
            if (dist > DreadnoughtRig.FOLLOW_START) {
                // 不传送：正常走过去；每 20 tick 重下一次路径，避免目标移动后失效
                if (e.getNavigator().noPath() || e.ticksExisted % 20 == 0) {
                    e.getNavigator().tryMoveToEntityLiving(owner, 1.0D);
                }
                wantFollow = true;
            } else {
                e.getNavigator().clearPath();
            }
        } else {
            e.getNavigator().clearPath();
        }

        // ===== 2. 朝向：只在"真的在移动"时跟随移动方向 =====
        // 用实际速度方向（比导航路径更可靠：被推挤、上台阶时也正确）
        double speedSq = e.motionX * e.motionX + e.motionZ * e.motionZ;
        if (wantFollow && speedSq > 1.0E-6D) {
            float wantYaw = (float) (Math.atan2(e.motionZ, e.motionX) * 180.0D / Math.PI) - 90.0F;
            float before = e.rotationYaw;
            e.rotationYaw = approachAngle(e.rotationYaw, wantYaw, DreadnoughtRig.BODY_TURN_SPEED);
            e.renderYawOffset = e.rotationYaw;
            if (Math.abs(MathHelper.wrapDegrees(e.rotationYaw - before)) > 0.01F) {
                // 让动画状态机知道"下半身正在转身"（M6 用来播 turn_step）
                e.turnTicks = 6;
            }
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
