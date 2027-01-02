package com.teamytz.tgceaddon.explosion;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.nuke.NukeBlockRules;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

/**
 * 自研爆炸体系（docs/19）：方块「爆炸成本」表。
 *
 * <p>射线每穿过一个可破坏方块，就扣除该方块的成本（整数单位）。默认成本由方块的爆炸抗性拟合：</p>
 * <pre>
 *   cost = max(1, ceil( sqrt( getExplosionResistance(world,pos,exploder,explosion) ) * blastCostScale ))
 * </pre>
 * <p>默认 scale=1.2 时：草/泥土/沙=2，玻璃=2，树叶=1，木板≈5，原木≈4，石头/圆石/铁块=7，羊毛=3，
 * 黑曜石≈93（20 能量射线打不穿）。<b>不</b>按硬度推导，因为玻璃/石头等方块的原版爆炸抗性与硬度比例差别很大，
 * 用抗性能让射线爆炸的坑与原版爆炸威力接近（对照数据见 docs/19）。</p>
 *
 * <p>特殊返回值：{@link #PASS}=0（空气/默认液体：不扣能量、不破坏、射线继续）；
 * {@link #STOP}=Integer.MAX_VALUE（黑名单、硬度&lt;0、未加载区块等：射线停在该方块前面，不破坏）。</p>
 */
public final class BlockCostTable {

    /** 不扣能量、不破坏、射线继续穿过（空气/液体） */
    public static final int PASS = 0;
    /** 射线停止（不可破坏/黑名单/未加载区块） */
    public static final int STOP = Integer.MAX_VALUE;

    private final World world;
    private final Entity exploder;
    private final Explosion context;
    private final float scale;
    private final boolean liquidsBlock;
    private final boolean affectUnloadedChunks;
    private final Map<String, Integer> overrides = new HashMap<>();
    private final HashMap<Long, Integer> costCache = new HashMap<>(4096);
    private final HashMap<Long, Boolean> chunkCache = new HashMap<>(64);
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

    public BlockCostTable(World world, Entity exploder, Explosion context) {
        this.world = world;
        this.exploder = exploder;
        this.context = context;
        this.scale = Math.max(0.01F, ConfigHandler.blastCostScale);
        this.liquidsBlock = ConfigHandler.blastLiquidsBlockRays;
        this.affectUnloadedChunks = ConfigHandler.blastAffectUnloadedChunks;
        String[] list = ConfigHandler.blastCostOverrides;
        if (list != null) {
            for (String entry : list) {
                if (entry == null) {
                    continue;
                }
                String s = entry.trim();
                int eq = s.indexOf('=');
                if (eq <= 0 || eq >= s.length() - 1) {
                    continue;
                }
                String key = s.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                try {
                    int value = Integer.parseInt(s.substring(eq + 1).trim());
                    overrides.put(key, value);
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    /** 方块坐标打包为 long（与 BlockPos.toLong 相同的位布局） */
    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF)) << 38 | ((long) (z & 0x3FFFFFF)) << 12 | (long) (y & 0xFFF);
    }

    /**
     * 取得该方块的成本（带缓存）：PASS(0)、STOP(MAX) 或正整数成本。
     */
    public int costOf(int bx, int by, int bz) {
        long key = pack(bx, by, bz);
        Integer cached = costCache.get(key);
        if (cached != null) {
            return cached;
        }
        int cost = computeCost(bx, by, bz);
        costCache.put(key, cost);
        return cost;
    }

    private int computeCost(int bx, int by, int bz) {
        if (by < 0 || by >= world.getHeight()) {
            return PASS; // 世界上下界的虚空：空气
        }
        if (!isChunkLoaded(bx, bz)) {
            return STOP; // 未加载区块：不加载、不破坏、射线停在它前面
        }
        probe.setPos(bx, by, bz);
        IBlockState state = world.getBlockState(probe);
        if (state == null) {
            return PASS;
        }
        Material mat = state.getMaterial();
        if (mat == Material.AIR) {
            return PASS;
        }
        if (mat.isLiquid() && !liquidsBlock) {
            return PASS; // 默认：液体不扣能量、不破坏、射线穿过
        }
        if (NukeBlockRules.matchesList(ConfigHandler.blastBlacklist, state)) {
            return STOP;
        }
        if (state.getBlockHardness(world, probe) < 0.0F) {
            return STOP; // 不可破坏方块（基岩等）
        }
        Integer override = overrideOf(state);
        if (override != null) {
            return override <= 0 ? STOP : override; // 覆盖值 0 表示不可破坏
        }
        float resistance = state.getBlock().getExplosionResistance(world, probe, exploder, context);
        if (resistance < 0.0F) {
            return STOP;
        }
        double raw = Math.sqrt((double) resistance) * (double) scale;
        int cost = (int) Math.ceil(raw);
        if (cost < 1) {
            cost = 1;
        }
        return cost;
    }

    private Integer overrideOf(IBlockState state) {
        if (overrides.isEmpty()) {
            return null;
        }
        ResourceLocation name = state.getBlock().getRegistryName();
        if (name == null) {
            return null;
        }
        String id = name.toString().toLowerCase(Locale.ROOT);
        Integer v = overrides.get(id);
        if (v != null) {
            return v;
        }
        int meta = state.getBlock().getMetaFromState(state);
        return overrides.get(id + ":" + meta);
    }

    private boolean isChunkLoaded(int bx, int bz) {
        if (affectUnloadedChunks) {
            return true;
        }
        int cx = bx >> 4;
        int cz = bz >> 4;
        long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
        Boolean cached = chunkCache.get(key);
        if (cached != null) {
            return cached;
        }
        probe.setPos(cx << 4, 0, cz << 4);
        boolean loaded = world.isBlockLoaded(probe);
        chunkCache.put(key, loaded);
        return loaded;
    }
}
