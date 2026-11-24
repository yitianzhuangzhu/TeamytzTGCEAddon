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

            // 0.64.0：**身体朝向走我们自己的同步通道 + 帧插值**。
            //
            // 真正的坑：原版实体 yaw 同步有阈值（约 11° 才发一次包），
            // 我们 1°/tick 慢速转身时客户端会"连续几秒不动 → 突然跳 11°"，
            // 看起来就是"播完动画直接到位"。
            // 现在服务端每 tick 把 rotationYaw 写进 DATA_BODY_YAW（DataParameter 无阈值），
            // 客户端每帧向它插值 → 60fps 连续。
            // 0.65.0：rotationYaw 已冻结（不再参与渲染），整体朝向完全由 DATA_BODY_YAW 驱动
            float targetBodyYaw = entity.getBodyYaw();
            if (this.renderEntityId != entity.getEntityId()) {
                this.renderEntityId = entity.getEntityId();
                this.renderBodyYaw = targetBodyYaw;
                this.renderTorsoRel = 0.0F;
                this.renderPitch = entity.getAimPitch();
            } else {
                this.renderBodyYaw += net.minecraft.util.math.MathHelper.wrapDegrees(
                        targetBodyYaw - this.renderBodyYaw) * RENDER_SMOOTH;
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

            // 根骨骼 main：整体朝向完全由我们的平滑值驱动。
            // 0.65.0：实体 rotationYaw 已冻结（不再改变），因此它就是模型整体的**固定**基准 ——
            // 不再使用 renderYawOffset（原版每 tick 平滑追 rotationYaw，是个变化的 20Hz 量，
            // 与 60fps 的 renderBodyYaw 相减会产生每帧抖动）。
            if (main != null) {
                float mainRel = net.minecraft.util.math.MathHelper.wrapDegrees(
                        this.renderBodyYaw - entity.rotationYaw);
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
    private float renderTorsoRel = 0.0F;
    private float renderPitch = 0.0F;
}
