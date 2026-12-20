package com.teamytz.tgceaddon.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.network.NukeEventMessage;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 核弹重做（docs/18）：客户端活跃事件表。
 *
 * <p>阶段 1+2 只负责接收 {@link NukeEventMessage}、维护事件列表并清理；
 * 阶段 6/7 会在其上实现贴地冲击波粒子环、天空橙黄、白闪与相机震动。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class NukeClientState {

    /** 客户端保存的一份核爆事件参数（从网络包来） */
    public static final class Event {
        public final int eventId;
        public final int dimension;
        public final double x;
        public final double y;
        public final double z;
        public final double rCore;
        public final double rIgnite;
        public final double rShock;
        public final float speed;
        public final long startWorldTime;
        /** 收到包时客户端世界的 totalWorldTime（用于同一世界时钟对齐） */
        public final long receivedWorldTime;

        Event(NukeEventMessage m, long receivedWorldTime) {
            this.eventId = m.eventId;
            this.dimension = m.dimension;
            this.x = m.x;
            this.y = m.y;
            this.z = m.z;
            this.rCore = m.rCore;
            this.rIgnite = m.rIgnite;
            this.rShock = m.rShock;
            this.speed = m.speed;
            this.startWorldTime = m.startWorldTime;
            this.receivedWorldTime = receivedWorldTime;
        }
    }

    private static final List<Event> EVENTS = new ArrayList<>();

    private NukeClientState() {
    }

    /** 由 {@link NukeEventMessage.Handler} 在主线程调用 */
    public static void onEvent(NukeEventMessage m) {
        if (m == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = (mc.world != null) ? mc.world.getTotalWorldTime() : 0L;
        EVENTS.add(new Event(m, now));
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][客户端] 收到事件 #{} pos=({},{},{}) rCore={} rIgnite={} rShock={} speed={} startTime={} recvTime={}",
                    m.eventId, fmt(m.x), fmt(m.y), fmt(m.z), fmt(m.rCore), fmt(m.rIgnite), fmt(m.rShock),
                    fmt(m.speed), m.startWorldTime, now);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            EVENTS.clear();
            return;
        }
        int dim = mc.world.provider.getDimension();
        long now = mc.world.getTotalWorldTime();
        Iterator<Event> it = EVENTS.iterator();
        while (it.hasNext()) {
            Event e = it.next();
            if (e.dimension != dim) {
                it.remove();
                continue;
            }
            double elapsed = (double) (now - e.startWorldTime);
            if (elapsed < 0.0D) {
                elapsed = 0.0D;
            }
            // 事件寿命：冲击波走完再留一段时间给天空淡出（阶段 7 会用到；这里只做淘汰）
            long maxLife = (long) Math.ceil(e.rShock / Math.max(0.05D, e.speed))
                    + Math.max(20, ConfigHandler.nukeSkyTintFadeTicks) + 20L;
            if (elapsed > maxLife) {
                it.remove();
            }
        }
    }

    /** 当前维度的活跃事件（只读；阶段 6/7 渲染用） */
    public static List<Event> activeEvents() {
        return EVENTS;
    }

    public static void clear() {
        EVENTS.clear();
    }

    private static String fmt(double v) {
        return String.format("%.1f", v);
    }
}
