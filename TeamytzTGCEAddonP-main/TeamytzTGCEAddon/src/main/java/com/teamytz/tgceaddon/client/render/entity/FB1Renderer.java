package com.teamytz.tgceaddon.client.render.entity;

import com.teamytz.tgceaddon.client.models.FB1Model;
import com.teamytz.tgceaddon.entities.EntityFB;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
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

    /** 1.24.1：左右发动机尾喷口（模型 geo 单位，1/16 格；即 geo 尾焰骨骼 group* 的喷口截面中心） */
    private static final double[][] ENGINE_NOZZLES = {
            {-17.0D, 49.0D, 98.0D},
            {17.0D, 49.0D, 98.0D}
    };

    /**
     * 1.24.1：死亡滑翔“起火”点（模型 geo 单位）：两个发动机喷口 + 左右发动机舱顶部 +
     * 左右翼根 + 机身背部 + 机身后段，每 tick 各复制一份 FlamethrowerTrailFlames 尾焰。
     */
    private static final double[][] BURN_POINTS = {
            {-17.0D, 49.0D, 98.0D}, {17.0D, 49.0D, 98.0D},
            {-17.0D, 63.0D, 55.0D}, {17.0D, 63.0D, 55.0D},
            {-34.0D, 58.5D, 8.0D}, {34.0D, 58.5D, 8.0D},
            {0.0D, 70.0D, 15.0D},
            {0.0D, 70.0D, 66.0D}
    };

    public FB1Renderer(RenderManager renderManager) {
        super(renderManager, new FB1Model());
        this.shadowSize = 1.5F;
    }

    /** 每个 FB 上一次生成喷气粒子的世界 tick（限制为每游戏 tick 一批，避免按渲染帧狂刷粒子） */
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
     * 1.24.1：GeoEntityRenderer 默认在 deathTime>0 时绕 Z 轴旋转最多 90°（原版死亡倒地）。
     * FB 死亡滑翔要保持最后一刻的飞行姿态，因此返回 0（不做死亡倒地旋转）。
     */
    @Override
    protected float getDeathMaxRotation(EntityFB entity) {
        return 0.0F;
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
     * 1.24.1：把模型局部点（geo 坐标，1/16 格）变换到世界坐标，严格复刻渲染管线的变换顺序：
     *   world = pos + Ry(180 - yaw) · Rx(-pitch) · Rz(-bank) · S(0.75) · (p_geo/16 + (0, -1.625, 1.65625))
     * 其中 yaw 与 GeckoLib 实际渲染用的旋转一致（prevRenderYawOffset→renderYawOffset 插值），
     * pitch 与 applyRotations 一致（prevRotationPitch→rotationPitch 插值），bank = getVisualBankDeg()。
     * 因此喷口/起火点会随俯仰、滚转（爬升、盘旋、筋斗）一起转动，不再左右漂移。
     */
    private static Vec3d modelPointToWorld(EntityFB entity, double gx, double gy, double gz, float partialTicks) {
        // geo 单位 → 模型局部格坐标，再按渲染器相同的 S(0.75)·T(0,-1.625,1.65625)
        double px = (gx / 16.0D) * 0.75D;
        double py = (gy / 16.0D - 1.625D) * 0.75D;
        double pz = (gz / 16.0D + 1.65625D) * 0.75D;

        // Rz(-bank)：滚转（与 applyRotations 的 rotate(-bank, 0,0,1) 同号）
        double bankRad = Math.toRadians(-entity.getVisualBankDeg());
        double cosB = Math.cos(bankRad);
        double sinB = Math.sin(bankRad);
        double x1 = px * cosB - py * sinB;
        double y1 = px * sinB + py * cosB;
        double z1 = pz;

        // Rx(-pitch)：俯仰（与 applyRotations 的 rotate(-pitch, 1,0,0) 同号）
        float pitchDeg = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partialTicks;
        double pitchRad = Math.toRadians(-pitchDeg);
        double cosP = Math.cos(pitchRad);
        double sinP = Math.sin(pitchRad);
        double y2 = y1 * cosP - z1 * sinP;
        double z2 = y1 * sinP + z1 * cosP;
        double x2 = x1;

        // Ry(180 - yaw)：与 GeoEntityRenderer.doRender 传入 applyRotations 的 yaw 一致
        float yawDeg = entity.prevRenderYawOffset
                + MathHelper.wrapDegrees(entity.renderYawOffset - entity.prevRenderYawOffset) * partialTicks;
        double yawRad = Math.toRadians(180.0D - yawDeg);
        double cosY = Math.cos(yawRad);
        double sinY = Math.sin(yawRad);
        double x3 = x2 * cosY + z2 * sinY;
        double y3 = y2;
        double z3 = -x2 * sinY + z2 * cosY;

        // 与 RenderManager 相同的实体位置插值（lastTickPos → pos）
        double wx = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partialTicks + x3;
        double wy = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partialTicks + y3;
        double wz = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partialTicks + z3;
        return new Vec3d(wx, wy, wz);
    }

    /**
     * 1.13.3：和玩家喷气背包相同的 FlamethrowerTrailFlames 喷气粒子，位置改为按模型变换精确计算的
     * 发动机尾喷口（geo group* 尾焰骨骼的喷口截面中心 ±17,49,98）。
     * 1.24.1：死亡滑翔阶段（getHealth()<=0 且尚未移除）复制多份尾焰到 8 个起火点，表现机体起火。
     * 每个游戏 tick 最多生成一批；随 yaw/pitch/roll 与模型完全一致。
     */
    @Override
    public void doRender(EntityFB entity, double x, double y, double z, float entityYaw, float partialTicks) {
        super.doRender(entity, x, y, z, entityYaw, partialTicks);
        try {
            if (entity == null || entity.world == null || !entity.world.isRemote || entity.isDead) {
                return;
            }
            boolean dying = entity.getHealth() <= 0.0F;
            boolean powered = entity.getVisualThrottle() > 0.05F;
            if (!dying && !powered) {
                return;
            }
            long now = entity.world.getTotalWorldTime();
            Long last = this.lastFxTick.get(entity.getEntityId());
            if (last != null && last.longValue() == now) {
                return;
            }
            this.lastFxTick.put(entity.getEntityId(), now);

            if (dying) {
                // 死亡滑翔：多处起火 —— 在 8 个起火点各生成一份尾焰粒子
                for (double[] p : BURN_POINTS) {
                    Vec3d w = modelPointToWorld(entity, p[0], p[1], p[2], partialTicks);
                    ClientProxy.get().createFX("FlamethrowerTrailFlames", entity.world,
                            w.x, w.y, w.z, 0.0D, -0.02D, 0.0D);
                }
            } else {
                // 正常飞行：左右发动机尾喷口各一份尾焰
                for (double[] p : ENGINE_NOZZLES) {
                    Vec3d w = modelPointToWorld(entity, p[0], p[1], p[2], partialTicks);
                    ClientProxy.get().createFX("FlamethrowerTrailFlames", entity.world,
                            w.x, w.y, w.z, 0.0D, -0.025D, 0.0D);
                }
            }
        } catch (Throwable ignored) {
            // 粒子失败不能影响渲染；静默
        }
    }
}
