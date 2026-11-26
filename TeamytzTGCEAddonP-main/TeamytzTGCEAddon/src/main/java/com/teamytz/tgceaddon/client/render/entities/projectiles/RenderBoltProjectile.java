package com.teamytz.tgceaddon.client.render.entities.projectiles;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.projectiles.BoltProjectile;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import techguns.client.render.entities.projectiles.RenderGenericProjectile;
import techguns.entities.projectiles.GenericProjectile;

/**
 * 爆弹弹丸渲染器（0.74.0 —— **自绘几何体**，最可靠方案）。
 *
 * <h3>为什么不再走模型系统</h3>
 * <p>先后试过两条路，都不稳：</p>
 * <ol>
 *   <li>手写 {@code ModelBase}：能画出来，但朝向/枢轴难调；</li>
 *   <li>{@code ModelLoaderRegistry.bake()} + {@code BakedQuad}（科技枪 40mm 的做法）：
 *       加载成功、日志无错，但弹丸完全不可见 —— bake 出的 UV 走图集坐标，与实体渲染阶段
 *       绑定的纹理/图集状态不一致，排查成本高。</li>
 * </ol>
 * <p>改成<b>直接往 Tessellator 里写 6 个面</b>：顶点、UV、法线全部自己给定，
 * 纹理直接绑定 {@code textures/entity/bolter_ammo.png}，不依赖模型 JSON / 图集 / bake。
 * <b>没有中间环节，就没有中间环节的问题。</b></p>
 *
 * <h3>几何（源自 bolter_ammo.bbmodel）</h3>
 * <pre>
 *   x: -0.5 .. 0.5   （1 单位宽）
 *   y: -0.5 .. 0.5   （1 单位高，居中）
 *   z: -1.5 .. 1.5   （3 单位长）
 * </pre>
 * <p>1 单位 = 1/16 格，乘以 {@link #SCALE} 输出。</p>
 */
@SideOnly(Side.CLIENT)
public class RenderBoltProjectile extends RenderGenericProjectile<BoltProjectile> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TGCEAddon.MODID, "textures/entity/bolter_ammo.png");

    /** 缩放倍率（1.0 = 原始 6cm 粗，飞行中不可见；3.0 ≈ 18cm） */
    private static final float SCALE = 3.0F;

    /** true = 黄色弹尖朝向玩家（发射者），false = 朝飞行方向 */
    private static final boolean TIP_FACING_SHOOTER = true;

    private static boolean hasLogged = false;

    public RenderBoltProjectile(RenderManager renderManager) {
        super(renderManager);
        if (!hasLogged) {
            TGCEAddon.getLogger().info("RenderBoltProjectile 已创建（自绘几何体渲染）");
            hasLogged = true;
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(GenericProjectile entity) {
        return TEXTURE;
    }

    @Override
    public void doRender(BoltProjectile entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        if (entity == null || entity.ticksExisted < 1) {
            return;
        }

        GlStateManager.pushMatrix();
        try {
            this.bindTexture(TEXTURE);
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.disableCull();
            GlStateManager.enableRescaleNormal();

            double ix = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partialTicks;
            double iy = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partialTicks;
            double iz = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partialTicks;
            GlStateManager.translate(x + (entity.posX - ix), y + (entity.posY - iy), z + (entity.posZ - iz));

            float[] dir = this.resolveDirection(entity);
            GlStateManager.rotate(180.0F - dir[0], 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(dir[1], 1.0F, 0.0F, 0.0F);
            if (TIP_FACING_SHOOTER) {
                GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            }

            float s = 0.0625F * SCALE;
            GlStateManager.scale(s, s, s);

            this.renderBox();
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[爆弹] 弹丸渲染失败", t);
        } finally {
            GlStateManager.disableRescaleNormal();
            GlStateManager.enableCull();
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    /** 画 1×1×3 长方体（模型单位 = 1/16 格）；纹理 16×16，内容在左上区域，UV 取 0~0.5 */
    private void renderBox() {
        final float x0 = -0.5F;
        final float x1 = 0.5F;
        final float y0 = -0.5F;
        final float y1 = 0.5F;
        final float z0 = -1.5F;
        final float z1 = 1.5F;
        final float u0 = 0.0F;
        final float u1 = 0.5F;
        final float v0 = 0.0F;
        final float v1 = 0.25F;

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder b = tessellator.getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_NORMAL);

        // 北 (-Z)
        b.pos(x0, y0, z0).tex(u1, v1).normal(0.0F, 0.0F, -1.0F).endVertex();
        b.pos(x1, y0, z0).tex(u0, v1).normal(0.0F, 0.0F, -1.0F).endVertex();
        b.pos(x1, y1, z0).tex(u0, v0).normal(0.0F, 0.0F, -1.0F).endVertex();
        b.pos(x0, y1, z0).tex(u1, v0).normal(0.0F, 0.0F, -1.0F).endVertex();

        // 南 (+Z)
        b.pos(x1, y0, z1).tex(u1, v1).normal(0.0F, 0.0F, 1.0F).endVertex();
        b.pos(x0, y0, z1).tex(u0, v1).normal(0.0F, 0.0F, 1.0F).endVertex();
        b.pos(x0, y1, z1).tex(u0, v0).normal(0.0F, 0.0F, 1.0F).endVertex();
        b.pos(x1, y1, z1).tex(u1, v0).normal(0.0F, 0.0F, 1.0F).endVertex();

        // 西 (-X)
        b.pos(x0, y0, z1).tex(u1, v1).normal(-1.0F, 0.0F, 0.0F).endVertex();
        b.pos(x0, y0, z0).tex(u0, v1).normal(-1.0F, 0.0F, 0.0F).endVertex();
        b.pos(x0, y1, z0).tex(u0, v0).normal(-1.0F, 0.0F, 0.0F).endVertex();
        b.pos(x0, y1, z1).tex(u1, v0).normal(-1.0F, 0.0F, 0.0F).endVertex();

        // 东 (+X)
        b.pos(x1, y0, z0).tex(u1, v1).normal(1.0F, 0.0F, 0.0F).endVertex();
        b.pos(x1, y0, z1).tex(u0, v1).normal(1.0F, 0.0F, 0.0F).endVertex();
        b.pos(x1, y1, z1).tex(u0, v0).normal(1.0F, 0.0F, 0.0F).endVertex();
        b.pos(x1, y1, z0).tex(u1, v0).normal(1.0F, 0.0F, 0.0F).endVertex();

        // 顶 (+Y)
        b.pos(x0, y1, z1).tex(u1, v1).normal(0.0F, 1.0F, 0.0F).endVertex();
        b.pos(x1, y1, z1).tex(u0, v1).normal(0.0F, 1.0F, 0.0F).endVertex();
        b.pos(x1, y1, z0).tex(u0, v0).normal(0.0F, 1.0F, 0.0F).endVertex();
        b.pos(x0, y1, z0).tex(u1, v0).normal(0.0F, 1.0F, 0.0F).endVertex();

        // 底 (-Y)
        b.pos(x0, y0, z0).tex(u1, v1).normal(0.0F, -1.0F, 0.0F).endVertex();
        b.pos(x1, y0, z0).tex(u0, v1).normal(0.0F, -1.0F, 0.0F).endVertex();
        b.pos(x1, y0, z1).tex(u0, v0).normal(0.0F, -1.0F, 0.0F).endVertex();
        b.pos(x0, y0, z1).tex(u1, v0).normal(0.0F, -1.0F, 0.0F).endVertex();

        tessellator.draw();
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
