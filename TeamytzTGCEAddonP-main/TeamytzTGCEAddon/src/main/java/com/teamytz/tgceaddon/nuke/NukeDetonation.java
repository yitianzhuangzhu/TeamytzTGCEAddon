package com.teamytz.tgceaddon.nuke;

import java.util.List;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.entities.projectiles.BlockPenetration;
import com.teamytz.tgceaddon.explosion.RayExplosion;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import techguns.TGPackets;
import techguns.TGRadiationSystem;
import techguns.TGSounds;
import techguns.entities.special.EntityRadiation;
import techguns.packets.PacketSpawnParticle;

/**
 * 核弹重做 —— 服务端引爆入口（docs/18）。
 *
 * <p>本阶段（阶段 1+2）实现：</p>
 * <ol>
 *   <li><b>第一轮 · 爆心</b>：直接走原版 {@link Explosion} 判定（{@code doExplosionA}）——
 *       方块是否被破坏由原版「伤害 / 方块爆炸抗性」算法决定，同时原版内部结算爆心区实体伤害与击退，
 *       并触发 {@code ForgeEventFactory.onExplosionDetonate}（其它 mod 可改列表）。</li>
 *   <li>候选方块由我们自己逐块 {@code onBlockExploded}（不调用原版 {@code doExplosionB}，
 *       避免原版粒子/音效；掉落按 {@code nukeCoreDropChance}）。</li>
 *   <li>安全模式（{@code BlockPenetration.canBreakBlocks(shooter) == false}）→
 *       <b>跳过全部方块破坏</b>（用户定：安全模式开启时完全没有任何破坏效果；伤害/视觉照常）。</li>
 *   <li>核爆粒子包（{@code NukeExplosion}，150 格）+ 核爆音效沿用科技枪；辐射生成 {@code EntityRadiation}
 *       （半径映射：内 {@code R_core}、外 {@code R_shock}）；注册冲击波事件并广播 {@code NukeEventMessage}。</li>
 * </ol>
 *
 * <p>参数（默认值见 docs/18 §2、§5）：{@code size = nukeCoreExplosionSize(20)}，
 * {@code R_core = 2*size(40)}，{@code R_ignite(48)}，{@code R_shock(64)}，{@code v(1.5) 格/tick}。</p>
 */
public final class NukeDetonation {

    private NukeDetonation() {
    }

    /**
     * 以配置参数引爆一次核弹（科技枪原版核火箭入口 / 调试命令）。
     */
    public static ShockwaveEvent detonate(World world, EntityLivingBase shooter, Entity projectile,
                                         double x, double y, double z) {
        return detonate(world, shooter, projectile, x, y, z, -1.0F);
    }

