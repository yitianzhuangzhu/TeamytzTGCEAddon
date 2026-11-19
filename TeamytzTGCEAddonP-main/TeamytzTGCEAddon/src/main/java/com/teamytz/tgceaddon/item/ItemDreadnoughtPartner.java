package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.partner.EntityDreadnoughtPartner;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import techguns.util.TextUtil;

import java.util.List;

/**
 * 无畏机甲召唤器（v2 重建，M1）。
 *
 * <ul>
 *   <li>右键方块：召唤伙伴（跟随模式）</li>
 *   <li>Shift+右键伙伴：切换 跟随/留守（HUD 提示）</li>
 *   <li>手持本物品 Shift+右键伙伴：收回成物品</li>
 * </ul>
 */
public class ItemDreadnoughtPartner extends Item {

    public static final String NAME = "dreadnought_partner";

    public ItemDreadnoughtPartner() {
        this.setRegistryName(new ResourceLocation(TGCEAddon.MODID, NAME));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + NAME);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        this.setMaxStackSize(1);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                      EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return EnumActionResult.SUCCESS;
        }
        // 同主人只能有一只
        for (net.minecraft.entity.Entity e : world.loadedEntityList) {
            if (e instanceof EntityDreadnoughtPartner) {
                EntityDreadnoughtPartner p = (EntityDreadnoughtPartner) e;
                if (p.isEntityAlive() && p.getOwner() == player) {
                    return EnumActionResult.FAIL;
                }
            }
        }
        double x = pos.getX() + 0.5D + facing.getFrontOffsetX() * 1.5D;
        double y = pos.getY() + 1.0D;
        double z = pos.getZ() + 0.5D + facing.getFrontOffsetZ() * 1.5D;
        EntityDreadnoughtPartner partner = new EntityDreadnoughtPartner(world, player);
        partner.setLocationAndAngles(x, y, z, MathHelper.wrapDegrees(player.rotationYaw), 0.0F);
        world.spawnEntity(partner);
        if (!player.capabilities.isCreativeMode) {
            player.getHeldItem(hand).shrink(1);
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        tooltip.add("§7" + TextUtil.trans("item.tgceaddon.dreadnought_partner.tip"));
        tooltip.add("§7" + TextUtil.trans("item.tgceaddon.dreadnought_partner.tip2"));
    }
}
