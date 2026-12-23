package com.teamytz.tgceaddon.nuke;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;

import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 核爆余波天气（1.25.0）：核爆后橙黄天空持续约 5 分钟，随后进入「干雷暴」——雷暴但不降雨。
 *
 * <p>原版没有“不下雨的雷暴”：原版雷暴与降雨联动（雷电生成需要 isRaining() && isThundering()，
 * 且雨强驱动雨滴渲染）。这里自建干雷暴：</p>
 * <ul>
 *   <li>只用原版 {@code WorldInfo} 的 thundering 状态（不置 raining）：服务器端 {@code thunderingStrength}
 *       照常升到 1（天空/雾变暗的雷暴氛围），客户端 rainStrength 保持 0 → 不下雨；</li>
 *   <li>原版雷电因 isRaining()==false 不会自然生成，由本管理器按随机间隔在随机玩家附近手动生成
 *       {@link EntityLightningBolt}（含闪电与雷声）；</li>
 *   <li>每 tick 固化 raining=false / thundering=true / 计时器，保证天气循环、cleanWeatherTime 不会提前结束；</li>
 *   <li>期间若自然天气本来在下雨，雨强会在约 5 秒内淡出（原版机制）；</li>
 *   <li>结束后恢复晴朗（thundering=false, raining=false，并给随机晴朗时长）。</li>
 * </ul>
 *
 * <p>时间轴（1.25.1）：核爆后经过 {@code thunderStartDelayTicks}（默认 3600 tick = 3 分钟）进入干雷暴，
 * 持续 {@code thunderDurationTicks}（默认 1200 tick = 2 分钟）；橙黄天空仍持续约 5 分钟（skyTintFadeTicks=6000），
 * 所以雷暴发生在橙黄天空的后 2 分钟（第 3~5 分钟），两者可叠加。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class NukeAftermathManager {

    private static final Map<Integer, State> STATES = new HashMap<>();

    private static final class State {
        final long thunderStartTick;
        long thunderEndTick;
        boolean active;
        long nextLightningTick;

        State(long thunderStartTick) {
            this.thunderStartTick = thunderStartTick;
        }
    }

    private NukeAftermathManager() {
    }

    /**
     * 核弹引爆时调用（由 NukeDetonation）：安排在橙黄天空淡出结束后开始干雷暴。
     * 若已有进行中的干雷暴，先结束它，再按新核弹的时间轴重新开始。
     */
    public static void onNukeDetonated(World world, double rShock, double shockSpeed) {
        if (world == null || world.isRemote) {
            return;
        }
        if (!ConfigHandler.nukeThunderEnabled) {
            return;
        }
        int dim = world.provider.getDimension();
        State old = STATES.get(dim);
        if (old != null && old.active) {
            clearThunder(world);
        }
        long delay = Math.max(0, ConfigHandler.nukeThunderStartDelayTicks);
        State st = new State(world.getTotalWorldTime() + delay);
        STATES.put(dim, st);
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][余波] 干雷暴已排程：dim={} 开始于 {} tick 后（核爆后 {} 秒），持续 {} tick",
                    dim, delay, String.format("%.0f", delay / 20.0D), ConfigHandler.nukeThunderDurationTicks);
        }
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        World world = event.world;
        int dim = world.provider.getDimension();
        State st = STATES.get(dim);
        if (st == null) {
            return;
        }
        long now = world.getTotalWorldTime();
        if (!st.active) {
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
        if (now >= st.thunderEndTick) {
            clearThunder(world);
            STATES.remove(dim);
            if (ConfigHandler.nukeDebug) {
                TGCEAddon.getLogger().info("[核弹][余波] 干雷暴结束：dim={} 恢复晴朗", dim);
            }
            return;
        }
        maintainThunder(world, st, now);
    }

    private static void startThunder(World world, State st, long now) {
        WorldInfo info = world.getWorldInfo();
        st.active = true;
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

    private static void clearThunder(World world) {
        WorldInfo info = world.getWorldInfo();
        info.setThundering(false);
        info.setRaining(false);
        info.setThunderTime(12000 + world.rand.nextInt(12000));
        info.setRainTime(12000 + world.rand.nextInt(12000));
        info.setCleanWeatherTime(0);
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
            STATES.remove(event.getWorld().provider.getDimension());
        }
    }
}
