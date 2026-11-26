package com.teamytz.tgceaddon.client.render.entities.projectiles;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.models.ModelBolterAmmo;
import com.teamytz.tgceaddon.entities.projectiles.BoltProjectile;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import techguns.client.render.entities.projectiles.RenderGenericProjectile;
import techguns.entities.projectiles.GenericProjectile;

/**
 * 爆弹投射物渲染器（模型渲染）。
 *
 * <h3>朝向（0.72.3 最终方案）</h3>
 * <p>按优先级取飞行方向：<b>motion 向量</b> → 本 tick 位移 → 实体 yaw。
 * 科技枪的投射物不保证更新 rotationYaw（常恒为 0），所以不能拿它当朝向；
 * 而 motion 一定会被设置（投射物就是靠 motion 飞的）。</p>
 *
 * <h3>GL 状态安全</h3>
 * <p>整体包在 try/finally 里：无论模型渲染是否出错，矩阵栈与剔除开关都会恢复，
 * <b>绝不影响其它实体（包括科技枪自己的弹丸）的渲染</b>。</p>
 */
@SideOnly(Side.CLIENT)
public class RenderBoltProjectile extends RenderGenericProjectile<BoltProjectile> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TGCEAddon.MODID, "textures/entity/bolter_ammo.png");
    private static final ModelBolterAmmo MODEL = new ModelBolterAmmo();
    /** 缩放：原始 1x1x3 单位约 6cm 太小，放大 3 倍 */
    private static final float SCALE = 3.0F;
    private static boolean hasLogged = false;

    public RenderBoltProjectile(RenderManager renderManager) {
        super(renderManager);
        if (!hasLogged) {
            TGCEAddon.getLogger().info("RenderBoltProjectile 已创建（模型渲染模式）");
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
        // 0.76.0：**从第 0 tick 就开始画**。原科技枪逻辑前 2 tick 不画，但弹速高时首帧已在 10 格外，
        // 玩家永远看不到"从枪口飞出"，只剩"凭空出现在远处"。改用出生时缩小代替隐藏，避免与枪模穿模。
        if (entity == null) {
        }

        GlStateManager.pushMatrix();
        boolean cullWasEnabled = true;
        try {
            this.bindTexture(TEXTURE);
            GlStateManager.disableCull();
            GlStateManager.enableRescaleNormal();

            // 0.75.0：**去掉二次插值补偿**。
            // RenderManager 传入的 x/y/z 已是「lastTickPos + 位移×partialTicks - 相机位置」，
            // 旧代码又加了一次 (posX - 插值) → 高速弹丸偏移 0~0.4 格（"被抬高/位置不对"的根因）。
            GlStateManager.translate(x, y, z);

            float[] dir = this.resolveDirection(entity, partialTicks);
            float yaw = dir[0];
            float pitch = dir[1];
            GlStateManager.rotate(180.0F - yaw, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);

            // 出生 2 tick 内略缩小（避免与枪模穿模），之后恢复正常尺寸
            float appear = entity.ticksExisted <= 1 ? 0.65F : 1.0F;
            GlStateManager.scale(appear, appear, appear);
            // 让模型几何中心对齐实体原点，并放大到可见尺寸
            GlStateManager.scale(SCALE, SCALE, SCALE);
            GlStateManager.translate(0.0F, -ModelBolterAmmo.CENTER_Y_OFFSET, -ModelBolterAmmo.CENTER_Z_OFFSET);
            MODEL.renderAll(0.0625F);
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[爆弹] 渲染失败", t);
        } finally {
            GlStateManager.disableRescaleNormal();
            GlStateManager.enableCull();
            GlStateManager.popMatrix();
        }
    }

    /**
     * 解析飞行方向。
     *
     * @return {yaw, pitch}（MC 约定：yaw 时前方 = (-sin yaw, cos yaw)；pitch 正为向上）
     */
    private float[] resolveDirection(BoltProjectile entity, float partialTicks) {
        double dx = entity.motionX;
        double dy = entity.motionY;
        double dz = entity.motionZ;

        // motion 为 0（部分投射物用 setPosition 逐帧推进）时退化为"本 tick 位移"
        if (dx * dx + dy * dy + dz * dz < 1.0E-8D) {
            dx = entity.posX - entity.lastTickPosX;
            dy = entity.posY - entity.lastTickPosY;
            dz = entity.posZ - entity.lastTickPosZ;
        }

        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1.0E-6D && Math.abs(dy) < 1.0E-6D) {
            // 完全静止：退回实体 yaw（此时朝向无所谓）
            return new float[]{entity.rotationYaw, entity.rotationPitch};
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(dy, Math.max(horiz, 1.0E-6D)));
        yaw = MathHelper.wrapDegrees(yaw);
        return new float[]{yaw, pitch};
    }
}