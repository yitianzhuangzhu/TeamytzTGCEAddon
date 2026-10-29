package com.teamytz.tgceaddon.entities;

import net.minecraft.util.math.Vec3d;

/**
 * 可被头瞄控制器（{@code HeadTrackerControl}）接管的炮塔。
 *
 * <p>实现本接口的炮塔：装了头瞄模块后，玩家佩戴头瞄控制器并开启控制模式时，
 * 炮塔朝向跟随玩家视线，开火由玩家按键触发（按方向射击，不强制锁定实体）。</p>
 *
 * <p><b>罗兰 {@code EntityRolandTurret} 故意不实现本接口</b>（用户要求：罗兰不能被头瞄控制）。</p>
 */
public interface IManualAimTurret {

    /** 瞄准世界中的某个点并进入手动模式（此后不再自动索敌） */
    void setManualAimTo(Vec3d worldPoint);

    /** 退出手动模式，恢复自动索敌 */
    void clearManualAim();

    boolean isManualAim();

    /**
     * 朝给定方向/落点开火（不需要锁定实体）。
     *
     * @param aimPoint 玩家视线落点（世界坐标）
     * @return 是否真的打出去了（弹药/能量/冷却满足）
     */
    boolean manualFireAt(Vec3d aimPoint);
}
