package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.flight.FBState;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.radar.PlayerRadarProvider;
import com.teamytz.tgceaddon.util.AirborneTargetUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.15.0：FB 多传感器探测（仿照 {@link TurretSensors} 的分路扫描思路）。
 *
 * <p>视觉、雷达、玩家火控被动锁定（玩家用火控锁定 FB）分别独立扫描，各自产出自己的名单；
 * 任何一路的结果都不会清除/覆盖另一路。状态机再根据合并后的“位置信息”决定目标与 AI 状态。</p>
 *
 * <table border="1">
 *   <tr><th>状态</th><th>视觉</th><th>雷达</th><th>火控被动</th></tr>
 *   <tr><td>SEARCH 索敌</td><td>120 格、任意方向、LOS</td><td>全向 500 格（仅搜敌，不提供攻击目标；RWR 告警）</td><td>直接提供玩家位置</td></tr>
 *   <tr><td>ALERT 警戒</td><td>180 格、任意方向、LOS</td><td>前半球 180°（半角 90°）/500 格，只提供位置，不锁定</td><td>直接提供玩家位置</td></tr>
 *   <tr><td>ATTACK 攻击</td><td>180 格、任意方向、LOS</td><td>前 120°（半角 60°）/500 格，可锁定</td><td>直接提供玩家位置</td></tr>
 * </table>
 *
 * <p>搜索雷达与警戒雷达都只“发现/提供信息”，不产生雷达锁定；只有 ATTACK 状态才更新雷达锁定。</p>
 */
public final class FBSensors {

    public static final double SEARCH_RADAR_RANGE = 500.0D;
    public static final double ALERT_RADAR_RANGE = 500.0D;
    public static final double ATTACK_RADAR_RANGE = 500.0D;
    public static final double VISUAL_RANGE_SEARCH = 120.0D;
    public static final double VISUAL_RANGE_ALERT = 180.0D;
    public static final double VISUAL_RANGE_ATTACK = 180.0D;
    /** 搜索雷达：全向（点积始终通过） */
    private static final double SEARCH_RADAR_CONE_COS = -1.0D;
    /** 警戒雷达：前半球 180°（半角 90°） */
    private static final double ALERT_RADAR_CONE_COS = 0.0D;
    /** 攻击雷达：现有 120° 锥体（半角 60°） */
    private static final double ATTACK_RADAR_CONE_COS = Math.cos(Math.toRadians(60.0D));

    private FBSensors() {
    }

    /** 多路传感器扫描结果：每一路独立保留自己的名单。 */
    public static final class Scan {
        public final List<EntityPlayer> fireControl = new ArrayList<>();
        public final List<EntityPlayer> visual = new ArrayList<>();
        public final List<EntityPlayer> radar = new ArrayList<>();
        /** SEARCH 状态的全向搜索雷达接触（仅用于触发 ALERT，不直接当攻击目标） */
        public final List<EntityPlayer> searchContacts = new ArrayList<>();

        public boolean hasPositionInfo() {
            return !fireControl.isEmpty() || !visual.isEmpty() || !radar.isEmpty();
        }

        public boolean contains(Entity target) {
            if (target == null) {
                return false;
            }
            for (EntityPlayer p : fireControl) {
                if (p == target) {
                    return true;
                }
            }
            for (EntityPlayer p : visual) {
                if (p == target) {
                    return true;
                }
            }
            for (EntityPlayer p : radar) {
                if (p == target) {
                    return true;
                }
            }
            return false;
        }
    }

    public static double visualRange(FBState state) {
        if (state == FBState.SEARCH) {
            return VISUAL_RANGE_SEARCH;
        }
        return state == FBState.ALERT ? VISUAL_RANGE_ALERT : VISUAL_RANGE_ATTACK;
    }

    public static double radarRange(FBState state) {
        if (state == FBState.SEARCH) {
            return SEARCH_RADAR_RANGE;
        }
        return state == FBState.ALERT ? ALERT_RADAR_RANGE : ATTACK_RADAR_RANGE;
    }

