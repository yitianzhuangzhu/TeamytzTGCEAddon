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
 * 头瞄控制器（0.33.0 新增）—— 佩戴在 Baubles「头部」槽的饰品。
 *
 * <p>佩戴后按「头瞄控制开关」键位开启模式：属于该玩家、且装了头瞄模块的炮塔会跟随玩家视线瞄准；
 * 按「头瞄开火」键位让这些炮塔开火。两个键位都在「控制 → 按键绑定」里可改。</p>
 *
 * <p>机制实现在 {@link HeadTrackerControl}（服务端）；本物品只负责"是否佩戴"和玩家提示。</p>
 */
public class ItemHeadTracker extends Item implements IBauble {

    public ItemHeadTracker(String name) {
        this.setRegistryName(new ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        this.setMaxStackSize(1);
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {
        // 头部槽：头瞄控制器是戴在头上的设备
        return BaubleType.HEAD;
    }

    /** 右键也能切换头瞄控制模式（键位之外的备选操作） */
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

    /** 饰品被戴上：提示怎么用 */
    @Override
    public void onWornTick(ItemStack itemstack, EntityLivingBase player) {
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
