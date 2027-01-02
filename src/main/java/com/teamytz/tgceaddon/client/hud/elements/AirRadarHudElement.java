package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.RadarClientState;
import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.client.hud.HudProjection;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightState;
import com.teamytz.tgceaddon.radar.PlayerRadarProvider;
import com.teamytz.tgceaddon.util.HeadDisplayAccessories;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import techguns.items.guns.GenericGun;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 玩家空对空雷达 + 火控 HUD（1.13.0）。
 *
 * <ul>
 *   <li>雷达升级：右下角方形 TWS 雷达页（120° 锥体 / 300 格），显示扫描角度、距离与接触点；</li>
 *   <li>火控升级：锁定目标；HUD 显示绿色锁定框、相对高度差（方块数，目标在上为正/在下为负）、
 *       距离（m）、目标速度（m/s）、对方相对玩家前进方向的圆圈+直线指示；</li>
 *   <li>同时拥有雷达+火控：雷达接触点在视野中显示为空心菱形；锁定目标额外显示提前量 '* ' 准星，
 *       提前量使用玩家速度与当前手持枪械弹速计算；</li>
 *   <li>不提供玩家雷达制导导弹。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class AirRadarHudElement implements HudElement {

    private static final int GREEN = 0xFF33FF66;
    private static final int GREEN_DIM = 0xB022CC44;
    private static final int GREEN_BG = 0x90102818;
    private static final int GREEN_GRID = 0x7022CC44;
    private static final int PANEL_SIZE = 112;

    private static Field gunSpeedField;
    private static boolean gunSpeedFieldFailed;

    @Override
    public String getId() {
        return "air_radar_fire_control";
    }

    @Override
    public int getPriority() {
        return 55;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        EntityPlayer player = mc.player;
        if (player == null || mc.world == null || mc.gameSettings.hideGUI) {
            return false;
        }
        boolean radar = HeadDisplayAccessories.canUseRadar(player);
        boolean fc = HeadDisplayAccessories.canUseFireControl(player);
        if (!radar && !fc) {
            return false;
        }
        return !RadarClientState.isStale();
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution res) {
        EntityPlayer player = mc.player;
        if (player == null) {
            return;
        }
        boolean radar = HeadDisplayAccessories.canUseRadar(player);
        boolean fc = HeadDisplayAccessories.canUseFireControl(player);
        List<RadarClientState.Contact> contacts = RadarClientState.getContacts();
        int w = res.getScaledWidth();
        int h = res.getScaledHeight();

        if (radar) {
            drawRadarPanel(mc, player, w, h, contacts);
        }
        if (radar && fc) {
            drawWorldDiamonds(player, contacts, w, h);
        }
        int locked = RadarClientState.getLockedId();
        if (fc && locked >= 0) {
            drawFireControl(mc, player, partialTicks, locked, w, h, res.getScaleFactor());
        }
    }

    // =====================================================================
    // 方形雷达页（TWS，300 格 / 120°）
    // =====================================================================

    private void drawRadarPanel(Minecraft mc, EntityPlayer player, int w, int h,
                                List<RadarClientState.Contact> contacts) {
        int size = PANEL_SIZE;
        int x0 = w - size - 8;
        int y0 = h - size - 8;
        int x1 = x0 + size;
        int y1 = y0 + size;

        Gui.drawRect(x0, y0, x1, y1, GREEN_BG);
        Gui.drawRect(x0, y0, x1, y0 + 1, GREEN);
        Gui.drawRect(x0, y1 - 1, x1, y1, GREEN);
        Gui.drawRect(x0, y0, x0 + 1, y1, GREEN);
        Gui.drawRect(x1 - 1, y0, x1, y1, GREEN);

        // 网格：方位 (横向) 与距离 (纵向，0 在底，300 在顶)
        for (int i = 1; i <= 3; i++) {
            int gx = x0 + size * i / 4;
            int gy = y0 + size * i / 4;
            Gui.drawRect(gx, y0 + 16, gx + 1, y1 - 12, GREEN_GRID);
            Gui.drawRect(x0 + 2, gy, x1 - 2, gy + 1, GREEN_GRID);
        }

        // 扫描亮线（示意）
        double phase = (player.world.getTotalWorldTime() % 80) / 80.0D;
        int sx = x0 + 4 + (int) Math.round((size - 8) * (0.5D + 0.35D * Math.sin(phase * Math.PI * 2.0D)));
        Gui.drawRect(sx, y0 + 16, sx + 1, y1 - 12, 0x8800FF55);

        // 顶部标题/角度/量程
        mc.fontRenderer.drawStringWithShadow("TWS", x0 + size / 2 - mc.fontRenderer.getStringWidth("TWS") / 2,
                y0 + 3, GREEN);
        mc.fontRenderer.drawStringWithShadow("120°", x0 + 3, y0 + 13, GREEN);
        String maxRange = "300 m";
        mc.fontRenderer.drawStringWithShadow(maxRange, x1 - 3 - mc.fontRenderer.getStringWidth(maxRange),
                y0 + 13, GREEN);
        String zero = "0 m";
        mc.fontRenderer.drawStringWithShadow(zero, x1 - 3 - mc.fontRenderer.getStringWidth(zero),
                y1 - 10, GREEN);

        int locked = RadarClientState.getLockedId();
        double lookYaw = Math.toDegrees(Math.atan2(-player.getLookVec().x, player.getLookVec().z));
        int plotTop = y0 + 23;
        int plotBottom = y1 - 12;
        int plotLeft = x0 + 3;
        int plotRight = x1 - 3;
        for (RadarClientState.Contact c : contacts) {
            double dx = c.x - player.posX;
            double dy = c.y - player.posY;
            double dz = c.z - player.posZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
            double delta = wrapDegrees(targetYaw - lookYaw);
            if (Math.abs(delta) > PlayerRadarProvider.HALF_CONE_DEG || dist > PlayerRadarProvider.RADAR_RANGE) {
                continue;
            }
            double fx = (plotLeft + plotRight) * 0.5D
                    + (delta / PlayerRadarProvider.HALF_CONE_DEG) * (plotRight - plotLeft) * 0.5D;
            double fy = plotBottom - (dist / PlayerRadarProvider.RADAR_RANGE) * (plotBottom - plotTop);
            int bx = (int) Math.round(fx);
            int by = (int) Math.round(fy);
            int col = c.entityId == locked ? 0xFFFFFFFF : GREEN;
            Gui.drawRect(bx - 2, by - 2, bx + 2, by + 2, col);
            if (c.entityId == locked) {
                Gui.drawRect(bx - 4, by - 4, bx + 4, by - 3, col);
                Gui.drawRect(bx - 4, by + 3, bx + 4, by + 4, col);
                Gui.drawRect(bx - 4, by - 4, bx - 3, by + 4, col);
                Gui.drawRect(bx + 3, by - 4, bx + 4, by + 4, col);
            }
        }
    }

    // =====================================================================
    // 视角中的空心菱形雷达接触点
    // =====================================================================

    private void drawWorldDiamonds(EntityPlayer player, List<RadarClientState.Contact> contacts, int w, int h) {
        if (contacts.isEmpty()) {
            return;
        }
        boolean tex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean light = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(0.20F, 1.0F, 0.40F, 0.90F);
            GL11.glLineWidth(2.0F);
            for (RadarClientState.Contact c : contacts) {
                Vec3d center = targetCenter(player, c);
                HudProjection.ScreenPos sp = HudProjection.project(center);
                if (!sp.visible || sp.x < -20.0D || sp.x > w + 20.0D
                        || sp.y < -20.0D || sp.y > h + 20.0D) {
                    continue;
                }
                double r = 6.0D;
                GL11.glBegin(GL11.GL_LINE_LOOP);
                GL11.glVertex2d(sp.x, sp.y - r);
                GL11.glVertex2d(sp.x + r, sp.y);
                GL11.glVertex2d(sp.x, sp.y + r);
                GL11.glVertex2d(sp.x - r, sp.y);
                GL11.glEnd();
            }
        } finally {
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
            if (tex) GL11.glEnable(GL11.GL_TEXTURE_2D); else GL11.glDisable(GL11.GL_TEXTURE_2D);
            if (light) GL11.glEnable(GL11.GL_LIGHTING); else GL11.glDisable(GL11.GL_LIGHTING);
            if (!blend) GL11.glDisable(GL11.GL_BLEND);
        }
    }

    // =====================================================================
    // 锁定框 + 高度差 + 距离/速度 + 目标前进方向 + 提前量 *
    // =====================================================================

    private void drawFireControl(Minecraft mc, EntityPlayer player, float partialTicks,
                                 int lockedId, int w, int h, int guiScale) {
        RadarClientState.Contact contact = RadarClientState.getContact(lockedId);
        if (contact == null) {
            return;
        }
        Entity target = player.world.getEntityByID(lockedId);
        Vec3d targetPos = targetCenter(player, contact);
        HudProjection.ScreenPos sp = HudProjection.project(targetPos);
        if (!sp.visible) {
            return;
        }
        int box = 32;
        int x0 = (int) Math.round(sp.x) - box / 2;
        int y0 = (int) Math.round(sp.y) - box / 2;
        Gui.drawRect(x0, y0, x0 + box, y0 + 2, GREEN);
        Gui.drawRect(x0, y0 + box - 2, x0 + box, y0 + box, GREEN);
        Gui.drawRect(x0, y0, x0 + 2, y0 + box, GREEN);
        Gui.drawRect(x0 + box - 2, y0, x0 + box, y0 + box, GREEN);

        double feetY = target != null ? target.posY : contact.y;
        int altDiff = (int) Math.round(feetY - player.posY);
        String altText = String.format("%+d 格", altDiff);
        int altW = mc.fontRenderer.getStringWidth(altText);
        int altY = y0 + box + 4;
        mc.fontRenderer.drawStringWithShadow(altText,
                (int) Math.round(sp.x) - altW / 2, altY, GREEN);

        double dx = contact.x - player.posX;
        double dy = contact.y - player.posY;
        double dz = contact.z - player.posZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        Vec3d targetVel = targetVelocity(player, contact, target);
        double targetSpeed = targetVel.lengthVector() * 20.0D;
        String rangeText = String.format("%.1f m", dist);
        String speedText = String.format("%.1f m/s", targetSpeed);
        mc.fontRenderer.drawStringWithShadow(rangeText, x0 + box + 4, y0 + 2, GREEN);
        mc.fontRenderer.drawStringWithShadow(speedText, x0 + box + 4, y0 + 14, GREEN);

        // 高度差下方：圆圈 + 直线（对方相对玩家的前进方向）
        int circleX = (int) Math.round(sp.x);
        int circleY = altY + 9 + 12;
        drawTargetHeading(player, targetVel, circleX, circleY, 7, guiScale);

        // 提前量 '*' 准星（火控升级即可，不要求雷达升级）
        drawLeadReticle(mc, player, targetPos, targetVel, partialTicks, guiScale);
    }

    /** 目标中心（优先实时实体，脱离视野时用数据包位置）。 */
    private Vec3d targetCenter(EntityPlayer player, RadarClientState.Contact c) {
        Entity e = player.world.getEntityByID(c.entityId);
        if (e != null) {
            return new Vec3d(e.posX, e.posY + e.height * 0.5D, e.posZ);
        }
        return new Vec3d(c.x, c.y + 1.0D, c.z);
    }

    private Vec3d targetVelocity(EntityPlayer player, RadarClientState.Contact c, Entity target) {
        if (c != null) {
            return new Vec3d(c.vx, c.vy, c.vz);
        }
        if (target != null) {
            return new Vec3d(target.motionX, target.motionY, target.motionZ);
        }
        return Vec3d.ZERO;
    }

    /**
     * 目标相对玩家朝向的水平前进方向：圆圈代表玩家前方，直线指向目标速度在玩家局部系中的方向
     * （屏幕向上 = 玩家前方，向右 = 玩家右方）。
     */
    private void drawTargetHeading(EntityPlayer player, Vec3d targetVel, int cx, int cy, double radius, int guiScale) {
        double yaw = Math.toRadians(player.rotationYaw);
        Vec3d fwd = new Vec3d(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        Vec3d right = new Vec3d(-Math.cos(yaw), 0.0D, -Math.sin(yaw));
        Vec3d vh = new Vec3d(targetVel.x, 0.0D, targetVel.z);
        double f = vh.dotProduct(fwd);
        double r = vh.dotProduct(right);
        double len = Math.sqrt(f * f + r * r);

        boolean tex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean light = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef((float) cx, (float) cy, 0.0F);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(0.20F, 1.0F, 0.40F, 0.95F);
            // 与锁定方框的 2 GUI 像素边框同粗：GL 线宽是窗口像素，不随 GUI 缩放，
            // 所以乘 GUI 缩放倍率才能在不同界面缩放下都与 Gui.drawRect 的 2px 边框一致。
            GL11.glLineWidth(2.0F * Math.max(1, guiScale));
            GL11.glBegin(GL11.GL_LINE_LOOP);
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2.0D / 24.0D;
                GL11.glVertex2d(Math.cos(a) * radius, Math.sin(a) * radius);
            }
            GL11.glEnd();
            if (len > 0.02D) {
                double nx = r / len;
                double ny = -f / len; // 屏幕 y 向下，前方应为屏幕上方
                GL11.glBegin(GL11.GL_LINES);
                GL11.glVertex2d(0.0D, 0.0D);
                GL11.glVertex2d(nx * radius, ny * radius);
                GL11.glEnd();
            }
        } finally {
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
            if (tex) GL11.glEnable(GL11.GL_TEXTURE_2D); else GL11.glDisable(GL11.GL_TEXTURE_2D);
            if (light) GL11.glEnable(GL11.GL_LIGHTING); else GL11.glDisable(GL11.GL_LIGHTING);
            if (!blend) GL11.glDisable(GL11.GL_BLEND);
        }
    }

    private void drawLeadReticle(Minecraft mc, EntityPlayer player, Vec3d targetPos,
                                 Vec3d targetVel, float partialTicks, int guiScale) {
        double bulletSpeed = getHeldProjectileSpeed(player);
        if (bulletSpeed <= 0.05D) {
            return;
        }
        Vec3d shooterPos = player.getPositionEyes(partialTicks);
        Vec3d shooterVel = playerVelocityBlocks(player);
        Vec3d rel = targetPos.subtract(shooterPos);
        Vec3d relVel = targetVel.subtract(shooterVel);
        double t = rel.lengthVector() / bulletSpeed;
        Vec3d leadVec = rel;
        for (int i = 0; i < 4; i++) {
            leadVec = rel.add(relVel.scale(t));
            double nt = leadVec.lengthVector() / bulletSpeed;
            if (Math.abs(nt - t) < 1.0E-4D) {
                t = nt;
                break;
            }
            t = nt;
        }
        if (leadVec.lengthVector() < 1.0E-3D) {
            return;
        }
        Vec3d aimWorld = shooterPos.add(leadVec.normalize().scale(500.0D));
        HudProjection.ScreenPos sp = HudProjection.project(aimWorld);
        if (!sp.visible) {
            return;
        }
        drawAsterisk(sp.x, sp.y, 7.0D, guiScale);
    }

    private void drawAsterisk(double sx, double sy, double r, int guiScale) {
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
            GL11.glColor4f(0.20F, 1.0F, 0.40F, 0.95F);
            // 1.13.1：提前量标记加粗（比锁定框略粗一点）
            GL11.glLineWidth(2.5F * Math.max(1, guiScale));
            GL11.glBegin(GL11.GL_LINES);
            for (int i = 0; i < 4; i++) {
                double a = Math.PI * i / 4.0D;
                double dx = Math.cos(a) * r;
                double dy = Math.sin(a) * r;
                GL11.glVertex2d(-dx, -dy);
                GL11.glVertex2d(dx, dy);
            }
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

    // =====================================================================
    // 速度/弹速工具
    // =====================================================================

    private static Vec3d playerVelocityBlocks(EntityPlayer player) {
        FlightState s = FlightManager.getClientState(player);
        if (s != null && s.phase.isCustomFlight()) {
            return s.velocity.scale(1.0D / 20.0D);
        }
        return new Vec3d(player.motionX, player.motionY, player.motionZ);
    }

    /**
     * 当前手持枪械的弹速（格/tick）。读取科技枪 GenericGun.speed（包私有字段，反射一次缓存）；
     * 近战/导弹发射器/光束等不做提前量。
     */
    private static double getHeldProjectileSpeed(EntityPlayer player) {
        ItemStack held = player.getHeldItemMainhand();
        if (held.isEmpty() || !(held.getItem() instanceof GenericGun)) {
            return 0.0D;
        }
        Item item = held.getItem();
        String n = item.getClass().getSimpleName();
        if (n.contains("Melee") || n.contains("Launcher") || n.contains("Missile") || n.contains("Beam")) {
            return 0.0D;
        }
        if (gunSpeedFieldFailed) {
            return 0.0D;
        }
        try {
            if (gunSpeedField == null) {
                Field f = GenericGun.class.getDeclaredField("speed");
                f.setAccessible(true);
                gunSpeedField = f;
            }
            float speed = gunSpeedField.getFloat(item);
            return speed > 0.2F ? speed : 0.0D;
        } catch (Throwable t) {
            gunSpeedFieldFailed = true;
            TGCEAddon.getLogger().warn("[Radar] 无法读取 GenericGun.speed，提前量关闭: {}", t.toString());
            return 0.0D;
        }
    }

    private static double wrapDegrees(double deg) {
        double d = deg % 360.0D;
        if (d > 180.0D) {
            d -= 360.0D;
        } else if (d < -180.0D) {
            d += 360.0D;
        }
        return d;
    }
}
