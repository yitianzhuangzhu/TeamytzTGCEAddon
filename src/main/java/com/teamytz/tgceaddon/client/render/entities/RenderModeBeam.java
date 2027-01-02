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
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import techguns.client.render.TGRenderHelper;
import techguns.client.render.TGRenderHelper.RenderType;
import techguns.util.MathUtil;

import com.teamytz.tgceaddon.entities.projectiles.ModeBeamProjectile;

/**
 * 相位光束的渲染器 —— 只画中间的中心光束（不画科技枪 NDR 的螺旋带）。
 *
 * <p>1.24.1 修复：第一人称下光束整体向左偏（命中/准星正确，只有画出来的光束方向歪了）。
 * 根因是旧代码自写的 view bobbing 补偿写错了：用<b>累计行走距离</b>
 * {@code player.distanceWalkedModified}（而不是每 tick 的位移增量）直接旋转矩阵，
 * 走/飞得越远，光束就被绕镜头越转越偏。现改为科技枪原版 {@code RenderNDRProjectile.setupViewBobbing}
 * 的写法（用 {@code distanceWalkedModified - prevDistanceWalkedModified} 与 cameraYaw/cameraPitch
 * 插值，且以 renderViewEntity 为准），光束方向与第一人称视角/准星严格一致。</p>
 *
 * <p>同时撤销 1.24.0 临时加入的 NDR 螺旋带（用户要的是原来的中心光束外观）。</p>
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
        if (entity.maxTicks <= 0 || entity.distance <= 0.0D) {
            return;
        }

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
            // 与科技枪原版一致的视点摇晃补偿；旧代码把累计距离当角度旋转矩阵，导致光束越走越偏左
            setupViewBobbing(partialTicks);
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

    /** 与科技枪 RenderNDRProjectile.setupViewBobbing 一致的视点摇晃补偿 */
    private void setupViewBobbing(float partialTicks) {
        if (Minecraft.getMinecraft().getRenderViewEntity() instanceof EntityPlayer) {
            EntityPlayer entityplayer = (EntityPlayer) Minecraft.getMinecraft().getRenderViewEntity();
            float f1 = entityplayer.distanceWalkedModified - entityplayer.prevDistanceWalkedModified;
            float f2 = -(entityplayer.distanceWalkedModified + f1 * partialTicks);
            float f3 = entityplayer.prevCameraYaw + (entityplayer.cameraYaw - entityplayer.prevCameraYaw) * partialTicks;
            float f4 = entityplayer.prevCameraPitch + (entityplayer.cameraPitch - entityplayer.prevCameraPitch) * partialTicks;

            float F1 = -1.0F;
            float F2 = -1.0F;

            GlStateManager.translate(MathHelper.sin(f2 * (float) Math.PI) * f3 * 0.5F * F1,
                    -Math.abs(MathHelper.cos(f2 * (float) Math.PI) * f3) * F2, 0.0F);
            GlStateManager.rotate(MathHelper.sin(f2 * (float) Math.PI) * f3 * 3.0F, 0.0F, 0.0F, 1.0F);
            GlStateManager.rotate(Math.abs(MathHelper.cos(f2 * (float) Math.PI - 0.2F) * f3) * 5.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(f4, 1.0F, 0.0F, 0.0F);
        }
    }
}
