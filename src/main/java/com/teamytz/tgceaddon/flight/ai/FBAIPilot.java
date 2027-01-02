package com.teamytz.tgceaddon.flight.ai;

import com.teamytz.tgceaddon.entities.EntityFB;
import com.teamytz.tgceaddon.flight.FlightInput;
import com.teamytz.tgceaddon.flight.FlightMath;
import com.teamytz.tgceaddon.flight.FlightPhase;
import com.teamytz.tgceaddon.flight.FlightProfile;
import com.teamytz.tgceaddon.flight.FlightState;
import com.teamytz.tgceaddon.util.PlayerVelocityTracker;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.Vec3d;

/**
 * FB 战斗机 AI 飞行员（Phase A：只实现 PATROL 高空盘旋靶机）。
 *
 * <p>Phase A 只产出飞行指令（aimDir/throttle/gLimit），把飞行交给现有 FBW
 * {@code FlightController} + {@code FlightPhysics}；武器/雷达/狗斗状态机在后续 Phase 接入。
 * 这类不依赖客户端，由服务端 EntityFB 每 tick 调用。</p>
 */
public final class FBAIPilot {

    /** 盘旋半径（格） */
    public static final double ORBIT_RADIUS = 140.0D;
    /** 径向修正增益/上限：r 偏离 ORBIT_RADIUS 时把机头往圆内/圆外带 */
    private static final double RADIAL_GAIN = 2.5D;
    private static final double MAX_RADIAL_CORR = 0.9D;
    private static final double ALTITUDE_GAIN = 1.0D / 80.0D;
    private static final double MAX_VERTICAL_CMD = 0.8D;
    /** 盘旋目标高度相对出生点的抬升（格）及安全范围 */
    private static final double ORBIT_ALTITUDE_RAISE = 120.0D;
    private static final double MIN_ALTITUDE = 120.0D;
    private static final double MAX_ALTITUDE = 220.0D;
    private static final double PATROL_THROTTLE = 0.70D;
    /** FB 过载上限：12G（用户需求） */
    public static final double G_LIMIT = 12.0D;

    public enum Mode {
        PATROL,
        COMBAT,
        /** 1.14.8：知道玩家存在但未发现/未击杀 → 在 100 格高度盘旋索敌 */
        ALERT,
        /** 1.16.0：单环僵持后加力脱离 / 回头对头 */
        DISENGAGE
    }

    private Mode mode = Mode.PATROL;
    private boolean initialized = false;
    private double anchorX;
    private double anchorY;
    private double anchorZ;
    private double targetAltitude = 160.0D;
    private double orbitAngle = 0.0D;
    private double orbitDir = 1.0D;
    /** 过近/过冲后暂时脱离的 tick 数 */
    private int extendTicks = 0;

    public boolean isInitialized() {
        return initialized;
    }

    public Mode getMode() {
        return mode;
    }

    public double getAnchorX() {
        return anchorX;
    }

    public double getAnchorY() {
        return anchorY;
    }

    public double getAnchorZ() {
        return anchorZ;
    }

    public double getTargetAltitude() {
        return targetAltitude;
    }

    /**
     * 1.30.0：护航高空盘旋锚点 —— 让 FB 围绕指定水平位置（玩家）盘旋，
     * 玩家始终处于 FB 的探测雷达覆盖范围内，不会越绕越远跟丢。
     * 只改锚点/目标高度，不改变 PATROL 的其他飞行逻辑。
     */
    public void setEscortAnchor(double x, double z, double altitude) {
        this.initialized = true;
        this.anchorX = x;
        this.anchorY = altitude;
        this.anchorZ = z;
        // 1.30.3：护航高度可为“玩家10秒平均高度+100”，可能高于原 PATROL 上限 220，这里放宽到 120..400
        this.targetAltitude = FlightMath.clamp(altitude, MIN_ALTITUDE, 400.0D);
    }

    /** 首次服务端 tick 以当前位置建立盘旋锚点与目标高度。 */
    public void init(double x, double y, double z) {
        this.anchorX = x;
        this.anchorY = y;
        this.anchorZ = z;
        this.targetAltitude = FlightMath.clamp(y + ORBIT_ALTITUDE_RAISE, MIN_ALTITUDE, MAX_ALTITUDE);
        this.orbitAngle = 0.0D;
        this.orbitDir = 1.0D;
        this.initialized = true;
    }

