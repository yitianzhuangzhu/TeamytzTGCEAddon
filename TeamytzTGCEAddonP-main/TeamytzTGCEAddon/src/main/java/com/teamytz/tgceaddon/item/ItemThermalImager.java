package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalClientState;
import baubles.api.BaubleType;
import baubles.api.IBauble;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 热成像仪（0.96.0）—— 佩戴在 Baubles <b>HEAD</b> 槽的饰品。
 *
 * <p>佩戴后用键位（默认 {@code B}）切换热成像视角。视角效果由
 * {@link com.teamytz.tgceaddon.client.fx.ThermalVisionHandler} 实现：</p>
 * <ul>
 *   <li>全屏冷色压暗罩（地形变暗蓝剪影）</li>
 *   <li>按 {@code TemperatureSystem} 的真实温差给热源画白热光斑</li>
 *   <li>HUD 显示准星目标的温度读数</li>
 * </ul>
 *
 * <p>⚠️ 与头瞄控制器（{@code ItemHeadTracker}）都占 HEAD 槽，二者只能戴一个。</p>
 *
 * <p>贴图/模型暂未制作：先用 {@code textures/items/thermal_imager.png} 占位图。</p>
 */
public class ItemThermalImager extends Item implements IBauble {

    public ItemThermalImager(String name) {
        // 必须显式 setRegistryName：registerItem 不会自动命名，缺了会在注册时抛
        // NullPointerException: Can't use a null-name for the registry（0.96.0 启动崩溃的根因）
        this.setRegistryName(new net.minecraft.util.ResourceLocation(TGCEAddon.MODID, name));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + name);
        this.setMaxStackSize(1);
        this.setCreativeTab(com.teamytz.tgceaddon.init.ModCreativeTabs.TAB_TGCEADDON);
    }

    @Override
    public BaubleType getBaubleType(ItemStack itemstack) {
        return BaubleType.HEAD;
    }

    /** 戴上时刷新一次状态（饰品可能刚从别的槽换过来） */
    @Override
    public void onWornTick(ItemStack itemstack, EntityLivingBase player) {
        // 不需要每 tick 做什么：开启状态由键位控制，摘下时由 onUnequipped 处理
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onEquipped(ItemStack itemstack, EntityLivingBase player) {
        if (player instanceof EntityPlayer) {
            ThermalClientState.refreshEquipped();
        }
    }

    /** 摘下饰品 → 强制关闭热成像视角 */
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
}
