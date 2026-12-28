package com.teamytz.tgceaddon.init;

import com.teamytz.tgceaddon.TGCEAddon;

import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.util.ResourceLocation;

/**
 * 烧焦原木（1.27.0）：保留原版原木的 {@code axis} 朝向属性（x/y/z，可横向放置），
 * 顶面用 {@code charred_log_*_top} 贴图、侧面用 {@code charred_log_*} 贴图。
 * 继承 {@link BlockRotatedPillar} 自动处理 axis 放置/旋转/元数据。
 */
public class BlockCharredLog extends BlockRotatedPillar {

    public BlockCharredLog(String name, float hardness, float resistance, float lightLevel) {
        super(Material.WOOD);
        this.setRegistryName(new ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setCreativeTab(ModCreativeTabs.TAB_CHARRED);
        this.setSoundType(SoundType.WOOD);
        this.setHardness(hardness);
        this.setResistance(resistance);
        if (lightLevel > 0.0F) {
            this.setLightLevel(lightLevel);
        }
        this.setHarvestLevel("axe", 0);
    }
}
