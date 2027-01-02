package com.teamytz.tgceaddon.client;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 客户端空对空雷达状态（1.13.0）：由 {@code RadarContactsMessage} 更新，供 HUD 绘制雷达页、
 * 视角菱形图标、锁定框/提前量使用。服务端每 5 tick 发一次；超时 40 tick 视为无效。
 */
public final class RadarClientState {

    public static final class Contact {
        public final int entityId;
        public final double x, y, z;
        public final double vx, vy, vz;

        Contact(int entityId, double x, double y, double z, double vx, double vy, double vz) {
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
        }
    }

    private static volatile List<Contact> contacts = Collections.emptyList();
    private static volatile int lockedId = -1;
    private static volatile long lastUpdateTick = Long.MIN_VALUE;

    private RadarClientState() {
    }

    public static void update(int[] ids, float[] px, float[] py, float[] pz,
                              float[] vx, float[] vy, float[] vz, int locked) {
        List<Contact> list = new ArrayList<>(ids.length);
        for (int i = 0; i < ids.length; i++) {
            list.add(new Contact(ids[i], px[i], py[i], pz[i], vx[i], vy[i], vz[i]));
        }
        contacts = Collections.unmodifiableList(list);
        lockedId = locked;
        lastUpdateTick = tick();
    }

    public static void clear() {
        contacts = Collections.emptyList();
        lockedId = -1;
        lastUpdateTick = Long.MIN_VALUE;
    }

    public static List<Contact> getContacts() {
        return contacts;
    }

    public static Contact getContact(int entityId) {
        for (Contact c : contacts) {
            if (c.entityId == entityId) {
                return c;
            }
        }
        return null;
    }

    public static int getLockedId() {
        return lockedId;
    }

    public static boolean isStale() {
        long last = lastUpdateTick;
        return last == Long.MIN_VALUE || tick() - last > 40L;
    }

    private static long tick() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.world != null ? mc.world.getTotalWorldTime() : 0L;
    }
}
