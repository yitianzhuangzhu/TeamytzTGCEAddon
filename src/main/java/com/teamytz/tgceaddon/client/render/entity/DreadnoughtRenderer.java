package com.teamytz.tgceaddon.client.render.entity;

import com.teamytz.tgceaddon.client.models.DreadnoughtModel;
import com.teamytz.tgceaddon.entities.partner.EntityDreadnoughtPartner;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;

/**
 * 无畏机甲伙伴渲染器（v2 重建，M1）。
 */
public class DreadnoughtRenderer extends GeoEntityRenderer<EntityDreadnoughtPartner> {

    public DreadnoughtRenderer(RenderManager renderManager) {
        super(renderManager, new DreadnoughtModel());
        this.shadowSize = 0.8F;
    }

    @Override
    public ResourceLocation getTextureLocation(EntityDreadnoughtPartner entity) {
        return this.modelProvider.getTextureLocation(entity);
    }
}
