package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalClientState;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import baubles.api.BaubleType;
import baubles.api.IBauble;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * 热成像升级（1.05.0 饰品改版，取代原独立「热成像仪」）。
 *
 * <p>头显模块的升级模块，可放在 <b>任意饰品栏</b>（BaubleType.TRINKET）；
 * 必须同时佩戴头显模块才生效。按 B（可重绑）切换热成像视角。</p>
 */
public class ItemThermalUpgrade extends Item implements IBauble {

    public ItemThermalUpgrade(String name) {
        this.setRegistryName(new net.minecraft.util.ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setMaxStackSize(1);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {
        // 用户要求：热成像升级放在任意饰品栏（TRINKET = 全部 7 个槽）
        return BaubleType.TRINKET;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onEquipped(ItemStack itemstack, EntityLivingBase player) {
        if (player instanceof EntityPlayer) {
            ThermalClientState.refreshEquipped();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onUnequipped(ItemStack itemstack, EntityLivingBase player) {
        ThermalClientState.setActive(false);
    }

    @Override
    public boolean canEquip(ItemStack itemstack, EntityLivingBase player) {
        return true;
    }

    @Override
    public boolean canUnequip(ItemStack itemstack, EntityLivingBase player) {
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        for (int i = 1; i <= 2; i++) {
            String key = "item.tgceaddon.thermal_imager.tip" + (i == 1 ? "" : i);
            String line = I18n.format(key);
            if (!line.equals(key)) {
                tooltip.add(line);
            }
        }
    }
}
