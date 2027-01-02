package com.teamytz.tgceaddon.nuke;

import com.teamytz.tgceaddon.config.ConfigHandler;
import com.teamytz.tgceaddon.init.BlockCharred;
import com.teamytz.tgceaddon.init.BlockCharredLog;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockVine;
import net.minecraft.block.BlockWeb;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 核弹重做（docs/18）的方块判定规则。
 *
 * <p>用户审定（2026-12-20）：</p>
 * <ul>
 *   <li>冲击波（第二轮）只破坏<b>植物类 + 玻璃</b>：树叶、草/花/树苗（{@link Material#PLANTS}）、
 *       藤蔓、蜘蛛网、玻璃/玻璃板。**不含**泥土/草方块/沙/砾石/羊毛/雪等（不按硬度判定）。</li>
 *   <li>点燃：{@code material.getCanBurn()} 为主，{@code Block#isFlammable} 作为模组方块补充；
 *       黑名单（默认 {@code minecraft:tnt}）不点。</li>
 * </ul>
 */
public final class NukeBlockRules {

    private NukeBlockRules() {
    }

    /**
     * 冲击波能否破坏这个方块。
     *
     * <p>判定顺序：液体/空气 → 否；植物/玻璃类别 → 是；显式白名单 → 是；
     * 否则否；黑名单 → 永不破坏（黑名单优先）。</p>
     */
    public static boolean isShockwaveFragile(World world, BlockPos pos, IBlockState state) {
        if (state == null) {
            return false;
        }
        Material mat = state.getMaterial();
        if (mat == Material.AIR || mat.isLiquid()) {
            return false;
        }
        boolean fragile = isPlantOrGlass(state, mat);
        if (!fragile) {
            if (!matchesList(ConfigHandler.nukeShockWhitelist, state)) {
                return false;
            }
        }
        return !matchesList(ConfigHandler.nukeShockBlacklist, state);
    }

    /** 植物类 + 玻璃：材质兜底 + 方块类型兜底（覆盖模组方块）。 */
    public static boolean isPlantOrGlass(IBlockState state, Material mat) {
        if (mat == Material.GLASS || mat == Material.LEAVES || mat == Material.VINE
                || mat == Material.PLANTS || mat == Material.WEB) {
            return true;
        }
        Block block = state.getBlock();
        return block instanceof BlockGlass || block instanceof BlockPane
                || block instanceof BlockLeaves || block instanceof BlockBush
                || block instanceof BlockVine || block instanceof BlockWeb;
    }

    /**
     * 是否可燃（用于点燃带放火）。
     */
    public static boolean isIgnitable(World world, BlockPos pos, IBlockState state) {
        if (state == null) {
            return false;
        }
        if (state.getBlock() instanceof BlockCharred || state.getBlock() instanceof BlockCharredLog) {
            return false; // 1.28.1：已经烧焦的方块不再被冲击波点燃（尤其木质材质的烧焦木板/原木）
        }
        Material mat = state.getMaterial();
        if (mat == Material.AIR || mat.isLiquid()) {
            return false;
        }
        if (matchesList(ConfigHandler.nukeIgniteBlacklist, state)) {
            return false;
        }
        if (mat.getCanBurn()) {
            return true;
        }
        try {
            return state.getBlock().isFlammable(world, pos, EnumFacing.UP);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 黑/白名单匹配：条目可以是 {@code modid:name} 或 {@code modid:name:meta}（meta 取
     * {@code getMetaFromState}）；也允许省略命名空间（与原版 config 其它列表一致）。
     */
    public static boolean matchesList(String[] list, IBlockState state) {
        if (list == null || list.length == 0 || state == null) {
            return false;
        }
        ResourceLocation key = state.getBlock().getRegistryName();
        if (key == null) {
            return false;
        }
        String id = key.toString().toLowerCase();
        String idMeta = id + ":" + state.getBlock().getMetaFromState(state);
        String shortId = id.indexOf(':') >= 0 ? id.substring(id.indexOf(':') + 1) : id;
        for (String entry : list) {
            if (entry == null) {
                continue;
            }
            String e = entry.trim().toLowerCase();
            if (e.isEmpty()) {
                continue;
            }
            if (e.equals(id) || e.equals(idMeta) || e.equals(shortId)) {
                return true;
            }
        }
        return false;
    }
}
