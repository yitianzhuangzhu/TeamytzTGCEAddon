package com.teamytz.tgceaddon.client.hud;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;

/**
 * 世界坐标 → 屏幕坐标的投影工具（0.34.0）。
 *
 * <p>HUD 阶段（{@code RenderGameOverlayEvent}）GL 矩阵已经切成正交 GUI 矩阵，
 * 在那里读矩阵是错的。所以这里在 {@code RenderWorldLastEvent}（3D 相机矩阵还在）
 * 抓一份 modelview / projection，HUD 阶段再用它做投影。</p>
 *
 * <p>用法：{@code HudProjection.ScreenPos p = HudProjection.project(worldVec3d);}
 * 返回的坐标已经是 GUI 缩放坐标（与 {@code ScaledResolution} 同一套），可直接交给
 * {@code Gui.drawRect} 使用。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class HudProjection {

    private static final float[] MODELVIEW = new float[16];
    private static final float[] PROJECTION = new float[16];
    /** 组合矩阵 P×M（列主序，与 GL 一致） */
    private static final float[] MVP = new float[16];
    private static boolean valid = false;

    private HudProjection() {
    }

    @SubscribeEvent
    public static void onRenderWorldLast(RenderWorldLastEvent event) {
        try {
            FloatBuffer mv = BufferUtils.createFloatBuffer(16);
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, mv);
            mv.rewind();
            mv.get(MODELVIEW);

            FloatBuffer pr = BufferUtils.createFloatBuffer(16);
            GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, pr);
            pr.rewind();
            pr.get(PROJECTION);

            multiply(PROJECTION, MODELVIEW, MVP);
            valid = true;
        } catch (Throwable t) {
            valid = false;
            TGCEAddon.getLogger().debug("HudProjection 抓取矩阵失败", t);
        }
    }

    /** 投影结果 */
    public static final class ScreenPos {
        public final double x;
        public final double y;
        public final boolean visible;
        /** 相机空间深度（正数=在相机前方），可用于按距离做淡出 */
        public final double depth;

        ScreenPos(double x, double y, boolean visible, double depth) {
            this.x = x;
            this.y = y;
            this.visible = visible;
            this.depth = depth;
        }
    }

    /**
     * 把世界坐标投影到屏幕（GUI 缩放坐标）。在相机背后/矩阵尚未就绪时 {@code visible=false}。
     */
    public static ScreenPos project(Vec3d world) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!valid || mc.player == null) {
            return new ScreenPos(0, 0, false, 0);
        }
        net.minecraft.client.renderer.entity.RenderManager rm = mc.getRenderManager();
        double x = world.x - rm.viewerPosX;
        double y = world.y - rm.viewerPosY;
        double z = world.z - rm.viewerPosZ;

        // 列主序：元素(行 i, 列 j) = m[i + 4*j]
        double cx = MVP[0] * x + MVP[4] * y + MVP[8] * z + MVP[12];
        double cy = MVP[1] * x + MVP[5] * y + MVP[9] * z + MVP[13];
        double cw = MVP[3] * x + MVP[7] * y + MVP[11] * z + MVP[15];
        if (cw <= 1.0E-4D) {
            return new ScreenPos(0, 0, false, cw);
        }
        double ndcX = cx / cw;
        double ndcY = cy / cw;

        ScaledResolution res = new ScaledResolution(mc);
        double screenX = (ndcX * 0.5D + 0.5D) * mc.displayWidth / (double) res.getScaleFactor();
        double screenY = (1.0D - (ndcY * 0.5D + 0.5D)) * mc.displayHeight / (double) res.getScaleFactor();
        boolean visible = ndcX >= -1.1D && ndcX <= 1.1D && ndcY >= -1.1D && ndcY <= 1.1D;
        return new ScreenPos(screenX, screenY, visible, cw);
    }

    /** out = a × b（4×4，列主序） */
    private static void multiply(float[] a, float[] b, float[] out) {
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 4; row++) {
                float sum = 0.0F;
                for (int k = 0; k < 4; k++) {
                    sum += a[row + 4 * k] * b[k + 4 * col];
                }
                out[row + 4 * col] = sum;
            }
        }
    }
}
