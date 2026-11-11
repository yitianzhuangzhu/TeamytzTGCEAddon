package com.teamytz.tgceaddon.client.render.entities;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import techguns.client.render.TGRenderHelper;
import techguns.client.render.TGRenderHelper.RenderType;
import techguns.util.MathUtil;

import com.teamytz.tgceaddon.entities.projectiles.ModeBeamProjectile;

/**
 * 相位光束的渲染器（0.48.0）—— **只画中间的射线**。
 *
 * <p>科技枪自带的 {@code RenderNDRProjectile} 除了射线还会画一圈圈缠绕的螺旋带；
 * 这里照抄它的射线部分（同样用 nukebeam 的 17 帧动画 + ADDITIVE 混合），
 * 把螺旋整段去掉，所以只剩一条光束。</p>
 */
public class RenderModeBeam extends Render<ModeBeamProjectile> {

    private static final ResourceLocation BEAM_TEXTURE =
            new ResourceLocation("techguns:textures/fx/nukebeam.png");

    /** 光束基础宽度（和科技枪 NDR 一致） */
    private final double laserWidth = 3.0D;

    public RenderModeBeam(RenderManager renderManager) {
        super(renderManager);
    }

    @Override
    protected ResourceLocation getEntityTexture(ModeBeamProjectile entity) {
        return BEAM_TEXTURE;
    }

    @Override
    public void doRender(ModeBeamProjectile entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            return;
        }
        Entity shooterEntity = mc.world.getEntityByID(entity.shooterID);
        if (!(shooterEntity instanceof EntityLivingBase)) {
            return;
        }
        EntityLivingBase shooter = (EntityLivingBase) shooterEntity;

        float prog = ((float) entity.ticksExisted + partialTicks) / (float) entity.maxTicks;
        double distance = entity.distance;

        // 光束起点：射手（第一人称就是自己，需要按视角修正到枪口位置）
        double sx = shooter.posX - mc.player.posX;
        double sy = shooter.posY + shooter.getEyeHeight() - mc.player.posY;
        double sz = shooter.posZ - mc.player.posZ;

        float pitch = MathUtil.interpolateRotation(shooter.prevRotationPitch, shooter.rotationPitch, partialTicks);
        float yaw = MathUtil.interpolateRotation(shooter.prevRotationYawHead, shooter.rotationYawHead, partialTicks);

        boolean firstPersonSelf = shooter == mc.player && mc.gameSettings.thirdPersonView == 0;
        if (!firstPersonSelf) {
            sx -= MathHelper.cos(shooter.rotationYaw / 180.0F * (float) Math.PI) * 0.16F;
            sy = sy + 0.1D + entity.get3PYOffset();
            sz -= MathHelper.sin(shooter.rotationYaw / 180.0F * (float) Math.PI) * 0.16F;
        }

        this.bindEntityTexture(entity);

        GlStateManager.pushMatrix();
        GlStateManager.translate(sx, sy, sz);
        GlStateManager.rotate(-(yaw - 90.0F), 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(pitch, 0.0F, 0.0F, 1.0F);
        GlStateManager.translate(0.0D, -0.08D, -0.12D);

        if (firstPersonSelf && mc.gameSettings.viewBobbing) {
            // 与科技枪原版一致：第一人称下的视点摇晃补偿
            float f1 = mc.player.distanceWalkedModified;
            float f2 = -(mc.player.distanceWalkedModified * (float) Math.PI / 180.0F);
            GlStateManager.rotate(f1 * 1.5F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(f2 * 2.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(f2 * 4.0F, 0.0F, 0.0F, 1.0F);
        }

        // 往前挪一点，避免光束从镜头里冒出来
        GlStateManager.translate(-0.25D, 0.0D, 0.0D);
        distance += 0.25D;

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        float scale = 0.0125F;

        distance *= 80.0D;
        float rotX = 45.0F + prog * 360.0F;
        GlStateManager.rotate(rotX + 90.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(scale, scale, scale);

        // 与 NDR 相同的宽度曲线：出生和消失时收细，中间最粗
        double width = laserWidth * Math.sin(Math.sqrt(prog) * Math.PI) * 2.0D;
        float brightness = (float) Math.sin(Math.sqrt(prog) * Math.PI);

        // 17 帧竖排动画
        double uvScale = 2.0D;
        int numFrames = 17;
        float frameTime = 0.5F;
        double u = distance / (laserWidth * 8.0 * uvScale);
        int frame = (int) ((((float) entity.ticksExisted + partialTicks) * frameTime) % numFrames);
        double v1 = (1.0D / (double) numFrames) * (double) frame;
        double v2 = (1.0D / (double) numFrames) * (double) (frame + 1);

        TGRenderHelper.enableBlendMode(RenderType.ADDITIVE);
        GlStateManager.disableCull();
        GlStateManager.enableRescaleNormal();

        // 两片十字面片组成"光柱"，没有螺旋
        for (int i = 0; i < 2; ++i) {
            GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.glNormal3f(0.0F, 0.0F, scale);

            buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
            buffer.pos(-distance, -width, 0.0D).tex(0.0D + i, v1).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            buffer.pos(0.0D, -width, 0.0D).tex(u + i, v1).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            buffer.pos(0.0D, width, 0.0D).tex(u + i, v2).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            buffer.pos(-distance, width, 0.0D).tex(0.0D + i, v2).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            tessellator.draw();
        }

        GlStateManager.disableRescaleNormal();
        GlStateManager.enableCull();
        TGRenderHelper.disableBlendMode(RenderType.ADDITIVE);
        GlStateManager.popMatrix();
    }
}
