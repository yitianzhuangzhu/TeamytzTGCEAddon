package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.item.ItemTurretModule;
import net.minecraft.item.ItemStack;
import techguns.util.TextUtil;

/**
 * 炮塔传感器模块（0.32.0 新增）。
 *
 * <p>对应新炮塔 GUI 左侧那一列三个图标（从上到下：雷达 / 红外 / 头瞄），
 * 模块放进升级槽（三个槽位任意一个）后，GUI 上对应图标从**黑白**切成**彩色**。</p>
 *
 * <p>三种模块分别对应一种被动/主动索敌能力，接的是 {@link TurretSensorType}：
 * 雷达 → {@link TurretSensorType#RADAR}、红外 → {@link TurretSensorType#INFRARED}、
 * 头瞄 → {@link TurretSensorType#PLAYER_GUIDED}（玩家指导）。<b>实际索敌机制下一步实现</b>，
 * 现在只有"模块是否安装"这一层，供 GUI 与后续的
 * {@code EntityBaseTurret#canSensorPerceive} 使用。</p>
 */
public enum TurretModule {

    /** 雷达（第 1 行图标） */
    RADAR("radar", TurretSensorType.RADAR),

    /** 红外（第 2 行图标） */
    INFRARED("infrared", TurretSensorType.INFRARED),

    /** 头瞄 · 玩家指导（第 3 行图标） */
    HMD("hmd", TurretSensorType.PLAYER_GUIDED);

    private final String id;
    private final TurretSensorType sensor;

    TurretModule(String id, TurretSensorType sensor) {
        this.id = id;
        this.sensor = sensor;
    }

    /** 稳定标识（语言键后缀、NBT 用，不要改名） */
    public String getId() {
        return this.id;
    }

    /** 该模块启用的索敌方式 */
    public TurretSensorType getSensorType() {
        return this.sensor;
    }

    /** 语言键：{@code tgceaddon.turret.module.<id>} */
    public String getLangKey() {
        return "tgceaddon.turret.module." + this.id;
    }

    /** 本地化显示名（服务端调用返回语言键） */
    public String getDisplayName() {
        return TextUtil.trans(this.getLangKey());
    }

    /** 指定物品堆是否就是本模块 */
    public boolean isInstalled(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemTurretModule
                && ((ItemTurretModule) stack.getItem()).getModule() == this;
    }

    /** 从物品堆反查模块（不是模块物品则返回 null） */
    public static TurretModule fromStack(ItemStack stack) {
        if (!stack.isEmpty() && stack.getItem() instanceof ItemTurretModule) {
            return ((ItemTurretModule) stack.getItem()).getModule();
        }
        return null;
    }

    /** 按 id 反查（未知返回 null） */
    public static TurretModule byId(String id) {
        if (id != null) {
            for (TurretModule module : values()) {
                if (module.id.equalsIgnoreCase(id)) {
                    return module;
                }
            }
        }
        return null;
    }
}
