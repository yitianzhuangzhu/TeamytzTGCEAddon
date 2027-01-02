package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import baubles.api.BaubleType;
import baubles.api.IBauble;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * 火控升级（1.13.0）：头显模块升级，任意饰品栏（TRINKET），需同时佩戴头显模块。
 * 提供目标选择/锁定与提前量准星（*）；与雷达升级相互独立。
 */
public class ItemFireControlUpgrade extends Item implements IBauble {

    public ItemFireControlUpgrade(String name) {
        this.setRegistryName(new net.minecraft.util.ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setMaxStackSize(1);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {
        return BaubleType.TRINKET;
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
        String key = "item.tgceaddon.fire_control_upgrade.tip";
        String line = I18n.format(key);
        if (!line.equals(key)) {
            tooltip.add(line);
        }
    }
}
