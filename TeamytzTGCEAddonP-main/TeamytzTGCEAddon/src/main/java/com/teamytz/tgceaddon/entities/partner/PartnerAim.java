package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * 上半身瞄准模块（v2 重建，M2）。
 *
 * <h3>设计要点（吸取上轮教训）</h3>
 * <ul>
 *   <li><b>枪口基准</b>：aimYaw 由「枪口世界位置 → 目标」计算，而不是机体中心。
 *       机枪挂在侧面约 2 格，用中心算会导致平行偏移，近距时偏差很大。</li>
 *   <li><b>固定点迭代 2 次</b>：枪口位置本身依赖 aimYaw/aimPitch，所以先算一次、更新、
 *       再算一次自洽收敛。</li>
 *   <li><b>直接赋值，无平滑/无死区</b>：上半身必须"足够快"以抵消下半身任何转动。</li>
 *   <li><b>无目标回正</b>：与下半身同向。</li>
 * </ul>
 *
 * <p>渲染侧（{@code DreadnoughtModel}）与本模块使用**同一套约定**（{@link DreadnoughtRig}），
 * 并且渲染是"覆盖赋值"而非叠加。</p>
 */
public class PartnerAim {

    private final EntityDreadnoughtPartner entity;

    /** 当前目标（M2 简版索敌，粘滞/威胁评分放 M3） */
    private EntityLivingBase target;

    public PartnerAim(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    public EntityLivingBase getTarget() {
        return this.target;
    }

    /** 每 tick（服务端） */
    public void tick(EntityPlayer owner) {
        this.target = this.findTarget(owner);
        if (this.target != null) {
            this.computeAim(this.target);
        } else {
            // 无目标（0.61.0 修正）：**直接等于下半身朝向**，不做"追赶"。
            //
            // 之前是 approachAngle(aimYaw → rotationYaw)，等于让上半身"追"下半身：
            // 下半身每 tick 转 1°，上半身又以 8°/tick 追过去，两者都在动 →
            // 相对角 body.rotY = aimYaw - rotationYaw 一直在剧烈变化 = 抽搐；
            // 而且它总在"往身体正前方靠" = 用户看到的"转回去"。
            //
            // 直接赋值后：body.rotY 恒为 0（上半身永远正对前方、随身体一起转），
            // 零抽搐；只有存在目标时才由瞄准逻辑接管。
            // 0.69.0：下半身原地转向流程中**冻结上半身**（不受下半身影响，如同稳定炮塔）
            if (!this.entity.isBodyTurning()) {
                this.entity.aimYaw = this.entity.bodyYaw;
            }
            this.entity.aimPitch = approachAngle(this.entity.aimPitch, 0.0F,
                    DreadnoughtRig.RETURN_SPEED);
        }
        // 同步给客户端渲染（0.63.1：同时告知"是否有目标"，客户端据此决定是否补偿）
        this.entity.syncHasTarget(this.target != null);
        this.entity.syncAim(this.entity.aimYaw, this.entity.aimPitch, this.entity.flameActive);

        if (DreadnoughtRig.DEBUG_AIM && this.target != null && this.entity.ticksExisted % 20 == 0) {
            Vec3d muzzle = this.muzzleWorld();
            float wantYaw = (float) (Math.atan2(this.target.posZ - muzzle.z,
                    this.target.posX - muzzle.x) * 180.0D / Math.PI) - 90.0F;
            TGCEAddon.getLogger().info("[机甲][瞄准] 目标={} aimYaw={} aimPitch={} 身体yaw={} 枪口=({},{},{}) 残差={}",
                    this.target.getName(),
                    String.format("%.1f", this.entity.aimYaw),
                    String.format("%.1f", this.entity.aimPitch),
                    String.format("%.1f", this.entity.rotationYaw),
                    String.format("%.2f", muzzle.x), String.format("%.2f", muzzle.y),
                    String.format("%.2f", muzzle.z),
                    String.format("%.1f", MathHelper.wrapDegrees(wantYaw - this.entity.aimYaw)));
        }
    }

    // ==================== 瞄准计算 ====================

    /** 枪口基准 + 固定点迭代（2 轮自洽） */
    private void computeAim(EntityLivingBase target) {
        float yaw = this.entity.aimYaw;
        float pitch = this.entity.aimPitch;
        for (int iter = 0; iter < 2; iter++) {
            Vec3d muzzle = DreadnoughtRig.muzzleWorld(this.entity,
                    DreadnoughtRig.MUZZLE_GUN, DreadnoughtRig.PIVOT_MINIGUN, yaw, pitch);
            double dx = target.posX - muzzle.x;
            double dy = target.posY + target.getEyeHeight() * 0.5D - muzzle.y;
            double dz = target.posZ - muzzle.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            yaw = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
            // 正 = 抬（渲染侧用 PITCH_SIGN 转成骨骼旋转）
            pitch = (float) Math.toDegrees(Math.atan2(dy, Math.max(horiz, 0.1D)));
        }
        // 丝滑：**限速逼近**目标角（参考 BMPT 炮塔的 approachAngle），
        // 不再"每 tick 直接跳到目标角" —— 那是上轮"一顿一顿"的来源（0.60.0）
        this.entity.aimYaw = approachAngle(this.entity.aimYaw, MathHelper.wrapDegrees(yaw),
                DreadnoughtRig.TORSO_TURN_SPEED);
        this.entity.aimPitch = approachAngle(this.entity.aimPitch,
                MathHelper.clamp(pitch, -DreadnoughtRig.PITCH_LIMIT, DreadnoughtRig.PITCH_LIMIT),
                DreadnoughtRig.TORSO_TURN_SPEED);
    }

    /** 当前机枪枪口的世界坐标（与渲染同一套变换） */
    public Vec3d muzzleWorld() {
        return DreadnoughtRig.muzzleWorld(this.entity,
                DreadnoughtRig.MUZZLE_GUN, DreadnoughtRig.PIVOT_MINIGUN,
                this.entity.aimYaw, this.entity.aimPitch);
    }

    // ==================== 索敌（M2 简版） ====================

    private EntityLivingBase findTarget(EntityPlayer owner) {
        List<EntityLivingBase> list = this.entity.world.getEntitiesWithinAABB(EntityLivingBase.class,
                this.entity.getEntityBoundingBox().grow(DreadnoughtRig.TARGET_RANGE),
                e -> e != null && e.isEntityAlive() && e != this.entity && e != owner
                        && (e instanceof IMob || isHostilePlayer(e, owner)));
        EntityLivingBase best = null;
        double bestDist = Double.MAX_VALUE;
        for (EntityLivingBase e : list) {
            double d = this.entity.getDistanceSq(e);
            if (d < bestDist && this.entity.canEntityBeSeen(e)) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    private boolean isHostilePlayer(EntityLivingBase e, EntityPlayer owner) {
        return e instanceof EntityPlayer && owner != null
                && ((EntityPlayer) e).getUniqueID() != owner.getUniqueID()
                && !((EntityPlayer) e).isCreative();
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