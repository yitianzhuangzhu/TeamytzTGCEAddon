package com.teamytz.tgceaddon.client;

import java.util.List;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import techguns.client.ClientProxy;

/**
 * 核弹重做（docs/18）冲击波云雾 + 贴地扬尘（客户端）。
 *
 * <p><b>1.20.0 云团</b>：引爆瞬间（{@link NukeClientState#onEvent}）在爆心一次性生成整圈云团
 * （{@link #spawnInitialCloud}）：粒子本身带向外速度（≈1.7~2.2 格/tick）自己飞出去，形成逐渐扩散的云环。</p>
 *
 * <p><b>1.21.0 扬尘（加回来）</b>：在云团之外，每 tick 沿当前冲击波前沿的地面交圆
 * <code>rh = sqrt(r² - (h - y)²)</code>（与服务器破坏用的同一个 r(t)=shockSpeed*t）生成一圈贴地扬尘
 * （{@code tgce_shocktrail}，短命、低外速），越靠外越稀，模拟冲击波扫过地面扬起的尘土；
 * 与云团叠加后既有"整圈云团向外飞"，也有"前沿一路扬尘"。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class NukeShockwaveFx {

    /** 粒子只在这个距离内生成（超过就跳过，省性能） */
    private static final double MAX_SPAWN_DISTANCE = 512.0D;
    /** 自建 FX 名（TGFX 会把配置块名转小写） */
    private static final String FX_CLOUD = "tgce_shockcloud";
    private static final String FX_DUST = "tgce_shockdust";
    private static final String FX_TRAIL = "tgce_shocktrail";

    private NukeShockwaveFx() {
    }

    /**
     * 引爆瞬间调用一次（客户端主线程，来自 {@link NukeClientState#onEvent}）：一次性生成整圈向外飞的云团。
     */
    public static void spawnInitialCloud(Minecraft mc, NukeClientState.Event e) {
        if (mc == null || mc.world == null || mc.player == null || e == null) {
            return;
        }
        if (!ConfigHandler.nukeShockParticleEnabled) {
            return;
        }
        if (mc.player.getDistance(e.x, e.y, e.z) > MAX_SPAWN_DISTANCE) {
            return;
        }
        int fx = MathHelper.floor(e.x);
        int fz = MathHelper.floor(e.z);
        int top = mc.world.getHeight(fx, fz);
        boolean underground = e.y < (double) top - 4.0D;
        double baseY = underground ? (e.y + 0.5D) : ((double) top + 1.05D);

        int systems = Math.max(4, ConfigHandler.nukeShockParticleCount);
        int dustSystems = Math.max(2, systems / 2);
        try {
            // 云团：一次性生成 systems 个系统（每个 6~9 粒），粒子各自随机水平方向向外飞（OUTWARD）
            for (int i = 0; i < systems; i++) {
                double ox = (mc.world.rand.nextDouble() - 0.5D) * 4.0D;
                double oz = (mc.world.rand.nextDouble() - 0.5D) * 4.0D;
                double oy = mc.world.rand.nextDouble() * 0.8D;
                ClientProxy.get().createFX(FX_CLOUD, mc.world, e.x + ox, baseY + oy, e.z + oz, 0.0D, 0.0D, 0.0D, 1.0F);
            }
            // 低尘浪：更少、更快、寿命更短
            for (int i = 0; i < dustSystems; i++) {
                double ox = (mc.world.rand.nextDouble() - 0.5D) * 4.0D;
                double oz = (mc.world.rand.nextDouble() - 0.5D) * 4.0D;
                ClientProxy.get().createFX(FX_DUST, mc.world, e.x + ox, baseY + 0.1D, e.z + oz, 0.0D, 0.0D, 0.0D, 1.0F);
            }
        } catch (Throwable t) {
            if (ConfigHandler.nukeDebug) {
                TGCEAddon.getLogger().warn("[核弹][客户端] 生成冲击波云团 FX 失败: {}", t.toString());
            }
        }
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][客户端] 冲击波初始云雾 event#{} cloudSystems={} dustSystems={} baseY={} underground={}",
                    e.eventId, systems, dustSystems, String.format("%.1f", baseY), underground);
        }
    }

    // ===== 1.21.0：冲击波前沿贴地扬尘（每 tick 生成在 r(t) 地面环上） =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!ConfigHandler.nukeShockParticleEnabled) {
            return;
        }
        int n = ConfigHandler.nukeShockTrailCount;
        if (n <= 0) {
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
        int dim = mc.world.provider.getDimension();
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
            spawnTrailRing(mc, e, r, Math.min(n, 64));
        }
    }

    private static void spawnTrailRing(Minecraft mc, NukeClientState.Event e, double r, int n) {
        int fx = MathHelper.floor(e.x);
        int fz = MathHelper.floor(e.z);
        int centerTop = mc.world.getHeight(fx, fz);
        boolean underground = e.y < (double) centerTop - 4.0D;
        double angJitter = mc.world.rand.nextDouble() * (Math.PI * 2.0D / (double) n);
        // 越靠外扬尘越稀（按 r/R_shock 降低每点概率），避免远端堆叠
        double density = 1.0D - 0.55D * Math.min(1.0D, r / Math.max(0.05D, e.rShock));

        for (int i = 0; i < n; i++) {
            if (mc.world.rand.nextDouble() > density) {
                continue;
            }
            double ang = angJitter + (Math.PI * 2.0D * (double) i) / (double) n;
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            double px;
            double py;
            double pz;
            if (!underground) {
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
                px = e.x + r * cos;
                pz = e.z + r * sin;
                py = e.y;
            }
            try {
                ClientProxy.get().createFX(FX_TRAIL, mc.world, px, py, pz,
                        cos * 0.05D, 0.01D, sin * 0.05D, 1.0F);
            } catch (Throwable t) {
                return;
            }
        }
    }
}
