package com.teamytz.tgceaddon.item;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModCreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * 炮塔升级卡
 *
 * 放入大型炮塔(炮塔基座)的升级槽(原科技枪炮台防护板槽位位置)生效。
 * 通过 NBT upgradeType 区分升级类型:
 * - lead_computing: 运算卡片——炮塔计算移动目标的提前量再开火（BMPT/罗兰）
 * - multi_beam     : 多重光束卡——激光炮塔一次射出多道光束
 * - chain_boost    : 连锁增幅卡——闪电炮塔的闪电连锁目标数增加
 * - overload       : 过载卡——激光炮塔 Mk.1 射击间隔增大、爆炸更强，并会破坏徒手可挖的软方块
 */
public class ItemTurretUpgrade extends Item {

    /** 运算卡片:计算移动目标提前量 */
    public static final String TYPE_LEAD_COMPUTING = "lead_computing";
    /** 多重光束卡:激光炮塔一次射出多道光束 */
    public static final String TYPE_MULTI_BEAM = "multi_beam";
    /** 连锁增幅卡:闪电炮塔连锁目标数增加 */
    public static final String TYPE_CHAIN_BOOST = "chain_boost";
    /** 过载卡:激光炮塔 Mk.1 射速下降、爆炸更强且破坏软方块 */
    public static final String TYPE_OVERLOAD = "overload";

    public static ItemTurretUpgrade INSTANCE;

    public ItemTurretUpgrade(String name) {
        setRegistryName(name);
        setUnlocalizedName(TGCEAddon.MODID + "." + name);
        setCreativeTab(ModCreativeTabs.TAB_TGCEADDON);
        setMaxStackSize(1);
        INSTANCE = this;
    }

    /** 读取升级卡的升级类型(NBT upgradeType) */
    public static String getUpgradeType(ItemStack stack) {
        if (stack.isEmpty()) {
            return "";
        }
        NBTTagCompound tags = stack.getTagCompound();
        return tags != null && tags.hasKey("upgradeType") ? tags.getString("upgradeType") : "";
    }

    /** 悬浮提示：显示该升级卡的效果（语言键 item.tgceaddon.turret_upgrade.<type>.tip） */
    @Override
    public void addInformation(ItemStack stack, net.minecraft.world.World worldIn,
                               java.util.List<String> tooltip, net.minecraft.client.util.ITooltipFlag flagIn) {
        String type = getUpgradeType(stack);
        if (type.isEmpty()) {
            return;
        }
        String key = "item.tgceaddon.turret_upgrade." + type + ".tip";
        String tip = net.minecraft.client.resources.I18n.format(key);
        if (!tip.equals(key)) {
            tooltip.add(tip);
        }
    }

    /** 创建指定类型的升级卡(带 NBT 标签,创造栏中提供预设) */
    public static ItemStack createUpgrade(String type) {
        ItemStack stack = new ItemStack(INSTANCE);
        stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound().setString("upgradeType", type);
        return stack;
    }
}
