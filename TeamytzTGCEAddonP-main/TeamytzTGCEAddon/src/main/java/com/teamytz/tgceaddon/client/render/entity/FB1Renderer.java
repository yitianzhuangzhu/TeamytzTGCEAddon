package com.teamytz.tgceaddon.client.render.entity;

import com.teamytz.tgceaddon.client.models.FB1Model;
import com.teamytz.tgceaddon.entities.EntityFB;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;
import techguns.client.ClientProxy;

import java.util.HashMap;
import java.util.Map;

/**
 * FB 战斗机 Boss 渲染器（Phase A）。
 * 模型缩放已烘进 geo 坐标（0.75），这里不额外缩放。
 */
public class FB1Renderer extends GeoEntityRenderer<EntityFB> {

    public FB1Renderer(RenderManager renderManager) {
        super(renderManager, new FB1Model());
        this.shadowSize = 1.5F;
    }

    /** 每个 FB 上一次生成喷气粒子的世界 tick（限制为每游戏 tick 一对，避免按渲染帧狂刷粒子） */
    private final Map<Integer, Long> lastFxTick = new HashMap<>();

    @Override
    public ResourceLocation getTextureLocation(EntityFB entity) {
        return this.modelProvider.getTextureLocation(entity);
    }

    /** 1.13.4：强制渲染，不因可见性判断/优化 mod 跳过 */
    @Override
    protected boolean isVisible(EntityFB entity) {
        return true;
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
        // 1.13.8：geo 使用 Blockbench 原样导出的坐标（不能把 0.75 缩放烘进 cube size！
        // Bedrock/GeckoLib 的 box UV 会用 cube 的 size 推导每个面的 UV 矩形，缩小 cube size
        // 会让贴图整体错位）。缩放、贴脚底、前后居中全部改在这里做：
        // 原模型底面 y=26/16=1.625 格、水平中心 z=-26.5/16=-1.65625 格。
        GlStateManager.scale(0.75F, 0.75F, 0.75F);
        GlStateManager.translate(0.0F, -1.625F, 1.65625F);
    }

    /**
     * 1.13.3：和玩家喷气背包相同的 FlamethrowerTrailFlames 喷气粒子。
     * 位于机体尾部左右两个喷口（模型局部 x=±0.8、y≈1.0、z≈+5.6 格；模型已烘入 0.75 缩放）。
     * 每个游戏 tick 最多生成一对；跟随机体 yaw/pitch。
     */
    @Override
    public void doRender(EntityFB entity, double x, double y, double z, float entityYaw, float partialTicks) {
        super.doRender(entity, x, y, z, entityYaw, partialTicks);
        try {
            if (entity == null || entity.world == null || !entity.world.isRemote || entity.isDead
                    || entity.getVisualThrottle() <= 0.05F) {
                return;
            }
            long now = entity.world.getTotalWorldTime();
            Long last = this.lastFxTick.get(entity.getEntityId());
            if (last != null && last.longValue() == now) {
                return;
            }
            this.lastFxTick.put(entity.getEntityId(), now);

            Vec3d look = entity.getLook(partialTicks);
            double yawRad = Math.toRadians(entity.rotationYaw);
            Vec3d right = new Vec3d(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));
            Vec3d base = new Vec3d(entity.posX, entity.posY + 1.05D, entity.posZ)
                    .add(look.scale(-5.6D));
            Vec3d leftNozzle = base.add(right.scale(-0.8D));
            Vec3d rightNozzle = base.add(right.scale(0.8D));
            ClientProxy.get().createFX("FlamethrowerTrailFlames", entity.world,
                    leftNozzle.x, leftNozzle.y, leftNozzle.z, 0.0D, -0.025D, 0.0D);
            ClientProxy.get().createFX("FlamethrowerTrailFlames", entity.world,
                    rightNozzle.x, rightNozzle.y, rightNozzle.z, 0.0D, -0.025D, 0.0D);
        } catch (Throwable ignored) {
            // 粒子失败不能影响渲染；静默
        }
    }
}
