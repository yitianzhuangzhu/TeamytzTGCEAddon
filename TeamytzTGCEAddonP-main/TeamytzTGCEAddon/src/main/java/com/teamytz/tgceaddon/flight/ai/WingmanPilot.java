package com.teamytz.tgceaddon.flight.ai;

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
 * 1.29.0：FB 无人僚机 AI 飞行员。
 *
 * <p>与玩家的狗斗方式一致：始终把机头指向目标前置点做追逐/提前量转弯（不设脱离、不设单环僵持判定），
 * 没有目标时在自身锚点高空盘旋。只产出 FlightInput / FlightState.aimDir，物理由
 * {@code FlightController} + {@code FlightPhysics} 负责。</p>
 */
public final class WingmanPilot {

    /** 无目标时盘旋半径（格）与目标高度范围 */
    public static final double ORBIT_RADIUS = 70.0D;
    private static final double RADIAL_GAIN = 2.5D;
    private static final double MAX_RADIAL_CORR = 0.9D;
    private static final double ALTITUDE_GAIN = 1.0D / 80.0D;
    private static final double MAX_VERTICAL_CMD = 0.8D;
    private static final double MIN_ALTITUDE = 120.0D;
    private static final double MAX_ALTITUDE = 220.0D;
    private static final double PATROL_THROTTLE = 0.72D;
    /** 僚机过载上限（略低于 FB 的 12G，但足够做激烈格斗） */
    public static final double G_LIMIT = 10.0D;

    public enum Mode {
        PATROL,
        /** 和玩家格斗：持续追瞄目标，不脱离 */
        DOGFIGHT
    }

    private Mode mode = Mode.PATROL;
    private boolean initialized = false;
    private double anchorX;
    private double anchorY;
    private double anchorZ;
    private double targetAltitude = 160.0D;
    private double orbitAngle = 0.0D;
    private double orbitDir = 1.0D;

    public boolean isInitialized() {
        return initialized;
    }

    public Mode getMode() {
        return mode;
    }

    public double getTargetAltitude() {
        return targetAltitude;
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

    /** 首次服务端 tick：以当前位置建立盘旋锚点与目标高度。 */
    public void init(double x, double y, double z) {
        this.anchorX = x;
        this.anchorY = y;
        this.anchorZ = z;
        this.targetAltitude = FlightMath.clamp(Math.max(y, MIN_ALTITUDE), MIN_ALTITUDE, MAX_ALTITUDE);
        this.orbitAngle = 0.0D;
        this.orbitDir = 1.0D;
        this.initialized = true;
    }

    /**
     * 每 tick 生成飞行指令。
     *
     * @param target 当前格斗目标（玩家）；null 表示没有目标 → 盘旋
     */
    public void tick(EntityLivingBase self, FlightState state, FlightInput input, FlightProfile profile,
                     double dt, EntityLivingBase target) {
        if (!initialized) {
            init(self.posX, self.posY, self.posZ);
        }
        if (target != null && !target.isDead && target.getHealth() > 0.0F) {
            mode = Mode.DOGFIGHT;
            tickDogfight(self, state, input, target);
            return;
        }
        if (mode != Mode.PATROL) {
            // 目标消失：在当前位置就近盘旋，别一路飞回出生点
            mode = Mode.PATROL;
            anchorX = self.posX;
            anchorY = self.posY;
            anchorZ = self.posZ;
            targetAltitude = FlightMath.clamp(Math.max(self.posY, MIN_ALTITUDE), MIN_ALTITUDE, MAX_ALTITUDE);
        }
        tickOrbit(self, state, input);
    }

    /** 与玩家格斗：持续前置量追逐（lead pursuit），始终尝试把机头压到目标上。 */
    private void tickDogfight(EntityLivingBase self, FlightState state, FlightInput input, EntityLivingBase target) {
        Vec3d selfPos = new Vec3d(self.posX, self.posY, self.posZ);
        Vec3d targetPos = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);
        Vec3d targetVel;
        if (target instanceof EntityPlayer) {
            targetVel = PlayerVelocityTracker.getVelocity((EntityPlayer) target);
        } else {
            targetVel = new Vec3d(target.motionX, target.motionY, target.motionZ);
        }
        double dist = targetPos.distanceTo(selfPos);
        double speed = Math.max(20.0D, state.velocity.lengthVector());
        // 玩家速度是格/tick，机枪/激光是即时光束：提前量取追逐收敛所需的小值（0~10 tick）
        double leadTicks = FlightMath.clamp(dist / speed * 20.0D, 0.0D, 10.0D);
        Vec3d leadPoint = targetPos.add(targetVel.scale(leadTicks));
        Vec3d aim = leadPoint.subtract(selfPos);
        if (aim.lengthVector() < 1.0E-4D) {
            aim = state.forward;
        }
        aim = aim.normalize();
        if (self.posY < 95.0D) {
            aim = aim.addVector(0.0D, 0.9D, 0.0D).normalize();
        }
        double throttle = (self.posY < 95.0D || dist > 160.0D) ? 1.0D : 0.92D;
        input.manualPitch = 0.0D;
        input.manualRoll = 0.0D;
        input.throttleUp = false;
        input.throttleDown = false;
        input.gLimit = G_LIMIT;
        state.aimDir = aim;
        state.phase = FlightPhase.CUSTOM_POWERED;
        state.throttle = FlightMath.clamp(throttle, 0.0D, 1.0D);
    }

