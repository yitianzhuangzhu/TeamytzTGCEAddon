package com.teamytz.tgceaddon.client;

import com.teamytz.tgceaddon.item.ItemThermalImager;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import baubles.api.BaublesApi;

/**
 * 热成像视角的客户端状态（0.96.0）。
 *
 * <p>纯客户端视觉效果，<b>不同步服务端</b>：其他玩家看不到你的视角，也没有任何游戏性影响。
 * 若以后要让热成像影响索敌/命中，再补数据包。</p>
 */
@SideOnly(Side.CLIENT)
public final class ThermalClientState {

    /** 玩家是否开启了热成像（键位切换） */
    private static boolean active = false;

    private ThermalClientState() {
    }

    public static boolean isActive() {
        return active;
    }

    /** 键位切换：只有在佩戴热成像仪时才能开启 */
    public static void toggle() {
        if (active) {
            active = false;
            ThermalRenderScope.setThermalActive(false);
            return;
        }
        if (isWearingImager()) {
            active = true;
            ThermalRenderScope.setThermalActive(true);
        }
    }

    public static void setActive(boolean value) {
        active = value;
        ThermalRenderScope.setThermalActive(value);
    }

    /** 饰品换上/换下时刷新：没戴就强制关掉 */
    public static void refreshEquipped() {
        if (active && !isWearingImager()) {
            active = false;
            ThermalRenderScope.setThermalActive(false);
        }
    }

    /** 玩家是否佩戴了热成像仪 */
    public static boolean isWearingImager() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null) {
            return false;
        }
        try {
            // Baubles 1.12.2 的 getBaubles 返回 IInventory（不是 NonNullList）
            net.minecraft.inventory.IInventory inv = BaublesApi.getBaubles(player);
            if (inv == null) {
                return false;
            }
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack stack = inv.getStackInSlot(i);
                if (!stack.isEmpty() && stack.getItem() instanceof ItemThermalImager) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Baubles 未安装时静默失败（本项目硬依赖 Baubles，这里是保险）
        }
        return false;
    }

    /** 每帧调用：戴着的饰品没了就自动关闭 */
    public static void tick() {
        if (active && !isWearingImager()) {
            active = false;
        }
        if (Minecraft.getMinecraft().player == null) {
            active = false;
        }
    }
}