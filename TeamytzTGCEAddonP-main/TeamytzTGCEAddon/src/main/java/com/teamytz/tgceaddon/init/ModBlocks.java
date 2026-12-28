package com.teamytz.tgceaddon.init;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = com.teamytz.tgceaddon.TGCEAddon.MODID)
public class ModBlocks {

    public static final List<Block> BLOCKLIST = new ArrayList<>();
    public static final List<ItemBlock> ITEMBLOCKLIST = new ArrayList<>();

    public static BlockUniversalCopier UNIVERSAL_COPIER;
    public static BlockTurretBase TURRET_BASE;
    public static BlockTurretBaseSlave TURRET_BASE_SLAVE;
    public static BlockHeatSource HEAT_SOURCE;

    // ===== 1.27.0 烧焦方块（12 种：6 类 × ashy/ember）=====
    public static Block CHARRED_ASH_BLOCK_ASHY;
    public static Block CHARRED_ASH_BLOCK_EMBER;
    public static Block CHARRED_DIRT_ASHY;
    public static Block CHARRED_DIRT_EMBER;
    public static Block CHARRED_GRASS_BLOCK_ASHY;
    public static Block CHARRED_GRASS_BLOCK_EMBER;
    public static Block CHARRED_LOG_ASHY;
    public static Block CHARRED_LOG_EMBER;
    public static Block CHARRED_PLANKS_ASHY;
    public static Block CHARRED_PLANKS_EMBER;
    public static Block CHARRED_STONE_ASHY;
    public static Block CHARRED_STONE_EMBER;