    /**
     * 每 tick 生成飞行指令；只修改 state.throttle/aimDir/phase 与 input 的瞄准/过载字段，
     * 不直接调用 FlightController/FlightPhysics（由 Host 统一执行）。
     */
    public void tick(EntityFB fb, FlightState state, FlightInput input, FlightProfile profile, double dt,
                     EntityLivingBase target, boolean radarLocked, boolean alert,
                     boolean disengaging, Vec3d disengageAim) {
        if (!initialized) {
            init(fb.posX, fb.posY, fb.posZ);
        }
        if (disengaging) {
            // 1.16.0：脱离/回头阶段由 EntityFB 直接给出方向；加力由 FlightState.afterburner 控制
            mode = Mode.DISENGAGE;
            extendTicks = 0;
            input.manualPitch = 0.0D;
            input.manualRoll = 0.0D;
            input.throttleUp = false;
            input.throttleDown = false;
            input.gLimit = G_LIMIT;
            Vec3d aim = disengageAim;
            if (aim == null || aim.lengthVector() < 1.0E-4D) {
                aim = state.forward;
            }
            state.aimDir = aim.normalize();
            state.throttle = 1.0D;
            state.phase = FlightPhase.CUSTOM_POWERED;
            return;
        }
        if (target != null && !target.isDead) {
            mode = Mode.COMBAT;
            tickCombat(fb, state, input, profile, target, radarLocked, dt);
            return;
        }
        if (alert) {
            if (mode != Mode.ALERT) {
                // 1.14.8：警戒状态 —— 锚定当前位置，在 100 格高度盘旋索敌
                mode = Mode.ALERT;
                extendTicks = 0;
                anchorX = fb.posX;
                anchorY = fb.posY;
                anchorZ = fb.posZ;
                targetAltitude = 100.0D;
            }
        } else if (mode != Mode.PATROL) {
            // 1.14.6：从空战脱战/丢失目标后，把盘旋锚点重置到当前位置，
            // 保持原地盘旋，而不是一路飞回出生点/原巡逻圆。
            mode = Mode.PATROL;
            extendTicks = 0;
            anchorX = fb.posX;
            anchorY = fb.posY;
            anchorZ = fb.posZ;
            // 1.15.0：SEARCH（索敌）状态需要高空盘旋
            targetAltitude = Math.max(160.0D,
                    FlightMath.clamp(fb.posY, MIN_ALTITUDE, MAX_ALTITUDE));
        }
        // 1.13.2：径向+高度保持的盘旋律（比追航点收敛更快，不会绕到很大的圈）。
        // 径向偏差 → 朝圆内/圆外修正；高度偏差 → 抬头/低头修正；切向始终绕圈。
        double dx = fb.posX - anchorX;
        double dz = fb.posZ - anchorZ;
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r > 1.0D) {
            orbitAngle = Math.atan2(dz, dx);
        } else {
            // 靠近圆心：用当前机头水平方向充当径向，避免 atan2(0,0) 跳变
            orbitAngle = Math.atan2(state.forward.z, state.forward.x);
        }
        Vec3d radial = new Vec3d(Math.cos(orbitAngle), 0.0D, Math.sin(orbitAngle));
        // 逆时针（x→z 角增大）切向；orbitDir 为 ±1
        Vec3d tangent = new Vec3d(-radial.z * orbitDir, 0.0D, radial.x * orbitDir);
        double radialCorr = FlightMath.clamp(
                (ORBIT_RADIUS - r) / ORBIT_RADIUS * RADIAL_GAIN, -MAX_RADIAL_CORR, MAX_RADIAL_CORR);
        double vertical = FlightMath.clamp(
                (targetAltitude - fb.posY) * ALTITUDE_GAIN, -MAX_VERTICAL_CMD, MAX_VERTICAL_CMD);
        Vec3d aim = new Vec3d(
                tangent.x + radial.x * radialCorr,
                vertical,
                tangent.z + radial.z * radialCorr);
        if (aim.lengthVector() < 1.0E-4D) {
            aim = state.forward;
        }
        aim = aim.normalize();
        // 低空保护：出生在低处时先强制抬升，别让靶机直接钻进地形
        if (fb.posY < 75.0D) {
            aim = aim.addVector(0.0D, 1.0D, 0.0D).normalize();
        }

        input.manualPitch = 0.0D;
        input.manualRoll = 0.0D;
        input.throttleUp = false;
        input.throttleDown = false;
        input.gLimit = G_LIMIT;
        state.aimDir = aim;
        state.phase = FlightPhase.CUSTOM_POWERED;

