package com.teamytz.tgceaddon.flight;

/**
 * 1.15.0：FB 的三种 AI 状态。
 *
 * <ul>
 *   <li>{@link #SEARCH} 索敌：不知道敌人位置。高空盘旋；全向 500 格搜索雷达（仅告警/发现，不锁定）。</li>
 *   <li>{@link #ALERT} 警戒：已发现敌人但没有精确目标位置。100 格高度盘旋；视觉 180 格；
 *       前半球 180° 雷达（不锁定）。搜索雷达停用。</li>
 *   <li>{@link #ATTACK} 攻击：知道玩家位置。执行空战/攻击；使用攻击雷达（前 120°）进行雷达锁定。</li>
 * </ul>
 */
public enum FBState {
    SEARCH,
    ALERT,
    ATTACK
}
