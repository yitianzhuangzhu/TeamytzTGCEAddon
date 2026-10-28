package com.teamytz.tgceaddon.entities;

import techguns.util.TextUtil;

/**
 * 炮塔的索敌能力类型（0.31.0 新增）。
 *
 * <p>分两大类：</p>
 * <ul>
 *   <li><b>主动索敌</b>（{@link Category#ACTIVE}）：炮塔自己去找目标
 *       <ul>
 *         <li>{@link #VISUAL} 视觉 —— 现有全部炮塔的默认方式：在射程内「看得到」就锁定。
 *             实现即基类里的 {@code canEntityBeSeen} + 弹道通视检查。</li>
 *         <li>{@link #INFRARED} 红外 —— 只搜索红外信号（热源）：目标没有热信号就完全看不到。
 *             本模组已有热信号体系（{@code tracking/HeatSourceManager}、红外导弹），后续接这一套。</li>
 *         <li>{@link #RADAR} 雷达 —— 只搜索雷达回波。<b>机制暂不实现，仅占位</b>（用户要求）。</li>
 *       </ul>
 *   </li>
 *   <li><b>被动引导</b>（{@link Category#PASSIVE}）：炮塔不自己搜索，而是接收外部信息
 *       <ul>
 *         <li>{@link #RADAR_SIGNAL} 雷达信号 —— 打别人（雷达/预警机）提供的目标坐标。</li>
 *         <li>{@link #PLAYER_GUIDED} 玩家指导 —— 由玩家指定目标。</li>
 *       </ul>
 *   </li>
 * </ul>
 *
 * <p><b>当前阶段只做「类型」这一层</b>：类型登记在 {@link TurretRegistry}（单一数据源），
 * 实体通过 {@link ITurretEntity#getSensorType()} 读取。红外/雷达/两种被动的具体机制下一步实现，
 * 接线口预留在 {@code EntityBaseTurret#canSensorPerceive}。</p>
 */
public enum TurretSensorType {

    /** 视觉：射程内看得到就锁定（现有炮塔的默认方式） */
    VISUAL("visual", Category.ACTIVE),

    /** 红外：只认热信号，没有热信号的目标完全看不到 */
    INFRARED("infrared", Category.ACTIVE),

    /** 雷达：只认雷达回波（机制暂为占位） */
    RADAR("radar", Category.ACTIVE),

    /** 被动：接收雷达信号（预警机/雷达站提供的目标） */
    RADAR_SIGNAL("radar_signal", Category.PASSIVE),

    /** 被动：玩家指导（玩家指定目标） */
    PLAYER_GUIDED("player_guided", Category.PASSIVE);

    /** 大类：主动索敌 / 被动引导 */
    public enum Category {
        ACTIVE,
        PASSIVE
    }

    private final String id;
    private final Category category;

    TurretSensorType(String id, Category category) {
        this.id = id;
        this.category = category;
    }

    /** 稳定标识（配置/存档/语言键后缀用，不要改名） */
    public String getId() {
        return this.id;
    }

    public Category getCategory() {
        return this.category;
    }

    /** 主动索敌（自己找目标） */
    public boolean isActive() {
        return this.category == Category.ACTIVE;
    }

    /** 被动引导（接收外部目标） */
    public boolean isPassive() {
        return this.category == Category.PASSIVE;
    }

    /** 语言键：{@code tgceaddon.turret.sensor.<id>} */
    public String getLangKey() {
        return "tgceaddon.turret.sensor." + this.id;
    }

    /** 本地化显示名（服务端调用时返回语言键本身） */
    public String getDisplayName() {
        return TextUtil.trans(this.getLangKey());
    }

    /** 按 id 反查（未知返回 VISUAL） */
    public static TurretSensorType byId(String id) {
        if (id != null) {
            for (TurretSensorType type : values()) {
                if (type.id.equalsIgnoreCase(id)) {
                    return type;
                }
            }
        }
        return VISUAL;
    }
}
