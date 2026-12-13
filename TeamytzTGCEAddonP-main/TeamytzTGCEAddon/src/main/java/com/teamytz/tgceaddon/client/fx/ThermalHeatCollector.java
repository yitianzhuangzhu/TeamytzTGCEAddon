package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.util.TemperatureSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * 热源收集与屏幕投影（1.00.0）。
 *
 * <p>为 {@link HeatVisionShader} 准备 uniform 数组：把附近所有热源（实体 + 方块）
 * 投影到屏幕 UV 空间，按世界距离反算屏幕半径，打包成
 * {@code (u, v, radius, intensity)}。</p>
 *
 * <h3>为什么在屏幕空间做</h3>
 * <p>深度重建世界坐标需要读深度纹理 + 逆投影矩阵，代码量大且受 OptiFine 影响。
 * 屏幕空间方案按世界距离折算屏幕半径，视觉上足够准确：远处的热源在屏幕上自然更小，
 * 近处更大，和真实透视一致。</p>
 */
public final class ThermalHeatCollector {

    /** 收集半径（格） */
    private static final double COLLECT_RANGE = 48.0D;
    /** 方块热源采样半径与步长 */
    private static final int BLOCK_RADIUS = 16;
    private static final int BLOCK_STEP = 2;
    /** 方块热源最小温差（低于这个不值得画） */
    private static final double BLOCK_MIN_DELTA = 100.0D;
    /** 热源在世界里的"视觉半径"（格），用于折算屏幕半径 */
    private static final double WORLD_RADIUS = 2.5D;

    private ThermalHeatCollector() {
    }

    /**
     * 收集当前视野附近的热源并投影到屏幕 UV。
     *
     * @param out   输出缓冲（长度 >= MAX_HEAT_SOURCES*4）
     * @param pt    partialTicks
     * @return 有效热源数量
     */
    public static int collectAndProject(float[] out, float pt) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null || mc.getRenderViewEntity() == null) {
            return 0;
        }
        Entity view = mc.getRenderViewEntity();
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;

        // 相机朝向的基向量
        Vec3d look = view.getLook(pt);
        Vec3d right = look.crossProduct(new Vec3d(0, 1, 0));
        if (right.lengthVector() < 1.0E-4) {
            right = new Vec3d(1, 0, 0);
        }
        right = right.normalize();
        Vec3d up = right.crossProduct(look).normalize();

        double fov = mc.gameSettings.fovSetting;
        // 屏幕半高对应的 tan（垂直 FOV 的一半）
        double tanHalfV = Math.tan(Math.toRadians(fov) / 2.0D);
        // 屏幕宽高比
        double aspect = (double) mc.displayWidth / Math.max(1, mc.displayHeight);

        int count = 0;
        int cap = HeatVisionShader.MAX_HEAT_SOURCES * 4;

        // ---------- 实体热源 ----------
        double ambient = TemperatureSystem.ambientAt(mc.player);
        for (Entity e : mc.world.getLoadedEntityList()) {
            if (!(e instanceof EntityLivingBase) || e == mc.player || e.isDead) {
                continue;
            }
            if (e.getDistanceSq(mc.player) > COLLECT_RANGE * COLLECT_RANGE) {
                continue;
            }
            double delta = TemperatureSystem.entity(e) - ambient;
            int bright = TemperatureSystem.toBrightness(delta);
            if (bright <= 0) {
                continue;
            }
            double ex = e.posX;
            double ey = e.posY + e.height * 0.5D;
            double ez = e.posZ;
            count = project(out, cap, count, camX, camY, camZ, look, right, up,
                    tanHalfV, aspect, ex, ey, ez, bright / 15.0F, WORLD_RADIUS);
        }

        // ---------- 方块热源 ----------
        BlockPos pp = new BlockPos(mc.player.posX, mc.player.posY, mc.player.posZ);
        for (int dx = -BLOCK_RADIUS; dx <= BLOCK_RADIUS; dx += BLOCK_STEP) {
            for (int dy = -BLOCK_RADIUS / 2; dy <= BLOCK_RADIUS / 2; dy += BLOCK_STEP) {
                for (int dz = -BLOCK_RADIUS; dz <= BLOCK_RADIUS; dz += BLOCK_STEP) {
                    BlockPos bp = pp.add(dx, dy, dz);
                    if (!mc.world.isBlockLoaded(bp)) {
                        continue;
                    }
                    double temp = TemperatureSystem.block(mc.world, bp);
                    double bdelta = temp - ambient;
                    if (bdelta < BLOCK_MIN_DELTA) {
                        continue;
                    }
                    int bright = TemperatureSystem.toBrightness(bdelta);
                    if (bright <= 0) {
                        continue;
                    }
                    count = project(out, cap, count, camX, camY, camZ, look, right, up,
                            tanHalfV, aspect,
                            bp.getX() + 0.5D, bp.getY() + 0.5D, bp.getZ() + 0.5D,
                            bright / 15.0F, WORLD_RADIUS * 0.8D);
                    if (count * 4 >= cap) {
                        return count;
                    }
                }
            }
        }
        return count;
    }

    /**
     * 把一个世界坐标点投影到屏幕 UV，并写入输出数组。
     *
     * @return 新的 count（超出容量或不在视野内时原样返回）
     */
    private static int project(float[] out, int cap, int count,
                               double camX, double camY, double camZ,
                               Vec3d look, Vec3d right, Vec3d up,
                               double tanHalfV, double aspect,
                               double wx, double wy, double wz,
                               float intensity, double worldRadius) {
        if (count * 4 + 4 > cap) {
            return count;
        }
        double rx = wx - camX;
        double ry = wy - camY;
        double rz = wz - camZ;

        // 相机空间：forward / right / up
        double fwd = rx * look.x + ry * look.y + rz * look.z;
        if (fwd <= 0.1D) {
            return count;   // 相机背后
        }
        double rightAmt = rx * right.x + ry * right.y + rz * right.z;
        double upAmt = rx * up.x + ry * up.y + rz * up.z;

        // 透视投影到 NDC（-1~1）
        double ndcX = rightAmt / (fwd * tanHalfV * aspect);
        double ndcY = upAmt / (fwd * tanHalfV);
        if (Math.abs(ndcX) > 1.6D || Math.abs(ndcY) > 1.6D) {
            return count;   // 视野外（留一点余量让边缘热源仍参与）
        }

        // NDC → UV（u: 0~1 从左到右；v: 0~1 从上到下，与后处理纹理一致）
        float u = (float) ((ndcX * 0.5D) + 0.5D);
        float v = (float) (0.5D - (ndcY * 0.5D));

        // 世界半径 → 屏幕半径（UV 空间，按垂直方向折算）
        float screenRadius = (float) (worldRadius / (fwd * tanHalfV));

        out[count * 4] = u;
        out[count * 4 + 1] = v;
        out[count * 4 + 2] = Math.max(0.02F, screenRadius);
        out[count * 4 + 3] = intensity;
        return count + 1;
    }
}
