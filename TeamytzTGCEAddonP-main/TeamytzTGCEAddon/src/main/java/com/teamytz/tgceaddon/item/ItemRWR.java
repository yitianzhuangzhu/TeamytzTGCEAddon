package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import techguns.util.TextUtil;

import baubles.api.BaubleType;
import baubles.api.IBauble;

import java.util.List;

/**
 * RWR 天线（雷达告警接收机，0.51.0）。
 *
 * <p>佩戴在饰品栏（CHARM），**必须同时佩戴头瞄模块**才工作：
 * 没有头瞄模块 / 没有天线 / 任意一个被摘掉 → 不接收雷达信号，HUD 不显示。</p>
 *
 * <p>作用：接收敌方雷达的照射信号与来袭导弹的制导信号，在 HUD 左侧中部
 * 以"雷达告警盘"显示方位（RLD = 雷达，MSL = 导弹）。</p>
 */
public class ItemRWR extends Item implements IBauble {

    public static final String NAME = "rwr_antenna";

    public ItemRWR(String name) {
        // 必须设注册名：否则 Forge 注册时会因 null-name 直接崩溃（0.51.1 修复）
        this.setRegistryName(new net.minecraft.util.ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        this.setMaxStackSize(1);
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {
        return BaubleType.CHARM;
    }

    @Override
    public boolean canEquip(ItemStack itemstack, EntityLivingBase player) {
        return true;
    }

    @Override
    public void onEquipped(ItemStack itemstack, EntityLivingBase player) {
        if (player instanceof EntityPlayer) {
            TGCEAddon.getLogger().info("[RWR] {} 佩戴了 RWR 天线", player.getName());
        }
    }

    @Override
    public void onUnequipped(ItemStack itemstack, EntityLivingBase player) {
        // 摘掉天线时客户端状态由服务端下一轮扫描自然清空
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        tooltip.add("§7" + TextUtil.trans("item.tgceaddon.rwr_antenna.tip"));
        tooltip.add("§7" + TextUtil.trans("item.tgceaddon.rwr_antenna.tip2"));
    }
}
