package com.teamytz.tgceaddon.gui;

import com.teamytz.tgceaddon.item.ItemTurretCard;
import com.teamytz.tgceaddon.item.ItemTurretModule;
import com.teamytz.tgceaddon.item.ItemTurretUpgrade;
import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import techguns.gui.containers.RedstoneTileContainer;
import techguns.gui.widgets.SlotItemHandlerOutput;
import techguns.gui.widgets.SlotMachineInput;
import techguns.gui.widgets.SlotTG;
import techguns.tileentities.operation.ItemStackHandlerPlus;

/**
 * 炮塔基座容器（0.32.0 起按新 GUI 重新布局）。
 *
 * <p>新布局（坐标取自 {@code textures/gui/turret_base_gui.png}，全部是 16×16 槽）：</p>
 * <pre>
 *   弹药输入 3×3      x = 18 / 36 / 54,  y = 17 / 35 / 53   （9 格，模型坐标不变）
 *   卡片槽             (85, 19)
 *   升级槽 1/2/3       x = 116,          y = 17 / 35 / 53   （GUI 上红框那一列）
 *   （152, y 那列是传感器图标位，不是槽位，由 TurretBaseGui 负责绘制/切换黑白彩色）
 * </pre>
 *
 * <p>旧的 3×3 弹药输出槽已经从界面上撤掉（炮塔不产出物品），TileEntity 里那 9 个槽位编号保留不动，
 * 以免老存档的槽位索引错位；界面上不再显示。</p>
 */
public class TurretBaseContainer extends RedstoneTileContainer {

    public static final int FIELD_SYNC_ID_POWER_STORED = FIELD_SYNC_ID_REDSTONE + 1;

    // ===== 容器内槽位下标（不是 TE 的槽位编号！顺序 = addSlotToContainer 的顺序）=====
    /** 弹药输入 9 格：容器下标 0..8（= TE 的 SLOT_INPUT1..+8） */
    public static final int CONTAINER_INPUT_START = 0;
    public static final int CONTAINER_INPUT_END = CONTAINER_INPUT_START + TurretBaseTileEntMaster.INPUTS_SIZE;
    /** 卡片槽 */
    public static final int CONTAINER_CARD = CONTAINER_INPUT_END;
    /** 升级槽 1/2/3 */
    public static final int CONTAINER_UPGRADE1 = CONTAINER_CARD + 1;
    public static final int CONTAINER_UPGRADE3 = CONTAINER_UPGRADE1 + TurretBaseTileEntMaster.UPGRADES_SIZE - 1;
    /** 机器侧槽位数量（之后的都是玩家背包） */
    public static final int CONTAINER_MACHINE_SLOTS = CONTAINER_UPGRADE3 + 1;

    /** 升级槽屏幕坐标（与 GUI 绘制一致） */
    public static final int UPGRADE_SLOT_X = 116;
    public static final int UPGRADE_SLOT_Y1 = 17;
    public static final int UPGRADE_SLOT_DY = 18;

    protected final TurretBaseTileEntMaster tile;
    protected int lastPowerStored = 0;

    public TurretBaseContainer(InventoryPlayer player, TurretBaseTileEntMaster ent) {
        super(player, ent);
        this.tile = ent;

        IItemHandler inventory = ent.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.SOUTH);

        if (inventory instanceof ItemStackHandlerPlus) {
            ItemStackHandlerPlus handler = (ItemStackHandlerPlus) inventory;

            // 3x3 弹药输入槽（与科技枪炮台一致：18,17 起）
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    this.addSlotToContainer(new SlotMachineInput(handler, TurretBaseTileEntMaster.SLOT_INPUT1 + (i * 3) + j, 18 + 18 * i, 17 + 18 * j) {
                        @Override
                        public String getSlotTexture() {
                            return SlotTG.AMMOSLOT_TEX.toString();
                        }
                    });
                }
            }

            // 卡片槽（85,19 不变）
            this.addSlotToContainer(new SlotTurretCard(handler, TurretBaseTileEntMaster.SLOT_CARD, 85, 19));

            // 三个升级槽（GUI 红框那一列）：可放通用升级卡或传感器模块
            for (int i = 0; i < TurretBaseTileEntMaster.UPGRADES_SIZE; i++) {
                this.addSlotToContainer(new SlotTurretUpgrade(handler,
                        TurretBaseTileEntMaster.SLOT_UPGRADE + i,
                        UPGRADE_SLOT_X, UPGRADE_SLOT_Y1 + UPGRADE_SLOT_DY * i));
            }
        }

        this.addDefaultPlayerInventorySlots(player);
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        for (int j = 0; j < this.listeners.size(); ++j) {
            IContainerListener listener = this.listeners.get(j);
            if (this.lastPowerStored != this.tile.getEnergyStorage().getEnergyStored()) {
                listener.sendWindowProperty(this, FIELD_SYNC_ID_POWER_STORED, this.tile.getEnergyStorage().getEnergyStored());
            }
        }
        this.lastPowerStored = this.tile.getEnergyStorage().getEnergyStored();
    }

    @Override
    public void updateProgressBar(int id, int data) {
        if (id == FIELD_SYNC_ID_POWER_STORED) {
            this.tile.getEnergyStorage().setEnergyStored(data);
        } else {
            super.updateProgressBar(id, data);
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int slotid) {
        ItemStack stack = ItemStack.EMPTY;
        Slot slot = this.inventorySlots.get(slotid);

        if (slot.getHasStack()) {
            ItemStack stack1 = slot.getStack();
            stack = stack1.copy();
            if (!stack.isEmpty()) {
                if (slotid < CONTAINER_MACHINE_SLOTS) {
                    // 机器槽位 -> 玩家背包
                    if (!this.mergeItemStack(stack1, CONTAINER_MACHINE_SLOTS, CONTAINER_MACHINE_SLOTS + 36, false)) {
                        return ItemStack.EMPTY;
                    }
                    slot.onSlotChange(stack1, stack);
                } else {
                    // 玩家背包 -> 机器
                    if (stack.getItem() instanceof ItemTurretCard) {
                        if (!this.mergeItemStack(stack1, CONTAINER_CARD, CONTAINER_CARD + 1, false)) {
                            return ItemStack.EMPTY;
                        }
                    } else if (stack.getItem() instanceof ItemTurretUpgrade
                            || stack.getItem() instanceof ItemTurretModule) {
                        // 升级卡 / 传感器模块 -> 三个升级槽
                        if (!this.mergeItemStack(stack1, CONTAINER_UPGRADE1, CONTAINER_UPGRADE3 + 1, false)) {
                            return ItemStack.EMPTY;
                        }
                    } else {
                        // 其他物品 -> 弹药输入槽
                        if (!this.mergeItemStack(stack1, CONTAINER_INPUT_START, CONTAINER_INPUT_END, false)) {
                            return ItemStack.EMPTY;
                        }
                    }
                    slot.onSlotChange(stack1, stack);
                }

                if (stack1.getCount() == 0) {
                    slot.putStack(ItemStack.EMPTY);
                } else {
                    slot.onSlotChanged();
                }

                if (stack1.getCount() == stack.getCount()) {
                    return ItemStack.EMPTY;
                }

                slot.onTake(player, stack1);
            }
        }
        return stack;
    }
}
