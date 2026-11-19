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
        // M1：不干预骨骼。M2 在这里实现覆盖赋值。
    }
}
