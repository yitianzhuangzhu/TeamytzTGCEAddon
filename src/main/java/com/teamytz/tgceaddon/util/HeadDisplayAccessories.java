package com.teamytz.tgceaddon.util;

import baubles.api.BaublesApi;
import com.teamytz.tgceaddon.init.ModItems;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;

/**
 * 头显模块/升级模块的佩戴判定（1.05.0 饰品改版）。
 *
 * <p>规则：基础「头显模块」占 HEAD 槽；三个升级（热成像 / 炮塔控制 / 飞行辅助）都是
 * BaubleType.TRINKET（任意饰品栏）。升级功能生效时必须同时佩戴头显模块。</p>
 */
public final class HeadDisplayAccessories {

    private HeadDisplayAccessories() {
    }

    private static boolean has(EntityPlayer player, Item item) {
        return player != null && item != null && BaublesApi.isBaubleEquipped(player, item) != -1;
    }

    public static boolean hasHeadDisplay(EntityPlayer player) {
        return has(player, ModItems.headDisplay);
    }

    public static boolean hasThermalUpgrade(EntityPlayer player) {
        return has(player, ModItems.thermalUpgrade);
    }

    public static boolean hasTurretControlUpgrade(EntityPlayer player) {
        return has(player, ModItems.turretControlUpgrade);
    }

    public static boolean hasFlightAssistUpgrade(EntityPlayer player) {
        return has(player, ModItems.flightAssistUpgrade);
    }

    public static boolean hasRadarUpgrade(EntityPlayer player) {
        return has(player, ModItems.radarUpgrade);
    }

    public static boolean hasFireControlUpgrade(EntityPlayer player) {
        return has(player, ModItems.fireControlUpgrade);
    }

    /** 热成像：头显模块 + 热成像升级 */
    public static boolean canUseThermal(EntityPlayer player) {
        return hasHeadDisplay(player) && hasThermalUpgrade(player);
    }

    /** 炮塔控制：头显模块 + 炮塔控制升级 */
    public static boolean canUseTurretControl(EntityPlayer player) {
        return hasHeadDisplay(player) && hasTurretControlUpgrade(player);
    }

    /** 飞行辅助：头显模块 + 飞行辅助升级（具体功能下一轮制作，先留判定接口） */
    public static boolean canUseFlightAssist(EntityPlayer player) {
        return hasHeadDisplay(player) && hasFlightAssistUpgrade(player);
    }

    /** 雷达升级：只提供 300 格/120° 探测机制与雷达页显示 */
    public static boolean canUseRadar(EntityPlayer player) {
        return hasHeadDisplay(player) && hasRadarUpgrade(player);
    }

    /** 火控升级：提供目标锁定、提前量准星；可与雷达升级独立佩戴 */
    public static boolean canUseFireControl(EntityPlayer player) {
        return hasHeadDisplay(player) && hasFireControlUpgrade(player);
    }

    /** RWR：仍需 RWR 天线 + 头显模块（由 RadarWarningProvider 组合判断） */
    public static boolean hasRwrHeadDependency(EntityPlayer player) {
        return hasHeadDisplay(player);
    }
}
