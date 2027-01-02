package com.teamytz.tgceaddon.client.render.entity;

import com.teamytz.tgceaddon.client.models.WingmanModel;
import com.teamytz.tgceaddon.entities.EntityWingman;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;

/**
 * 1.29.0：FB 无人僚机渲染器（GeckoLib，与 FB1Renderer 同一套姿态变换与缩放）。
 *
 * <p>模型变换与 FB1Renderer 完全一致：
 * {@code Ry(180-yaw)·Rx(-pitch)·Rz(-bank)·S(0.75)·T(0,-1.625,1.65625)}；
 * 贴图按 variant（1..3）由 {@link WingmanModel} 选择；尾焰由模型自带 group* 骨骼闪烁，
 * 不额外生成粒子（僚机体型/位置与 FB 相同，共用机背激光炮口换算坐标系）。</p>
 */
public class WingmanRenderer extends GeoEntityRenderer<EntityWingman> {

    public WingmanRenderer(RenderManager renderManager) {
        super(renderManager, new WingmanModel());
        this.shadowSize = 1.2F;
    }

    @Override
    public ResourceLocation getTextureLocation(EntityWingman entity) {
        return this.modelProvider.getTextureLocation(entity);
    }

    /** 僚机为小型目标，始终渲染不剔除 */
    @Override
    protected boolean isVisible(EntityWingman entity) {
        return true;
    }

    /** 死亡时不倒地旋转，保持最后飞行姿态 */
    @Override
    protected float getDeathMaxRotation(EntityWingman entity) {
        return 0.0F;
    }

    @Override
    protected void applyRotations(EntityWingman entity, float ageInTicks, float rotationYaw, float partialTicks) {
        super.applyRotations(entity, ageInTicks, rotationYaw, partialTicks);
        float pitch = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partialTicks;
        GlStateManager.rotate(-pitch, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(-entity.getVisualBankDeg(), 0.0F, 0.0F, 1.0F);
        GlStateManager.scale(0.75F, 0.75F, 0.75F);
        GlStateManager.translate(0.0F, -1.625F, 1.65625F);
    }
}
