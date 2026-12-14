package com.teamytz.tgceaddon.client;

import com.teamytz.tgceaddon.TGCEAddon;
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
        setActive(!active && isWearingImager());
    }

    public static void setActive(boolean value) {
        boolean changed = (active != value);
        active = value;
        ThermalRenderScope.setThermalActive(value);
        if (changed) {
            reloadChunkVbos();
        }
    }

    /**
     * 重建所有区块的顶点缓存（1.02.5）。
     *
     * <h3>为什么必须做这件事</h3>
     * <p>MC 1.12.2 把方块顶点（含 lightmap 座标）烘焙进
     * {@code RenderChunk} 的 <b>VBO</b>，之后每帧只是
     * {@code glMultiDrawElements} 直接用缓存，<b>不会</b>重新调用
     * {@code getCombinedLight} 。</p>
     *
     * <p>所以即使 Mixin 正确返回了温度亮度，区块只要不重建，
     * 画面上看到的还是<b>开热成像之前烘焙的旧亮度</b> ——
     * 这就是「Mixin 日志全对但画面没变」的根因。</p>
     *
     * <p>开/关热成像时各重建一次（会卡一下，可接受）。</p>
     */
    private static void reloadChunkVbos() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world != null && mc.renderGlobal != null) {
                TGCEAddon.getLogger().info(
                        "[热成像][DEBUG] 重建所有区块 VBO（active={}）让温度亮度生效", active);
                mc.renderGlobal.loadRenderers();
                TGCEAddon.getLogger().info("[热成像][DEBUG] 区块 VBO 重建完成");
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[热成像] 重建区块 VBO 失败", t);
        }
    }

    /** 饰品换上/换下时刷新：没戴就强制关掉 */
    public static void refreshEquipped() {
        if (active && !isWearingImager()) {
            setActive(false);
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