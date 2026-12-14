package com.teamytz.tgceaddon.client;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.util.TemperatureSystem;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 温度 → lightmap 亮度缓存（1.02.0）。
 *
 * <h3>为什么需要缓存</h3>
 * <p>{@code World.getCombinedLight} 每帧被调用<b>几十万次</b>
 * （可见方块数 × 每个面的顶点数，再加 AO 计算）。若每次都调
 * {@code TemperatureSystem.block(world, pos)} → {@code getBlockState}，
 * 帧率会直接崩掉。</p>
 *
 * <p>所以这里做一层 「方块坐标 → 亮度 0..15」 的缓存：</p>
 * <ul>
 *   <li>用 {@code Long2ByteOpenHashMap}（fastutil，MC 自带）避免装箱与 GC</li>
 *   <li>未命中时才真正算一次温度，算完写回</li>
 *   <li>玩家移动超过阈值时整体清空（温度场只在玩家附近有意义）</li>
 * </ul>
 *
 * <h3>亮度映射</h3>
 * <pre>
 *   lightmap 亮度 = AMBIENT_BRIGHT + toBrightness(温度 - 环境温度)
 *
 *   AMBIENT_BRIGHT = 4  →  普通方块在 lightmap[4][4]，对应约 27% 亮度，
 *                          经后处理 gamma 提亮后足够看清地形
 *   岩浆 1080°C      →  4 + 15 = 19 → clamp 15 → 满亮
 *   人体  37°C       →  4 + 4  = 8
 * </pre>
 *
 * <p>这里没有用「最终亮度 = 0.3 + 0.7 × 档位」那种绝对值，而是直接给出
 * lightmap 索引 —— 因为 MC 的 lightmap 曲线本身是非线性的（暗部被拉伸），
 * 交给它处理比我们在后处理里手算更还原。</p>
 */
@SideOnly(Side.CLIENT)
public final class ThermalLightCache {

    /** 普通方块的基础亮度档（0~15），对应环境温度 */
    private static final int AMBIENT_BRIGHT = 4;

    /** 玩家移动超过这个距离（格）就清空缓存并重算 */
    private static final double INVALIDATE_DISTANCE_SQ = 24.0D * 24.0D;

    /** 坐标 → 亮度。key = BlockPos#toLong() */
    private static final Long2ByteOpenHashMap CACHE = new Long2ByteOpenHashMap(1 << 16);

    /** 上次清理时玩家所在位置 */
    private static double lastPlayerX = Double.NaN;
    private static double lastPlayerZ = Double.NaN;
    private static int lastPlayerDim = Integer.MIN_VALUE;

    /** 本帧的统计（调试用） */
    private static int hitCount = 0;
    private static int missCount = 0;

    private ThermalLightCache() {
    }

    /**
     * 取某个方块位置在热成像下应该使用的 lightmap 亮度（0~15）。
     *
     * <p>Mixin 侧热点调用，必须快。未命中时最多做一次 {@code getBlockState}。</p>
     *
     * @return 0~15；返回 -1 表示「不该接管，用原版光照」
     */
    public static int brightnessAt(World world, BlockPos pos) {
        if (world == null || pos == null) {
            return -1;
        }
        maybeInvalidate();

        long key = pos.toLong();
        if (CACHE.containsKey(key)) {
            hitCount++;
            return CACHE.get(key);
        }

        missCount++;
        int bright = computeBrightness(world, pos);
        CACHE.put(key, (byte) bright);
        return bright;
    }

    /** 调试：已打印的高亮/环境样本数 */
    private static int dbgHighSamples = 0;
    private static int dbgLowSamples = 0;
    private static int dbgErrors = 0;

    /** 真正计算一格方块的热成像亮度 */
    private static int computeBrightness(World world, BlockPos pos) {
        try {
            double ambient = ambientOf(world);
            double temp = TemperatureSystem.block(world, pos);
            double delta = temp - ambient;
            int bright = AMBIENT_BRIGHT + TemperatureSystem.toBrightness(delta);
            int result = bright > 15 ? 15 : (bright < 0 ? 0 : bright);

            // 调试采样：高亮（热源）与环境各打印前几个，确认温度读取正确
            if (result >= 10 && dbgHighSamples < 5) {
                dbgHighSamples++;
                TGCEAddon.getLogger().info(
                        "[热成像][DEBUG] 温度采样[热源] pos={} state={} 温度={}°C 环境={}°C 档={}",
                        pos, world.getBlockState(pos).getBlock().getRegistryName(),
                        String.format("%.1f", temp), String.format("%.1f", ambient), result);
            } else if (result <= AMBIENT_BRIGHT && dbgLowSamples < 2) {
                dbgLowSamples++;
                TGCEAddon.getLogger().info(
                        "[热成像][DEBUG] 温度采样[普通] pos={} state={} 温度={}°C 环境={}°C 档={}",
                        pos, world.getBlockState(pos).getBlock().getRegistryName(),
                        String.format("%.1f", temp), String.format("%.1f", ambient), result);
            }
            return result;
        } catch (Throwable t) {
            // 任何异常都不能让渲染崩掉 —— 退回原版光照，但必须记录前几次
            if (dbgErrors < 5) {
                dbgErrors++;
                TGCEAddon.getLogger().error("[热成像][DEBUG] 温度计算出错 pos=" + pos, t);
            }
            return -1;
        }
    }

    /** 实体的热成像亮度（实体自己走过的路径，不进缓存：数量少且每帧位置会变） */
    public static int brightnessForEntity(World world, double x, double y, double z, double temp) {
        try {
            double ambient = ambientOf(world);
            int bright = AMBIENT_BRIGHT + TemperatureSystem.toBrightness(temp - ambient);
            return bright > 15 ? 15 : (bright < 0 ? 0 : bright);
        } catch (Throwable t) {
            return -1;
        }
    }

    private static double ambientOf(World world) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && mc.player.world == world) {
            return TemperatureSystem.ambientAt(mc.player);
        }
        return TemperatureSystem.AMBIENT_PLAINS;
    }

    /** 玩家跑远了就清空（温度场只对附近有意义） */
    private static void maybeInvalidate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            return;
        }
        double px = mc.player.posX;
        double pz = mc.player.posZ;
        int dim = mc.player.dimension;

        if (dim != lastPlayerDim
                || Double.isNaN(lastPlayerX)
                || (px - lastPlayerX) * (px - lastPlayerX) + (pz - lastPlayerZ) * (pz - lastPlayerZ)
                        > INVALIDATE_DISTANCE_SQ) {
            CACHE.clear();
            lastPlayerX = px;
            lastPlayerZ = pz;
            lastPlayerDim = dim;
        }
    }

    /** 世界卸载 / 退出时清理 */
    public static void clear() {
        CACHE.clear();
        lastPlayerX = Double.NaN;
        lastPlayerZ = Double.NaN;
        lastPlayerDim = Integer.MIN_VALUE;
    }

    /** 调试统计（每秒由 ThermalVisionHandler 打一次日志） */
    public static String stats() {
        String s = "cache=" + CACHE.size() + " hit=" + hitCount + " miss=" + missCount;
        hitCount = 0;
        missCount = 0;
        return s;
    }
}
