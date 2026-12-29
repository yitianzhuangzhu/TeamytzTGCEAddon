package com.teamytz.tgceaddon.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.entities.EntityMuzzleLight;
import com.teamytz.tgceaddon.network.NukeEventMessage;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import techguns.TGSounds;

/**
 * 核弹重做（docs/18）：客户端活跃事件表 + 天空/雾染色、白闪、震动、延迟核爆音的参数计算。
 *
 * <p>所有客户端表现都由服务端 {@link NukeEventMessage} 的同一组参数驱动：
 * {@code r(t)=min(rShock, speed*(worldTime-startWorldTime))}，与服务器破坏/点燃同速。</p>
 *
 * <p>热成像开启时（{@link ThermalRenderScope#shouldApplyTemperatureLight()}）天色/白闪让位，保持热成像黑天。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class NukeClientState {

    /** 白闪持续时间（tick） */
    public static final int FLASH_TICKS = 10;
    /** 相机震动持续时间（tick） */
    public static final int SHAKE_TICKS = 20;
    /** 声速换算：343 m/s = 17.15 格/tick */
    private static final double SOUND_SPEED_BLOCKS_PER_TICK = 17.15D;
    /** 近距玩家由服务端 playSound(volume 4.0 → 64 格)负责，超出这个距离才由客户端延迟音补上 */
    private static final double LOCAL_SOUND_SKIP_DISTANCE = 48.0D;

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
        /** 收到包时的客户端 tick 计数（1.22.0：客户端本地时钟，避免世界时间同步延迟导致 r(t) 错位） */
        public final long receivedClientTicks;

        Event(NukeEventMessage m, long receivedClientTicks) {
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
            this.receivedClientTicks = receivedClientTicks;
        }
    }

    /** 延迟核爆音（按距离/声速，在客户端到点时本地播放） */
    private static final class PendingSound {
        final double x;
        final double y;
        final double z;
        final long playAtWorldTime;
        final float volume;
        final int dimension;

        PendingSound(double x, double y, double z, long playAtWorldTime, float volume, int dimension) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.playAtWorldTime = playAtWorldTime;
            this.volume = volume;
            this.dimension = dimension;
        }
    }

    private static final List<Event> EVENTS = new ArrayList<>();
    private static final List<PendingSound> PENDING_SOUNDS = new ArrayList<>();
    /** 客户端 tick 计数（NukeClientState.onClientTick 末尾 +1），用于计算事件经过的 tick 数 */
    private static long clientTicks = 0L;

    // 橙黄色缓存（解析 "r,g,b"）
    private static Vec3d orangeColor = null;
    private static String orangeColorSource = null;
    /** 1.30.3：客户端当前世界中是否存在存活的 FB Boss（每客户端 tick 刷新；Boss 存在时天空/雾染成核爆橙黄色） */
    private static boolean bossPresentCache = false;
    /** 1.30.4：Boss 消失后橙黄天空的持续时间（30 秒 = 600 客户端 tick）；看到 Boss 时每 tick 刷新到期时间 */
    private static final int BOSS_TINT_LINGER_TICKS = 600;
    private static long bossTintExpireClientTick = -1L;
    private static int bossTintLastDim = Integer.MIN_VALUE;

    private NukeClientState() {
    }

    /** 由 {@link NukeEventMessage.Handler} 在主线程调用 */
    public static void onEvent(NukeEventMessage m) {
        if (m == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = (mc.world != null) ? mc.world.getTotalWorldTime() : 0L;
        Event ev = new Event(m, clientTicks);
        EVENTS.add(ev);

        if (mc.world != null) {
            if (mc.player != null) {
                // 1.20.0：引爆瞬间一次性生成整圈冲击波云雾（粒子自己向外飞，不再每 tick 在新半径生成）
                NukeShockwaveFx.spawnInitialCloud(mc, ev);
            }
            // 大范围动态光（OptiFine 动态光源；未装/关闭配置时无效，不影响功能）
            try {
                EntityMuzzleLight.spawnFlash(mc.world, m.x, m.y + 1.0D, m.z, 15, 40);
            } catch (Throwable ignored) {
            }
            // 远距延迟核爆音（声速 17.15 格/tick）
            if (mc.player != null) {
                double dist = mc.player.getDistance(m.x, m.y, m.z);
                if (dist > LOCAL_SOUND_SKIP_DISTANCE) {
                    long delay = (long) Math.ceil(dist / SOUND_SPEED_BLOCKS_PER_TICK);
                    float vol = (float) Math.max(4.0D, dist / 16.0D + 2.0D);
                    PENDING_SOUNDS.add(new PendingSound(m.x, m.y, m.z, now + delay, vol, m.dimension));
                }
            }
        }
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
        clientTicks++;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            EVENTS.clear();
            PENDING_SOUNDS.clear();
            bossPresentCache = false;
            bossTintExpireClientTick = -1L;
            bossTintLastDim = Integer.MIN_VALUE;
            return;
        }
        int dim = mc.world.provider.getDimension();
        if (dim != bossTintLastDim) {
            // 切换维度/世界：重置 Boss 天空倒计时，旧维度残留的橙黄不会带过来
            bossTintLastDim = dim;
            bossTintExpireClientTick = -1L;
            bossPresentCache = false;
        }
        if (computeBossPresent(mc.world)) {
            // 只要还看得到存活 Boss，就把倒计时刷新为 30 秒；
            // Boss 暂时不可见（脱离飞出客户端追踪范围）或已死亡后，橙黄天空继续保留 30 秒倒计时
            bossTintExpireClientTick = clientTicks + BOSS_TINT_LINGER_TICKS;
        }
        bossPresentCache = bossTintExpireClientTick >= clientTicks;
        long now = mc.world.getTotalWorldTime();
        Iterator<Event> it = EVENTS.iterator();
        while (it.hasNext()) {
            Event e = it.next();
            if (e.dimension != dim) {
                it.remove();
                continue;
            }
            double elapsed = elapsedTicks(e);
            long maxLife = (long) Math.ceil(e.rShock / Math.max(0.05D, e.speed))
                    + Math.max(20, ConfigHandler.nukeSkyTintFadeTicks) + 20L;
            if (elapsed > (double) maxLife) {
                it.remove();
            }
        }
        // 延迟核爆音到点播放（客户端本地）
        Iterator<PendingSound> sit = PENDING_SOUNDS.iterator();
        while (sit.hasNext()) {
            PendingSound s = sit.next();
            if (s.dimension != dim) {
                sit.remove();
                continue;
            }
            if (now >= s.playAtWorldTime) {
                try {
                    mc.world.playSound(s.x, s.y, s.z, TGSounds.NUKE_EXPLOSION, SoundCategory.BLOCKS,
                            s.volume, 1.0F, false);
                    if (ConfigHandler.nukeDebug) {
                        TGCEAddon.getLogger().info("[核弹][客户端] 延迟核爆音播放 vol={} pos=({},{},{})", s.volume,
                                fmt(s.x), fmt(s.y), fmt(s.z));
                    }
                } catch (Throwable ignored) {
                }
                sit.remove();
            }
        }
    }

    /** 当前维度的活跃事件（只读） */
    public static List<Event> activeEvents() {
        return EVENTS;
    }

    public static void clear() {
        EVENTS.clear();
        PENDING_SOUNDS.clear();
    }

    /** 事件已经过的 tick 数（1.22.0：客户端本地 tick 计数，从收到事件包起算，单调且无世界时间同步延迟） */
    public static double elapsedTicks(Event e) {
        return Math.max(0.0D, (double) (clientTicks - e.receivedClientTicks));
    }

    // ===== 天空/雾染色（阶段 7） =====

    /**
     * 天空/雾的橙黄强度（0..1，已含时间曲线与距离衰减、多事件取最大、热成像/配置门控）。
     *
     * @return null 表示不需要改色
     */
    public static Vec3d tint(Vec3d base, Entity camera) {
        float t = skyTintIntensity(camera);
        // 1.30.3：Boss 在场 → 天空/雾使用与核爆后相同的橙黄色（满强度），热成像瞄准时仍让位黑天空
        if (bossPresentCache && camera != null && !ThermalRenderScope.shouldApplyTemperatureLight()) {
            t = 1.0F;
        }
        if (t <= 0.001F || base == null) {
            return null;
        }
        Vec3d oc = orange();
        double r = clamp01(base.x * (1.0D - t) + oc.x * t);
        double g = clamp01(base.y * (1.0D - t) + oc.y * t);
        double b = clamp01(base.z * (1.0D - t) + oc.z * t);
        return new Vec3d(r, g, b);
    }

    /** 1.30.3：扫描客户端世界是否加载着存活的 FB Boss（health>0 且未 isDead）。 */
    private static boolean computeBossPresent(net.minecraft.world.World world) {
        if (world == null) {
            return false;
        }
        for (Entity e : world.loadedEntityList) {
            if (e instanceof com.teamytz.tgceaddon.entities.EntityFB) {
                com.teamytz.tgceaddon.entities.EntityFB fb = (com.teamytz.tgceaddon.entities.EntityFB) e;
                if (fb != null && !fb.isDead && fb.getHealth() > 0.0F) {
                    return true;
                }
            }
        }
        return false;
    }

    public static float skyTintIntensity(Entity camera) {
        if (!ConfigHandler.nukeSkyTintEnabled || camera == null) {
            return 0.0F;
        }
        if (ThermalRenderScope.shouldApplyTemperatureLight()) {
            return 0.0F; // 热成像让位（黑天空）
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return 0.0F;
        }
        int dim = mc.world.provider.getDimension();
        float best = 0.0F;
        int fadeTicks = Math.max(1, ConfigHandler.nukeSkyTintFadeTicks);
        float maxDist = ConfigHandler.nukeSkyTintMaxDistance;
        for (Event e : EVENTS) {
            if (e.dimension != dim) {
                continue;
            }
            double el = elapsedTicks(e);
            if (el < 0.0D) {
                continue;
            }
            double shockEnd = e.rShock / Math.max(0.05D, e.speed);
            float base;
            if (el < 2.0D) {
                base = (float) (el / 2.0D);
            } else if (el <= shockEnd) {
                base = 1.0F;
            } else {
                base = (float) Math.max(0.0D, 1.0D - (el - shockEnd) / (double) fadeTicks);
            }
            if (base <= 0.0F) {
                continue;
            }
            float df = distanceFactor(camera, e.x, e.y, e.z, maxDist);
            best = Math.max(best, base * df);
        }
        return Math.min(1.0F, best);
    }

    private static Vec3d orange() {
        String src = ConfigHandler.nukeSkyTintColor;
        if (orangeColor != null && src != null && src.equals(orangeColorSource)) {
            return orangeColor;
        }
        double r = 1.0D;
        double g = 0.62D;
        double b = 0.22D;
        try {
            if (src != null) {
                String[] parts = src.split(",");
                if (parts.length >= 3) {
                    r = clamp01(Double.parseDouble(parts[0].trim()) / 255.0D);
                    g = clamp01(Double.parseDouble(parts[1].trim()) / 255.0D);
                    b = clamp01(Double.parseDouble(parts[2].trim()) / 255.0D);
                }
            }
        } catch (Throwable ignored) {
        }
        orangeColor = new Vec3d(r, g, b);
        orangeColorSource = src;
        return orangeColor;
    }

    // ===== 白闪（阶段 7） =====

    /** 0..1 白闪覆盖强度（已乘 flashStrength 与距离衰减）；热成像/关闭配置时为 0 */
    public static float flashAlpha(Entity camera) {
        if (!ConfigHandler.nukeFlashEnabled || camera == null) {
            return 0.0F;
        }
        if (ThermalRenderScope.shouldApplyTemperatureLight()) {
            return 0.0F;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return 0.0F;
        }
        int dim = mc.world.provider.getDimension();
        float maxDist = ConfigHandler.nukeFlashMaxDistance;
        float best = 0.0F;
        for (Event e : EVENTS) {
            if (e.dimension != dim) {
                continue;
            }
            double el = elapsedTicks(e);
            if (el < 0.0D || el >= (double) FLASH_TICKS) {
                continue;
            }
            float fade = 1.0F - (float) (el / (double) FLASH_TICKS);
            float df = distanceFactor(camera, e.x, e.y, e.z, maxDist);
            best = Math.max(best, fade * df);
        }
        return Math.min(1.0F, best * ConfigHandler.nukeFlashStrength);
    }

    // ===== 相机震动（阶段 7） =====

    /** 当前震动幅度（度）；已含时间衰减与距离衰减、配置门控 */
    public static float shakeAmplitude(Entity camera) {
        if (!ConfigHandler.nukeShakeEnabled || camera == null) {
            return 0.0F;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return 0.0F;
        }
        int dim = mc.world.provider.getDimension();
        float maxDist = ConfigHandler.nukeFlashMaxDistance;
        float best = 0.0F;
        for (Event e : EVENTS) {
            if (e.dimension != dim) {
                continue;
            }
            double el = elapsedTicks(e);
            if (el < 0.0D || el >= (double) SHAKE_TICKS) {
                continue;
            }
            float fade = 1.0F - (float) (el / (double) SHAKE_TICKS);
            float df = distanceFactor(camera, e.x, e.y, e.z, maxDist);
            best = Math.max(best, fade * df);
        }
        return best * ConfigHandler.nukeShakeStrength;
    }

    private static float distanceFactor(Entity camera, double x, double y, double z, float maxDist) {
        if (maxDist <= 0.0F) {
            return 1.0F;
        }
        double dist = camera.getDistance(x, y, z);
        if (dist >= (double) maxDist) {
            return 0.0F;
        }
        return (float) Math.max(0.0F, 1.0D - dist / (double) maxDist);
    }

    private static double clamp01(double v) {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }

    private static String fmt(double v) {
        return String.format("%.1f", v);
    }
}