    private static double radarConeCos(FBState state) {
        if (state == FBState.SEARCH) {
            return SEARCH_RADAR_CONE_COS;
        }
        return state == FBState.ALERT ? ALERT_RADAR_CONE_COS : ATTACK_RADAR_CONE_COS;
    }

    public static boolean isAirTarget(EntityLivingBase target) {
        if (target == null || target.isDead) {
            return false;
        }
        if (target instanceof EntityPlayer) {
            return AirborneTargetUtil.isAirborne(target) || FlightManager.isCustomFlying(target);
        }
        return AirborneTargetUtil.isAirborne(target);
    }

    /** 视觉：任意方向，按状态使用 120/180 格，需要视线可达。 */
    public static boolean visualSees(EntityFB fb, FBState state, EntityPlayer player) {
        if (fb == null || fb.world == null || player == null || player.isDead) {
            return false;
        }
        Vec3d eye = new Vec3d(fb.posX, fb.posY + fb.getEyeHeight(), fb.posZ);
        Vec3d center = new Vec3d(player.posX, player.posY + player.height * 0.5D, player.posZ);
        Vec3d delta = center.subtract(eye);
        double dist = delta.lengthVector();
        if (dist < 1.0D || dist > visualRange(state)) {
            return false;
        }
        RayTraceResult hit = fb.world.rayTraceBlocks(eye, center, true, false, false);
        return hit == null;
    }

    /**
     * 雷达：不同状态使用不同覆盖：
     * SEARCH 全向 500（RWR 告警/触发警戒）、ALERT 前半球 180°、ATTACK 前 120°；
     * 只探测空中玩家；视线被方块/液体遮挡时不可见。
     */
    public static boolean radarSees(EntityFB fb, FBState state, Entity target) {
        if (fb == null || fb.world == null || target == null || target == fb || target.isDead) {
            return false;
        }
        if (target instanceof EntityLivingBase && !isAirTarget((EntityLivingBase) target)) {
            return false;
        }
        Vec3d forward = fb.getForwardDir();
        if (forward == null || forward.lengthVector() < 1.0E-4D) {
            return false;
        }
        forward = forward.normalize();
        Vec3d eye = new Vec3d(fb.posX, fb.posY + fb.getEyeHeight(), fb.posZ);
        Vec3d center = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);
        Vec3d delta = center.subtract(eye);
        double dist = delta.lengthVector();
        double maxRange = radarRange(state);
        if (dist < 1.0D || dist > maxRange) {
            return false;
        }
        if (forward.dotProduct(delta.scale(1.0D / dist)) < radarConeCos(state)) {
            return false;
        }
        RayTraceResult hit = fb.world.rayTraceBlocks(eye, center, true, false, false);
        return hit == null;
    }

    /** 玩家是否用火控锁定了该 FB（被动索敌，直接提供玩家位置）。 */
    public static boolean fireControlLockedBy(EntityPlayer player, EntityFB fb) {
        return player != null && fb != null && PlayerRadarProvider.isLockedOn(player, fb);
    }

    /** 独立扫描所有候选玩家：每一路传感器单独收集，互不覆盖。 */
    public static Scan scan(EntityFB fb, FBState state, List<EntityPlayer> players) {
        Scan scan = new Scan();
        if (fb == null || fb.world == null || players == null) {
            return scan;
        }
        for (EntityPlayer p : players) {
            if (p == null || p.isDead) {
                continue;
            }
            if (fireControlLockedBy(p, fb)) {
                scan.fireControl.add(p);
            }
            if (visualSees(fb, state, p)) {
                scan.visual.add(p);
            }
            if (radarSees(fb, state, p)) {
                if (state == FBState.SEARCH) {
                    scan.searchContacts.add(p);
                } else {
                    scan.radar.add(p);
                }
            }
        }
        return scan;
    }
}
