package com.teamytz.tgceaddon.client;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.MathHelper;
import techguns.client.ClientProxy;

/**
 * 核弹重做（docs/18）冲击波云雾（客户端，1.20.0 改为"一次性生成整圈、粒子自己向外跑"）。
 *
 * <p>引爆瞬间（收到 {@code NukeEventMessage} 时）在爆心一次性生成一整圈云团：</p>
 * <ul>
 *   <li>{@code tgce_shockcloud}（{@code largesmoke} 大烟团）：外移初速 ≈ 1.7~2.2 格/tick、极低阻尼
 *       （0.997~0.9985），寿命 34~44 tick → 约 40 tick 内向外滚出 ~65~84 格，与服务器破坏前沿
 *       {@code r(t)=shockSpeed*t}（默认 2.0 格/tick、R_shock=80）大致同速；</li>
 *   <li>{@code tgce_shockdust}（{@code dustclouds02} 低尘浪）：更快（2.2~2.8 格/tick）、更短命（24~34 tick），
 *       领在最前沿。</li>
 * </ul>
 *
 * <p><b>不再每 tick 在新半径上生成粒子</b>——粒子从爆心出发，靠自己的速度形成"一圈逐渐向外扩散"的冲击波。
 * 速度换算：科技枪 {@code TGParticle} 实际速度 = FX {@code Velocity * 0.05}，之后每 tick {@code *= VelocityDamping}。</p>
 *
 * <p>生成点高度：地表/空爆取爆心所在列的地表 {@code getHeight+1}（贴地）；地下爆炸取爆心 y+0.5。
 * 云雾数量由 {@code nukeShockParticleCount} 控制（一次性生成的云团系统数，默认 12 → 约 24~36 个大烟团）。</p>
 */
public final class NukeShockwaveFx {

    /** 自建 FX 名（TGFX 会把配置块名转小写） */
    private static final String FX_CLOUD = "tgce_shockcloud";
    private static final String FX_DUST = "tgce_shockdust";

    private NukeShockwaveFx() {
    }

    /**
     * 引爆瞬间调用一次（客户端主线程，来自 {@link NukeClientState#onEvent}）。
     */
    public static void spawnInitialCloud(Minecraft mc, NukeClientState.Event e) {
        if (mc == null || mc.world == null || mc.player == null || e == null) {
            return;
        }
        if (!ConfigHandler.nukeShockParticleEnabled) {
            return;
        }
        if (mc.player.getDistance(e.x, e.y, e.z) > 512.0D) {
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
            // 云团：一次性生成 systems 个系统（每个 2~3 粒），粒子各自随机水平方向向外飞（OUTWARD）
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
}
