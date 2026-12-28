package com.teamytz.tgceaddon.nuke;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.init.BlockCharred;
import com.teamytz.tgceaddon.init.BlockCharredLog;
import com.teamytz.tgceaddon.init.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 核爆后的「烧焦方块」地表替换（1.28.0）。
 *
 * <p>1.28.1：在爆心破坏方块的爆炸（NukeDetonation 的 breakBlocks）之后<b>立刻</b>调度，不再等冲击波结束：
 * 以爆心为中心、范围 = 燃烧半径 {@code rIgnite} × {@code charredReplacementRadiusFactor}（默认 0.5，外半径默认 45 格）按列处理地表：</p>
 * <ul>
 *   <li><b>爆心全部覆盖</b>：水平距离 d ≤ rCore×factor（默认 48×0.5=24）的每一列都替换；</li>
 *   <li><b>爆心外越朝外越稀疏</b>：内圈到外圈（默认 24~45 格）按
 *       {@code p = (rOuter - d)/(rOuter - rInner)} 的线性概率决定是否烧焦；</li>
 *   <li><b>从中间朝外扩散</b>：待处理列按到爆心的距离升序排序，每 tick 按预算由近到远替换，
 *       视觉上是从中心向外一圈圈扩展，而不是按 x/z 逐行从一侧刷到另一侧；</li>
 *   <li><b>每列向下替换</b>：从该列地表（heightmap 顶部）向下扫描，把最多
 *       {@code charredReplacementDepth}（默认 3）个符合条件的地表方块替换成对应烧焦方块（空气/液体/火/传送门、
 *       冲击波会清除的脆弱方块（树叶/草/花/藤蔓/蜘蛛网/玻璃）、
 *       已烧焦方块、黑名单/不可破坏方块、带 TileEntity 的方块跳过）；</li>
 *   <li><b>映射</b>：原木（BlockLog/名称 *_log）→ charred_log（保留原木 axis 朝向）；木板 → charred_planks；
 *       草方块 → charred_grass_block；泥土/耕地 → charred_dirt；石头/圆石/苔石/石砖 → charred_stone；
 *       其它没有对应种类的方块 → 灰烬块 ash_block（按上方命名要求「没有对应种类就用灰烬块」）；</li>
 *   <li><b>灰烬/余烬</b>：_ember 版本按 {@code 1 - d/rIgnite} 的概率选择（越靠中心越可能发光，越远越是冷却的 _ashy 灰烬态）。</li>
 * </ul>
 *
 * <p>性能：调度时预生成待处理列（核心全列 + 外圈按概率抽中的列，并按距离排序），之后每 tick 按
 * {@code charredBlocksPerTick}（默认 1024 块/tick）预算逐列 {@code setBlockState(world, pos, target, 3)} 替换，
 * 分帧完成；整圈 90 格半径默认约数秒内完成，不会在单 tick 卡顿。安全模式（{@code blockDestructionAllowed=false}）
 * 时不调度（与「安全模式只管方块破坏」一致，特效/伤害不受影响）。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class NukeCharredManager {

    private static final Map<Integer, List<Task>> TASKS = new HashMap<>();

    private static final class Column {
        final int x;
        final int z;
        final double dist;

        Column(int x, int z, double dist) {
            this.x = x;
            this.z = z;
            this.dist = dist;
        }
    }

    private static final class Task {
        final List<Column> columns;
        final int depth;
        final double cx;
        final double cz;
        final double rIgnite;
        int cursor;

        Task(List<Column> columns, int depth, double cx, double cz, double rIgnite) {
            this.columns = columns;
            this.depth = depth;
            this.cx = cx;
            this.cz = cz;
            this.rIgnite = rIgnite;
        }
    }

    private NukeCharredManager() {
    }

    /**
     * 冲击波结束后调用（ShockwaveEvent.advance 在 radius >= rShock 时）：
     * 预先选好要烧焦的地表列（爆心全选，外圈按距离递减概率抽取）。
     */
    public static void schedule(World world, double cx, double cy, double cz, double rCore, double rIgnite) {
        if (world == null || world.isRemote) {
            return;
        }
        if (!ConfigHandler.nukeCharredReplacementEnabled) {
            return;
        }
        double factor = Math.max(0.05D, Math.min(1.0D, (double) ConfigHandler.nukeCharredReplacementRadiusFactor));
        double rI = Math.max(1.0D, rIgnite * factor);
        double rC = Math.max(0.0D, Math.min(rCore * factor, rI));
        int x0 = MathHelper.floor(cx - rI);
        int x1 = MathHelper.floor(cx + rI);
        int z0 = MathHelper.floor(cz - rI);
        int z1 = MathHelper.floor(cz + rI);
        List<Column> columns = new ArrayList<>();
        double rI2 = rI * rI;
        double span = Math.max(1.0E-6D, rI - rC);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                double dx = (x + 0.5D) - cx;
                double dz = (z + 0.5D) - cz;
                double d2 = dx * dx + dz * dz;
                if (d2 > rI2) {
                    continue;
                }
                BlockPos probe = new BlockPos(x, 0, z);
                if (!world.isBlockLoaded(probe)) {
                    continue; // 不加载未加载区块
                }
                double d = Math.sqrt(d2);
                boolean selected;
                if (d <= rC) {
                    selected = true; // 爆心全部覆盖
                } else {
                    double p = (rI - d) / span; // 越朝外越稀疏
                    selected = p > 0.0D && world.rand.nextDouble() < p;
                }
                if (selected) {
                    columns.add(new Column(x, z, d));
                }
            }
        }
        if (columns.isEmpty()) {
            return;
        }
        // 按到爆心距离升序 → 每 tick 从中间朝外一圈圈扩散（而不是按 x/z 从一边刷到另一边）
        columns.sort((a, b) -> Double.compare(a.dist, b.dist));
        int depth = Math.max(1, ConfigHandler.nukeCharredReplacementDepth);
        int dim = world.provider.getDimension();
        List<Task> list = TASKS.get(dim);
        if (list == null) {
            list = new ArrayList<>();
            TASKS.put(dim, list);
        }
        list.add(new Task(columns, depth, cx, cz, rI));
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][烧焦] 已排程地表烧焦：dim={} 中心=({},{}) rCore={} rIgnite={} 待处理列={} 每列深度={}",
                    dim, String.format("%.1f", cx), String.format("%.1f", cz),
                    String.format("%.1f", rC), String.format("%.1f", rI), columns.size(), depth);
        }
    }

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        World world = event.world;
        int dim = world.provider.getDimension();
        List<Task> list = TASKS.get(dim);
        if (list == null || list.isEmpty()) {
            return;
        }
        int budget = Math.max(16, ConfigHandler.nukeCharredBlocksPerTick);
        int doneThisTick = 0;
        int cursor = 0;
        while (cursor < list.size() && doneThisTick < budget) {
            Task t = list.get(cursor);
            int before = t.cursor;
            doneThisTick += processTask(world, t, budget - doneThisTick);
            if (t.cursor >= t.columns.size()) {
                list.remove(cursor);
                if (ConfigHandler.nukeDebug) {
                    TGCEAddon.getLogger().info("[核弹][烧焦] 烧焦完成：dim={} 处理列={}（本 tick 替换 {} 块）",
                            dim, t.columns.size(), doneThisTick);
                }
            } else {
                cursor++;
            }
            if (t.cursor == before) {
                break; // 防御：无进展则留到下一 tick，避免死循环
            }
        }
        if (list.isEmpty()) {
            TASKS.remove(dim);
        }
    }

    /** 处理一列任务：最多替换 depth 个方块，返回实际替换数量。 */
    private static int processTask(World world, Task t, int remaining) {
        int done = 0;
        while (t.cursor < t.columns.size() && done < remaining) {
            Column col = t.columns.get(t.cursor++);
            done += processColumn(world, t, col.x, col.z);
        }
        return done;
    }

    private static int processColumn(World world, Task t, int x, int z) {
        int top = world.getHeight(x, z);
        int scanned = 0;
        int depthUsed = 0; // 只统计非原木方块消耗的深度（原木整棵树全部烧焦，不占 depth 名额）
        int changed = 0;   // 实际替换总数（包括原木，用于每 tick 预算）
        // 向下最多看 96 格，足以穿过整棵树冠/树干；一般地表列替换 depth 个后就会停
        int maxScan = 96;
        for (int y = top - 1; y >= 0 && depthUsed < t.depth && scanned < maxScan; y--, scanned++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!world.isBlockLoaded(pos)) {
                break;
            }
            IBlockState state = world.getBlockState(pos);
            Material mat = state.getMaterial();
            if (mat == Material.AIR || mat.isLiquid() || mat == Material.FIRE || mat == Material.PORTAL) {
                continue;
            }
            Block block = state.getBlock();
            if (block instanceof BlockCharred || block instanceof BlockCharredLog) {
                continue;
            }
            if (NukeBlockRules.isShockwaveFragile(world, pos, state)) {
                continue; // 留给冲击波按原逻辑清除（树叶/草/花/藤蔓/蜘蛛网/玻璃），避免变成灰烬悬空残留
            }
            if (NukeBlockRules.matchesList(ConfigHandler.blastBlacklist, state)) {
                continue;
            }
            if (state.getBlockHardness(world, pos) < 0.0F) {
                continue;
            }
            if (block.hasTileEntity(state)) {
                continue; // 有 TileEntity 的方块（箱子等）不替换，避免吞物品
            }
            double dx = (x + 0.5D) - t.cx;
            double dz = (z + 0.5D) - t.cz;
            double d = Math.sqrt(dx * dx + dz * dz);
            double emberChance = Math.max(0.0D, 1.0D - d / t.rIgnite);
            boolean ember = world.rand.nextDouble() < emberChance;
            String path = block.getRegistryName() != null ? block.getRegistryName().getResourcePath() : "";
            boolean isLog = block instanceof BlockLog || path.equals("log") || path.endsWith("_log");
            IBlockState target = targetFor(state, ember);
            world.setBlockState(pos, target, 3);
            changed++;
            if (!isLog) {
                depthUsed++;
            }
        }
        return changed;
    }

    /**
     * 1.30.0：核爆瞬间蒸发燃烧半径内的水。
     *
     * <p>按列在水平半径 {@code radius}（NukeDetonation 传入 rIgnite=燃烧半径，默认 90）内扫描，
     * 从每列地表顶层向下把所有连通的水（水/流动水，{@code Material.WATER}）移除为空气；
     * 使用 flag=2（只同步客户端、不触发邻块更新），所以周围水不会马上流回来，也避免大片水域的邻块更新风暴。
     * 未加载区块跳过；只处理地表/水面以下的连续水列（湖泊、河流、海洋），地下封闭水洞不处理。</p>
     */
    public static void evaporateWater(World world, double cx, double cy, double cz, double radius) {
        if (world == null || world.isRemote) {
            return;
        }
        if (!ConfigHandler.nukeEvaporateWaterEnabled) {
            return;
        }
        double r = Math.max(1.0D, radius);
        double r2 = r * r;
        int x0 = MathHelper.floor(cx - r);
        int x1 = MathHelper.floor(cx + r);
        int z0 = MathHelper.floor(cz - r);
        int z1 = MathHelper.floor(cz + r);
        int columns = 0;
        long removed = 0L;
        long t0 = System.nanoTime();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        IBlockState air = Blocks.AIR.getDefaultState();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                double dx = (x + 0.5D) - cx;
                double dz = (z + 0.5D) - cz;
                if (dx * dx + dz * dz > r2) {
                    continue;
                }
                pos.setPos(x, 0, z);
                if (!world.isBlockLoaded(pos)) {
                    continue;
                }
                // 用 getTopSolidOrLiquidBlock 找该列最高固体或液体方块（1.12 heightmap 不含液体时也能找到水面）
                int top = world.getTopSolidOrLiquidBlock(pos).getY();
                boolean columnHadWater = false;
                for (int y = top; y >= 0; y--) {
                    pos.setPos(x, y, z);
                    if (world.getBlockState(pos).getMaterial() != Material.WATER) {
                        break;
                    }
                    world.setBlockState(pos, air, 2);
                    removed++;
                    columnHadWater = true;
                }
                if (columnHadWater) {
                    columns++;
                }
            }
        }
        if (ConfigHandler.nukeDebug) {
            TGCEAddon.getLogger().info("[核弹][蒸发] 蒸发燃烧半径内的水：中心=({},{},{}) 半径={} 水列={} 移除水方块={} 耗时={}ms",
                    String.format("%.1f", cx), String.format("%.1f", cy), String.format("%.1f", cz),
                    String.format("%.1f", r), columns, removed,
                    String.format("%.1f", (System.nanoTime() - t0) / 1000000.0D));
        }
    }

    /** 原方块 → 对应烧焦方块；没有对应种类的用灰烬块 */
    private static IBlockState targetFor(IBlockState state, boolean ember) {
        Block b = state.getBlock();
        String path = b.getRegistryName() != null ? b.getRegistryName().getResourcePath() : "";
        if (b instanceof BlockLog || path.equals("log") || path.endsWith("_log")) {
            Block target = ember ? ModBlocks.CHARRED_LOG_EMBER : ModBlocks.CHARRED_LOG_ASHY;
            IBlockState out = target.getDefaultState();
            try {
                if (state.getPropertyKeys().contains(BlockLog.LOG_AXIS)) {
                    BlockLog.EnumAxis logAxis = state.getValue(BlockLog.LOG_AXIS);
                    EnumFacing.Axis axis = EnumFacing.Axis.Y;
                    if (logAxis == BlockLog.EnumAxis.X) {
                        axis = EnumFacing.Axis.X;
                    } else if (logAxis == BlockLog.EnumAxis.Z) {
                        axis = EnumFacing.Axis.Z;
                    }
                    out = out.withProperty(BlockRotatedPillar.AXIS, axis);
                }
            } catch (Throwable ignored) {
            }
            return out;
        }
        if (b == Blocks.PLANKS || path.equals("planks") || path.endsWith("_planks")) {
            return (ember ? ModBlocks.CHARRED_PLANKS_EMBER : ModBlocks.CHARRED_PLANKS_ASHY).getDefaultState();
        }
        if (b == Blocks.GRASS || path.equals("grass")) {
            return (ember ? ModBlocks.CHARRED_GRASS_BLOCK_EMBER : ModBlocks.CHARRED_GRASS_BLOCK_ASHY).getDefaultState();
        }
        if (b == Blocks.DIRT || b == Blocks.FARMLAND || path.equals("dirt") || path.equals("farmland")) {
            return (ember ? ModBlocks.CHARRED_DIRT_EMBER : ModBlocks.CHARRED_DIRT_ASHY).getDefaultState();
        }
        if (b == Blocks.STONE || b == Blocks.COBBLESTONE || b == Blocks.MOSSY_COBBLESTONE || b == Blocks.STONEBRICK
                || path.equals("stone") || path.equals("cobblestone") || path.equals("mossy_cobblestone")
                || path.equals("stonebrick")) {
            return (ember ? ModBlocks.CHARRED_STONE_EMBER : ModBlocks.CHARRED_STONE_ASHY).getDefaultState();
        }
        return (ember ? ModBlocks.CHARRED_ASH_BLOCK_EMBER : ModBlocks.CHARRED_ASH_BLOCK_ASHY).getDefaultState();
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld() != null) {
            TASKS.remove(event.getWorld().provider.getDimension());
        }
    }
}
