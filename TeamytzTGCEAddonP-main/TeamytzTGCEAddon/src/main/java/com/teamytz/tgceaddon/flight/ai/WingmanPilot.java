package com.teamytz.tgceaddon.flight.ai;

import com.teamytz.tgceaddon.entities.EntityFB;
import com.teamytz.tgceaddon.entities.EntityWingman;
import com.teamytz.tgceaddon.flight.FlightInput;
import com.teamytz.tgceaddon.flight.FlightMath;
import com.teamytz.tgceaddon.flight.FlightPhase;
import com.teamytz.tgceaddon.flight.FlightProfile;
import com.teamytz.tgceaddon.flight.FlightState;
import com.teamytz.tgceaddon.util.PlayerVelocityTracker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.Vec3d;

/**
 * 1.30.2：FB 无人僚机 AI 飞行员（多方向包抄 / 轮流攻击 / 互相避撞）。
 *
 * <h3>设计目标</h3>
 * 三架僚机不再像编队一样排成一列追在玩家后面，而是：
 * <ul>
 *   <li><b>各自占据不同的环绕层</b>：每架僚机按 variant（1..3）配置不同的环绕半径
 *       （46/62/76 格）、环绕方向（顺/逆时针）、相对玩家的高度层（+8/+2/+18 格）与速度，
 *       平时在玩家四周不同方位、不同高度盘旋施压（从四面八方过来）；</li>
 *   <li><b>轮流进入攻击航路</b>：各自有不同的首次攻击延迟（20/70/120 tick）与攻击后冷却
 *       （90~160 tick 随机），一次只让 1~2 架进入攻击航路，其余继续在外圈盘旋，玩家可以逐个击破；</li>
 *   <li><b>攻击航路</b>：冷却结束且进入距离后，切换为直接对目标前置点做追逐（与原格斗一致），
 *       机头指向玩家时由 {@link EntityWingman} 发射三道散射激光；航路持续约 2.3~3 秒后脱离，
 *       回到自己的环绕层重新盘旋，再从另一个方向发起下一轮；</li>
 *   <li><b>避免互撞</b>：每 tick 对所有僚机/母机 FB 做分离计算——
 *       近距离斥力（30 格内随距离增强）+ 速度线性外推 25 tick 的最接近点预判（最近距离 &lt; 14 格时提前横向/纵向让开）；
 *       分离向量叠加到最终 aimDir 上，因此盘旋与攻击航路中都会主动避让，不会撞成一团。</li>
 * </ul>
 * 不设脱离/僵持判定（三架协同缠斗）。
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

    // ===== 1.30.2：多方向包抄参数 =====
    /** 每架僚机环绕玩家时的半径（格） */
    private static final double[] RING_RADIUS = {46.0D, 62.0D, 76.0D};
    /** 环绕方向：+1 逆时针(x→z 角增大)，-1 顺时针 */
    private static final double[] RING_DIR = {1.0D, -1.0D, 1.0D};
    /** 相对玩家身体中心的高度层偏移（格） */
    private static final double[] RING_HEIGHT = {10.0D, 2.0D, 18.0D};
    /** 首次进入攻击航路前的盘旋延迟（tick）：错开三架的攻击波次（1.30.3：缩短以增强战斗意愿） */
    private static final int[] FIRST_ATTACK_DELAY = {0, 20, 45};
    /** 一次攻击航路持续时间（tick）（1.30.3：加长，留出更多瞄准/开火窗口） */
    private static final int[] ATTACK_RUN_TICKS = {70, 80, 86};
    /** 攻击航路结束后的盘旋冷却基准（tick），另加 0~24 随机（1.30.3：90/120/145 → 35/48/60，攻击更频繁） */
    private static final int[] ATTACK_COOLDOWN_BASE = {35, 48, 60};
    /** 距离小于此值才允许开始攻击航路（1.30.3：120 → 150，从环绕层更早切入） */
    private static final double ATTACK_START_RANGE = 150.0D;
    /** 距目标非常近时（格）提前结束攻击航路，避免直接穿过玩家模型 */
    private static final double ATTACK_BREAK_RANGE = 7.0D;
    /** 盘旋层转向增益：径向纠偏（偏离自己的环绕半径时往内/往外拉） */
    private static final double RING_RADIAL_GAIN = 2.0D;
    private static final double RING_MAX_RADIAL = 0.75D;
    private static final double RING_VERTICAL_GAIN = 1.0D / 45.0D;

    // ===== 避撞参数 =====
    /** 近距斥力半径（格） */
    private static final double SEP_REPEL_RADIUS = 30.0D;
    /** 预判避让开启距离（格） */
    private static final double SEP_LOOKAHEAD_RANGE = 95.0D;
    /** 线性外推的最长预判时间（tick） */
    private static final double SEP_LOOKAHEAD_TICKS = 25.0D;
    /** 预判最接近距离小于此值（格）时让开 */
    private static final double SEP_AVOID_DIST = 15.0D;
    /** 与 FB 母机保持更大间距 */
    private static final double SEP_FB_RADIUS = 36.0D;

    public enum Mode {
        PATROL,
        /** 和玩家格斗（多方向包抄 + 轮流攻击） */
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

    // 1.30.2：variant 槽位与攻击航路状态
    private int slotVariant = 0;
    private double ringRadius = 60.0D;
    private double ringDir = 1.0D;
    private double ringHeight = 8.0D;
    private int attackRunTicks = 50;
    private int attackCooldownBase = 110;
    private int attackCooldown = 0;
    private boolean attacking = false;
    private int attackTicks = 0;
    /** 随机相位（避免同 variant 的多只僚机完全同步） */
    private double phaseJitter = 0.0D;

    public boolean isInitialized() {
        return initialized;
    }

    public Mode getMode() {
        return mode;
    }

    public boolean isOnAttackRun() {
        return attacking;
    }

    public int getAttackCooldown() {
        return attackCooldown;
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
     * 1.30.2：按僚机 variant（1..3）配置各自的包抄层与攻击节奏；同 variant 多只时加随机抖动。
     * 只在 variant 改变（或首次调用）时初始化一次。
     */
    public void configureSlot(int variant, java.util.Random rand) {
        int v = Math.max(1, Math.min(3, variant));
        if (slotVariant == v) {
            return;
        }
        slotVariant = v;
        int idx = v - 1;
        ringRadius = RING_RADIUS[idx];
        ringDir = RING_DIR[idx];
        ringHeight = RING_HEIGHT[idx];
        attackRunTicks = ATTACK_RUN_TICKS[idx];
        attackCooldownBase = ATTACK_COOLDOWN_BASE[idx];
        attackCooldown = FIRST_ATTACK_DELAY[idx];
        attacking = false;
        attackTicks = 0;
        double r = rand == null ? 0.5D : rand.nextDouble();
        phaseJitter = (r - 0.5D) * 1.2D; // 半径 ±0.6 格、高度/节奏略有差异
        ringRadius += (r - 0.5D) * 8.0D;
        attackCooldown += rand == null ? 0 : rand.nextInt(15);
        if (rand != null && rand.nextBoolean()) {
            attackCooldown += 10;
        }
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
        // 目标消失：清掉攻击航路状态，改为无目标盘旋
        attacking = false;
        attackTicks = 0;
        if (mode != Mode.PATROL) {
            mode = Mode.PATROL;
            anchorX = self.posX;
            anchorY = self.posY;
            anchorZ = self.posZ;
            targetAltitude = FlightMath.clamp(Math.max(self.posY, MIN_ALTITUDE), MIN_ALTITUDE, MAX_ALTITUDE);
        }
        tickOrbit(self, state, input);
    }

    /**
     * 1.30.2：格斗 = 各自环绕玩家的不同层（半径/方向/高度不同）→ 冷却结束进入攻击航路（直瞄前置点）→
     * 航路结束回环绕层，错峰轮流攻击；全程叠加僚机/母机避撞分离向量。
     */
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

        if (attackCooldown > 0) {
            attackCooldown--;
        }

        Vec3d aim;
        double throttle;
        if (attacking) {
            attackTicks++;
            // 攻击航路：直接追逐目标前置点（与原来格斗一致），让机头压到玩家身上发射激光
            double speed = Math.max(20.0D, state.velocity.lengthVector());
            double leadTicks = FlightMath.clamp(dist / speed * 20.0D, 0.0D, 10.0D);
            Vec3d leadPoint = targetPos.add(targetVel.scale(leadTicks));
            aim = leadPoint.subtract(selfPos);
            if (aim.lengthVector() < 1.0E-4D) {
                aim = state.forward;
            }
            aim = aim.normalize();
            throttle = 1.0D;
            // 航路结束：到达航路时长 / 距目标过近（避免穿过模型）/ 已冲过目标
            // “冲过”：距离很近且自身速度方向已经背离目标（目标落到机尾方向）
            boolean passed = false;
            if (dist < 22.0D && dist > 1.0E-3D && state.velocity != null && state.velocity.lengthVector() > 1.0D) {
                passed = state.velocity.normalize().dotProduct(targetPos.subtract(selfPos).scale(1.0D / dist)) < -0.1D;
            }
            if (attackTicks >= attackRunTicks || dist < ATTACK_BREAK_RANGE || passed) {
                attacking = false;
                attackTicks = 0;
                int rnd = self.getRNG() == null ? 0 : self.getRNG().nextInt(25);
                attackCooldown = attackCooldownBase + rnd;
            }
        } else {
            // 环绕玩家（多方向包抄层）：到冷却结束且进入可攻击距离 → 转攻击航路
            if (attackCooldown <= 0 && dist <= ATTACK_START_RANGE) {
                attacking = true;
                attackTicks = 0;
            }
            aim = ringAim(self, state, targetPos);
            throttle = 0.86D;
            if (dist > 160.0D) {
                // 1.30.3：远距离时同时朝玩家方向靠拢，尽快进入攻击距离，而不是一直绕大圈
                Vec3d toTarget = targetPos.subtract(selfPos);
                if (toTarget.lengthVector() > 1.0E-4D) {
                    aim = aim.add(toTarget.normalize().scale(1.2D)).normalize();
                }
                throttle = 1.0D;
            }
        }

        // 低空保护 + 驾驶杆输入
        if (self.posY < 95.0D) {
            aim = aim.addVector(0.0D, 0.9D, 0.0D).normalize();
            throttle = 1.0D;
        }
        // 1.30.2：僚机/母机避撞分离向量
        Vec3d sep = separation(self, state);
        if (sep != null && sep.lengthVector() > 1.0E-4D) {
            // 1.30.3：攻击航路中降低避让权重（仍避免相撞），保证机头压向目标的开火窗口
            aim = aim.add(sep.scale(attacking ? 0.55D : 1.0D));
            if (aim.lengthVector() < 1.0E-4D) {
                aim = state.forward;
            }
            aim = aim.normalize();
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

    /**
     * 环绕玩家某层的切向 + 径向纠偏 + 高度纠偏（每架僚机半径/方向/高度层不同），
     * 让三架僚机从不同方位与高度围着玩家转，而不是排成一列尾追。
     */
    private Vec3d ringAim(EntityLivingBase self, FlightState state, Vec3d targetPos) {
        double dx = self.posX - targetPos.x;
        double dz = self.posZ - targetPos.z;
        double r = Math.sqrt(dx * dx + dz * dz);
        double angle;
        if (r > 1.0D) {
            angle = Math.atan2(dz, dx);
        } else {
            angle = Math.atan2(state.forward.z, state.forward.x);
        }
        Vec3d radial = new Vec3d(Math.cos(angle), 0.0D, Math.sin(angle));
        // 切向（绕目标旋转）：ringDir=+1 逆时针；因为 dx=self-target，围绕目标同向旋转的切向为 (-radial.z, 0, radial.x)*ringDir
        Vec3d tangent = new Vec3d(-radial.z * ringDir, 0.0D, radial.x * ringDir);
        double radialCorr = FlightMath.clamp(
                (ringRadius - r) / ringRadius * RING_RADIAL_GAIN, -RING_MAX_RADIAL, RING_MAX_RADIAL);
        double desiredY = targetPos.y + ringHeight;
        double vertical = FlightMath.clamp((desiredY - self.posY) * RING_VERTICAL_GAIN, -0.75D, 0.75D);
        Vec3d aim = new Vec3d(
                tangent.x + radial.x * radialCorr,
                vertical,
                tangent.z + radial.z * radialCorr);
        if (aim.lengthVector() < 1.0E-4D) {
            aim = state.forward;
        }
        return aim.normalize();
    }

    /**
     * 1.30.2：僚机之间 / 僚机与母机 FB 的避撞分离向量。
     * 两个分量为：
     * 1) 近距斥力：距离 &lt; 30 格（对 FB 36 格）时沿远离方向推开，越近越强，并附带按槽位区分的上下让开；
     * 2) 航迹预判：对 95 格内的僚机/FB，用当前速度线性外推未来 25 tick 的最接近点，
     *    若最接近距离 &lt; 15 格则提前朝远离最接近点的方向让开（横向为主 + 少量纵向）。
     * 返回的向量直接叠加到 aimDir 上（长度约 0~1.6），由 FlightController 转成加力/转弯。
     */
    private Vec3d separation(EntityLivingBase self, FlightState state) {
        if (self.world == null) {
            return null;
        }
        Vec3d selfPos = new Vec3d(self.posX, self.posY, self.posZ);
        Vec3d selfVel = state.velocity == null ? Vec3d.ZERO : state.velocity.scale(1.0D / 20.0D); // 格/tick
        Vec3d sep = new Vec3d(0.0D, 0.0D, 0.0D);
        double sideSign = (slotVariant == 2) ? -1.0D : 1.0D;
        for (Entity e : new java.util.ArrayList<Entity>(self.world.loadedEntityList)) {
            if (e == null || e == self || e.isDead) {
                continue;
            }
            boolean isFB = e instanceof EntityFB;
            if (!isFB && !(e instanceof EntityWingman)) {
                continue;
            }
            Vec3d otherPos = new Vec3d(e.posX, e.posY, e.posZ);
            Vec3d delta = selfPos.subtract(otherPos);
            double d = delta.lengthVector();
            if (d < 1.0E-3D) {
                // 完全重叠：按槽位强行分开
                sep = sep.add(new Vec3d(sideSign * 0.8D, 0.4D, 0.0D));
                continue;
            }
            double repelRadius = isFB ? SEP_FB_RADIUS : SEP_REPEL_RADIUS;
            // 1) 近距斥力
            if (d < repelRadius) {
                double strength = (repelRadius - d) / repelRadius;
                sep = sep.add(delta.scale((1.0D / d) * strength * 1.5D));
                // 水平接近时按槽位增加垂直让开（1号/3号向上，2号向下）
                if (Math.abs(delta.y) < 8.0D) {
                    sep = sep.add(new Vec3d(0.0D, (slotVariant == 2 ? -0.35D : 0.45D) * strength, 0.0D));
                }
            }
            // 2) 线性外推最接近点预判
            if (d < SEP_LOOKAHEAD_RANGE) {
                Vec3d otherVel = new Vec3d(e.motionX, e.motionY, e.motionZ); // 格/tick
                Vec3d relVel = selfVel.subtract(otherVel);
                double vv = relVel.lengthSquared();
                if (vv > 1.0E-5D) {
                    double t = (-(delta.x * relVel.x + delta.y * relVel.y + delta.z * relVel.z)) / vv;
                    if (t < 0.0D) {
                        t = 0.0D;
                    } else if (t > SEP_LOOKAHEAD_TICKS) {
                        t = SEP_LOOKAHEAD_TICKS;
                    }
                    Vec3d closest = delta.add(relVel.scale(t));
                    double cd = closest.lengthVector();
                    if (cd < SEP_AVOID_DIST) {
                        double strength = (SEP_AVOID_DIST - cd) / SEP_AVOID_DIST;
                        // 越早发现权重越高（t 小说明即将相撞）；最接近点向量指向远离对方的方向
                        double urgency = 1.0D - (t / (SEP_LOOKAHEAD_TICKS * 1.6D));
                        if (urgency < 0.35D) {
                            urgency = 0.35D;
                        }
                        Vec3d avoid = cd > 1.0E-3D ? closest.scale(1.0D / cd) : delta.normalize();
                        // 横向为主：压低垂直分量，额外加按槽位的水平侧偏避免对头镜像机动相撞
                        Vec3d lateral = new Vec3d(avoid.x, avoid.y * 0.45D, avoid.z);
                        if (lateral.lengthVector() > 1.0E-3D) {
                            lateral = lateral.normalize();
                        }
                        lateral = lateral.add(new Vec3d(0.0D, 0.25D * sideSign * urgency, 0.0D));
                        sep = sep.add(lateral.scale(strength * urgency * 1.3D));
                    }
                }
            }
        }
        return sep;
    }

    /** 无目标时的高空盘旋（与 FB PATROL 同款径向+高度保持盘旋律，半径更小）；同样叠加避撞分离。 */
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
        Vec3d sep = separation(self, state);
        if (sep != null && sep.lengthVector() > 1.0E-4D) {
            aim = aim.add(sep).normalize();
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
        compound.setInteger("WMSlotVariant", slotVariant);
        compound.setInteger("WMAttackCooldown", attackCooldown);
        compound.setBoolean("WMAttacking", attacking);
        compound.setInteger("WMAttackTicks", attackTicks);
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
        if (compound.hasKey("WMSlotVariant")) {
            slotVariant = compound.getInteger("WMSlotVariant");
            int idx = Math.max(0, Math.min(2, slotVariant - 1));
            ringRadius = RING_RADIUS[idx];
            ringDir = RING_DIR[idx];
            ringHeight = RING_HEIGHT[idx];
            attackRunTicks = ATTACK_RUN_TICKS[idx];
            attackCooldownBase = ATTACK_COOLDOWN_BASE[idx];
            attackCooldown = compound.getInteger("WMAttackCooldown");
            attacking = compound.getBoolean("WMAttacking");
            attackTicks = compound.getInteger("WMAttackTicks");
        }
    }
}
