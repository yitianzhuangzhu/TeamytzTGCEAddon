package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.24.3：FB 按需强制加载（“有玩家在附近才持票，无人在旁则随区块休眠”）。
 *
 * <p>背景：服务端实体只在已加载区块中 tick。FB 脱离阶段要拉到 350 格、加力速度可达 180 m/s，
 * 死亡滑翔还会再滑数百格，很容易飞出玩家视图距离对应的加载范围；区块一旦卸载，FB 被存进区块
 * NBT 并不再 tick，表现为“卡在某处”。</p>
 *
 * <p>策略（避免无人区常驻加载与区块生成风暴）：</p>
 * <ul>
 *   <li>FB 存活（含死亡滑翔阶段）且<b>任意玩家距它 ≤ {@link #KEEP_LOADED_PLAYER_RANGE} 格</b>时：
 *       为它持有一张 {@link ForgeChunkManager} ticket，强制加载所在区块及周围 3×3 邻域
 *       （ticket 深度不足时退化为只加载自身区块）；跨区块时先解除旧的再强制新的；
 *       死亡爆炸时立即释放。</li>
 *   <li>没有玩家在范围内时释放 ticket：FB 所在区块恢复普通卸载，FB 随区块保存并休眠；
 *       玩家再次靠近、区块自然加载后从 NBT 恢复（飞行状态/AI/热诱弹库存等已持久化）继续。</li>
 *   <li>世界重载：{@code ticket.getModData()} 保存 FB UUID 与强制中心区块；{@link LoadingCallback}
 *       收到 Forge 恢复的 ticket 后按 modData 重新 forceChunk，并把 ticket 放入 PENDING，
 *       等待 FB 实体加载后在其 tick 中按 UUID 接管；若 200 tick 内无 FB 接管则判定为残留并释放。</li>
 * </ul>
 */
public final class FBChunkLoader {

    /** 1.24.3：有玩家在该距离内才保持 FB 区块强加载（格） */
    public static final double KEEP_LOADED_PLAYER_RANGE = 512.0D;
    private static final double KEEP_LOADED_PLAYER_RANGE_SQ =
            KEEP_LOADED_PLAYER_RANGE * KEEP_LOADED_PLAYER_RANGE;
    /** 3×3 邻域（半径 1 区块） */
    private static final int AREA_RADIUS = 1;
    private static final String TAG_UUID = "fbUuid";
    private static final String TAG_CX = "fbCx";
    private static final String TAG_CZ = "fbCz";
    /** 世界重载后等待 FB 实体接管恢复 ticket 的超时（tick） */
    private static final int PENDING_TIMEOUT_TICKS = 200;

    private static final FBChunkLoader INSTANCE = new FBChunkLoader();
    private static final Map<UUID, ForgeChunkManager.Ticket> PENDING = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PENDING_SINCE = new ConcurrentHashMap<>();
    private static final Map<UUID, World> PENDING_WORLD = new ConcurrentHashMap<>();
    private static boolean registered = false;
    private static long lastDeniedLogTick = -1000L;

    private FBChunkLoader() {
    }

    /**
     * 在 TGCEAddon.preInit（公共端）调用一次：注册 world 存档加载回调与清理用的事件监听。
     * 两侧都调用是安全的：ticketsLoaded 只会由服务端 WorldServer 触发，事件监听内有 isRemote 过滤。
     */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ForgeChunkManager.setForcedChunkLoadingCallback(TGCEAddon.instance, new ForgeChunkManager.LoadingCallback() {
            @Override
            public void ticketsLoaded(List<ForgeChunkManager.Ticket> tickets, World world) {
                for (ForgeChunkManager.Ticket ticket : tickets) {
                    try {
                        NBTTagCompound data = ticket.getModData();
                        String uuidStr = data.getString(TAG_UUID);
                        if (uuidStr == null || uuidStr.isEmpty()) {
                            ForgeChunkManager.releaseTicket(ticket);
                            continue;
                        }
                        UUID uuid = UUID.fromString(uuidStr);
                        int cx = data.getInteger(TAG_CX);
                        int cz = data.getInteger(TAG_CZ);
                        // 1.12.2 Forge 不会持久化 ticket 的区块列表，需要模组在回调中自行重新 forceChunk
                        forceArea(ticket, cx, cz, radiusFor(ticket));
                        PENDING.put(uuid, ticket);
                        PENDING_SINCE.put(uuid, world.getTotalWorldTime());
                        PENDING_WORLD.put(uuid, world);
                        TGCEAddon.getLogger().info("[FB-Chunk] 存档恢复：重新强制加载 ({},{}) 周边区块，等待 FB {} 接管",
                                cx, cz, uuid);
                    } catch (Throwable t) {
                        TGCEAddon.getLogger().error("[FB-Chunk] 恢复 ticket 失败，释放: {}", t.toString());
                        ForgeChunkManager.releaseTicket(ticket);
                    }
                }
            }
        });
        MinecraftForge.EVENT_BUS.register(INSTANCE);
    }

    /**
     * 每个 FB 服务端 tick 调用（存活与死亡滑翔阶段都调用；客户端/已 setDead 不调用）：
     * 有玩家在 512 格内则保持/申请 ticket 并更新强制区块；否则释放 ticket 让 FB 随区块休眠。
     */
    static void maintain(EntityFB fb) {
        if (fb == null || fb.world == null || fb.world.isRemote) {
            return;
        }
        try {
            if (fb.isDead) {
                release(fb);
                return;
            }
            if (!hasPlayerNear(fb)) {
                if (fb.chunkTicket != null) {
                    release(fb);
                }
                return;
            }
            ensureTicket(fb);
            if (fb.chunkTicket == null) {
                return;
            }
            updateArea(fb);
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[FB-Chunk] maintain 失败: {}", t.toString());
        }
    }

    private static boolean hasPlayerNear(EntityFB fb) {
        return hasPlayerNear(fb.world, fb.posX, fb.posY, fb.posZ);
    }

    private static boolean hasPlayerNear(World world, double x, double y, double z) {
        for (EntityPlayer p : world.playerEntities) {
            if (p == null || p.isDead) {
                continue;
            }
            if (p.getDistanceSq(x, y, z) <= KEEP_LOADED_PLAYER_RANGE_SQ) {
                return true;
            }
        }
        return false;
    }

    /**
     * 1.30.0：无人僚机也走同一套按需强制加载策略（与 FB 相同：玩家 512 格内持票，3×3 邻域，远离/死亡释放）。
     * 防止僚机在追逐中落入未加载区块卡住，导致“僚机永远杀不完 → 护航母机永远无敌”的死局。
     */
    static void maintain(EntityWingman w) {
        if (w == null || w.world == null || w.world.isRemote) {
            return;
        }
        try {
            if (w.isDead) {
                release(w);
                return;
            }
            if (!hasPlayerNear(w.world, w.posX, w.posY, w.posZ)) {
                if (w.chunkTicket != null) {
                    release(w);
                }
                return;
            }
            ensureTicket(w);
            if (w.chunkTicket == null) {
                return;
            }
            updateArea(w);
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[FB-Chunk] 僚机 maintain 失败: {}", t.toString());
        }
    }

    private static void ensureTicket(EntityFB fb) {
        UUID id = fb.getUniqueID();
        if (fb.chunkTicket == null) {
            ForgeChunkManager.Ticket pending = PENDING.remove(id);
            PENDING_SINCE.remove(id);
            World pendingWorld = PENDING_WORLD.remove(id);
            if (pending != null) {
                if (pending.world == fb.world) {
                    // 接管世界重载时恢复的 ticket（区块已在回调里按 modData 重新强制）
                    fb.chunkTicket = pending;
                    NBTTagCompound data = pending.getModData();
                    fb.chunkForcedCx = data.getInteger(TAG_CX);
                    fb.chunkForcedCz = data.getInteger(TAG_CZ);
                    fb.chunkForcedRadius = radiusFor(pending);
                    TGCEAddon.getLogger().info("[FB-Chunk] FB {} 接管存档恢复的 ticket", id);
                } else {
                    ForgeChunkManager.releaseTicket(pending);
                }
            }
        }
        if (fb.chunkTicket == null) {
            ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(
                    TGCEAddon.instance, fb.world, ForgeChunkManager.Type.NORMAL);
            if (ticket == null) {
                long now = fb.world.getTotalWorldTime();
                if (now - lastDeniedLogTick > 600L) {
                    lastDeniedLogTick = now;
                    TGCEAddon.getLogger().warn("[FB-Chunk] ForgeChunkManager 无可用 ticket（检查 forgeChunkLoading.cfg 配额），FB {} 暂不强制加载", id);
                }
                return;
            }
            ticket.getModData().setString(TAG_UUID, id.toString());
            fb.chunkTicket = ticket;
            TGCEAddon.getLogger().info("[FB-Chunk] FB {} 申请强制加载 ticket（有玩家在 {} 格内）",
                    id, (int) KEEP_LOADED_PLAYER_RANGE);
        }
    }

    private static void ensureTicket(EntityWingman w) {
        UUID id = w.getUniqueID();
        if (w.chunkTicket == null) {
            ForgeChunkManager.Ticket pending = PENDING.remove(id);
            PENDING_SINCE.remove(id);
            World pendingWorld = PENDING_WORLD.remove(id);
            if (pending != null) {
                if (pending.world == w.world) {
                    w.chunkTicket = pending;
                    NBTTagCompound data = pending.getModData();
                    w.chunkForcedCx = data.getInteger(TAG_CX);
                    w.chunkForcedCz = data.getInteger(TAG_CZ);
                    w.chunkForcedRadius = radiusFor(pending);
                    TGCEAddon.getLogger().info("[FB-Chunk] 僚机 {} 接管存档恢复的 ticket", id);
                } else {
                    ForgeChunkManager.releaseTicket(pending);
                }
            }
        }
        if (w.chunkTicket == null) {
            ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(
                    TGCEAddon.instance, w.world, ForgeChunkManager.Type.NORMAL);
            if (ticket == null) {
                long now = w.world.getTotalWorldTime();
                if (now - lastDeniedLogTick > 600L) {
                    lastDeniedLogTick = now;
                    TGCEAddon.getLogger().warn("[FB-Chunk] ForgeChunkManager 无可用 ticket（检查 forgeChunkLoading.cfg 配额），僚机 {} 暂不强制加载", id);
                }
                return;
            }
            ticket.getModData().setString(TAG_UUID, id.toString());
            w.chunkTicket = ticket;
            TGCEAddon.getLogger().info("[FB-Chunk] 僚机 {} 申请强制加载 ticket（有玩家在 {} 格内）",
                    id, (int) KEEP_LOADED_PLAYER_RANGE);
        }
    }

    /** 根据 ticket 允许的区块深度决定邻域半径：≥9 用 3×3（半径 1），≥1 只加载自身区块，否则不加载 */
    private static int radiusFor(ForgeChunkManager.Ticket ticket) {
        int depth = ticket.getChunkListDepth();
        if (depth >= 9) {
            return AREA_RADIUS;
        }
        return depth >= 1 ? 0 : -1;
    }

    private static void forceArea(ForgeChunkManager.Ticket ticket, int cx, int cz, int radius) {
        if (radius < 0) {
            return;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ForgeChunkManager.forceChunk(ticket, new ChunkPos(cx + dx, cz + dz));
            }
        }
    }

    private static void unforceArea(ForgeChunkManager.Ticket ticket, int cx, int cz, int radius) {
        if (radius < 0) {
            return;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ForgeChunkManager.unforceChunk(ticket, new ChunkPos(cx + dx, cz + dz));
            }
        }
    }

    private static void updateArea(EntityFB fb) {
        int cx = ((int) Math.floor(fb.posX)) >> 4;
        int cz = ((int) Math.floor(fb.posZ)) >> 4;
        int radius = radiusFor(fb.chunkTicket);
        if (cx == fb.chunkForcedCx && cz == fb.chunkForcedCz && radius == fb.chunkForcedRadius) {
            return;
        }
        // 先解除旧的强制区块再强制新的，保证 ticket 的区块数不超过深度上限
        if (fb.chunkForcedRadius >= 0) {
            unforceArea(fb.chunkTicket, fb.chunkForcedCx, fb.chunkForcedCz, fb.chunkForcedRadius);
        }
        forceArea(fb.chunkTicket, cx, cz, radius);
        fb.chunkForcedCx = cx;
        fb.chunkForcedCz = cz;
        fb.chunkForcedRadius = radius;
        fb.chunkTicket.getModData().setInteger(TAG_CX, cx);
        fb.chunkTicket.getModData().setInteger(TAG_CZ, cz);
    }

    private static void updateArea(EntityWingman w) {
        int cx = ((int) Math.floor(w.posX)) >> 4;
        int cz = ((int) Math.floor(w.posZ)) >> 4;
        int radius = radiusFor(w.chunkTicket);
        if (cx == w.chunkForcedCx && cz == w.chunkForcedCz && radius == w.chunkForcedRadius) {
            return;
        }
        if (w.chunkForcedRadius >= 0) {
            unforceArea(w.chunkTicket, w.chunkForcedCx, w.chunkForcedCz, w.chunkForcedRadius);
        }
        forceArea(w.chunkTicket, cx, cz, radius);
        w.chunkForcedCx = cx;
        w.chunkForcedCz = cz;
        w.chunkForcedRadius = radius;
        w.chunkTicket.getModData().setInteger(TAG_CX, cx);
        w.chunkTicket.getModData().setInteger(TAG_CZ, cz);
    }

    /** 释放 FB 持有的 ticket（死亡爆炸 / 玩家远离）。 */
    static void release(EntityFB fb) {
        if (fb == null) {
            return;
        }
        boolean held = fb.chunkTicket != null;
        if (held) {
            ForgeChunkManager.releaseTicket(fb.chunkTicket);
            fb.chunkTicket = null;
            TGCEAddon.getLogger().info("[FB-Chunk] FB {} 释放强制加载 ticket", fb.getUniqueID());
        }
        fb.chunkForcedCx = Integer.MIN_VALUE;
        fb.chunkForcedCz = Integer.MIN_VALUE;
        fb.chunkForcedRadius = -1;
    }

    /** 释放僚机持有的 ticket（僚机死亡/自毁 / 玩家远离）。 */
    static void release(EntityWingman w) {
        if (w == null) {
            return;
        }
        if (w.chunkTicket != null) {
            ForgeChunkManager.releaseTicket(w.chunkTicket);
            w.chunkTicket = null;
            TGCEAddon.getLogger().info("[FB-Chunk] 僚机 {} 释放强制加载 ticket", w.getUniqueID());
        }
        w.chunkForcedCx = Integer.MIN_VALUE;
        w.chunkForcedCz = Integer.MIN_VALUE;
        w.chunkForcedRadius = -1;
    }

    /**
     * 清理世界重载后未被任何 FB 接管的残留 ticket（例如 FB 已被移除）。
     * 每 100 tick 检查一次；恢复后 200 tick 仍无对应 FB 实体加载则释放。
     */
    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world == null || event.world.isRemote) {
            return;
        }
        if (PENDING.isEmpty()) {
            return;
        }
        World world = event.world;
        long now = world.getTotalWorldTime();
        if (now % 100L != 0L) {
            return;
        }
        for (UUID id : new ArrayList<>(PENDING.keySet())) {
            if (PENDING_WORLD.get(id) != world) {
                continue;
            }
            boolean found = false;
            for (Object o : world.loadedEntityList) {
                if (o instanceof EntityFB && !((EntityFB) o).isDead
                        && ((EntityFB) o).getUniqueID().equals(id)) {
                    found = true;
                    break;
                }
                if (o instanceof EntityWingman && !((EntityWingman) o).isDead
                        && ((EntityWingman) o).getUniqueID().equals(id)) {
                    found = true;
                    break;
                }
            }
            if (found) {
                // FB 已加载，它的下一次 tick 会接管 ticket
                continue;
            }
            Long since = PENDING_SINCE.get(id);
            if (since != null && now - since > PENDING_TIMEOUT_TICKS) {
                ForgeChunkManager.Ticket ticket = PENDING.remove(id);
                PENDING_SINCE.remove(id);
                PENDING_WORLD.remove(id);
                if (ticket != null) {
                    ForgeChunkManager.releaseTicket(ticket);
                    TGCEAddon.getLogger().info("[FB-Chunk] 恢复的 ticket 超时（{} tick）无 FB 接管，已释放: {}",
                            PENDING_TIMEOUT_TICKS, id);
                }
            }
        }
    }

    /** 世界卸载时丢弃内存中的待接管条目（ticket 已由 Forge 随世界存档保存）。 */
    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        for (UUID id : new ArrayList<>(PENDING.keySet())) {
            if (PENDING_WORLD.get(id) == world) {
                PENDING.remove(id);
                PENDING_SINCE.remove(id);
                PENDING_WORLD.remove(id);
            }
        }
    }
}
