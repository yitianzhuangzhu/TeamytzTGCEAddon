package com.teamytz.tgceaddon.client;

import java.util.List;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 核弹重做（docs/18）阶段 6：贴地冲击波粒子环（客户端本地模拟）。
 *
 * <p>每 tick 对每个活跃事件算 {@code r = min(rShock, speed*elapsed)}（与服务器破坏同一个 r(t)）：
 * 沿方位角采样 N 个点，取地面高度 {@code h=world.getHeight(x,z)}，按球面与地面相交
 * {@code rh = sqrt(r² - (h - y)²)} 求地面环位置，在 {@code (cx + rh·cosθ, h+1, cz + rh·sinθ)} 生成粒子。
 * 空爆时波前还没触及地面则跳过；地下爆炸退化为 y 平面上的球面环。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class NukeShockwaveFx {

    /** 粒子只在这个距离内生成（超过就跳过，省性能） */
    private static final double MAX_SPAWN_DISTANCE = 512.0D;

    private NukeShockwaveFx() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!ConfigHandler.nukeShockParticleEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            return;
        }
        List<NukeClientState.Event> events = NukeClientState.activeEvents();
        if (events.isEmpty()) {
            return;
        }
        int every = Math.max(1, ConfigHandler.nukeShockParticleEveryNTicks);
        long now = mc.world.getTotalWorldTime();
        if (every > 1 && (now % every) != 0L) {
            return;
        }
        int dim = mc.world.provider.getDimension();
        int n = Math.max(8, ConfigHandler.nukeShockParticleCount);
        for (NukeClientState.Event e : events) {
            if (e.dimension != dim) {
                continue;
            }
            double el = NukeClientState.elapsedTicks(e);
            if (el <= 0.0D) {
                continue;
            }
            double r = Math.min(e.rShock, (double) e.speed * el);
            if (r <= 0.5D || r >= e.rShock) {
                continue;
            }
            if (mc.player.getDistance(e.x, e.y, e.z) > MAX_SPAWN_DISTANCE) {
                continue;
            }
            spawnRing(mc, e, r, n);
        }
    }

    private static void spawnRing(Minecraft mc, NukeClientState.Event e, double r, int n) {
        int fx = MathHelper.floor(e.x);
        int fz = MathHelper.floor(e.z);
        int centerTop = mc.world.getHeight(fx, fz);
        boolean underground = e.y < (double) centerTop - 4.0D;

        for (int i = 0; i < n; i++) {
            double ang = (Math.PI * 2.0D * (double) i) / (double) n;
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            double px;
            double py;
            double pz;
            if (!underground) {
                // 球面与地形地面的交圆：迭代两次让 rh 与地面高度一致
                double h = (double) centerTop + 1.0D;
                double rh = -1.0D;
                for (int iter = 0; iter < 2; iter++) {
                    double dy = h - e.y;
                    if (Math.abs(dy) >= r) {
                        rh = -1.0D;
                        break;
                    }
                    rh = Math.sqrt(Math.max(0.0D, r * r - dy * dy));
                    int bx = MathHelper.floor(e.x + rh * cos);
                    int bz = MathHelper.floor(e.z + rh * sin);
                    if (!mc.world.isBlockLoaded(new BlockPos(bx, 0, bz))) {
                        rh = -1.0D;
                        break;
                    }
                    h = (double) mc.world.getHeight(bx, bz) + 1.0D;
                }
                if (rh < 0.0D) {
                    continue;
                }
                px = e.x + rh * cos;
                pz = e.z + rh * sin;
                py = h + 0.05D;
            } else {
                // 地下爆炸：退化为同一水平面的球面环
                px = e.x + r * cos;
                pz = e.z + r * sin;
                py = e.y;
            }
            double prog = Math.min(1.0D, r / Math.max(0.05D, e.rShock));
            double outSpeed = 0.05D + 0.12D * prog;
            double vx = cos * outSpeed;
            double vz = sin * outSpeed;
            double vy = 0.04D;
            // 尘云（主）
            mc.world.spawnParticle(EnumParticleTypes.CLOUD, px, py, pz, vx, vy, vz);
            if ((i & 3) == 0) {
                mc.world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, px, py + 0.1D, pz, vx * 0.6D, vy * 0.5D, vz * 0.6D);
            }
            if ((i & 7) == 0) {
                mc.world.spawnParticle(EnumParticleTypes.EXPLOSION_NORMAL, px, py + 0.2D, pz, vx, 0.02D, vz);
            }
        }
        if (ConfigHandler.nukeDebug && (mc.world.getTotalWorldTime() & 7L) == 0L) {
            TGCEAddon.getLogger().info("[核弹][客户端] 冲击波粒子环 event#{} r={} samples={} underground={}",
                    e.eventId, String.format("%.1f", r), n, underground);
        }
    }
}