    /**
     * @param sizeOverride >0 时覆盖配置的 {@code coreExplosionSize}（供 /tgcenuke 调试）；否则用配置值
     */
    public static ShockwaveEvent detonate(World world, EntityLivingBase shooter, Entity projectile,
                                         double x, double y, double z, float sizeOverride) {
        if (world == null || world.isRemote) {
            return null;
        }
        float size = sizeOverride > 0.0F ? sizeOverride : ConfigHandler.nukeCoreExplosionSize;
        if (size < 1.0F) {
            size = 1.0F;
        }
        if (size > 64.0F) {
            size = 64.0F;
        }
        // R_core 派生自原版爆炸：doExplosionA 的实体伤害半径 f3 = size * 2
        double rCore = 2.0D * size;
        double rIgnite = Math.max(rCore + 4.0D, (double) ConfigHandler.nukeIgniteRadius);
        double rShock = Math.max(rIgnite + 4.0D, (double) ConfigHandler.nukeShockRadius);
        double speed = Math.max(0.05D, (double) ConfigHandler.nukeShockSpeed);

        // 用户定：安全模式开启时完全没有任何破坏效果（第一轮破坏 + 冲击波 + 点燃全跳过；伤害/视觉照常）
        boolean blockDestructionAllowed = BlockPenetration.canBreakBlocks(shooter);

        Entity exploder = shooter != null ? shooter : projectile;

        // ===== 第一轮 · 爆心 =====
        // 1.23.0：默认用自研射线爆炸算方块（球面射线 + 方块成本预算，见 docs/19）；
        // 配置 rayExplosionEnabled=false 时回退原版 Explosion 的 16³ 方块计算（完全旧行为）。
        Explosion ex;
        if (ConfigHandler.nukeRayExplosionEnabled) {
            ex = new RayExplosion(world, exploder, x, y, z, size, blockDestructionAllowed,
                    ConfigHandler.nukeRayEnergy, ConfigHandler.nukeRayRadius, ConfigHandler.nukeRayDensity);
        } else {
            ex = new Explosion(world, exploder, x, y, z, size, false, true);
        }
        if (ForgeEventFactory.onExplosionStart(world, ex)) {
            // 原版语义：被其它 mod 取消 → 整次爆炸不执行（我们也不做粒子/音效/冲击波）
            if (ConfigHandler.nukeDebug) {
                TGCEAddon.getLogger().info("[核弹] onExplosionStart 被取消（其它 mod 拦截），中止本次核爆");
            }
            return null;
        }
        // 内部：方块候选 + 爆心区实体伤害/击退 + ForgeEventFactory.onExplosionDetonate
        // 1.22.1：标记核弹伤害结算窗口 —— DynamicStealth 适配据此跳过近战/潜行攻击与刺杀增益
        NukeDamageContext.enter();
        try {
            ex.doExplosionA();
        } finally {
            NukeDamageContext.leave();
        }

        int broken = 0;
        if (blockDestructionAllowed) {
            broken = breakBlocks(world, ex);
            // 1.30.0：核爆瞬间蒸发燃烧半径内的水（在水面/水中把整列水移除为空气）
            if (ConfigHandler.nukeEvaporateWaterEnabled) {
                NukeCharredManager.evaporateWater(world, x, y, z, rIgnite);
            }
            // 1.28.1：不等待冲击波结束 —— 在爆心破坏方块的爆炸之后立刻开始烧焦地表替换，
            // 由 NukeCharredManager 按距离由近到远逐 tick 向外扩散（每 tick 预算 charredBlocksPerTick）
            NukeCharredManager.schedule(world, x, y, z, rCore, rIgnite);
        }

        // ===== 视觉/音效（沿用科技枪核爆） =====
        try {
            int dim = world.provider.getDimension();
            TGPackets.wrapper.sendToAllAround(new PacketSpawnParticle("NukeExplosion", x, y, z),
                    new NetworkRegistry.TargetPoint(dim, x, y, z, 150.0D));
        } catch (Throwable t) {
            TGCEAddon.getLogger().warn("[核弹] 发送 NukeExplosion 粒子包失败: {}", t.toString());
        }
        world.playSound(null, x, y, z, TGSounds.NUKE_EXPLOSION, SoundCategory.BLOCKS, 4.0F, 1.0F);

        // ===== 辐射（保留科技枪 EntityRadiation；半径反的公式由 MixinTGRadiationSystem 修正） =====
        if (ConfigHandler.nukeRadiationEnabled && TGRadiationSystem.isEnabled()) {
            // 1.26.0：辐射场持续到「雷暴结束开始下雨」时（由 NukeAftermathManager 在下雨开始时强制清除）；
            // 若关闭余波天气则保持原来的 60 秒。
            int radDurationTicks = 20 * 60;
            if (ConfigHandler.nukeThunderEnabled) {
                long untilRain = (long) Math.max(0, ConfigHandler.nukeThunderStartDelayTicks)
                        + Math.max(200, ConfigHandler.nukeThunderDurationTicks);
                radDurationTicks = (int) Math.min(Integer.MAX_VALUE, Math.max((long) radDurationTicks, untilRain + 40L));
            }
            spawnRadiation(world, projectile, x, y, z, rCore, rShock, radDurationTicks);
        }

        // ===== 冲击波事件（阶段 3 起逐 tick 破坏/点燃/伤害；当前推进半径并广播客户端） =====
        ShockwaveEvent ev = ShockwaveManager.start(world, x, y, z, rCore, rIgnite, rShock, speed,
                blockDestructionAllowed, ex, shooter, projectile);
        // 1.26.0：余波天气 —— 核爆后 20 秒进入干雷暴（4 分钟，每 15 秒闪电），之后下雨 30 秒并清除该区域辐射
        NukeAftermathManager.onNukeDetonated(world, x, y, z, rShock);

        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹] 引爆: pos=({},{},{}) size={} rCore={} rIgnite={} rShock={} speed={} blockDestructionAllowed={} coreBroken={}",
                    fmt(x), fmt(y), fmt(z), fmt(size), fmt(rCore), fmt(rIgnite), fmt(rShock), fmt(speed),
                    blockDestructionAllowed, broken);
        }
        return ev;
    }

    /**
     * 第一轮方块破坏：逐块 {@code onBlockExploded}（与原版 doExplosionB 的破坏方式一致，但不放原版粒子/音效）。
     *
     * @return 实际移除的方块数
     */
    private static int breakBlocks(World world, Explosion ex) {
        List<BlockPos> affected = ex.getAffectedBlockPositions();
        if (affected == null || affected.isEmpty()) {
            return 0;
        }
        float dropChance = ConfigHandler.nukeCoreDropChance;
        int broken = 0;
        for (BlockPos pos : affected) {
            IBlockState state = world.getBlockState(pos);
            if (state.getMaterial() == Material.AIR) {
                continue;
            }
            Block block = state.getBlock();
            if (dropChance > 0.0F && world.rand.nextFloat() < dropChance) {
                try {
                    if (block.canDropFromExplosion(ex)) {
                        block.dropBlockAsItemWithChance(world, pos, state, 1.0F, 0);
                    }
                } catch (Throwable t) {
                    TGCEAddon.getLogger().warn("[核弹] 掉落方块失败 pos={}: {}", pos, t.toString());
                }
            }
            block.onBlockExploded(world, pos, ex);
            broken++;
        }
        return broken;
    }

    /** 生成科技枪辐射场（1200 tick，内半径强度 9 → 外半径强度 2）。 */
    private static void spawnRadiation(World world, Entity projectile, double x, double y, double z,
                                       double innerRadius, double outerRadius, int durationTicks) {
        try {
            EntityRadiation rad;
            if (projectile != null) {
                rad = new EntityRadiation(projectile, durationTicks, (float) innerRadius, 9, (float) outerRadius, 2);
            } else {
                rad = new EntityRadiation(world);
                rad.setPosition(x, y, z);
                rad.setRadiationValues(durationTicks, (float) innerRadius, 9, (float) outerRadius, 2);
            }
            world.spawnEntity(rad);
        } catch (Throwable t) {
            TGCEAddon.getLogger().warn("[核弹] 生成 EntityRadiation 失败: {}", t.toString());
        }
    }

    private static String fmt(double v) {
        return String.format("%.1f", v);
    }
}