        double throttle = PATROL_THROTTLE;
        if (fb.posY < targetAltitude - 40.0D) {
            throttle = 0.85D;
        }
        if (fb.posY < 75.0D) {
            throttle = 1.0D;
        }
        state.throttle = FlightMath.clamp(throttle, 0.0D, 1.0D);
    }

    /**
     * 1.14.0：空战尾追飞行。
     * - 不在目标后半球时，瞄准目标后方 trailPoint（尝试切入尾追位置）；
     * - 已在后半球时，瞄准目标前置点，让目标保持在机头前方以进入 45° 发射锥；
     * - 过近时先直线脱离（extendTicks）。
     */
    private void tickCombat(EntityFB fb, FlightState state, FlightInput input, FlightProfile profile,
                            EntityLivingBase target, boolean radarLocked, double dt) {
        Vec3d bossPos = new Vec3d(fb.posX, fb.posY, fb.posZ);
        Vec3d targetPos = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);
        Vec3d targetVel;
        if (target instanceof EntityPlayer) {
            targetVel = PlayerVelocityTracker.getVelocity((EntityPlayer) target);
        } else {
            targetVel = new Vec3d(target.motionX, target.motionY, target.motionZ);
        }
        Vec3d toTarget = targetPos.subtract(bossPos);
        double dist = toTarget.lengthVector();
        Vec3d targetDir;
        if (targetVel.lengthVector() > 0.2D) {
            targetDir = targetVel.normalize();
        } else {
            targetDir = target.getLookVec();
            if (targetDir.lengthVector() < 1.0E-4D) {
                targetDir = new Vec3d(0.0D, 0.0D, 1.0D);
            }
            targetDir = targetDir.normalize();
        }
        // 1.14.2：攻击逻辑以“尽可能把机头指向玩家”为优先：始终朝目标前置点做追逐，
        // 不再刻意切到目标后半球，也不再为了抢尾追位置而把机头转离玩家。
        // 迎头对冲（对头）时同样直接指向目标并开火。
        double speed = Math.max(20.0D, state.velocity.lengthVector());
        double leadTicks = FlightMath.clamp(dist / speed * 20.0D, 0.0D, 20.0D);
        Vec3d leadPoint = targetPos.add(targetVel.scale(leadTicks));
        Vec3d aim = leadPoint.subtract(bossPos);
        double throttle = 0.85D;
        if (aim.lengthVector() < 1.0E-4D) {
            aim = state.forward;
        }
        aim = aim.normalize();
        if (fb.posY < 90.0D) {
            aim = aim.addVector(0.0D, 0.8D, 0.0D).normalize();
        }
        if (fb.posY < 75.0D) {
            throttle = 1.0D;
        }

        input.manualPitch = 0.0D;
        input.manualRoll = 0.0D;
        input.throttleUp = false;
        input.throttleDown = false;
        input.gLimit = G_LIMIT;
        state.aimDir = aim;
        state.phase = FlightPhase.CUSTOM_POWERED;
        state.throttle = FlightMath.clamp(throttle, 0.0D, 1.0D);
    }

    public void writeToNBT(NBTTagCompound compound) {
        compound.setBoolean("FBAnchorInit", initialized);
        compound.setDouble("FBAnchorX", anchorX);
        compound.setDouble("FBAnchorY", anchorY);
        compound.setDouble("FBAnchorZ", anchorZ);
        compound.setDouble("FBTargetAltitude", targetAltitude);
        compound.setDouble("FBOrbitAngle", orbitAngle);
        compound.setDouble("FBOrbitDir", orbitDir);
        compound.setInteger("FBAIMode", mode.ordinal());
        compound.setInteger("FBExtendTicks", extendTicks);
    }

    public void readFromNBT(NBTTagCompound compound) {
        if (!compound.hasKey("FBAnchorInit")) {
            return;
        }
        initialized = compound.getBoolean("FBAnchorInit");
        anchorX = compound.getDouble("FBAnchorX");
        anchorY = compound.getDouble("FBAnchorY");
        anchorZ = compound.getDouble("FBAnchorZ");
        targetAltitude = compound.getDouble("FBTargetAltitude");
        orbitAngle = compound.getDouble("FBOrbitAngle");
        orbitDir = compound.getDouble("FBOrbitDir");
        int ord = compound.getInteger("FBAIMode");
        Mode[] modes = Mode.values();
        mode = ord >= 0 && ord < modes.length ? modes[ord] : Mode.PATROL;
        extendTicks = compound.getInteger("FBExtendTicks");
    }
}
