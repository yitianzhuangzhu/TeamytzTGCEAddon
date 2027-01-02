package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import net.minecraft.item.Item;

/**
 * 空对空导弹弹药（1.11.0）：红外发射器的 AAM 弹药变种，可由科技枪的弹药切换键在
 * 默认火箭弹 / 空对空导弹之间切换。
 */
public class ItemAirToAirMissile extends Item {

    public ItemAirToAirMissile(String name) {
        setRegistryName(name);
        setUnlocalizedName(TGCEAddon.MODID + "." + name);
        setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        setMaxStackSize(64);
    }
}
