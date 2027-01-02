package com.teamytz.tgceaddon.nuke;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.network.NukeEventMessage;
import com.teamytz.tgceaddon.network.PacketHandler;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 服务端核爆冲击波事件管理器（docs/18）。
 *
 * <p>{@code @Mod.EventBusSubscriber} 只扫描静态 {@code @SubscribeEvent}。
 * 事件按维度存；每 tick（{@code WorldTickEvent.END}）推进所有活跃事件；
 * 世界卸载时清理。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class ShockwaveManager {

    private static final Map<Integer, List<ShockwaveEvent>> ACTIVE = new HashMap<>();

    private static int nextEventId = 1;

    private ShockwaveManager() {
    }

    /**
     * 注册一次核爆事件，并向同维度客户端广播 {@link NukeEventMessage}。
     */
    public static ShockwaveEvent start(World world, double x, double y, double z,
                                       double rCore, double rIgnite, double rShock, double speed,
                                       boolean blockDestructionAllowed, Explosion coreExplosion,
                                       EntityLivingBase shooter, Entity projectile) {
        if (world == null || world.isRemote) {
            return null;
        }
        int dim = world.provider.getDimension();
        List<ShockwaveEvent> list = ACTIVE.get(dim);
        if (list == null) {
            list = new ArrayList<>();
            ACTIVE.put(dim, list);
        }
        int max = Math.max(1, ConfigHandler.nukeMaxConcurrentEvents);
        if (list.size() >= max) {
            // 并发上限：强制结束最早的一个（停止其视觉/破坏推进），保留新事件
            ShockwaveEvent oldest = list.remove(0);
            oldest.finished = true;
            TGCEAddon.getLogger().warn("[核弹] 并发事件达上限 {}，强制结束最早事件 #{}", max, oldest.eventId);
        }
        ShockwaveEvent ev = new ShockwaveEvent(nextEventId++, world, x, y, z,
                rCore, rIgnite, rShock, speed, blockDestructionAllowed, coreExplosion,
                shooter != null ? shooter.getEntityId() : -1,
                projectile != null ? projectile.getEntityId() : -1);
        list.add(ev);

        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹] 事件 #{} 开始 dim={} pos=({},{},{}) rCore={} rIgnite={} rShock={} speed={} blockDestruction={} startTime={}",
                    ev.eventId, dim, fmt(x), fmt(y), fmt(z), fmt(rCore), fmt(rIgnite), fmt(rShock), fmt(speed),
                    blockDestructionAllowed, ev.startWorldTime);
        }
        PacketHandler.sendToDimension(new NukeEventMessage(ev.eventId, dim, x, y, z,
                rCore, rIgnite, rShock, (float) speed, ev.startWorldTime), dim);
        return ev;
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        int dim = event.world.provider.getDimension();
        List<ShockwaveEvent> list = ACTIVE.get(dim);
        if (list == null || list.isEmpty()) {
            return;
        }
        Iterator<ShockwaveEvent> it = list.iterator();
        while (it.hasNext()) {
            ShockwaveEvent ev = it.next();
            try {
                if (ev.advance(event.world)) {
                    it.remove();
                    if (ConfigHandler.nukeDebug) {
                        TGCEAddon.getLogger().info("[核弹] 事件 #{} 结束（r={}）", ev.eventId, fmt(ev.radius));
                    }
                }
            } catch (Throwable t) {
                TGCEAddon.getLogger().error("[核弹] 事件 #{} 推进异常，移除", ev.eventId, t);
                it.remove();
            }
        }
        if (list.isEmpty()) {
            ACTIVE.remove(dim);
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld() == null) {
            return;
        }
        ACTIVE.remove(event.getWorld().provider.getDimension());
    }

    /** 当前某维度的活跃事件列表（只读用途，例如调试/测试） */
    public static List<ShockwaveEvent> getActive(int dimension) {
        List<ShockwaveEvent> list = ACTIVE.get(dimension);
        return list == null ? java.util.Collections.<ShockwaveEvent>emptyList() : list;
    }

    public static int activeCount(int dimension) {
        return getActive(dimension).size();
    }

    private static String fmt(double v) {
        return String.format("%.2f", v);
    }
}
