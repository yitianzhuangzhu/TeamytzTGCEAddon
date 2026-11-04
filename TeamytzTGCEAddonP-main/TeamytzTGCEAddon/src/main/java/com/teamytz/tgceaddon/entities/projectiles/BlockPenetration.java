package com.teamytz.tgceaddon.entities.projectiles;

import com.teamytz.tgceaddon.config.ConfigHandler;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.Block;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.Set;

/**
 * 弹丸穿方块系统（0.36.0）。
 *
 * <p>规则：</p>
 * <ul>
 *   <li><b>可穿透白名单</b>：config「弹丸穿透 → penetrableBlocks」里列的方块，子弹/炮弹直接穿过去。
 *       默认是各种树叶、藤蔓、蜘蛛网、草。</li>
 *   <li><b>玻璃</b>：不在白名单也**照样会被子弹击碎**（单独机制）——击碎后弹丸继续飞。</li>
 *   <li><b>黑名单</b>：高爆弹（{@code HEShellProjectile} / {@code M1HEShellProjectile}）与
 *       烧穿方块的光束（{@code TurretLaserBeamProjectile} / {@code ModeBeamProjectile}）
 *       **不参与**穿透 —— 它们有自己的方块交互（爆炸 / 烧穿）。</li>
 * </ul>
 *
 * <p>液体永远不穿透。</p>
 */
public final class BlockPenetration {

    /** 白名单解析缓存（避免每次命中都解析注册名） */
    private static Set<String> cachedNames = null;
    private static int cachedLength = -1;

    private BlockPenetration() {
    }

    /** 该方块是否在白名单里（可被弹丸穿过） */
    public static boolean isPenetrable(IBlockState state) {
        if (state == null) {
            return false;
        }
        if (state.getMaterial().isLiquid()) {
            return false;
        }
        return configuredNames().contains(blockId(state));
    }

    /** 是否玻璃类方块（会被子弹击碎，不需要配白名单） */
    public static boolean isGlass(IBlockState state) {
        if (state == null) {
            return false;
        }
        Material mat = state.getMaterial();
        if (mat == Material.GLASS) {
            return true;
        }
        String id = blockId(state);
        return id.contains("glass") || id.contains("pane");
    }

    /**
     * 击碎玻璃：方块碎掉 + 玻璃破碎音效 + 粒子。掉落物不给（击碎不等于可回收）。
     */
    public static void shatterGlass(World world, BlockPos pos) {
        if (world == null || pos == null || world.isRemote) {
            return;
        }
        IBlockState state = world.getBlockState(pos);
        if (!isGlass(state)) {
            return;
        }
        // 用 destroyBlock 走标准破坏流程，但把掉落清掉
        world.destroyBlock(pos, false);
        world.playSound(null, pos, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.BLOCKS, 0.8F, 1.0F);
        for (int i = 0; i < 6; i++) {
            world.spawnParticle(EnumParticleTypes.BLOCK_CRACK,
                    pos.getX() + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.8D,
                    pos.getY() + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.8D,
                    pos.getZ() + 0.5D + (world.rand.nextDouble() - 0.5D) * 0.8D,
                    0.0D, 0.0D, 0.0D,
                    Block.getStateId(state));
        }
    }

    /** 方块注册名（如 minecraft:leaves） */
    private static String blockId(IBlockState state) {
        ResourceLocation key = state.getBlock().getRegistryName();
        return key == null ? "" : key.toString();
    }

    private static Set<String> configuredNames() {
        String[] config = ConfigHandler.penetrableBlocks;
        int len = config == null ? 0 : config.length;
        if (cachedNames == null || cachedLength != len) {
            Set<String> set = new HashSet<>();
            if (config != null) {
                for (String s : config) {
                    if (s != null && !s.trim().isEmpty()) {
                        set.add(s.trim().toLowerCase());
                    }
                }
            }
            cachedNames = set;
            cachedLength = len;
        }
        return cachedNames;
    }
}
