package com.teamytz.tgceaddon.gui;

import com.teamytz.tgceaddon.item.ItemTurretModule;
import net.minecraft.item.ItemStack;
import techguns.gui.widgets.SlotMachineInput;
import techguns.gui.widgets.SlotTG;
import techguns.tileentities.operation.ItemStackHandlerPlus;

/**
 * 炮塔传感器模块槽（0.32.1 新增，共 3 个，GUI 红框那一列：116, 17 / 35 / 53）。
 *
 * <p>只允许放 {@link ItemTurretModule}（雷达 / 红外 / 头瞄）。与 (85,42) 的升级卡槽功能不同，
 * 物品不通用。</p>
 */
public class SlotTurretModule extends SlotMachineInput {

    public SlotTurretModule(ItemStackHandlerPlus itemHandler, int index, int xPosition, int yPosition) {
        super(itemHandler, index, xPosition, yPosition);
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return stack.getItem() instanceof ItemTurretModule;
    }

    @Override
    public int getSlotStackLimit() {
        return 1;
    }

    @Override
    public String getSlotTexture() {
        // 复用科技枪炮台防护板槽位的空槽纹理
        return SlotTG.TURTETARMORSLOT_TEX.toString();
    }
}