    public static void init() {
        UNIVERSAL_COPIER = new BlockUniversalCopier("universal_copier");
        BLOCKLIST.add(UNIVERSAL_COPIER);

        TURRET_BASE = new BlockTurretBase("turret_controller");
        BLOCKLIST.add(TURRET_BASE);

        TURRET_BASE_SLAVE = new BlockTurretBaseSlave("turret_plate");
        BLOCKLIST.add(TURRET_BASE_SLAVE);

        // 热源测试方块(红外系统测试用)
        HEAT_SOURCE = new BlockHeatSource("heat_source");
        BLOCKLIST.add(HEAT_SOURCE);

        // ===== 1.27.0 烧焦方块 =====
        // 灰烬块（灰烬态 / 余烬态）
        CHARRED_ASH_BLOCK_ASHY = new BlockCharred("ash_block_ashy", net.minecraft.block.material.Material.SAND,
                net.minecraft.block.SoundType.SAND, 0.5F, 2.5F, 0.0F, "shovel");
        BLOCKLIST.add(CHARRED_ASH_BLOCK_ASHY);
        CHARRED_ASH_BLOCK_EMBER = new BlockCharred("ash_block_ember", net.minecraft.block.material.Material.SAND,
                net.minecraft.block.SoundType.SAND, 0.5F, 2.5F, 0.5F, "shovel");
        BLOCKLIST.add(CHARRED_ASH_BLOCK_EMBER);

        // 烧焦泥土
        CHARRED_DIRT_ASHY = new BlockCharred("charred_dirt_ashy", net.minecraft.block.material.Material.GROUND,
                net.minecraft.block.SoundType.GROUND, 0.5F, 2.5F, 0.0F, "shovel");
        BLOCKLIST.add(CHARRED_DIRT_ASHY);
        CHARRED_DIRT_EMBER = new BlockCharred("charred_dirt_ember", net.minecraft.block.material.Material.GROUND,
                net.minecraft.block.SoundType.GROUND, 0.5F, 2.5F, 0.5F, "shovel");
        BLOCKLIST.add(CHARRED_DIRT_EMBER);

        // 烧焦草方块
        CHARRED_GRASS_BLOCK_ASHY = new BlockCharred("charred_grass_block_ashy", net.minecraft.block.material.Material.GRASS,
                net.minecraft.block.SoundType.GROUND, 0.6F, 3.0F, 0.0F, "shovel");
        BLOCKLIST.add(CHARRED_GRASS_BLOCK_ASHY);
        CHARRED_GRASS_BLOCK_EMBER = new BlockCharred("charred_grass_block_ember", net.minecraft.block.material.Material.GRASS,
                net.minecraft.block.SoundType.GROUND, 0.6F, 3.0F, 0.5F, "shovel");
        BLOCKLIST.add(CHARRED_GRASS_BLOCK_EMBER);

        // 烧焦原木（BlockRotatedPillar：带 axis 属性，可横放）
        CHARRED_LOG_ASHY = new BlockCharredLog("charred_log_ashy", 2.0F, 10.0F, 0.0F);
        BLOCKLIST.add(CHARRED_LOG_ASHY);
        CHARRED_LOG_EMBER = new BlockCharredLog("charred_log_ember", 2.0F, 10.0F, 0.5F);
        BLOCKLIST.add(CHARRED_LOG_EMBER);

        // 烧焦木板
        CHARRED_PLANKS_ASHY = new BlockCharred("charred_planks_ashy", net.minecraft.block.material.Material.WOOD,
                net.minecraft.block.SoundType.WOOD, 2.0F, 15.0F, 0.0F, "axe");
        BLOCKLIST.add(CHARRED_PLANKS_ASHY);
        CHARRED_PLANKS_EMBER = new BlockCharred("charred_planks_ember", net.minecraft.block.material.Material.WOOD,
                net.minecraft.block.SoundType.WOOD, 2.0F, 15.0F, 0.5F, "axe");
        BLOCKLIST.add(CHARRED_PLANKS_EMBER);

        // 烧焦石头
        CHARRED_STONE_ASHY = new BlockCharred("charred_stone_ashy", net.minecraft.block.material.Material.ROCK,
                net.minecraft.block.SoundType.STONE, 1.5F, 30.0F, 0.0F, "pickaxe");
        BLOCKLIST.add(CHARRED_STONE_ASHY);
        CHARRED_STONE_EMBER = new BlockCharred("charred_stone_ember", net.minecraft.block.material.Material.ROCK,
                net.minecraft.block.SoundType.STONE, 1.5F, 30.0F, 0.5F, "pickaxe");
        BLOCKLIST.add(CHARRED_STONE_EMBER);
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Block block : BLOCKLIST) {
            if (block instanceof BlockUniversalCopier) {
                ((BlockUniversalCopier) block).registerBlock(event);
            } else if (block instanceof BlockTurretBase) {
                ((BlockTurretBase) block).registerBlock(event);
            } else if (block instanceof BlockTurretBaseSlave) {
                ((BlockTurretBaseSlave) block).registerBlock(event);
            } else if (block instanceof BlockHeatSource) {
                ((BlockHeatSource) block).registerBlock(event);
            } else {
                event.getRegistry().register(block);
            }
        }
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<net.minecraft.item.Item> event) {
        for (Block block : BLOCKLIST) {
            ItemBlock itemBlock = null;
            if (block instanceof BlockUniversalCopier) {
                itemBlock = ((BlockUniversalCopier) block).createItemBlock();
            } else if (block instanceof BlockTurretBase) {
                itemBlock = ((BlockTurretBase) block).createItemBlock();
            } else if (block instanceof BlockTurretBaseSlave) {
                itemBlock = ((BlockTurretBaseSlave) block).createItemBlock();
            } else if (block instanceof BlockHeatSource) {
                itemBlock = ((BlockHeatSource) block).createItemBlock();
            } else {
                itemBlock = new ItemBlock(block);
            }
            if (itemBlock != null) {
                itemBlock.setRegistryName(block.getRegistryName());
                event.getRegistry().register(itemBlock);
                ITEMBLOCKLIST.add(itemBlock);
            }
        }
    }

    // ===== 物品模型注册：所有方块物品统一注册 <name>#inventory =====
    // 1.12.2 对 #inventory variant 会自动补全到 models/item/<name>.json（VanillaLoader 兜底），
    // 而 blockstate 的 inventory variant（如有）会优先命中方块模型。
    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void onModelRegistry(ModelRegistryEvent event) {
        for (ItemBlock itemBlock : ITEMBLOCKLIST) {
            String path = itemBlock.getRegistryName().getResourcePath();
            ModelLoader.setCustomModelResourceLocation(itemBlock, 0,
                    new ModelResourceLocation(new ResourceLocation(TGCEAddon.MODID, path), "inventory"));
        }
    }
}