    /** 无目标时的高空盘旋（与 FB PATROL 同款径向+高度保持盘旋律，半径更小）。 */
    private void tickOrbit(EntityLivingBase self, FlightState state, FlightInput input) {
        double dx = self.posX - anchorX;
        double dz = self.posZ - anchorZ;
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r > 1.0D) {
            orbitAngle = Math.atan2(dz, dx);
        } else {
            orbitAngle = Math.atan2(state.forward.z, state.forward.x);
        }
        Vec3d radial = new Vec3d(Math.cos(orbitAngle), 0.0D, Math.sin(orbitAngle));
        Vec3d tangent = new Vec3d(-radial.z * orbitDir, 0.0D, radial.x * orbitDir);
        double radialCorr = FlightMath.clamp(
                (ORBIT_RADIUS - r) / ORBIT_RADIUS * RADIAL_GAIN, -MAX_RADIAL_CORR, MAX_RADIAL_CORR);
        double vertical = FlightMath.clamp(
                (targetAltitude - self.posY) * ALTITUDE_GAIN, -MAX_VERTICAL_CMD, MAX_VERTICAL_CMD);
        Vec3d aim = new Vec3d(
                tangent.x + radial.x * radialCorr,
                vertical,
                tangent.z + radial.z * radialCorr);
        if (aim.lengthVector() < 1.0E-4D) {
            aim = state.forward;
        }
        aim = aim.normalize();
        if (self.posY < 85.0D) {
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
        if (self.posY < targetAltitude - 40.0D) {
            throttle = 0.85D;
        }
        if (self.posY < 85.0D) {
            throttle = 1.0D;
        }
        state.throttle = FlightMath.clamp(throttle, 0.0D, 1.0D);
    }

    public void writeToNBT(NBTTagCompound compound) {
        compound.setBoolean("WMAnchorInit", initialized);
        compound.setDouble("WMAnchorX", anchorX);
        compound.setDouble("WMAnchorY", anchorY);
        compound.setDouble("WMAnchorZ", anchorZ);
        compound.setDouble("WMTargetAltitude", targetAltitude);
        compound.setDouble("WMOrbitAngle", orbitAngle);
        compound.setDouble("WMOrbitDir", orbitDir);
        compound.setInteger("WMAIMode", mode.ordinal());
    }

    public void readFromNBT(NBTTagCompound compound) {
        if (!compound.hasKey("WMAnchorInit")) {
            return;
        }
        initialized = compound.getBoolean("WMAnchorInit");
        anchorX = compound.getDouble("WMAnchorX");
        anchorY = compound.getDouble("WMAnchorY");
        anchorZ = compound.getDouble("WMAnchorZ");
        targetAltitude = compound.getDouble("WMTargetAltitude");
        orbitAngle = compound.getDouble("WMOrbitAngle");
        orbitDir = compound.getDouble("WMOrbitDir");
        int ord = compound.getInteger("WMAIMode");
        Mode[] modes = Mode.values();
        mode = ord >= 0 && ord < modes.length ? modes[ord] : Mode.PATROL;
    }
}
