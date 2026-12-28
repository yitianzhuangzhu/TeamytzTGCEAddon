package com.teamytz.tgceaddon.client.models;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.EntityWingman;
import net.minecraft.util.ResourceLocation;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.model.AnimatedGeoModel;

/**
 * 1.29.0：FB 无人僚机 GeckoLib 模型。
 *
 * <p>几何：由 {@code models/entity/boss/fb1/wingman/wingman.bbmodel} 转换的
 * {@code geo/wingman.geo.json}（232 个方块 / 25 根骨骼，与 FB 同在 1024×1024 贴图空间；
 * 转换规则与 fb1.geo.json 相同：镜像 X 轴、box UV 取自 east 面）。</p>
 * <p>三套材质：{@code textures/entity/wingman/wingman1.png} / wingman2 / wingman3，
 * 按 {@link EntityWingman#getVariant()}（1..3）选择。动画沿用 {@code animations/fb1.animation.json}
 * （同名骨骼 wl/wr/group*）；尾焰骨骼 group/group2/group3/group4 按油门闪烁。</p>
 */
public class WingmanModel extends AnimatedGeoModel<EntityWingman> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(TGCEAddon.MODID, "geo/wingman.geo.json");
    private static final ResourceLocation ANIMATIONS =
            new ResourceLocation(TGCEAddon.MODID, "animations/fb1.animation.json");
    private static final ResourceLocation[] TEXTURES = {
            new ResourceLocation(TGCEAddon.MODID, "textures/entity/wingman/wingman1.png"),
            new ResourceLocation(TGCEAddon.MODID, "textures/entity/wingman/wingman2.png"),
            new ResourceLocation(TGCEAddon.MODID, "textures/entity/wingman/wingman3.png")
    };
    private static final String[] FLAME_BONES = {"group", "group2", "group3", "group4"};

    @Override
    public ResourceLocation getModelLocation(EntityWingman entity) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureLocation(EntityWingman entity) {
        int variant = entity == null ? 1 : entity.getVariant();
        return TEXTURES[Math.max(0, Math.min(TEXTURES.length - 1, variant - 1))];
    }

    @Override
    public ResourceLocation getAnimationFileLocation(EntityWingman entity) {
        return ANIMATIONS;
    }

    @Override
    public void setLivingAnimations(EntityWingman entity, Integer uniqueID, AnimationEvent event) {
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
                    scale = ((tick + i + entity.getVariant()) % 4L == 0L) ? 1.0F : 0.0F;
                }
                bone.setScaleX(scale);
                bone.setScaleY(scale);
                bone.setScaleZ(scale);
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[WINGMAN] 模型骨骼动画失败", t);
        }
    }
}
