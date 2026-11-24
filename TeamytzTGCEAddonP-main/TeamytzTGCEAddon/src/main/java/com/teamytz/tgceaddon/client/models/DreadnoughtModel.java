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

            float torsoRel = net.minecraft.util.math.MathHelper.wrapDegrees(
                    entity.getAimYaw() - entity.renderYawOffset);
            float targetPitch = entity.getAimPitch();

            // 0.61.1 相对角改用 **renderYawOffset** 计算（模型整体旋转的实际渲染基准）。
            // 之前用 rotationYaw：模型整体按 renderYawOffset（原版对它 0.3/tick 平滑）旋转，
            // 骨骼却按 rotationYaw 补偿 → 两个基准错开，转动时互相拉扯 = 抽搐/回弹。
            // 0.60.1 **帧间插值**：服务端 aimYaw 只有 20Hz（每 tick 同步一次），
            // 而渲染是 60fps —— 直接使用会看到 20Hz 的步进（"一顿一顿"）。
            // 这里在客户端按帧向目标值插值，视觉上就连续了。
            if (this.renderEntityId != entity.getEntityId()) {
                this.renderEntityId = entity.getEntityId();
                this.renderTorsoRel = torsoRel;
                this.renderPitch = targetPitch;
            } else {
                this.renderTorsoRel += net.minecraft.util.math.MathHelper.wrapDegrees(
                        torsoRel - this.renderTorsoRel) * RENDER_SMOOTH;
                this.renderPitch += (targetPitch - this.renderPitch) * RENDER_SMOOTH;
            }

            float torsoRad = (float) Math.toRadians(DreadnoughtRig.TORSO_SIGN * this.renderTorsoRel);
            float pitchRad = (float) Math.toRadians(DreadnoughtRig.PITCH_SIGN * this.renderPitch);

            // 0.60.3：**根骨骼 main 也必须接管**。
            // 实测 animation.turn 对 main 有 rotation+position 关键帧（等于动画自己在做转身），
            // 与代码的 1°/tick 转向叠加 → 抽搐 + 转不到位。
            // 清零后：动画只驱动腿（leg_l/leg_r/2/3/4/6/7/8），转身完全由代码控制。
            if (main != null) {
                main.setRotationX(0.0F);
                main.setRotationY(0.0F);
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
    private float renderTorsoRel = 0.0F;
    private float renderPitch = 0.0F;
}
