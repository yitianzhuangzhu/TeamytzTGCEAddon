package com.teamytz.tgceaddon.client.models;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.partner.DreadnoughtRig;
import com.teamytz.tgceaddon.entities.partner.EntityDreadnoughtPartner;
import net.minecraft.util.ResourceLocation;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.model.AnimatedGeoModel;

/**
 * 无畏机甲伙伴 GeckoLib 模型（v2 重建）。
 *
 * <p>M1：只加载资源 + 播放动画，**不做任何骨骼姿态干预**。</p>
 *
 * <p>M2 瞄准接入点（PLAN §5.2）：在这里用 <b>覆盖赋值</b>（不是叠加）设置
 * {@code body} 的 rotY / {@code arm_minigun} 的 rotX。前提是动画片段不驱动
 * 这三根 aim 骨骼 —— 见 PLAN §9 协作规范。</p>
 */
public class DreadnoughtModel extends AnimatedGeoModel<EntityDreadnoughtPartner> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(TGCEAddon.MODID, DreadnoughtRig.GEO_LOCATION);
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TGCEAddon.MODID, DreadnoughtRig.TEXTURE_LOCATION);
    private static final ResourceLocation ANIMATIONS =
            new ResourceLocation(TGCEAddon.MODID, DreadnoughtRig.ANIMATION_LOCATION);

    @Override
    public ResourceLocation getModelLocation(EntityDreadnoughtPartner entity) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureLocation(EntityDreadnoughtPartner entity) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationFileLocation(EntityDreadnoughtPartner entity) {
        return ANIMATIONS;
    }

    /**
     * M2 接入点：aim 覆盖赋值。
     *
     * <pre>
     * body.setRotationY(toRadians(TORSO_SIGN * wrapDegrees(entity.getAimYaw() - entity.rotationYaw)));
     * minigun.setRotationX(toRadians(PITCH_SIGN * entity.getAimPitch()));
     * </pre>
     */
    @Override
    public void setLivingAnimations(EntityDreadnoughtPartner entity, Integer uniqueID, AnimationEvent event) {
        super.setLivingAnimations(entity, uniqueID, event);
        if (entity == null) {
            return;
        }
        // M2：瞄准骨骼**覆盖赋值**（绝对值，不是叠加）。
        // 每帧重设绝对值 → 不存在累加、不需要判断"动画是否重置骨骼"、暂停时也不会继续转。
        try {
            IBone main = this.getAnimationProcessor().getBone(DreadnoughtRig.BONE_MAIN);
            IBone body = this.getAnimationProcessor().getBone(DreadnoughtRig.BONE_BODY);
            IBone minigun = this.getAnimationProcessor().getBone(DreadnoughtRig.BONE_MINIGUN);
            IBone armL = this.getAnimationProcessor().getBone(DreadnoughtRig.BONE_ARM_L);

            if (!this.hierarchyLogged) {
                this.hierarchyLogged = true;
                TGCEAddon.getLogger().info("[机甲][层级] main={} body={} minigun={} arm_l={}",
                        main == null ? "缺失" : main.getName(),
                        body == null ? "缺失" : body.getName(),
                        minigun == null ? "缺失" : minigun.getName(),
                        armL == null ? "缺失" : armL.getName());
            }

            // 0.66.0：rotationYaw 必须**自由**变化 —— 1.12.2 的 travel() 用它决定移动方向，
            // 冻结它会让机甲沿固定方向走（实测 motion≈0，绕着玩家转圈）。
            // 所以渲染层改成"双通道平滑"：
            //   renderBodyYaw     ← 平滑追踪 DATA_BODY_YAW（我们想要的朝向，精确通道）
            //   renderRotationYaw ← 平滑追踪 entity.rotationYaw（原版同步的基准，含 11° 跳变）
            // 两个孩子都在客户端做 60fps 插值，相减得到的补偿量自然平滑。
            float targetBodyYaw = entity.getBodyYaw();
            if (this.renderEntityId != entity.getEntityId()) {
                this.renderEntityId = entity.getEntityId();
                this.renderBodyYaw = targetBodyYaw;
                this.renderRotationYaw = entity.rotationYaw;
                this.renderTorsoRel = 0.0F;
                this.renderPitch = entity.getAimPitch();
            } else {
                this.renderBodyYaw += net.minecraft.util.math.MathHelper.wrapDegrees(
                        targetBodyYaw - this.renderBodyYaw) * RENDER_SMOOTH;
                this.renderRotationYaw += net.minecraft.util.math.MathHelper.wrapDegrees(
                        entity.rotationYaw - this.renderRotationYaw) * RENDER_SMOOTH;
            }

            float targetPitch = entity.getAimPitch();
            this.renderPitch += (targetPitch - this.renderPitch) * RENDER_SMOOTH;
            float pitchRad = (float) Math.toRadians(DreadnoughtRig.PITCH_SIGN * this.renderPitch);

            // 上半身：无目标时与身体一体（rotY=0，零补偿）；有目标时绝对瞄准
            boolean hasTarget = entity.hasAimTarget();
            float torsoRad;
            if (hasTarget) {
                float torsoRel = net.minecraft.util.math.MathHelper.wrapDegrees(
                        entity.getAimYaw() - this.renderBodyYaw);
                this.renderTorsoRel += net.minecraft.util.math.MathHelper.wrapDegrees(
                        torsoRel - this.renderTorsoRel) * RENDER_SMOOTH;
                torsoRad = (float) Math.toRadians(DreadnoughtRig.TORSO_SIGN * this.renderTorsoRel);
            } else {
                this.renderTorsoRel = 0.0F;
                torsoRad = 0.0F;
            }

            // 根骨骼 main：把模型从"平滑后的原版基准"送到"我们想要的朝向"。
            // 两个都是客户端插值量 → 补偿量连续，不会抖。
            if (main != null) {
                float mainRel = net.minecraft.util.math.MathHelper.wrapDegrees(
                        this.renderBodyYaw - this.renderRotationYaw);
                main.setRotationX(0.0F);
                main.setRotationY((float) Math.toRadians(DreadnoughtRig.TORSO_SIGN * mainRel));
                main.setRotationZ(0.0F);
                main.setPositionX(0.0F);
                main.setPositionY(0.0F);
                main.setPositionZ(0.0F);
            }

            // 0.60.2：**完全接管**上半身骨骼。
            // 之前只覆盖了 body 的 rotY，但 turn/turn_step/walk 动画还会驱动 body 的
            // rotX/rotZ 与 position → 转身时躯干前后摇摆 = 用户看到的"抽搐"。
            // 这里把三根 aim 骨骼的旋转与位移全部清成指定值，动画对上半身彻底失效，
            // 真正做到"上下半身互不影响"。
            if (body != null) {
                body.setRotationX(0.0F);
                body.setRotationY(torsoRad);
                body.setRotationZ(0.0F);
                body.setPositionX(0.0F);
                body.setPositionY(0.0F);
                body.setPositionZ(0.0F);
            }
            if (minigun != null) {
                minigun.setRotationX(pitchRad);
                minigun.setRotationY(0.0F);
                minigun.setRotationZ(0.0F);
            }
            if (armL != null) {
                // 左臂随仰角抬降（M5 再叠加"喷射时抬起 62°"）
                armL.setRotationX(pitchRad);
                armL.setRotationY(0.0F);
                armL.setRotationZ(0.0F);
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[机甲] setLivingAnimations 失败", t);
        }
    }

    /** 帧间插值系数（每个渲染帧向目标值靠近的比例） */
    private static final float RENDER_SMOOTH = 0.22F;

    private boolean hierarchyLogged = false;
    private int renderEntityId = Integer.MIN_VALUE;
    private float renderBodyYaw = 0.0F;
    /** 平滑追踪 entity.rotationYaw（原版同步基准，含 11° 跳变） */
    private float renderRotationYaw = 0.0F;
    private float renderTorsoRel = 0.0F;
    private float renderPitch = 0.0F;
}
