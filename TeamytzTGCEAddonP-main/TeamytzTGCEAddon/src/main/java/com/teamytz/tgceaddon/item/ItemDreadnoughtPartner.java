package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.entities.partner.EntityDreadnoughtPartner;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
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
 * 无畏机甲召唤器（v2 重建，M1 / 0.57.4 两态物品）。
 *
 * <h3>两态设计</h3>
 * <ul>
 *   <li><b>满</b>（默认，新拿到的都是满的）：右键方块 → 召唤机甲，召唤器变成<b>空</b>（物品保留）</li>
 *   <li><b>空</b>：右键方块的伙伴 → 收回机甲，**把手里这个空召唤器变满**（不额外给新的）</li>
 * </ul>
 *
 * <p>状态用 NBT 标记 {@value #TAG_FILLED}；没有 NBT 的旧召唤器一律视为满的（向后兼容）。</p>
 *
 * <h3>交互</h3>
 * <ul>
 *   <li>空手右键 / Shift+右键 伙伴：切换 跟随 / 留守（HUD 提示）</li>
 *   <li>手持召唤器右键 伙伴：收回机甲（召唤器由空变满）</li>
 * </ul>
 */
public class ItemDreadnoughtPartner extends Item {

    public static final String NAME = "dreadnought_partner";
    private static final String TAG_FILLED = "filled";

    public ItemDreadnoughtPartner() {
        this.setRegistryName(new ResourceLocation(TGCEAddon.MODID, NAME));
        this.setUnlocalizedName(TGCEAddon.MODID + "." + NAME);
        this.setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        this.setMaxStackSize(1);
    }

    // ==================== 状态读写 ====================

    /** 召唤器是否装着机甲（无 NBT / 无标记 = 满） */
    public static boolean isFilled(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemDreadnoughtPartner)) {
            return false;
        }
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null || !tag.hasKey(TAG_FILLED) || tag.getBoolean(TAG_FILLED);
    }

    public static void setFilled(ItemStack stack, boolean filled) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemDreadnoughtPartner)) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setBoolean(TAG_FILLED, filled);
    }

    // ==================== 召唤 ====================

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                      EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return EnumActionResult.SUCCESS;
        }
        ItemStack stack = player.getHeldItem(hand);
        // 空召唤器：不能召唤，提示玩家去收回机甲
        if (!isFilled(stack)) {
            if (player instanceof EntityPlayerMP) {
                com.teamytz.tgceaddon.network.PacketHandler.sendTo(
                        new com.teamytz.tgceaddon.network.PartnerHintMessage(
                                "item.tgceaddon.dreadnought_partner.mode.empty", 1200),
                        (EntityPlayerMP) player);
            }
            return EnumActionResult.FAIL;
        }
        double x = pos.getX() + 0.5D + facing.getFrontOffsetX() * 1.5D;
        double y = pos.getY() + 1.0D;
        double z = pos.getZ() + 0.5D + facing.getFrontOffsetZ() * 1.5D;
        EntityDreadnoughtPartner partner = new EntityDreadnoughtPartner(world, player);
        partner.setLocationAndAngles(x, y, z, MathHelper.wrapDegrees(player.rotationYaw), 0.0F);
        world.spawnEntity(partner);
        // 召唤器变空（物品保留，不消耗）
        setFilled(stack, false);
        TGCEAddon.getLogger().info("[机甲] 召唤完成，召唤器变为空");
        return EnumActionResult.SUCCESS;
    }

    // ==================== 显示 ====================

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        return isFilled(stack)
                ? super.getUnlocalizedName(stack)
                : super.getUnlocalizedName(stack) + "_empty";
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        if (isFilled(stack)) {
            tooltip.add("§a" + TextUtil.trans("item.tgceaddon.dreadnought_partner.tip"));
            tooltip.add("§7" + TextUtil.trans("item.tgceaddon.dreadnought_partner.tip2"));
        } else {
            tooltip.add("§c" + TextUtil.trans("item.tgceaddon.dreadnought_partner.tip_empty"));
        }
    }
}
