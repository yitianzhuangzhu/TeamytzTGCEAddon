package com.teamytz.tgceaddon.init;

import com.teamytz.tgceaddon.TGCEAddon;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.util.ResourceLocation;

/**
 * 烧焦方块（1.27.0）：核爆/火灾后的焦土与余烬方块。
 *
 * <p>贴图来自工作区 {@code textures/block/texture/}（16×16）。共 12 种 =
 * 6 类（灰烬块 ash_block / 烧焦泥土 charred_dirt / 烧焦草方块 charred_grass_block /
 * 烧焦原木 charred_log / 烧焦木板 charred_planks / 烧焦石头 charred_stone）×
 * 2 种外观（{@code _ashy} 已冷却的灰烬态、{@code _ember} 仍有余烬发光的余烬态）。</p>
 *
 * <p>余烬态（ember）自带 0.5 光照等级（亮度 7），灰烬态不发光。全部放入
 * {@link ModCreativeTabs#TAB_CHARRED} 专用创造物品栏。方块/物品模型与 blockstate
 * 位于 {@code assets/tgceaddon/{blockstates,models/block,models/item}}。</p>
 */
public class BlockCharred extends Block {

    public BlockCharred(String name, Material material, SoundType sound, float hardness, float resistance,
                        float lightLevel, String harvestTool) {
        super(material);
        this.setRegistryName(new ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setCreativeTab(ModCreativeTabs.TAB_CHARRED);
        this.setSoundType(sound);
        this.setHardness(hardness);
        this.setResistance(resistance);
        if (lightLevel > 0.0F) {
            this.setLightLevel(lightLevel);
        }
        if (harvestTool != null) {
            this.setHarvestLevel(harvestTool, 0);
        }
    }
}
