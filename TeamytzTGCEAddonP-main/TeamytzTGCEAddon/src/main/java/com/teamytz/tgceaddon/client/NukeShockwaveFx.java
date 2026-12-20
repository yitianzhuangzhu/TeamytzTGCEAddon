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
 * 核弹重做（docs/18）冲击波视觉效果（客户端本地模拟）。
 *
 * <p>每 tick 对每个活跃事件算 {@code r = min(rShock, speed*elapsed)}（与服务器破坏同一个 r(t)）：
 * 沿方位角采样 N 个点（{@code nukeShockParticleCount}，默认 8），取地面高度 {@code h=world.getHeight(x,z)}，
 * 按球面与地面相交 {@code rh = sqrt(r² - (h - y)²)} 求地面环位置。</p>
 *
 * <p><b>1.19.0 改为翻滚云团</b>：不再用原版小粒子，而是在环上每个采样点生成科技枪粒子系统的
 * 自建 FX（{@code assets/tgceaddon/particles/nuke_shockcloud.txt}，ClientProxy.preInit 加载）：</p>
 * <ul>
 *   <li>{@code tgce_shockcloud}：{@code largesmoke} 大烟团（Size 3.5~6 → 持续膨胀到 ~12 格），
 *       随机旋转+自旋（angleRate）、外飘+上升、渐隐——形成向外翻滚推进的云墙；</li>
 *   <li>{@code tgce_shockdust}：{@code dustclouds02} 低矮尘浪（更快外飘、寿命更短），补贴地前沿。</li>
 * </ul>
 * <p>空爆时波前未触及地面则跳过；地下爆炸（y 低于地面 4 格以上）退化为同一 y 平面的球面环；
 * 超出 512 格不生成。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class NukeShockwaveFx {

    /** 粒子只在这个距离内生成（超过就跳过，省性能） */
    private static final double MAX_SPAWN_DISTANCE = 512.0D;
    /** 自建 FX 名（TGFX 会把配置块名转小写） */
    private static final String FX_CLOUD = "tgce_shockcloud";
    private static final String FX_DUST = "tgce_shockdust";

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
        int n = Math.max(4, ConfigHandler.nukeShockParticleCount);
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
        double angJitter = mc.world.rand.nextDouble() * (Math.PI * 2.0D / (double) n);

        for (int i = 0; i < n; i++) {
            double ang = angJitter + (Math.PI * 2.0D * (double) i) / (double) n;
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
            // 系统漂移速度（TGParticleSystem.pos += motion；粒子按 SystemVelocityFactor 继承一部分）
            double outSpeed = 0.10D + 0.28D * prog;
            double vx = cos * outSpeed;
            double vz = sin * outSpeed;
            double vy = 0.015D + 0.03D * prog;

            // 翻滚云团（主）：每个采样点一团（largesmoke 大尺寸 + 旋转 + 外飘上升）
            try {
                ClientProxy.get().createFX(FX_CLOUD, mc.world, px, py + 0.35D, pz, vx, vy, vz, 1.0F);
                // 云墙上层（1.19.1 加密）：隔点再补一团更高、更慢外飘的云，形成有厚度的翻滚墙面
                if ((i & 1) == 0) {
                    ClientProxy.get().createFX(FX_CLOUD, mc.world, px, py + 1.6D, pz,
                            vx * 0.8D, vy * 1.5D, vz * 0.8D, 1.0F);
                }
                // 贴地尘浪（次）：每个采样点都补一团更快更低的尘（dustclouds02）
                ClientProxy.get().createFX(FX_DUST, mc.world, px, py + 0.1D, pz,
                        vx * 1.4D, vy * 0.6D, vz * 1.4D, 1.0F);
            } catch (Throwable t) {
                if (ConfigHandler.nukeDebug) {
                    TGCEAddon.getLogger().warn("[核弹][客户端] 生成冲击波云团 FX 失败: {}", t.toString());
                }
            }
        }
        if (ConfigHandler.nukeDebug && (mc.world.getTotalWorldTime() & 7L) == 0L) {
            TGCEAddon.getLogger().info("[核弹][客户端] 冲击波云团环 event#{} r={} samples={} underground={}",
                    e.eventId, String.format("%.1f", r), n, underground);
        }
    }
}
