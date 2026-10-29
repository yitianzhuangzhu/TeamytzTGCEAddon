package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.HmdClientState;
import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.client.hud.HudProjection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

/**
 * 头瞄火控落点标记（0.34.0）。
 *
 * <p>开启头瞄控制后，在玩家视线的**大致落点**（沿视线射线命中的方块表面，没命中就取最远处）
 * 投影一个绿色的半透明十字准星。</p>
 *
 * <p>它是 HUD 的一部分：位置按世界坐标投影，但**尺寸固定**（不随距离变大变小）。</p>
 */
public class HmdImpactMarkerElement implements HudElement {

    /** 视线探测距离（格） */
    private static final double REACH = 96.0D;
    /** 十字准星臂长/间隙/线宽（GUI 像素，固定尺寸） */
    private static final int ARM = 7;
    private static final int GAP = 3;
    private static final int THICK = 1;
    /** 绿色荧光配色（ARGB） */
    private static final int COLOR_MAIN = 0xB400FF88;
    private static final int COLOR_GLOW = 0x3300FF88;
    private static final int COLOR_DOT = 0xE0B4FFD0;

    @Override
    public String getId() {
        return "hmd_impact_marker";
    }

    @Override
    public int getPriority() {
        return 60;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        return HmdClientState.isActive() && mc.player != null && mc.world != null;
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution res) {
        Vec3d eye = mc.player.getPositionEyes(partialTicks);
        Vec3d look = mc.player.getLook(partialTicks);
        Vec3d end = eye.add(look.scale(REACH));
        RayTraceResult hit = mc.world.rayTraceBlocks(eye, end, false, true, false);
        Vec3d point = hit != null ? hit.hitVec : end;

        HudProjection.ScreenPos sp = HudProjection.project(point);
        if (!sp.visible) {
            return;
        }
        drawCrosshair(sp.x, sp.y);
    }

    /** 画一个固定的绿色荧光十字准星（屏幕坐标） */
    private void drawCrosshair(double sx, double sy) {
        int cx = (int) Math.round(sx);
        int cy = (int) Math.round(sy);

        // 外层荧光（更粗、更淡）
        int gt = THICK + 2;
        drawArms(cx, cy, gt, COLOR_GLOW);
        // 主十字
        drawArms(cx, cy, THICK, COLOR_MAIN);
        // 中心点
        Gui.drawRect(cx - 1, cy - 1, cx + 1, cy + 1, COLOR_DOT);
    }

    private void drawArms(int cx, int cy, int thick, int color) {
        int gap = GAP;
        int far = GAP + ARM;
        // 上
        Gui.drawRect(cx - thick / 2, cy - far, cx + thick / 2 + 1, cy - gap, color);
        // 下
        Gui.drawRect(cx - thick / 2, cy + gap, cx + thick / 2 + 1, cy + far, color);
        // 左
        Gui.drawRect(cx - far, cy - thick / 2, cx - gap, cy + thick / 2 + 1, color);
        // 右
        Gui.drawRect(cx + gap, cy - thick / 2, cx + far, cy + thick / 2 + 1, color);
    }
}
