package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.RwrClientState;
import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.network.RadarWarningMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/**
 * RWR 雷达告警盘（0.51.0）。
 *
 * <p>屏幕**左侧中部**的绿色告警圈，只在被雷达照射 / 有来袭导弹时出现：</p>
 * <ul>
 *   <li>圆心 = 玩家自己，圆的上方 = 玩家正前方</li>
 *   <li>目标离玩家越远，标记越靠近圆周（500 格 = 圆周）</li>
 *   <li>1.14.3：罗兰雷达标 {@code RLD}，其它炮塔雷达模块标 {@code AI}，
 *       FB 机载雷达标 {@code ？}，导弹标 {@code MSL}；
 *       圈上方仍显示敌跟踪/敌导弹状态框</li>
 * </ul>
 *
 * <p>角度用服务端下发的**世界方位**（atan2(dx,dz)），每帧减去玩家朝向，
 * 所以玩家转身时标记会跟着在圈上移动。</p>
 */
public class RwrElement implements HudElement {

    /** 告警盘半径（GUI 像素） */
    private static final int RADIUS = 40;   // 0.53.1：圈缩小
    /** 左侧位置：圆心 x */
    private static final int CENTER_X = 66;
    /** RWR 最大接收距离（格） */
    private static final float MAX_RANGE = 500.0f;
    private static final int GREEN = 0xFF33FF66;

    @Override
    public String getId() {
        return "rwr";
    }

    @Override
    public int getPriority() {
        return 90;      // 在准星之前画
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        if (mc.player == null || mc.world == null) {
            return false;
        }
        return RwrClientState.count() > 0;
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution resolution) {
        int cx = CENTER_X;
        int cy = resolution.getScaledHeight() / 2;
        FontRenderer font = mc.fontRenderer;

        GlStateManager.pushMatrix();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();

        float yaw = mc.player.rotationYaw;
        boolean flash = (mc.world.getTotalWorldTime() / 5L) % 2L == 0L;

        // ===== 圆周 + 刻度 =====
        drawCircle(cx, cy, RADIUS, GREEN);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0D;
            double sx = cx + Math.sin(a) * (RADIUS - 6);
            double sy = cy - Math.cos(a) * (RADIUS - 6);
            double ex = cx + Math.sin(a) * RADIUS;
            double ey = cy - Math.cos(a) * RADIUS;
            drawLine(sx, sy, ex, ey, GREEN);
        }

        // ===== 中心小十字（代表玩家） =====
        drawLine(cx - 4, cy, cx + 4, cy, 0x8022DD44);
        drawLine(cx, cy - 4, cx, cy + 4, 0x8022DD44);

        // ===== 接触点 =====
        int count = RwrClientState.count();
        for (int i = 0; i < count; i++) {
            float worldBearing = RwrClientState.bearing(i);
            float dist = RwrClientState.distance(i);
            byte contactType = RwrClientState.type(i);

            // 相对玩家朝向的角度（0 = 正前方）
            // MC 的 yaw：0=南(+Z)、90=西(-X)，"前方"在世界里的方位角 = -yaw；
            // 服务端下发 bearing = atan2(dx,dz)（从 +Z 朝 +X 量），所以 rel = bearing + yaw。
            // 屏幕 x 取 -sin：面朝南时玩家右手是西(-X)，正好落在屏幕右侧。
            double rel = worldBearing + Math.toRadians(yaw);
            double r = RADIUS * Math.min(dist / MAX_RANGE, 1.0D);
            double mx = cx - Math.sin(rel) * r;
            double my = cy - Math.cos(rel) * r;

            // 0.51.1：导弹标记也用同一个绿色，不再红/橙闪
            int color = GREEN;
            // 1.14.3：罗兰 → RLD；其它炮塔雷达模块 → AI；FB 雷达 → ？；导弹 → MSL
            GlStateManager.enableTexture2D();
            String label = contactType == RadarWarningMessage.TYPE_MISSILE ? "MSL"
                    : (contactType == RadarWarningMessage.TYPE_FB_RADAR ? "？"
                    : (contactType == RadarWarningMessage.TYPE_AI_RADAR ? "AI" : "RLD"));
            font.drawStringWithShadow(label,
                    (float) (mx - font.getStringWidth(label) / 2.0F), (float) (my - 4), color);
            GlStateManager.disableTexture2D();
        }

