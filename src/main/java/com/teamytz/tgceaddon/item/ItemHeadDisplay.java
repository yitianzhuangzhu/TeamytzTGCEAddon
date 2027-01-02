package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.HeadTrackerControl;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import baubles.api.BaubleType;
import baubles.api.IBauble;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

import java.util.List;

/**
 * 头显模块（1.05.0 饰品改版，取代原「头瞄控制器」）。
 *
 * <p>佩戴在 Baubles「头部」槽，是所有升级模块（热成像 / 炮塔控制 / 飞行辅助）与 RWR 的前置。
 * 右键或按键可请求切换炮塔控制（需要同时佩戴炮塔控制升级）。</p>
 */
public class ItemHeadDisplay extends Item implements IBauble {

    public ItemHeadDisplay(String name) {
        this.setRegistryName(new ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        this.setMaxStackSize(1);
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {
        return BaubleType.HEAD;
    }

    /** 右键：切换炮塔控制（需要头显模块 + 炮塔控制升级） */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World worldIn, EntityPlayer playerIn, EnumHand handIn) {
        ItemStack stack = playerIn.getHeldItem(handIn);
        if (!worldIn.isRemote) {
            boolean on = HeadTrackerControl.toggle(playerIn);
            playerIn.sendStatusMessage(new TextComponentTranslation(
                    on ? "tgceaddon.hmd.toggle.on" : "tgceaddon.hmd.toggle.off"), true);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    @Override
    public void onEquipped(ItemStack itemstack, EntityLivingBase player) {
        if (player instanceof EntityPlayer && !player.world.isRemote) {
            ((EntityPlayer) player).sendStatusMessage(
                    new TextComponentTranslation("tgceaddon.hmd.equipped"), true);
        }
    }

    @Override
    public void onUnequipped(ItemStack itemstack, EntityLivingBase player) {
        if (player instanceof EntityPlayer) {
            HeadTrackerControl.clear((EntityPlayer) player);
        }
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
    public boolean willAutoSync(ItemStack itemstack, EntityLivingBase player) {
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        for (int i = 1; i <= 5; i++) {
            String key = "item.tgceaddon.head_tracker.tip" + (i == 1 ? "" : i);
            String line = I18n.format(key);
            if (!line.equals(key)) {
                tooltip.add(line);
            }
        }
    }
}
