package com.teamytz.tgceaddon.nuke;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.world.Explosion;
import net.minecraft.world.World;

/**
 * 一次核爆的冲击波事件状态（docs/18）。
 *
 * <p>前沿半径 {@code r(t) = min(rShock, speed * (worldTime - startWorldTime))}；
 * 服务端每 tick 推进（{@link ShockwaveManager}），客户端用同一组参数本地模拟（{@code client.NukeClientState}），
 * 因此贴地粒子环与方块破坏天然同速。</p>
 *
 * <p>阶段 1+2：只记录参数与推进半径（破坏逻辑在阶段 3 补齐）。</p>
 */
public class ShockwaveEvent {

    public final int eventId;
    public final double x;
    public final double y;
    public final double z;
    public final double rCore;
    public final double rIgnite;
    public final double rShock;
    public final double speed;
    /** 安全模式等为 false 时：冲击波与点燃都不破坏（伤害仍结算） */
    public final boolean blockDestructionAllowed;
    /** 第一轮原版 Explosion（供冲击波破坏方块、点燃、伤害源复用） */
    public final Explosion coreExplosion;
    /** 创建时的 world.getTotalWorldTime() */
    public final long startWorldTime;

    /** 上一 tick 的波前半径 / 当前波前半径 */
    public double prevRadius = 0.0D;
    public double radius = 0.0D;

    public boolean finished = false;

    /** 已经吃过点燃带/冲击带伤害的实体 id（防重复） */
    public final Set<Integer> damagedEntities = new HashSet<>();

    public ShockwaveEvent(int eventId, World world, double x, double y, double z,
                          double rCore, double rIgnite, double rShock, double speed,
                          boolean blockDestructionAllowed, Explosion coreExplosion) {
        this.eventId = eventId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.rCore = rCore;
        this.rIgnite = rIgnite;
        this.rShock = rShock;
        this.speed = Math.max(0.05D, speed);
        this.blockDestructionAllowed = blockDestructionAllowed;
        this.coreExplosion = coreExplosion;
        this.startWorldTime = world.getTotalWorldTime();
    }

    /**
     * 推进本 tick：更新 prevRadius/radius。
     *
     * @return true 表示本事件已结束（应移除）
     */
    public boolean advance(World world) {
        if (finished) {
            return true;
        }
        long elapsed = world.getTotalWorldTime() - startWorldTime;
        if (elapsed < 0L) {
            elapsed = 0L;
        }
        prevRadius = radius;
        radius = Math.min(rShock, speed * (double) elapsed);
        // 阶段 3 将在此处处理环带 (prevRadius, radius] 的方块破坏/点燃/实体伤害
        if (radius >= rShock) {
            finished = true;
            return true;
        }
        return false;
    }
}
