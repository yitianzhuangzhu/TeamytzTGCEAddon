package com.teamytz.tgceaddon.client.render.entities;

import java.util.Random;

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
import net.minecraft.util.math.Vec2f;
import techguns.client.render.TGRenderHelper;
import techguns.client.render.TGRenderHelper.RenderType;
import techguns.util.MathUtil;

import com.teamytz.tgceaddon.entities.projectiles.ModeBeamProjectile;

/**
 * 相位光束的渲染器。
 *
 * <p>1.24.0 修复：之前（0.48.0 起）这里只保留了科技枪 NDR 光束的「中间射线」十字面片、
 * 把包在外面的螺旋带整段删掉了，导致第一人称下只剩一条宽而平的半透明面片（近处透视拉宽、
 * 看起来像一个大三角光锥），和科技枪原版 NDR 光束（螺旋缠绕 + 中心光束，见对比图第二张）完全不像。</p>
 *
 * <p>现在恢复为科技枪 {@code RenderNDRProjectile} 的完整渲染：17 帧 nukebeam 中心光束十字面片 +
 * 绕光束旋转的螺旋带（含出生/消失的宽窄曲线、亮度曲线、随机螺旋相位），并使用其原版
 * {@code setupViewBobbing} 保证第一人称视点摇晃时光束与枪口对齐。</p>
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
        Entity e = mc.player.world.getEntityByID(entity.shooterID);
        if (!(e instanceof EntityLivingBase)) {
            return;
        }
        EntityLivingBase shooter = (EntityLivingBase) e;
        if (entity.maxTicks <= 0 || entity.distance <= 0.0D) {
            return;
        }

        Random rand = new Random(entity.getEntityId());
        double distance = entity.distance;
        float prog = ((float) entity.ticksExisted + partialTicks) / (float) entity.maxTicks;
        double width = laserWidth * Math.sin(Math.sqrt(prog) * Math.PI) * 2.0D;

        this.bindEntityTexture(entity);

        double sx = shooter.posX - mc.player.posX;
        double sy = shooter.posY + shooter.getEyeHeight() - mc.player.posY;
        double sz = shooter.posZ - mc.player.posZ;

        float pitch = MathUtil.interpolateRotation(shooter.prevRotationPitch, shooter.rotationPitch, partialTicks);
        float yaw = MathUtil.interpolateRotation(shooter.prevRotationYawHead, shooter.rotationYawHead, partialTicks);

        boolean firstPersonSelf = shooter == mc.player && mc.gameSettings.thirdPersonView == 0;
        if (!firstPersonSelf) {
            sx -= MathHelper.cos(shooter.rotationYaw / 180.0F * (float) Math.PI) * 0.16F;
            sy += 0.1D + entity.get3PYOffset();
            sz -= MathHelper.sin(shooter.rotationYaw / 180.0F * (float) Math.PI) * 0.16F;
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(sx, sy, sz);
        GlStateManager.rotate(-(yaw - 90.0F), 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(pitch, 0.0F, 0.0F, 1.0F);
        GlStateManager.translate(0.0D, -0.08D, -0.12D);

        if (firstPersonSelf && mc.gameSettings.viewBobbing) {
            setupViewBobbing(partialTicks);
        }

        // 光束起点向前挪 0.25 格，避免从镜头里冒出来
        GlStateManager.translate(-0.25D, 0.0D, 0.0D);
        distance += 0.25D;

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        float f10 = 0.0125F;

        distance *= 80.0D;
        float rotX = 45.0F + (prog * 360.0F);
        GlStateManager.rotate(rotX + 90.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(f10, f10, f10);

        float brightness = (float) Math.sin(Math.sqrt(prog) * Math.PI);

        // ----- 中间光束（17 帧 nukebeam 动画的十字面片） -----
        double uvScale = 2.0D;
        int numFrames = 17;
        float frameTime = 0.5F; // 每帧持续 tick
        double u = distance / (laserWidth * 8.0D * uvScale);
        int frame = (int) ((((float) entity.ticksExisted + partialTicks) * frameTime) % numFrames);
        double v1 = (1.0D / (double) numFrames) * (double) frame;
        double v2 = (1.0D / (double) numFrames) * (double) (frame + 1);

        TGRenderHelper.enableBlendMode(RenderType.ADDITIVE);
        GlStateManager.disableCull();
        GlStateManager.enableRescaleNormal();

        for (int i = 0; i < 2; ++i) {
            GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.glNormal3f(0.0F, 0.0F, f10);
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
            buffer.pos(-distance, -width, 0.0D).tex(0.0D + i, v1).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            buffer.pos(0.0D, -width, 0.0D).tex(u + i, v1).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            buffer.pos(0.0D, width, 0.0D).tex(u + i, v2).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            buffer.pos(-distance, width, 0.0D).tex(0.0D + i, v2).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
            tessellator.draw();
        }

        // ----- 缠绕螺旋带（科技枪原版 NDR 光束的识别特征） -----
        distance = Math.min(distance, 400.0D); // 螺旋只画前面一段
        int segments = (int) (distance / 8.0D);
        double w = 4.0D; // 螺旋带宽/2
        double angle = Math.PI / 8.0D;
        double prevX = 0.0D;
        double prevY = 0.0D;
        double prevZ = 0.0D;
        double prevu = 0.0D;
        double cos2 = Math.cos((Math.PI - angle) * 0.5D) * 2.0D;
        double angleOffset = rand.nextDouble() * Math.PI * 2.0D;
        uvScale = 8.0D;
        if (segments > 0) {
            double d = distance / segments;
            for (int i = 0; i < segments; i++) {
                double px = -d * i;
                float iprog = (float) i / (float) segments;
                double radius = 0.5D * (1.0D - Math.cos(2.0D * Math.sqrt(iprog) * Math.PI)) * 8.0D;
                Vec2f yz = MathUtil.polarOffsetXZ(0.0F, 0.0F, (float) radius, (float) (angleOffset - angle * i));
                double py = yz.x;
                double pz = yz.y;
                u = prevu + (cos2 * radius / uvScale);

                buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
                buffer.pos(prevX - w, prevY, prevZ).tex(prevu, v2).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
                buffer.pos(px - w, py, pz).tex(u, v2).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
                buffer.pos(px + w, py, pz).tex(u, v1).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
                buffer.pos(prevX + w, prevY, prevZ).tex(prevu, v1).color(1.0F, 1.0F, 1.0F, brightness).endVertex();
                tessellator.draw();

                prevX = px;
                prevY = py;
                prevZ = pz;
                prevu = u;
            }
        }

        GlStateManager.disableRescaleNormal();
        GlStateManager.enableCull();
        TGRenderHelper.disableBlendMode(RenderType.ADDITIVE);
        GlStateManager.popMatrix();
    }

    /** 与科技枪 RenderNDRProjectile 相同的视点摇晃补偿，保证第一人称光束对齐枪口 */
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
