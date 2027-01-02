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
 * <p>资源：geo/fb1.geo.json（Blockbench 直接导出的原始 Bedrock 几何，保持原始 cube size，
 * 以便 GeckoLib 的 box UV 按原始尺寸计算贴图面；0.75 缩放/贴脚底/居中在 FB1Renderer 里做）、
 * animations/fb1.animation.json、
 * textures/entity/fb1/texturefinalboss.png。</p>
 *
 * <p>1.13.3：取消机翼前后掠动画（机翼保持 geo 默认姿态）；不依赖动画控制器，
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
