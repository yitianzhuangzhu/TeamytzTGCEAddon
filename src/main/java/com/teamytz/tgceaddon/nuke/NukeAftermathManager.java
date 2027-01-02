package com.teamytz.tgceaddon.nuke;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import techguns.TGRadiationSystem;
import techguns.capabilities.TGExtendedPlayer;
import techguns.entities.special.EntityRadiation;

/**
 * 核弹重做（docs/18/19）：核爆余波天气（1.26.0 最终时间轴）。
 *
 * <p><b>时间轴（默认值）</b>：</p>
 * <ol>
 *   <li>t = 0：核爆。橙黄天空从 0 持续到约 5 分钟（{@code skyTintFadeTicks=6000}）。</li>
 *   <li>t = 20 秒（400 tick {@code thunderStartDelayTicks}）：进入<b>干雷暴</b>（原版没有不下雨的雷暴，
 *       故自建：只开 thundering 不开 raining，雷暴暗天/雷声/闪电由本管理器驱动）。</li>
 *   <li>雷暴持续 4 分钟（4800 tick）至 t = 260 秒；期间每 15 秒（300 tick）在随机玩家附近落一道闪电。</li>
 *   <li>雷暴结束后进入<b>下雨</b>状态，持续 30 秒（600 tick）：原版 raining=true；<b>下雨开始时清除该区域的辐射</b>
 *       （移除区域内的 {@link EntityRadiation} 辐射场、清除生物的辐射药水效果、清零区域内玩家的辐射值）。</li>
 *   <li>下雨结束后恢复晴朗（thundering=false, raining=false），原版天气循环继续。</li>
 * </ol>
 *
 * <p><b>干雷暴原理</b>：原版 1.12.2 的闪电生成需要 {@code isRaining() && isThundering()}，雨滴渲染由 rainStrength 驱动。
 * 因此干雷暴期间每 tick 固化 {@code WorldInfo}: thundering=true、raining=false（并锁 thunderTime/rainTime/cleanWeatherTime）；
 * 服务器 {@code thunderingStrength} 照常升到 1，客户端经原版 {@code SPacketChangeGameState(8)} 获得雷暴强度
 * （天空/雾变暗）而 rainStrength 保持 0（不下雨）。原版闪电不会自然生成，由 {@link #spawnLightning} 手动
 * {@code addWeatherEffect(new EntityLightningBolt(...))}。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class NukeAftermathManager {

    private enum Phase {
        WAITING_THUNDER,
        THUNDER,
        RAIN
    }

    private static final class State {
        final double cx;
        final double cy;
        final double cz;
        final double radius;
        final long thunderStartTick;
        Phase phase = Phase.WAITING_THUNDER;
        long thunderEndTick;
        long rainEndTick;
        long nextLightningTick;

        State(long thunderStartTick, double cx, double cy, double cz, double radius) {
            this.thunderStartTick = thunderStartTick;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.radius = radius;
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    // 1.30.3：Boss 在场时的干雷暴（按维度）：记录倒计时到期 tick / 最近一次看到 Boss 的 tick / 下次闪电 tick
    /** 1.30.4：Boss 存在期间每 tick 刷新；Boss 不可见后进入 30 秒（600 tick）倒计时，倒计时结束才结束干雷暴 */
    public static final int BOSS_WEATHER_LINGER_TICKS = 600;
    private static final Map<Integer, Long> BOSS_STORM_EXPIRE = new HashMap<>();
    private static final Map<Integer, Long> BOSS_LAST_SEEN = new HashMap<>();
    private static final Map<Integer, Long> BOSS_NEXT_LIGHTNING = new HashMap<>();

    private NukeAftermathManager() {
    }

    /**
     * 核弹引爆时调用（由 NukeDetonation）：安排核爆后 20 秒进入干雷暴（时间轴由配置决定），
     * 并记录爆心与冲击波半径用于下雨开始时清除区域辐射。
     * 若已有进行中的雷暴/下雨，先恢复天气再按新核弹重新排程。
     */
    public static void onNukeDetonated(World world, double x, double y, double z, double radius) {
        if (world == null || world.isRemote) {
            return;
        }
        if (!ConfigHandler.nukeThunderEnabled) {
            return;
        }
        int dim = world.provider.getDimension();
        State old = STATES.get(dim);
        if (old != null && old.phase != Phase.WAITING_THUNDER) {
            clearAllWeather(world);
        }
        long delay = Math.max(0, ConfigHandler.nukeThunderStartDelayTicks);
        State st = new State(world.getTotalWorldTime() + delay, x, y, z, radius);
        STATES.put(dim, st);
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][余波] 余波天气已排程：dim={} 雷暴开始于 {} tick 后（核爆后 {} 秒），持续 {} tick；之后下雨 {} tick",
                    dim, delay, String.format("%.0f", delay / 20.0D),
                    ConfigHandler.nukeThunderDurationTicks, ConfigHandler.nukeRainDurationTicks);
        }
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        World world = event.world;
        int dim = world.provider.getDimension();
        long now = world.getTotalWorldTime();
        // ===== 1.30.3/1.30.4：Boss（FB 战斗机）在场 → 干雷暴（thundering=true, raining=false + 周期闪电）；
        // 每次看到 Boss 都把到期时间刷新为 now+600 tick（30 秒）；Boss 不可见（脱离飞出追踪范围/区块暂未加载/死亡）后
        // 进入 30 秒倒计时，期间雷暴与橙黄天空继续保持；倒计时结束才真正恢复天气。=====
        boolean bossAlive = hasLivingBoss(world);
        Long bossExpire = BOSS_STORM_EXPIRE.get(dim);
        boolean bossStormActive = bossExpire != null;
        if (bossAlive && world.provider.hasSkyLight()) {
            long lastSeen = BOSS_LAST_SEEN.containsKey(dim) ? BOSS_LAST_SEEN.get(dim) : Long.MIN_VALUE;
            if (!bossStormActive) {
                BOSS_NEXT_LIGHTNING.put(dim, now + nextLightningDelay(world.rand));
                TGCEAddon.getLogger().info("[Boss][天气] 检测到 FB Boss → 开始干雷暴（thundering=true, raining=false，每 15 秒左右闪电），天空染为核爆橙黄色；Boss 消失后仍会保持 {} 秒",
                        BOSS_WEATHER_LINGER_TICKS / 20);
            } else if (now - lastSeen > 2L) {
                TGCEAddon.getLogger().info("[Boss][天气] FB Boss 重新出现 → 干雷暴/橙黄天空倒计时重置为 {} 秒", BOSS_WEATHER_LINGER_TICKS / 20);
            }
            BOSS_LAST_SEEN.put(dim, now);
            BOSS_STORM_EXPIRE.put(dim, now + BOSS_WEATHER_LINGER_TICKS);
            maintainBossStorm(world, dim, now);
            return;
        }
        if (bossStormActive) {
            long expire = bossExpire.longValue();
            if (now < expire) {
                // 倒计时中：Boss 暂不可见，但雷暴与橙黄天空继续保持
                long lastSeen = BOSS_LAST_SEEN.containsKey(dim) ? BOSS_LAST_SEEN.get(dim) : Long.MIN_VALUE;
                if (now - lastSeen == 1L) {
                    TGCEAddon.getLogger().info("[Boss][天气] FB Boss 暂不可见（脱离/超出追踪范围/已死亡）→ 进入 {} 秒倒计时，期间继续保持干雷暴与橙黄天空",
                            BOSS_WEATHER_LINGER_TICKS / 20);
                }
                maintainBossStorm(world, dim, now);
                return;
            }
            // 30 秒倒计时结束：结束 Boss 干雷暴/橙黄天空
            BOSS_STORM_EXPIRE.remove(dim);
            BOSS_LAST_SEEN.remove(dim);
            BOSS_NEXT_LIGHTNING.remove(dim);
            State ns = STATES.get(dim);
            if (ns == null || ns.phase == Phase.WAITING_THUNDER) {
                clearAllWeather(world);
            }
            TGCEAddon.getLogger().info("[Boss][天气] FB Boss 消失 {} 秒倒计时结束 → 结束干雷暴与橙黄天空，恢复{}",
                    BOSS_WEATHER_LINGER_TICKS / 20, ns == null ? "晴朗天气" : "核爆余波天气流程");
        }
        State st = STATES.get(dim);
        if (st == null) {
            return;
        }
        if (st.phase == Phase.WAITING_THUNDER) {
            if (now < st.thunderStartTick) {
                return;
            }
            if (!world.provider.hasSkyLight()) {
                // 下界/末地没有天气与天空，不启动
                STATES.remove(dim);
                return;
            }
            startThunder(world, st, now);
            return;
        }
        if (st.phase == Phase.THUNDER) {
            if (now >= st.thunderEndTick) {
                startRain(world, st, now);
                return;
            }
            maintainThunder(world, st, now);
            return;
        }
        if (st.phase == Phase.RAIN) {
            if (now >= st.rainEndTick) {
                clearAllWeather(world);
                STATES.remove(dim);
                if (ConfigHandler.nukeDebug) {
                    TGCEAddon.getLogger().info("[核弹][余波] 下雨结束：dim={} 恢复晴朗", dim);
                }
                return;
            }
            maintainRain(world, st, now);
        }
    }

    // ===== 阶段：干雷暴 =====

    /** 1.30.3：世界中是否存在存活的 FB Boss（血条 >0 且未死亡；死亡滑翔阶段 health=0 不算）。 */
    private static boolean hasLivingBoss(World world) {
        for (Object o : world.loadedEntityList) {
            if (o instanceof com.teamytz.tgceaddon.entities.EntityFB) {
                com.teamytz.tgceaddon.entities.EntityFB fb = (com.teamytz.tgceaddon.entities.EntityFB) o;
                if (fb != null && !fb.isDead && fb.getHealth() > 0.0F) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 1.30.3：Boss 干雷暴每 tick 固化：保持 thundering=true、raining=false，并周期在玩家附近落雷。 */
    private static void maintainBossStorm(World world, int dim, long now) {
        WorldInfo info = world.getWorldInfo();
        info.setCleanWeatherTime(0);
        info.setRaining(false);
        info.setThundering(true);
        info.setThunderTime(120000);
        if (info.getRainTime() < 121000) {
            info.setRainTime(121000);
        }
        Long next = BOSS_NEXT_LIGHTNING.get(dim);
        if (next == null) {
            BOSS_NEXT_LIGHTNING.put(dim, now + nextLightningDelay(world.rand));
            return;
        }
        if (ConfigHandler.nukeThunderLightningEnabled && now >= next) {
            spawnLightning(world);
            BOSS_NEXT_LIGHTNING.put(dim, now + nextLightningDelay(world.rand));
        }
    }

    private static void startThunder(World world, State st, long now) {
        WorldInfo info = world.getWorldInfo();
        st.phase = Phase.THUNDER;
        st.thunderEndTick = now + Math.max(200, ConfigHandler.nukeThunderDurationTicks);
        st.nextLightningTick = now + nextLightningDelay(world.rand);
        info.setCleanWeatherTime(0);
        info.setRaining(false);
        info.setThundering(true);
        info.setThunderTime((int) Math.min(Integer.MAX_VALUE, st.thunderEndTick - now + 20));
        info.setRainTime((int) Math.min(Integer.MAX_VALUE, st.thunderEndTick - now + 1000));
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][余波] 干雷暴开始：dim={} 持续 {} tick（thundering=true, raining=false）",
                    world.provider.getDimension(), st.thunderEndTick - now);
        }
    }

    /** 每 tick 固化：不下雨、保持雷暴状态和计时，避免原版天气循环把它提前关掉或切到下雨 */
    private static void maintainThunder(World world, State st, long now) {
        WorldInfo info = world.getWorldInfo();
        info.setCleanWeatherTime(0);
        info.setRaining(false);
        info.setThundering(true);
        int remain = (int) Math.min(1200000L, st.thunderEndTick - now);
        info.setThunderTime(remain + 20);
        if (info.getRainTime() < remain + 1000) {
            info.setRainTime(remain + 1000);
        }
        if (ConfigHandler.nukeThunderLightningEnabled && now >= st.nextLightningTick) {
            spawnLightning(world);
            st.nextLightningTick = now + nextLightningDelay(world.rand);
        }
    }

    // ===== 阶段：下雨（30 秒；下雨开始时清除区域辐射） =====

    private static void startRain(World world, State st, long now) {
        WorldInfo info = world.getWorldInfo();
        clearRadiationInArea(world, st);
        st.phase = Phase.RAIN;
        st.rainEndTick = now + Math.max(20, ConfigHandler.nukeRainDurationTicks);
        info.setCleanWeatherTime(0);
        info.setThundering(false);
        info.setRaining(true);
        info.setRainTime((int) Math.min(Integer.MAX_VALUE, st.rainEndTick - now + 20));
        if (info.getThunderTime() < ConfigHandler.nukeRainDurationTicks + 1000) {
            info.setThunderTime(12000 + world.rand.nextInt(12000));
        }
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][余波] 干雷暴结束→下雨：dim={} 下雨 {} tick；已清除该区域辐射",
                    world.provider.getDimension(), st.rainEndTick - now);
        }
    }

    private static void maintainRain(World world, State st, long now) {
        WorldInfo info = world.getWorldInfo();
        info.setCleanWeatherTime(0);
        info.setThundering(false);
        info.setRaining(true);
        int remain = (int) Math.min(1200000L, st.rainEndTick - now);
        info.setRainTime(remain + 20);
        if (info.getThunderTime() < remain + 1000) {
            info.setThunderTime(remain + 1000);
        }
    }

    private static void clearAllWeather(World world) {
        WorldInfo info = world.getWorldInfo();
        info.setThundering(false);
        info.setRaining(false);
        info.setThunderTime(12000 + world.rand.nextInt(12000));
        info.setRainTime(12000 + world.rand.nextInt(12000));
        info.setCleanWeatherTime(0);
    }

    /**
     * 下雨开始时清除该区域辐射：移除区域内的 EntityRadiation 辐射场、清除区域内生物的辐射药水效果、
     * 清零区域内玩家的辐射值（TGExtendedPlayer.radlevel；之前累积的 radlevel 不会自然衰减，会继续触发辐射病症与 HUD）。
     */
    private static void clearRadiationInArea(World world, State st) {
        double clearR = Math.max(16.0D, st.radius + 16.0D);
        double clearR2 = clearR * clearR;

        int removedFields = 0;
        List<Entity> entities = new ArrayList<>(world.loadedEntityList);
        for (Entity e : entities) {
            if (!(e instanceof EntityRadiation) || e.isDead) {
                continue;
            }
            double dx = e.posX - st.cx;
            double dy = e.posY - st.cy;
            double dz = e.posZ - st.cz;
            if (dx * dx + dy * dy + dz * dz <= clearR2) {
                e.setDead();
                removedFields++;
            }
        }

        int clearedLiving = 0;
        AxisAlignedBB bb = new AxisAlignedBB(st.cx - clearR, st.cy - clearR, st.cz - clearR,
                st.cx + clearR, st.cy + clearR, st.cz + clearR);
        List<EntityLivingBase> living = world.getEntitiesWithinAABB(EntityLivingBase.class, bb);
        for (EntityLivingBase e : living) {
            double dx = e.posX - st.cx;
            double dy = e.posY - st.cy;
            double dz = e.posZ - st.cz;
            if (dx * dx + dy * dy + dz * dz > clearR2) {
                continue;
            }
            if (TGRadiationSystem.radiation_effect != null) {
                e.removePotionEffect(TGRadiationSystem.radiation_effect);
            }
            if (e instanceof EntityPlayer) {
                TGExtendedPlayer props = TGExtendedPlayer.get((EntityPlayer) e);
                if (props != null) {
                    props.radlevel = 0;
                }
            }
            clearedLiving++;
        }
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][余波] 清除区域辐射：中心=({},{},{}) 半径={} 移除辐射场={} 清除生物={}",
                    String.format("%.1f", st.cx), String.format("%.1f", st.cy), String.format("%.1f", st.cz),
                    String.format("%.0f", clearR), removedFields, clearedLiving);
        }
    }

    private static int nextLightningDelay(Random rand) {
        int min = Math.max(1, ConfigHandler.nukeThunderLightningMinTicks);
        int max = Math.max(min, ConfigHandler.nukeThunderLightningMaxTicks);
        return min + rand.nextInt(max - min + 1);
    }

    /** 在随机玩家附近找地表并生成一道原版闪电（EntityLightningBolt，附带闪电与雷声） */
    private static void spawnLightning(World world) {
        List<EntityPlayer> players = world.playerEntities;
        if (players == null || players.isEmpty()) {
            return;
        }
        EntityPlayer target = players.get(world.rand.nextInt(players.size()));
        double angle = world.rand.nextDouble() * Math.PI * 2.0D;
        int maxRadius = Math.max(4, ConfigHandler.nukeThunderLightningRadius);
        double radius = 6.0D + world.rand.nextDouble() * (double) Math.max(1, maxRadius - 6);
        int bx = MathHelper.floor(target.posX + Math.cos(angle) * radius);
        int bz = MathHelper.floor(target.posZ + Math.sin(angle) * radius);
        if (!world.isBlockLoaded(new BlockPos(bx, 0, bz))) {
            return;
        }
        int by = world.getHeight(bx, bz);
        EntityLightningBolt bolt = new EntityLightningBolt(world, bx + 0.5D, (double) by, bz + 0.5D, false);
        world.addWeatherEffect(bolt);
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][余波] 干雷暴闪电：dim={} pos=({},{},{}) 距玩家 {}",
                    world.provider.getDimension(), bx, by, bz, target.getName());
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld() != null) {
            int dim = event.getWorld().provider.getDimension();
            STATES.remove(dim);
            BOSS_STORM_EXPIRE.remove(dim);
            BOSS_LAST_SEEN.remove(dim);
            BOSS_NEXT_LIGHTNING.remove(dim);
        }
    }
}