        // ===== 上方提示框（0.52.0）=====
        //   有雷达制导导弹 → "敌导弹"（边框闪烁）
        //   只被锁定、还没导弹 → "敌跟踪"（稳定显示）
        String banner = RwrClientState.hasMissile() ? "敌导弹"
                : (RwrClientState.hasTracking() ? "敌跟踪" : null);
        if (banner != null) {
            GlStateManager.enableTexture2D();
            int w = font.getStringWidth(banner) + 8;
            int bx = cx - w / 2;
            int by = cy - RADIUS - 22;
            boolean blink = RwrClientState.hasMissile();
            int boxColor = !blink ? GREEN : (flash ? GREEN : 0x8033FF66);
            drawBoxed(bx, by, w, 12, boxColor);
            font.drawStringWithShadow(banner, bx + 4, by + 2, GREEN);
            GlStateManager.disableTexture2D();
        }

        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }

    /**
     * 画一个**粗圆**（0.54.0）。
     *
     * <p>0.53.1 用 -1/0/+1 三个半径画 → 看起来是三个细圈；
     * 0.53.2 改成 11 层 0.4px 偏移，但半径取整后只落到 5 个整数半径上 → 仍然像几条细线。
     * 现在改成**带宽度线段**（每段画成 2.5px 半宽的四边形）围成一圈，是真正连续的粗线。</p>
     */
    private static void drawCircle(int cx, int cy, int radius, int color) {
        int segments = 96;
        double prevX = cx;
        double prevY = cy - radius;
        for (int i = 1; i <= segments; i++) {
            double a = i * 2.0D * Math.PI / segments;
            double x = cx + Math.sin(a) * radius;
            double y = cy - Math.cos(a) * radius;
            drawThickLine(prevX, prevY, x, y, 1.2D, color);   // 0.54.1：从 2.5 调细到 1.2
            prevX = x;
            prevY = y;
        }
    }

    /** 带宽度线段（画成四边形），给粗圆用 */
    private static void drawThickLine(double x1, double y1, double x2, double y2, double halfW, int color) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-6D) {
            return;
        }
        double nx = -dy / len * halfW;
        double ny = dx / len * halfW;
        net.minecraft.client.renderer.Tessellator tess = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.BufferBuilder buf = tess.getBuffer();
        float a = (float) (color >>> 24) / 255.0F;
        float r = (float) ((color >> 16) & 0xFF) / 255.0F;
        float g = (float) ((color >> 8) & 0xFF) / 255.0F;
        float b = (float) (color & 0xFF) / 255.0F;
        buf.begin(7, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x1 + nx, y1 + ny, 0.0D).color(r, g, b, a).endVertex();
        buf.pos(x2 + nx, y2 + ny, 0.0D).color(r, g, b, a).endVertex();
        buf.pos(x2 - nx, y2 - ny, 0.0D).color(r, g, b, a).endVertex();
        buf.pos(x1 - nx, y1 - ny, 0.0D).color(r, g, b, a).endVertex();
        tess.draw();
    }

    private static void drawCircleThin(int cx, int cy, int radius, int color) {
        int segments = 96;
        double prevX = cx;
        double prevY = cy - radius;
        for (int i = 1; i <= segments; i++) {
            double a = i * 2.0D * Math.PI / segments;
            double x = cx + Math.sin(a) * radius;
            double y = cy - Math.cos(a) * radius;
            drawLine(prevX, prevY, x, y, color);
            prevX = x;
            prevY = y;
        }
    }

    private static void drawBoxed(int x, int y, int w, int h, int color) {
        drawLine(x, y, x + w, y, color);
        drawLine(x + w, y, x + w, y + h, color);
        drawLine(x + w, y + h, x, y + h, color);
        drawLine(x, y + h, x, y, color);
    }

    private static void drawFilledRect(int x, int y, int w, int h, int color) {
        net.minecraft.client.renderer.Tessellator tess = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.BufferBuilder buf = tess.getBuffer();
        float a = (float) (color >>> 24) / 255.0F;
        float r = (float) ((color >> 16) & 0xFF) / 255.0F;
        float g = (float) ((color >> 8) & 0xFF) / 255.0F;
        float b = (float) (color & 0xFF) / 255.0F;
        buf.begin(7, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x, y + h, 0.0D).color(r, g, b, a).endVertex();
        buf.pos(x + w, y + h, 0.0D).color(r, g, b, a).endVertex();
        buf.pos(x + w, y, 0.0D).color(r, g, b, a).endVertex();
        buf.pos(x, y, 0.0D).color(r, g, b, a).endVertex();
        tess.draw();
    }

    private static void drawLine(double x1, double y1, double x2, double y2, int color) {
        net.minecraft.client.renderer.Tessellator tess = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.BufferBuilder buf = tess.getBuffer();
        float a = (float) (color >>> 24) / 255.0F;
        float r = (float) ((color >> 16) & 0xFF) / 255.0F;
        float g = (float) ((color >> 8) & 0xFF) / 255.0F;
        float b = (float) (color & 0xFF) / 255.0F;
        buf.begin(3, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        buf.pos(x1, y1, 0.0D).color(r, g, b, a).endVertex();
        buf.pos(x2, y2, 0.0D).color(r, g, b, a).endVertex();
        tess.draw();
    }
}
