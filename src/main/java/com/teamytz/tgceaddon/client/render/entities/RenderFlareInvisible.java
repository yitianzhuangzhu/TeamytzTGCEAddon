package com.teamytz.tgceaddon.client.render.entities;

import com.teamytz.tgceaddon.entities.EntityFlare;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;

/**
 * 1.14.9：热诱弹实体本身不可见，只显示附着的白烟粒子系统。
 * 注册空渲染器，避免某些环境（OptiFine/默认兜底）给无渲染器实体画白色方块。
 */
public class RenderFlareInvisible extends Render<EntityFlare> {

    public RenderFlareInvisible(RenderManager renderManager) {
        super(renderManager);
    }

    @Override
    public void doRender(EntityFlare entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        // 实体本体不渲染；白烟由 TGCE_FLARE_SMOKE 粒子系统负责
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityFlare entity) {
        return TextureMap.LOCATION_BLOCKS_TEXTURE;
    }
}
