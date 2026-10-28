package com.teamytz.tgceaddon.gui;

import com.teamytz.tgceaddon.item.ItemTurretModule;
import com.teamytz.tgceaddon.item.ItemTurretUpgrade;
import net.minecraft.item.ItemStack;
import techguns.gui.widgets.SlotMachineInput;
import techguns.gui.widgets.SlotTG;
import techguns.tileentities.operation.ItemStackHandlerPlus;

/**
 * 炮塔升级槽（0.32.0 起共 3 个，GUI 上红框那一列：116, 17 / 35 / 53）。
 *
 * <p>允许放两类物品：</p>
 * <ul>
 *   <li>{@link ItemTurretUpgrade} 通用炮塔升级卡（解锁该炮塔的专属强化）</li>
 *   <li>{@link ItemTurretModule} 传感器模块（雷达 / 红外 / 头瞄，GUI 图标切彩色）</li>
 * </ul>
 */
public class SlotTurretUpgrade extends SlotMachineInput {

    public SlotTurretUpgrade(ItemStackHandlerPlus itemHandler, int index, int xPosition, int yPosition) {
        super(itemHandler, index, xPosition, yPosition);
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return stack.getItem() instanceof ItemTurretUpgrade || stack.getItem() instanceof ItemTurretModule;
    }

    @Override
    public int getSlotStackLimit() {
        return 1;
    }

    @Override
    public String getSlotTexture() {
        // 复用科技枪炮台防护板槽位的空槽纹理(注意科技枪字段拼写为 TURTETARMORSLOT_TEX)
        return SlotTG.TURTETARMORSLOT_TEX.toString();
    }
}
