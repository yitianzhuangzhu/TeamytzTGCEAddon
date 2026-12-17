package com.teamytz.tgceaddon.client.models;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.EntityFB;
import net.minecraft.util.ResourceLocation;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.model.AnimatedGeoModel;

/**
 * FB 战斗机 Boss GeckoLib 模型（Phase A）。
 *
 * <p>资源：geo/fb1.geo.json（由 models/entity/boss/fb1/final_boss.bbmodel 转换，
 * 已把 0.75 渲染缩放与底面/前后居中烘进坐标）、animations/fb1.animation.json、
 * textures/entity/fb1/texturefinalboss.png。</p>
 *
 * <p>Phase A 不依赖动画控制器：机翼按速度在“前掠 52.5°”与“后掠 -22.5°”之间插值，
 * 尾焰组 group/group2/group3/group4 按油门 + 2 tick 相位闪烁。</p>
 */
public class FB1Model extends AnimatedGeoModel<EntityFB> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(TGCEAddon.MODID, "geo/fb1.geo.json");
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TGCEAddon.MODID, "textures/entity/fb1/texturefinalboss.png");
    private static final ResourceLocation ANIMATIONS =
            new ResourceLocation(TGCEAddon.MODID, "animations/fb1.animation.json");

    private static final String[] FLAME_BONES = {"group", "group2", "group3", "group4"};
    /** 机翼前掠角（度，wl 左翼；wr 右翼取反） */
    private static final float WING_FORWARD_DEG = 52.5F;
    /** 机翼后掠角（度，wl 左翼；wr 右翼取反） */
    private static final float WING_BACK_DEG = -22.5F;
    private static final float WING_SWEEP_START_SPEED = 45.0F;
    private static final float WING_SWEEP_END_SPEED = 65.0F;

    @Override
    public ResourceLocation getModelLocation(EntityFB entity) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureLocation(EntityFB entity) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationFileLocation(EntityFB entity) {
        return ANIMATIONS;
    }

    @Override
    public void setLivingAnimations(EntityFB entity, Integer uniqueID, AnimationEvent event) {
        super.setLivingAnimations(entity, uniqueID, event);
        if (entity == null) {
            return;
        }
        try {
            float speed = entity.getVisualSpeed();
            float sweep = Math.max(0.0F,
                    Math.min(1.0F, (speed - WING_SWEEP_START_SPEED) / (WING_SWEEP_END_SPEED - WING_SWEEP_START_SPEED)));
            float wingY = (WING_FORWARD_DEG + (WING_BACK_DEG - WING_FORWARD_DEG) * sweep) * (float) Math.PI / 180.0F;
            IBone wl = this.getAnimationProcessor().getBone("wl");
            IBone wr = this.getAnimationProcessor().getBone("wr");
            if (wl != null) {
                wl.setRotationY(wingY);
            }
            if (wr != null) {
                wr.setRotationY(-wingY);
            }

            boolean flameOn = entity.getVisualThrottle() > 0.05F;
            long tick = entity.ticksExisted / 2L;
            for (int i = 0; i < FLAME_BONES.length; i++) {
                IBone bone = this.getAnimationProcessor().getBone(FLAME_BONES[i]);
                if (bone == null) {
                    continue;
                }
                float scale = 0.0F;
                if (flameOn) {
                    scale = ((tick + i) % 4L == 0L) ? 1.0F : 0.0F;
                }
                bone.setScaleX(scale);
                bone.setScaleY(scale);
                bone.setScaleZ(scale);
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[FB] 模型骨骼动画失败", t);
        }
    }
}
