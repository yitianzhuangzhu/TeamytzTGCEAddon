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
            // 0.81.5：枪管滚转骨骼（第三段旋转动画驱动它）
            IBone roll = this.getAnimationProcessor().getBone("roll");

            if (!this.hierarchyLogged) {
                this.hierarchyLogged = true;
                TGCEAddon.getLogger().info("[机甲][层级] main={} body={} minigun={} arm_l={}",
                        main == null ? "缺失" : main.getName(),
                        body == null ? "缺失" : body.getName(),
                        minigun == null ? "缺失" : minigun.getName(),
                        armL == null ? "缺失" : armL.getName());
            }

            // 0.70.0：**唯一朝向来源 = DATA_BODY_YAW**。
            // 服务端已把 rotationYaw 冻结（移动改成自己写 motion，不再依赖 travel 的方向），
            // 所以 entity.rotationYaw 在客户端是个**恒定**基准 —— 原版那个"约 11° 才同步一次"
            // 的跳变彻底消失，main 的补偿量单调连续，不抖。
            // 0.69.1 注释（历史）：**单一数据源**。服务端 bodyYaw 恒等于 rotationYaw，
            // 所以只需要一条平滑量 renderBodyYaw（追踪 DATA_BODY_YAW）。
            // 之前同时追踪 DATA_BODY_YAW 和 rotationYaw 两条通道 —— 两个包的到达帧不同，
            // 两个平滑量互相追不上 → main 的补偿量每帧正负跳变 = 原地转向时抖动。
            if (this.renderEntityId != entity.getEntityId()) {
                this.renderEntityId = entity.getEntityId();
                this.renderBodyYaw = entity.getBodyYaw();
                this.renderTorsoRel = 0.0F;
                this.renderPitch = entity.getAimPitch();
            } else {
                this.renderBodyYaw += net.minecraft.util.math.MathHelper.wrapDegrees(
                        entity.getBodyYaw() - this.renderBodyYaw) * RENDER_SMOOTH;
            }

            float targetPitch = entity.getAimPitch();
            this.renderPitch += (targetPitch - this.renderPitch) * RENDER_SMOOTH;
            float pitchRad = (float) Math.toRadians(DreadnoughtRig.PITCH_SIGN * this.renderPitch);

            // 0.80.1：**无目标时保持上半身姿态**，不再把 renderTorsoRel 归零。
            //
            // 之前这里 `renderTorsoRel = 0` → 服务端虽然已经不再归位，但客户端渲染仍然
            // 立刻把上半身转回身体正前方 —— 就是用户看到的"一瞬间面向目标、又一瞬间回正"。
            // 现在无目标时什么都不改，上半身停在最后的瞄准方向。
            boolean hasTarget = entity.hasAimTarget();
            if (hasTarget) {
                float torsoRel = net.minecraft.util.math.MathHelper.wrapDegrees(
                        entity.getAimYaw() - this.renderBodyYaw);
                this.renderTorsoRel += net.minecraft.util.math.MathHelper.wrapDegrees(
                        torsoRel - this.renderTorsoRel) * RENDER_SMOOTH;
            }
            float torsoRad = (float) Math.toRadians(DreadnoughtRig.TORSO_SIGN * this.renderTorsoRel);

            // 根骨骼 main：把模型从"原版瞬时 rotationYaw"补到"本帧的平滑值"。
            // 两边都来自同一通道 → 补偿量单调连续，原地转向不抖。
            if (main != null) {
                // rotationYaw 恒定 → 基准稳定，补偿量只随 renderBodyYaw 平滑变化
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
                // 0.84.0：火焰喷射器激活时左臂抬到固定喷射角（Rig.FLAME_ARM_PITCH），
                // 否则仍然跟随瞄准仰角。
                float armPitch = entity.flameActive
                        ? (float) Math.toRadians(DreadnoughtRig.FLAME_ARM_PITCH)
                        : pitchRad;
                armL.setRotationX(armPitch);
                armL.setRotationY(0.0F);
                armL.setRotationZ(0.0F);
            }

            // 0.81.5：**枪管滚转骨骼接管**。
            // 旋转动画的 roll 关键帧是 0->360 / 0->1080 / 0->360，切换或结束时
            // GeckoLib 在 360 与 0 之间插值 → 看起来"快速反转一圈"。
            // 360° 与 0° 视觉等价，所以战斗通道回到空闲（IDLE=0）时直接把枪管角度
            // 钉在 0，禁止任何插值画出反向旋转。
            if (roll != null && entity.getCombatAnim() == 0) {
                roll.setRotationZ(0.0F);
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[机甲] setLivingAnimations 失败", t);
        }
    }

    /** 帧间插值系数（每个渲染帧向目标值靠近的比例） */
    private static final float RENDER_SMOOTH = 0.22F;

    private boolean hierarchyLogged = false;
    private int renderEntityId = Integer.MIN_VALUE;
    /** 平滑追踪 entity.rotationYaw（原版同步基准，含 11° 跳变） */
    private float renderBodyYaw = 0.0F;
    private float renderTorsoRel = 0.0F;
    private float renderPitch = 0.0F;
}