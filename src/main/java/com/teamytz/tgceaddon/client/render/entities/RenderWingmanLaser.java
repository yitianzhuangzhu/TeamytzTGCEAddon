package com.teamytz.tgceaddon.client.render.entities;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.renderer.entity.RenderManager;
import techguns.client.render.entities.projectiles.RenderLaserProjectile;

import java.lang.reflect.Field;

/**
 * 1.30.0：FB 无人僚机机背激光的放大渲染器。
 *
 * <p>科技枪 {@link RenderLaserProjectile} 的光柱半宽 = {@code laserWidth * sin(sqrt(t)*π) * 2 * 0.0125} 格，
 * 默认 {@code laserWidth = 3.0}（最粗约 0.15 格宽，较细）。本类复用科技枪完整的光柱渲染
 * （叠加混合、三帧展开、起止端贴图、逐 tick 收束动画），只通过反射把私有字段 {@code laserWidth}
 * 调大到 {@link #WINGMAN_LASER_WIDTH}（3.0 → 12.0，约 4 倍粗细），用于僚机“三道散射激光”的醒目效果。
 * 仅注册给 {@link com.teamytz.tgceaddon.entities.projectiles.WingmanLaserProjectile}，
 * 不影响科技枪原版激光枪与激光炮塔。</p>
 */
public class RenderWingmanLaser extends RenderLaserProjectile {

    /** 科技枪默认 laserWidth = 3.0；放大到 12.0（4 倍粗细，最粗约 0.6 格宽） */
    public static final double WINGMAN_LASER_WIDTH = 12.0D;

    public RenderWingmanLaser(RenderManager renderManager) {
        super(renderManager);
        try {
            Field f = RenderLaserProjectile.class.getDeclaredField("laserWidth");
            f.setAccessible(true);
            f.setDouble(this, WINGMAN_LASER_WIDTH);
        } catch (Throwable t) {
            TGCEAddon.getLogger().warn("[WINGMAN] 无法放大僚机激光宽度（保持科技枪默认值）: {}", t.toString());
        }
    }
}
