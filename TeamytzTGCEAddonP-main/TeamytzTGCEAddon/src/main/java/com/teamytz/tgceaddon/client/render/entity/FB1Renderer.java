package com.teamytz.tgceaddon.client.render.entity;

import com.teamytz.tgceaddon.client.models.FB1Model;
import com.teamytz.tgceaddon.entities.EntityFB;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;

/**
 * FB 战斗机 Boss 渲染器（Phase A）。
 * 模型缩放已烘进 geo 坐标（0.75），这里不额外缩放。
 */
public class FB1Renderer extends GeoEntityRenderer<EntityFB> {

    public FB1Renderer(RenderManager renderManager) {
        super(renderManager, new FB1Model());
        this.shadowSize = 1.5F;
    }

    @Override
    public ResourceLocation getTextureLocation(EntityFB entity) {
        return this.modelProvider.getTextureLocation(entity);
    }

    /**
     * GeoEntityRenderer 默认只按实体 yaw 旋转（180-yaw），不会把 rotationPitch/滚转应用到模型；
     * 对飞机需要整个机体跟着飞行姿态俯仰/滚转，否则爬升、盘旋看起来永远平飞。
     */
    @Override
    protected void applyRotations(EntityFB entity, float ageInTicks, float rotationYaw, float partialTicks) {
        super.applyRotations(entity, ageInTicks, rotationYaw, partialTicks);
        float pitch = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partialTicks;
        GlStateManager.rotate(-pitch, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(-entity.getVisualBankDeg(), 0.0F, 0.0F, 1.0F);
    }
}
