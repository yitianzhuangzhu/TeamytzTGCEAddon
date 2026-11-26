package com.teamytz.tgceaddon.client.render.entities.projectiles;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.projectiles.BoltProjectile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.common.model.TRSRTransformation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import techguns.client.render.entities.projectiles.RenderGenericProjectile;
import techguns.entities.projectiles.GenericProjectile;

import java.util.List;

/**
 * 爆弹弹丸渲染器（模型渲染，0.73.0）。
 *
 * <h3>照抄科技枪 40mm 榴弹的做法</h3>
 * <p>参考 {@code techguns.client.render.entities.projectiles.RenderGrenade40mmProjectile}：
 * 把 {@code models/item/*.json} 用 {@link ModelLoaderRegistry#getModelOrLogError} + {@code bake(...)}
 * 烘成 {@link IBakedModel}，然后在 {@code doRender} 里直接渲染它的 {@link BakedQuad}。
 * 这是科技枪自己渲染弹药模型的官方模式 —— 模型坐标系与 UV 完全由 JSON 决定，
 * 比手写 {@code ModelBase} 可靠（之前自己画模型的朝向问题就是这样来的）。</p>
 *
 * <h3>朝向</h3>
 * <p>用**实际速度方向**（motion）推导 yaw/pitch：科技枪的投射物不保证更新
 * {@code rotationYaw}，用它会让模型朝向错误。模型 JSON 的长轴沿 +Z，正面朝 -Z，
 * 与 MC 实体朝向约定一致。</p>
 */
@SideOnly(Side.CLIENT)
public class RenderBoltProjectile extends RenderGenericProjectile<BoltProjectile> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TGCEAddon.MODID, "textures/entity/bolter_ammo.png");
    /**
     * 0.73.1：直接用 ResourceLocation 指向 {@code models/item/bolter_ammo.json}。
     * 之前用 {@code ModelResourceLocation("tgceaddon:bolter_ammo", "inventory")} 会被当成
     * blockstates 解析（日志里 VariantLoader 报错），导致模型加载失败、弹丸不显示。
     */
    private static final ResourceLocation MODEL_RL =
            new ResourceLocation(TGCEAddon.MODID, "item/bolter_ammo");

    /** 模型缩放倍率：模型原始尺寸 1×1×3 单位（6cm×6cm×19cm）太小看不见，放大 3 倍 */
    private static final float SCALE = 3.0F;

    private static IBakedModel bakedModel;
    private static boolean hasLogged = false;

    /** 由 ClientProxy 在模型加载阶段调用（与科技枪 initModel 同职责） */
    public static void initModel() {
        try {
            bakedModel = ModelLoaderRegistry
                    .getModelOrLogError(MODEL_RL, "无法加载爆弹弹丸模型 " + MODEL_RL)
                    .bake(TRSRTransformation.identity(), DefaultVertexFormats.ITEM,
                            location -> Minecraft.getMinecraft().getTextureMapBlocks()
                                    .getAtlasSprite(location.toString()));
            TGCEAddon.getLogger().info("[爆弹] 弹丸模型烘焙完成");
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[爆弹] 弹丸模型烘焙失败", t);
        }
    }

    public RenderBoltProjectile(RenderManager renderManager) {
        super(renderManager);
        if (!hasLogged) {
            TGCEAddon.getLogger().info("RenderBoltProjectile 已创建（IBakedModel 模型渲染）");
            hasLogged = true;
        }
    }

    /**
     * 0.73.2：bake 出来的 BakedQuad 的 UV 是**图集（atlas）坐标**，
     * 所以这里必须返回方块图集，而不是单独的 entity 纹理 ——
     * 否则 UV 与绑定的纹理对不上，弹丸会完全看不见。
     */
    @Override
    protected ResourceLocation getEntityTexture(GenericProjectile entity) {
        return net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE;
    }

    @Override
    public void doRender(BoltProjectile entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        if (entity == null || entity.ticksExisted < 2 || bakedModel == null) {
            return;
        }

        GlStateManager.pushMatrix();
        try {
            this.bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.disableLighting();
            GlStateManager.disableCull();

            double ix = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partialTicks;
            double iy = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partialTicks;
            double iz = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partialTicks;
            GlStateManager.translate(x + (entity.posX - ix), y + (entity.posY - iy), z + (entity.posZ - iz));

            float[] dir = this.resolveDirection(entity);
            GlStateManager.rotate(180.0F - dir[0], 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(dir[1], 1.0F, 0.0F, 0.0F);

            // JSON 模型是 0..16 方块坐标、长轴沿 +Z（0..48）→ 缩放到格并居中
            GlStateManager.scale(0.0625F * SCALE, 0.0625F * SCALE, 0.0625F * SCALE);
            GlStateManager.translate(-8.0F, -8.0F, -16.0F);

            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder buffer = tessellator.getBuffer();
            buffer.begin(7, DefaultVertexFormats.ITEM);
            for (EnumFacing facing : EnumFacing.values()) {
                this.renderQuads(buffer, bakedModel.getQuads(null, facing, 0L));
            }
            this.renderQuads(buffer, bakedModel.getQuads(null, null, 0L));
            tessellator.draw();
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[爆弹] 弹丸渲染失败", t);
        } finally {
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            RenderHelper.enableStandardItemLighting();
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
        }
    }

    private void renderQuads(BufferBuilder buffer, List<BakedQuad> quads) {
        if (quads == null || quads.isEmpty()) {
            return;
        }
        for (BakedQuad quad : quads) {
            buffer.addVertexData(quad.getVertexData());
        }
    }

    /** {yaw, pitch}；MC 约定：yaw 时前方 = (-sin yaw, cos yaw)，pitch 正为向上 */
    private float[] resolveDirection(BoltProjectile entity) {
        double dx = entity.motionX;
        double dy = entity.motionY;
        double dz = entity.motionZ;
        if (dx * dx + dy * dy + dz * dz < 1.0E-8D) {
            dx = entity.posX - entity.lastTickPosX;
            dy = entity.posY - entity.lastTickPosY;
            dz = entity.posZ - entity.lastTickPosZ;
        }
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1.0E-6D && Math.abs(dy) < 1.0E-6D) {
            return new float[]{entity.rotationYaw, entity.rotationPitch};
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(dy, Math.max(horiz, 1.0E-6D)));
        return new float[]{yaw, pitch};
    }
}
