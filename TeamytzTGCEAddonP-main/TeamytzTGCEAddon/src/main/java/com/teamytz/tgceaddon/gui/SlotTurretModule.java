package com.teamytz.tgceaddon.gui;

import com.teamytz.tgceaddon.entities.TurretModule;
import com.teamytz.tgceaddon.item.ItemTurretModule;
import net.minecraft.item.ItemStack;
import techguns.gui.widgets.SlotMachineInput;
import techguns.gui.widgets.SlotTG;
import techguns.tileentities.operation.ItemStackHandlerPlus;

/**
 * 炮塔传感器模块槽（0.32.2：每个槽只认一种模块）。
 *
 * <p>GUI 坐标 (116, y)，自上而下固定对应：</p>
 * <pre>
 *   第 1 格 (y=17) → 雷达模块 RADAR
 *   第 2 格 (y=35) → 红外模块 INFRARED
 *   第 3 格 (y=53) → 头瞄模块 HMD
 * </pre>
 *
 * <p>与 (85,42) 的升级卡槽功能不同，物品不通用。</p>
 */
public class SlotTurretModule extends SlotMachineInput {

    /** 这个槽只接受哪种模块 */
    private final TurretModule accepted;

    public SlotTurretModule(ItemStackHandlerPlus itemHandler, int index, int xPosition, int yPosition,
                            TurretModule accepted) {
        super(itemHandler, index, xPosition, yPosition);
        this.accepted = accepted;
    }

    public TurretModule getAcceptedModule() {
        return this.accepted;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return this.accepted != null && this.accepted.isInstalled(stack);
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
