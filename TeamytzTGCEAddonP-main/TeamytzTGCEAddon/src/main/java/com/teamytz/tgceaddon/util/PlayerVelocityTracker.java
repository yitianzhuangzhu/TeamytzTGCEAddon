package com.teamytz.tgceaddon.util;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.WeakHashMap;

/**
 * 玩家速度追踪器(服务端)
 *
 * 用"多 tick 指数平滑位移"估算玩家真实速度,供投射物初速继承使用。
 * 为什么不用 player.motion / lastTickPos:
 * - 服务端 EntityPlayerMP 的 motion 字段对玩家不可靠(实测水平方向几乎为 0)
 * - **1.10.1 关键修复**：Forge 的 PlayerTickEvent.END 实际在 EntityPlayer.updateSize()
 *   末尾触发，而此时 Entity.onEntityUpdate() 早已把 lastTickPos 设成当前 pos，
 *   所以旧实现 `player.posX - player.lastTickPosX` 在同一 tick 内恒等于 0 →
 *   所有发射出去的导弹读到的“玩家速度”都是 0，只能靠 0.01 种子慢慢加速。
 *   现在改为自己保存每个玩家上一次 tick 的坐标，在 END 时用 pos - 自存 lastPos 求速度。
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class PlayerVelocityTracker {

    /** 指数平滑系数:新采样权重(越大响应越快,越小越平滑) */
    private static final double SMOOTH_FACTOR = 0.5;

    /** 玩家 -> 平滑速度(格/tick) */
    private static final WeakHashMap<EntityPlayer, Vec3d> VELOCITIES = new WeakHashMap<>();
    /** 玩家 -> 上一次 tick 观察到的坐标（不能依赖 lastTickPos：触发 END 时它已是当前坐标） */
    private static final WeakHashMap<EntityPlayer, Vec3d> LAST_POS = new WeakHashMap<>();

    private PlayerVelocityTracker() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.world.isRemote) {
            return;
        }
        EntityPlayer player = event.player;
        if (player.isDead) {
            VELOCITIES.remove(player);
            LAST_POS.remove(player);
            return;
        }
        Vec3d pos = new Vec3d(player.posX, player.posY, player.posZ);
        Vec3d lastPos = LAST_POS.put(player, pos);
        if (lastPos == null) {
            // 首次采样没有上一帧，只记录位置，速度先为 0
            VELOCITIES.put(player, Vec3d.ZERO);
            return;
        }
        double vx = pos.x - lastPos.x;
        double vy = pos.y - lastPos.y;
        double vz = pos.z - lastPos.z;
        // 传送/换维度/重生造成的巨大跳变不作为速度，直接清零
        if (vx * vx + vy * vy + vz * vz > 400.0D) {
            VELOCITIES.put(player, Vec3d.ZERO);
            return;
        }
        // 1.12.0：站定/悬停时服务端位置可能有一两个 tick 的微小残差，平滑值会残留为
        // 0.01~0.3 格/tick 的随机方向速度；导弹低速发射时会被当成初速方向导致"乱飞"。
        // 原始位移低于 0.02 格/tick(0.4 m/s) 直接视为静止，清掉平滑残留。
        if (vx * vx + vy * vy + vz * vz < 0.0004D) {
            VELOCITIES.put(player, Vec3d.ZERO);
            return;
        }
        Vec3d prev = VELOCITIES.get(player);
        if (prev == null) {
            VELOCITIES.put(player, new Vec3d(vx, vy, vz));
        } else {
            VELOCITIES.put(player, new Vec3d(
                    prev.x + (vx - prev.x) * SMOOTH_FACTOR,
                    prev.y + (vy - prev.y) * SMOOTH_FACTOR,
                    prev.z + (vz - prev.z) * SMOOTH_FACTOR));
        }
    }

    /** 获取玩家平滑速度(格/tick);无记录返回 0 */
    public static Vec3d getVelocity(EntityPlayer player) {
        Vec3d v = VELOCITIES.get(player);
        return v != null ? v : Vec3d.ZERO;
    }
}
