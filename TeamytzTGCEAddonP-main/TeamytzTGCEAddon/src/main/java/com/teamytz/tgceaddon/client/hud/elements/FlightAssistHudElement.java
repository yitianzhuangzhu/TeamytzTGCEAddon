package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.client.hud.HudProjection;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightMath;
import com.teamytz.tgceaddon.flight.FlightState;
import com.teamytz.tgceaddon.util.HeadDisplayAccessories;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

/**
 * 飞行辅助升级的 HUD（1.06.0，显示类）：
 * <ul>
 *   <li>半透明圆环 = 实际飞行方向（速度矢量投影；转向时朝准星移动直到对齐）</li>
 *   <li>俯仰梯 = 以地平线为基准的俯仰刻度线；随相机滚转反向旋转，始终与地面平行</li>
 *   <li>航向带 = 当前机体航向；右侧数字 = 机体俯仰/滚转角</li>
 * </ul>
 * 仅在佩戴「头显模块 + 飞行辅助升级」且处于 CUSTOM 飞行时显示。
 */
@SideOnly(Side.CLIENT)
public class FlightAssistHudElement implements HudElement {

    private static final int HUD_COLOR = 0xCC7CFFB0;
    private static final int HUD_COLOR_DIM = 0x887CFFB0;
    private static final int HUD_COLOR_TEXT = 0xFF7CFFB0;

    @Override
    public String getId() {
        return "flight_assist";
    }

    @Override
    public int getPriority() {
        return 220;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        if (mc.player == null || mc.gameSettings.hideGUI) {
            return false;
        }
        if (!HeadDisplayAccessories.canUseFlightAssist(mc.player)) {
            return false;
        }
        FlightState s = FlightManager.getClientState(mc.player);
        return s != null && s.phase.isCustomFlight();
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution res) {
        EntityPlayer player = mc.player;
        FlightState s = FlightManager.getClientState(player);
        if (s == null) {
            return;
        }
        int w = res.getScaledWidth();
        int h = res.getScaledHeight();
        double cx = w * 0.5D;
        double cy = h * 0.5D;

        double bankDeg = s.prevBankDeg + (s.bankDeg - s.prevBankDeg) * partialTicks;
        float viewYaw = player.prevRotationYaw
                + (player.rotationYaw - player.prevRotationYaw) * partialTicks;
        float viewPitch = player.prevRotationPitch
                + (player.rotationPitch - player.prevRotationPitch) * partialTicks;
        boolean freeLookHud = s.freeLook || s.returningFromFreeLook;
        // 1.07.1：自由观察时 HUD 固定在“飞行/瞄准前方”（类似 VR 固定前方），不跟自由视角乱转；
        // 只有航向带改为跟随视线 yaw。俯仰梯使用自由观察开始时的冻结视角（=当时瞄准/飞行方向）。
        double ladderYaw = freeLookHud ? s.frozenYaw : viewYaw;
        double ladderPitch = freeLookHud ? s.frozenPitch : viewPitch;
        // 第一人称相机已随 bank 滚转（且用连续投影滚转避免筋斗越顶时翻转）；第三人称相机不滚转
        double cameraRollDeg = mc.gameSettings.thirdPersonView == 0
                ? FlightMath.cameraRollDegrees(s, ladderYaw, ladderPitch) : 0.0D;
        // 1.07.0：CUSTOM 飞行允许 pitch 越过天顶（未夹在 ±90）；先把实际相机姿态
        // 归一化成 [-90,90] 的俯仰 + 等效滚转（越过天顶时等效滚转翻转 180°），
        // 俯仰梯才能在越顶/筋斗时继续正确显示。
        double[] viewAttitude = FlightMath.normalizedViewAttitude(ladderYaw, ladderPitch, cameraRollDeg);
        double ladderPitchDeg = viewAttitude[0];
        double ladderRollDeg = viewAttitude[1];
        double fov = Math.max(30.0D, Math.min(110.0D, mc.gameSettings.fovSetting));
        double pixelsPerDeg = (h * 0.5D) / Math.toDegrees(Math.tan(Math.toRadians(fov) * 0.5D));

        drawPitchLadder(mc, w, h, cx, cy, pixelsPerDeg, ladderPitchDeg, ladderRollDeg, s);
        drawVelocityRing(mc, player, s, w, h, cx, cy, freeLookHud, ladderYaw, ladderPitch,
                cameraRollDeg, fov);
        // 自由观察时只有航向跟随视线；其余时间显示机体航向（按 tick 插值平滑滚动）
        double heading = freeLookHud
                ? normalize360(viewYaw + 180.0D)
                : interpolateHeading(s.prevHeadingDeg, s.headingDeg, partialTicks);
        drawHeadingTape(mc, w, h, cx, heading);
        drawAttitudeText(mc, w, h, s, bankDeg);
    }

    // ===== 俯仰梯 =====

    private void drawPitchLadder(Minecraft mc, int w, int h, double cx, double cy,
                                 double pixelsPerDeg, double viewPitchDeg,
                                 double cameraRollDeg, FlightState s) {
        org.lwjgl.opengl.GL11.glPushMatrix();
        org.lwjgl.opengl.GL11.glTranslatef((float) cx, (float) cy, 0.0F);
        // 屏幕坐标 y 向下；相机滚转时地平线在屏幕上的倾斜方向与相机滚转相反
        org.lwjgl.opengl.GL11.glRotatef((float) (-cameraRollDeg), 0.0F, 0.0F, 1.0F);
        try {
            // 1.07.0：按用户要求 —— 全角度 ±90，刻度每 10° 一条（去掉 05/15 这类 5° 数字），
            // 线长减半，但数字仍留在原来的 x 位置（labelHalf=64）。
            for (int e = -90; e <= 90; e += 10) {
                double y = -(e + viewPitchDeg) * pixelsPerDeg;
                if (y < -h * 0.85D || y > h * 0.85D) {
                    continue;
                }
                int yi = (int) Math.round(y);
                int half = e == 0 ? 60 : 32;
                int labelHalf = 64;
                int gap = 14;
                int color = e == 0 ? HUD_COLOR : HUD_COLOR_DIM;
                Gui.drawRect(-half, yi - 1, -gap, yi + 1, color);
                Gui.drawRect(gap, yi - 1, half, yi + 1, color);
                if (e != 0) {
                    String label = e > 0 ? String.format("%02d", e) : String.format("-%02d", -e);
                    int tw = mc.fontRenderer.getStringWidth(label);
                    mc.fontRenderer.drawStringWithShadow(label, -labelHalf - 8 - tw, yi - 4, HUD_COLOR_TEXT);
                    mc.fontRenderer.drawStringWithShadow(label, labelHalf + 8, yi - 4, HUD_COLOR_TEXT);
                }
            }
            // 中心小准星
            Gui.drawRect(-1, -8, 1, -3, HUD_COLOR);
            Gui.drawRect(-1, 3, 1, 8, HUD_COLOR);
            Gui.drawRect(-8, -1, -3, 1, HUD_COLOR);
            Gui.drawRect(3, -1, 8, 1, HUD_COLOR);
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    // ===== 速度矢量圆环 =====

    private void drawVelocityRing(Minecraft mc, EntityPlayer player, FlightState s, int w, int h,
                                  double cx, double cy, boolean freeLookHud,
                                  double fixedYawDeg, double fixedPitchDeg,
                                  double fixedCameraRollDeg, double fovDeg) {
        double speed = s.velocity.lengthVector();
        if (speed < 1.0E-3D) {
            return;
        }
        Vec3d vhat = s.velocity.scale(1.0D / speed);
        double sx;
        double sy;
        if (freeLookHud) {
            // 1.07.2：自由观察时速度环也固定在“飞行前方”的 HUD 坐标系里，
            // 不随玩家头部/相机转动（只用固定视角方向与相机 roll 做投影）。
            Vec3d fwd = FlightMath.lookVec((float) fixedYawDeg, (float) fixedPitchDeg);
            double yawRad = Math.toRadians(fixedYawDeg);
            Vec3d rightBase = new Vec3d(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));
            Vec3d upBase = rightBase.crossProduct(fwd);
            if (upBase.lengthVector() < 1.0E-5D) {
                upBase = FlightMath.WORLD_UP;
            }
            upBase = upBase.normalize();
            double rollRad = Math.toRadians(fixedCameraRollDeg);
            Vec3d rightCam = rightBase.scale(Math.cos(rollRad)).subtract(upBase.scale(Math.sin(rollRad)));
            Vec3d upCam = upBase.scale(Math.cos(rollRad)).add(rightBase.scale(Math.sin(rollRad)));
            double z = vhat.dotProduct(fwd);
            if (z <= 0.05D) {
                return;
            }
            double x = vhat.dotProduct(rightCam);
            double y = vhat.dotProduct(upCam);
            double focal = (h * 0.5D) / Math.tan(Math.toRadians(fovDeg) * 0.5D);
            sx = cx + (x / z) * focal;
            sy = cy - (y / z) * focal;
            if (sx < -20.0D || sx > w + 20.0D || sy < -20.0D || sy > h + 20.0D) {
                return;
            }
        } else {
            Vec3d eye = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
            Vec3d ahead = eye.add(vhat.scale(500.0D));
            HudProjection.ScreenPos sp = HudProjection.project(ahead);
            if (!sp.visible || sp.x < -20.0D || sp.x > w + 20.0D
                    || sp.y < -20.0D || sp.y > h + 20.0D) {
                return;
            }
            sx = sp.x;
            sy = sp.y;
        }

        boolean tex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean light = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef((float) sx, (float) sy, 0.0F);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(0.65F, 1.0F, 0.78F, 0.60F);
            GL11.glLineWidth(2.0F);
            GL11.glBegin(GL11.GL_LINE_LOOP);
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI * 2.0D / 32.0D;
                GL11.glVertex2d(Math.cos(a) * 9.0D, Math.sin(a) * 9.0D);
            }
            GL11.glEnd();
            // 小中心点
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex2d(-2.0D, 0.0D);
            GL11.glVertex2d(2.0D, 0.0D);
            GL11.glVertex2d(0.0D, -2.0D);
            GL11.glVertex2d(0.0D, 2.0D);
            GL11.glEnd();
        } finally {
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
            if (tex) GL11.glEnable(GL11.GL_TEXTURE_2D); else GL11.glDisable(GL11.GL_TEXTURE_2D);
            if (light) GL11.glEnable(GL11.GL_LIGHTING); else GL11.glDisable(GL11.GL_LIGHTING);
            if (!blend) GL11.glDisable(GL11.GL_BLEND);
        }
    }

    // ===== 航向带 =====

    private void drawHeadingTape(Minecraft mc, int w, int h, double cx, double heading) {
        // 1.07.0：航向移到生命值上方（生命值约 h-39，盔甲条 h-49），不再被血条/物品栏遮挡
        int tapeY = h - 70;
        int halfW = Math.min(170, w / 3);
        int rangeDeg = 60;
        double pxPerDeg = (double) halfW / (double) rangeDeg;
        // 1.07.1：航向变化时刻度线整体左右滚动（而不是固定在屏幕位置只换数字）；
        // 全部用不透明颜色，避免半透明叠加随背景变化产生“闪烁”。
        int firstDeg = (int) Math.floor((heading - rangeDeg) / 5.0D) * 5;
        int lastDeg = (int) Math.ceil((heading + rangeDeg) / 5.0D) * 5;
        for (int deg = firstDeg; deg <= lastDeg; deg += 5) {
            double delta = deg - heading;
            if (Math.abs(delta) > rangeDeg) {
                continue;
            }
            int x = (int) Math.round(cx + delta * pxPerDeg);
            boolean major = ((deg % 10) + 10) % 10 == 0;
            int len = major ? 8 : 4;
            Gui.drawRect(x, tapeY, x + 1, tapeY + len, HUD_COLOR_TEXT);
            if (major) {
                int degInt = ((deg % 360) + 360) % 360;
                String label = String.format("%03d", degInt);
                int tw = mc.fontRenderer.getStringWidth(label);
                mc.fontRenderer.drawStringWithShadow(label, x - tw / 2, tapeY + 10, HUD_COLOR_TEXT);
            }
        }
        // 中心指针
        int centerX = (int) Math.round(cx);
        Gui.drawRect(centerX - 1, tapeY - 6, centerX + 1, tapeY, HUD_COLOR_TEXT);
        Gui.drawRect(centerX - 4, tapeY - 8, centerX + 4, tapeY - 6, HUD_COLOR_TEXT);

        String hdg = I18n.format("tgceaddon.flight_assist.heading") + " "
                + String.format("%03d", ((int) Math.round(heading)) % 360);
        int tw = mc.fontRenderer.getStringWidth(hdg);
        mc.fontRenderer.drawStringWithShadow(hdg, (int) (cx - tw / 2), tapeY - 20, HUD_COLOR_TEXT);
    }

    // ===== 俯仰/滚转数字 =====

    private void drawAttitudeText(Minecraft mc, int w, int h, FlightState s, double rollDeg) {
        double pitch = FlightMath.forwardPitchDegrees(s);
        String p = I18n.format("tgceaddon.flight_assist.pitch") + String.format(" %+.1f°", pitch);
        String r = I18n.format("tgceaddon.flight_assist.roll") + String.format(" %+.1f°", rollDeg);
        int x = w - 8 - Math.max(mc.fontRenderer.getStringWidth(p), mc.fontRenderer.getStringWidth(r));
        int y = h / 2 - 44;
        mc.fontRenderer.drawStringWithShadow(p, x, y, HUD_COLOR_TEXT);
        mc.fontRenderer.drawStringWithShadow(r, x, y + 10, HUD_COLOR_TEXT);
    }

    private static double normalize360(double deg) {
        double d = deg % 360.0D;
        if (d < 0.0D) {
            d += 360.0D;
        }
        return d;
    }

    private static double interpolateHeading(double prevDeg, double curDeg, float partialTicks) {
        double d = curDeg - prevDeg;
        while (d > 180.0D) {
            d -= 360.0D;
        }
        while (d < -180.0D) {
            d += 360.0D;
        }
        return normalize360(prevDeg + d * partialTicks);
    }
}
