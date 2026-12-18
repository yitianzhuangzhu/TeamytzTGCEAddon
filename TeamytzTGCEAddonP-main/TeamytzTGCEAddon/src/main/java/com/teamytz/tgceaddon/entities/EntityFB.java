package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.flight.FlightController;
import com.teamytz.tgceaddon.flight.FlightInput;
import com.teamytz.tgceaddon.flight.FlightMath;
import com.teamytz.tgceaddon.flight.FlightPhase;
import com.teamytz.tgceaddon.flight.FlightPhysics;
import com.teamytz.tgceaddon.flight.FlightProfile;
import com.teamytz.tgceaddon.flight.FlightState;
import com.teamytz.tgceaddon.flight.ai.FBAIPilot;
import com.teamytz.tgceaddon.entities.projectiles.A2ARadarMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.AirToAirMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.FBCannonBulletProjectile;
import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.radar.PlayerRadarProvider;
import com.teamytz.tgceaddon.util.AirborneTargetUtil;
import com.teamytz.tgceaddon.util.PlayerVelocityTracker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.EnumHandSide;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;
import techguns.entities.projectiles.EnumBulletFirePos;

import java.util.ArrayList;
import java.util.Collections;

/**
 * FB 战斗机 Boss（Phase A：飞行靶机 / 飞行 AI 验证）。
 *
 * <p>本阶段只做：GeckoLib 模型渲染 + 服务端权威飞行（复用 FlightController/FlightPhysics）
 * + PATROL 高空盘旋 + 12G 过载上限 + 可被玩家攻击的靶机。不做雷达/武器/自动热诱弹
 * （后续 Phase 接入）。</p>
 *
 * <p>服务端每 tick 把 FlightState 的物理结果写回实体位置/朝向；客户端不跑第二套物理，
 * 只接收实体同步与 DATA_VISUAL_SPEED/THROTTLE 用于机翼/尾焰显示。</p>
 */
public class EntityFB extends EntityLivingBase implements IAnimatable {

    /** 初始飞行参数（docs/14 §5；用户要求参数暂不改，后续完整方案再调） */
    public static final FlightProfile PROFILE = FlightProfile.PLAYER_FB1;
    /** 靶机血量（后续 Boss 血量方案再定） */
    public static final float MAX_HEALTH = 300.0F;
    /** 初始速度（m/s） */
    private static final double INITIAL_SPEED = 60.0D;

    private static final DataParameter<Float> DATA_VISUAL_SPEED = EntityDataManager.createKey(
            EntityFB.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> DATA_VISUAL_THROTTLE = EntityDataManager.createKey(
            EntityFB.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> DATA_VISUAL_BANK = EntityDataManager.createKey(
            EntityFB.class, DataSerializers.FLOAT);

    private final AnimationFactory factory = new AnimationFactory(this);
    private final FlightState flightState = new FlightState();
    private final FlightInput flightInput = new FlightInput();
    private final FBAIPilot pilot = new FBAIPilot();
    private boolean flightInitialized = false;
    /** 上一次打印调试日志的 tick */
    private long lastDebugTick = -100L;
    /** 1.13.3：地面高度查询节流（原每 tick 调 getTopSolidOrLiquidBlock，可能触发同步区块加载/拖慢服务端） */
    private long lastGroundCheckTick = -100L;
    private int cachedGroundY = 0;
    /** 1.14.7：地形前瞻/最低安全高度（海平面 63，最低 90 防入海；山脉用前视采样爬升） */
    private static final double MIN_SAFE_ALTITUDE = 90.0D;
    private static final double TERRAIN_CLEARANCE = 24.0D;
    private long lastTerrainCheckTick = -100L;
    private double terrainSafeY = MIN_SAFE_ALTITUDE;

    // ==================== 1.14.0：FB 空战雷达/导弹 ====================
    /** FB 机载雷达：120° 锥体（半角 60°）/ 500 格（用户 spec） */
    public static final double RADAR_RANGE = 500.0D;
    /** 1.14.3：视觉索敌半径（格） */
    private static final double VISUAL_RANGE = 120.0D;
    /** 1.14.8：警戒状态视觉范围 180 格（知道玩家存在但尚未击杀/尚未重新发现时） */
    private static final double ALERT_VISUAL_RANGE = 180.0D;
    private static final double RADAR_CONE_COS = Math.cos(Math.toRadians(60.0D));
    /** 1.14.1：前半球（180°）内均可发起攻击；不再限制在 45° 锥内。 */
    private static final double LAUNCH_CONE_COS = 0.0D;
    private static final double IR_SEEKER_COS = Math.cos(Math.toRadians(45.0D));
    private static final int RADAR_LOCK_TICKS = 20;
    private static final int ATTACK_COOLDOWN_TICKS = 80;
    /** 1.14.5：总热诱弹库存 20；每次被红外攻击：两轮、每轮左右各 1 发（共 4 发） */
    public static final int FLARE_STOCK_MAX = 20;
    private static final int FLARE_BURST_INTERVAL_TICKS = 10;
    private static final double IR_MAX_LAUNCH_RANGE = 220.0D;
    private static final double RADAR_PREFER_RANGE = 130.0D;
    private static final double MIN_LAUNCH_RANGE = 25.0D;
    private static final double TAIL_TRAIL_DISTANCE = 60.0D;
    /** 1.14.4：机炮（中/后 1/3 血量阶段使用） */
    private static final double CANNON_RANGE = 180.0D;
    private static final double CANNON_CONE_COS = Math.cos(Math.toRadians(12.0D));
    private static final int CANNON_COOLDOWN_TICKS = 4;
    private static final float CANNON_DAMAGE = 2.0F;

    private EntityLivingBase radarTarget;
    private boolean radarLocked = false;
    private int radarLockTicks = 0;
    private int radarNotchTicks = 0;
    private int radarLostTicks = 0;
    private int attackCooldown = 0;
    private int flareStock = FLARE_STOCK_MAX;
    private int pendingFlareBursts = 0;
    private long nextFlareBurstTick = -1L;
    private int cannonCooldown = 0;
    /**
     * 1.14.8：警戒状态 —— 只要 FB 已经发现过玩家且未确认击杀，就保持警戒：
     * 视觉 180 格；无目标时在 100 格高度盘旋索敌。
     */
    private boolean alertMode = false;
    /** 玩家火控锁定 FB 时，FB 先朝被锁定方向转向/搜索（自己的雷达/视觉探测到后才成为正式目标）。 */
    private EntityPlayer searchPlayer;
    /** 当前火控锁定 FB 的玩家（仅用于强制立即朝该方向转向；不直接授予攻击权限）。 */
    private EntityPlayer fireControlLocker;

    public EntityFB(World worldIn) {
        super(worldIn);
        this.setSize(9.0F, 3.2F);
        this.setNoGravity(true);
        // 1.13.4：强制渲染 —— 不参与视锥剔除、不受实体渲染距离剔除；
        // 避免优化 mod / 远处视锥把 FB 隐藏导致玩家看不见。
        this.ignoreFrustumCheck = true;
        this.setCustomNameTag("FB");
        this.setAlwaysRenderNameTag(true);
        this.setHealth(MAX_HEALTH);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(DATA_VISUAL_SPEED, 0.0F);
        this.dataManager.register(DATA_VISUAL_THROTTLE, 0.0F);
        this.dataManager.register(DATA_VISUAL_BANK, 0.0F);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(MAX_HEALTH);
    }

    @Override
    public void registerControllers(AnimationData data) {
        // Phase A：机翼/尾焰由 FB1Model 按 DATA_VISUAL_SPEED/THROTTLE 做骨骼插值，
        // 不依赖 GeckoLib 动画控制器（动画文件仍随模型加载，后续可接 wing 过渡动画）。
    }

    @Override
    public AnimationFactory getFactory() {
        return this.factory;
    }

    public float getVisualSpeed() {
        return this.dataManager.get(DATA_VISUAL_SPEED);
    }

    public float getVisualThrottle() {
        return this.dataManager.get(DATA_VISUAL_THROTTLE);
    }

    /** 机体滚转（度，右翼下沉为正；用于渲染器姿态） */
    public float getVisualBankDeg() {
        return this.dataManager.get(DATA_VISUAL_BANK);
    }

    // ==================== 服务端飞行 ====================

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.world.isRemote && !this.isDead) {
            updateFlareResponse();
            updateFBFlight();
        }
    }

    /** 自定义飞行完全接管移动：原版 travel 不再施加走路/重力/摩擦。 */
    @Override
    public void travel(float strafe, float vertical, float forward) {
        // no-op：位置由 updateFBFlight 写回
    }

    @Override
    public EnumHandSide getPrimaryHand() {
        return EnumHandSide.RIGHT;
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        return true;
    }

    @Override
    public boolean isInRangeToRender3d(double x, double y, double z) {
        return true;
    }

    @Override
    public Iterable<ItemStack> getArmorInventoryList() {
        return Collections.emptyList();
    }

    @Override
    public ItemStack getItemStackFromSlot(EntityEquipmentSlot slotIn) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemStackToSlot(EntityEquipmentSlot slotIn, ItemStack stack) {
    }

    private void ensureFlightInitialized() {
        if (flightInitialized) {
            return;
        }
        Vec3d[] basis = new Vec3d[3];
        FlightMath.basisFromYawPitch(this.rotationYaw, 0.0D, basis);
        flightState.forward = basis[0];
        flightState.right = basis[1];
        flightState.up = basis[2];
        flightState.prevForward = basis[0];
        flightState.velocity = basis[0].scale(INITIAL_SPEED);
        flightState.aimDir = basis[0];
        flightState.throttle = 0.70D;
        flightState.rollRate = 0.0D;
        flightState.pitchRate = 0.0D;
        flightState.yawRate = 0.0D;
        flightState.controlLocked = false;
        flightState.invertedMode = false;
        flightState.phase = FlightPhase.CUSTOM_POWERED;
        flightInitialized = true;
    }

    // ==================== 1.14.0：空对空雷达 / 武器 ====================

    private static boolean isAirTarget(EntityLivingBase target) {
        if (target == null || target.isDead || target instanceof EntityFB) {
            return false;
        }
        if (target instanceof EntityPlayer) {
            return AirborneTargetUtil.isAirborne(target) || FlightManager.isCustomFlying(target);
        }
        return AirborneTargetUtil.isAirborne(target);
    }

    /** 目标是否在 FB 的 120°/500 格雷达锥体内且视线未被方块/液体遮挡。 */
    public boolean canRadarSee(Entity target) {
        if (this.world == null || target == null || target == this || target.isDead) {
            return false;
        }
        if (target instanceof EntityLivingBase && !isAirTarget((EntityLivingBase) target)) {
            return false;
        }
        Vec3d forward = flightState.forward;
        if (forward == null || forward.lengthVector() < 1.0E-4D) {
            forward = this.getLook(1.0F);
        }
        if (forward == null || forward.lengthVector() < 1.0E-4D) {
            return false;
        }
        forward = forward.normalize();
        Vec3d eye = new Vec3d(this.posX, this.posY + this.getEyeHeight(), this.posZ);
        Vec3d center = new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);
        Vec3d delta = center.subtract(eye);
        double dist = delta.lengthVector();
        if (dist < 1.0D || dist > RADAR_RANGE) {
            return false;
        }
        if (forward.dotProduct(delta.scale(1.0D / dist)) < RADAR_CONE_COS) {
            return false;
        }
        RayTraceResult hit = this.world.rayTraceBlocks(eye, center, true, false, false);
        return hit == null;
    }

    /**
     * 1.14.3：视觉索敌 —— 120 格内、无方块遮挡的玩家（不要求在空中）。
     * 视觉只在 FB 脑内用于获取目标，不会触发玩家 RWR。
     */
    private boolean canSeePlayerVisually(EntityPlayer player) {
        return canSeePlayerVisually(player, VISUAL_RANGE);
    }

    private boolean canSeePlayerVisually(EntityPlayer player, double maxRange) {
        if (this.world == null || player == null || player.isDead) {
            return false;
        }
        Vec3d eye = new Vec3d(this.posX, this.posY + this.getEyeHeight(), this.posZ);
        Vec3d center = new Vec3d(player.posX, player.posY + player.height * 0.5D, player.posZ);
        Vec3d delta = center.subtract(eye);
        double dist = delta.lengthVector();
        if (dist < 1.0D || dist > maxRange) {
            return false;
        }
        RayTraceResult hit = this.world.rayTraceBlocks(eye, center, true, false, false);
        return hit == null;
    }

    private double currentVisualRange() {
        return alertMode ? ALERT_VISUAL_RANGE : VISUAL_RANGE;
    }

    private EntityPlayer findPlayerRadarLocker() {
        if (this.world == null) {
            return null;
        }
        for (EntityPlayer p : new ArrayList<>(this.world.playerEntities)) {
            if (p != null && !p.isDead && PlayerRadarProvider.isLockedOn(p, this)) {
                return p;
            }
        }
        return null;
    }

    private boolean isTargetStillValid(EntityLivingBase target) {
        if (target == null || target.isDead) {
            return false;
        }
        // 玩家目标允许从视觉/火控锁定/雷达获取；非玩家仍只接受空中目标
        if (target instanceof EntityPlayer) {
            return true;
        }
        return isAirTarget(target);
    }

    private boolean isNotching(EntityLivingBase target) {
        Vec3d targetVel;
        if (target instanceof EntityPlayer) {
            targetVel = PlayerVelocityTracker.getVelocity((EntityPlayer) target);
        } else {
            targetVel = new Vec3d(target.motionX, target.motionY, target.motionZ);
        }
        double speed = targetVel.lengthVector();
        if (speed < 0.75D) {
            return false;
        }
        Vec3d los = new Vec3d(target.posX - this.posX,
                target.posY + target.height * 0.5D - (this.posY + this.getEyeHeight()),
                target.posZ - this.posZ);
        if (los.lengthVector() < 1.0E-3D) {
            return false;
        }
        los = los.normalize();
        return Math.abs(targetVel.dotProduct(los)) / speed < Math.sin(Math.toRadians(15.0D));
    }

    private void clearRadarTarget() {
        radarTarget = null;
        radarLocked = false;
        radarLockTicks = 0;
        radarNotchTicks = 0;
        radarLostTicks = 0;
    }

    /**
     * 每 tick 更新目标/锁定：
     * - 1.14.3：玩家火控锁定 FB → 立即把该玩家设为目标（直接知道其位置）；
     * - 雷达：120°/500 格、空中玩家、20 tick 锁定、39/notch 20 tick 脱锁；
     * - 视觉：120 格内、无遮挡的玩家（全方位）也可成为目标；
     * - 目标离开所有传感器 80 tick 后放弃。
     */
    private void updateRadar() {
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (cannonCooldown > 0) {
            cannonCooldown--;
        }
        // 1.14.8：玩家火控锁定 FB 时，FB 只知道“后方/该方向有玩家”，先转身/搜索；
        // 不用锁定信息直接开火，必须由 FB 自己的雷达或视觉（警戒时 180 格）重新探测到才锁为目标。
        EntityPlayer locker = findPlayerRadarLocker();
        fireControlLocker = locker;
        if (locker != null) {
            alertMode = true;
            if (radarTarget == locker) {
                searchPlayer = null;
            } else {
                if (radarTarget != null) {
                    clearRadarTarget();
                }
                if (searchPlayer != locker) {
                    searchPlayer = locker;
                    if (TGCEAddon.DEBUG_IR) {
                        TGCEAddon.getLogger().info("[FB] 被火控锁定 → 转向搜索锁定者 {}", locker.getName());
                    }
                }
            }
        } else if (searchPlayer != null) {
            // 火控锁定丢失：停止按锁定方向追踪，若仍未探测到则进入警戒盘旋索敌
            searchPlayer = null;
        }

        // 锁定者方向搜索：只有当 FB 自己的雷达/视觉真正看到玩家后，才转为正式目标
        if (searchPlayer != null && radarTarget == null) {
            boolean ownSensorsSee = canRadarSee(searchPlayer)
                    || canSeePlayerVisually(searchPlayer, currentVisualRange());
            if (ownSensorsSee) {
                radarTarget = searchPlayer;
                searchPlayer = null;
                radarLocked = false;
                radarLockTicks = 0;
                radarNotchTicks = 0;
                radarLostTicks = 0;
                alertMode = true;
                if (TGCEAddon.DEBUG_IR) {
                    TGCEAddon.getLogger().info("[FB] 自身传感器发现玩家 {}", radarTarget.getName());
                }
            }
        }

        // 目标死亡：确认已击杀玩家，退出警戒；目标丢失但仍活着：保持警戒由 FBAIPilot 100 格盘旋索敌
        if (radarTarget != null && radarTarget.isDead) {
            alertMode = false;
            clearRadarTarget();
        }
        if (radarTarget != null && (!isTargetStillValid(radarTarget) || radarLostTicks > 80)) {
            clearRadarTarget();
        }
        // 正在按火控锁定方向搜索时，不抢占其他目标；先让其完成转身/自身传感器确认
        if (radarTarget == null && searchPlayer == null) {
            EntityLivingBase best = null;
            double bestDist = Double.MAX_VALUE;
            int bestPriority = -1;
            for (EntityPlayer p : new ArrayList<>(this.world.playerEntities)) {
                if (p == null || p.isDead) {
                    continue;
                }
                boolean radarSees = canRadarSee(p);
                boolean visualSees = canSeePlayerVisually(p, currentVisualRange());
                if (!radarSees && !visualSees) {
                    continue;
                }
                int priority = radarSees ? 2 : 1;
                double d = p.getDistance(this.posX, this.posY, this.posZ);
                if (priority > bestPriority || (priority == bestPriority && d < bestDist)) {
                    bestPriority = priority;
                    bestDist = d;
                    best = p;
                }
            }
            if (best != null) {
                radarTarget = best;
                radarLocked = false;
                radarLockTicks = 0;
                radarNotchTicks = 0;
                radarLostTicks = 0;
                alertMode = true;
                if (TGCEAddon.DEBUG_IR) {
                    TGCEAddon.getLogger().info("[FB] 雷达发现目标 {} 距离={} 格",
                            best.getName(), String.format("%.1f", bestDist));
                }
            }
        }
        if (radarTarget == null) {
            return;
        }
        boolean radarSees = canRadarSee(radarTarget);
        boolean visualSees = radarTarget instanceof EntityPlayer
                && canSeePlayerVisually((EntityPlayer) radarTarget, currentVisualRange());
        if (radarSees) {
            radarLostTicks = 0;
            if (isNotching(radarTarget)) {
                radarNotchTicks++;
                if (radarLockTicks > 0) {
                    radarLockTicks--;
                }
                if (radarNotchTicks >= 20) {
                    radarLocked = false;
                }
            } else {
                radarNotchTicks = 0;
                if (radarLockTicks < RADAR_LOCK_TICKS) {
                    radarLockTicks++;
                }
                if (radarLockTicks >= RADAR_LOCK_TICKS) {
                    radarLocked = true;
                }
            }
        } else if (visualSees) {
            // 自身视觉可见，但没有自己的雷达锁定
            radarLostTicks = 0;
            radarLocked = false;
            radarLockTicks = 0;
            radarNotchTicks = 0;
        } else {
            radarLostTicks++;
            radarLocked = false;
            radarLockTicks = 0;
        }
    }

    public EntityLivingBase getRadarTarget() {
        return radarTarget;
    }

    public boolean isRadarLocked() {
        return radarLocked;
    }

    public boolean isRadarLockedOn(Entity target) {
        return radarLocked && radarTarget == target;
    }

    /**
     * 1.14.4：血量阶段（按当前生命/最大生命）：
     * 1 = 前 1/3（>2/3 血），2 = 中间 1/3，3 = 后 1/3（≤1/3 血）。
     */
    public int getCombatPhase() {
        float max = this.getMaxHealth();
        float ratio = max > 0.0F ? this.getHealth() / max : 1.0F;
        if (ratio > 2.0F / 3.0F) {
            return 1;
        }
        if (ratio > 1.0F / 3.0F) {
            return 2;
        }
        return 3;
    }

    private Vec3d getTargetVelocity(EntityLivingBase target) {
        if (target instanceof EntityPlayer) {
            return PlayerVelocityTracker.getVelocity((EntityPlayer) target);
        }
        return new Vec3d(target.motionX, target.motionY, target.motionZ);
    }

    /**
     * 1.14.4：中/后 1/3 血阶段尝试用机炮攻击。
     * 目标在 180 格且机头前方 12° 内时，按目标速度提前量发射 Techguns 子弹（带粗曳光）。
     */
    private void tryFireCannon() {
        if (this.world == null || this.world.isRemote || cannonCooldown > 0
                || getCombatPhase() < 2 || radarTarget == null || radarTarget.isDead) {
            return;
        }
        Vec3d forward = flightState.forward;
        if (forward == null || forward.lengthVector() < 1.0E-4D) {
            return;
        }
        forward = forward.normalize();
        Vec3d targetPos = new Vec3d(radarTarget.posX,
                radarTarget.posY + radarTarget.height * 0.5D, radarTarget.posZ);
        Vec3d bossPos = new Vec3d(this.posX, this.posY + 1.5D, this.posZ);
        Vec3d toTarget = targetPos.subtract(bossPos);
        double dist = toTarget.lengthVector();
        if (dist < 4.0D || dist > CANNON_RANGE) {
            return;
        }
        Vec3d dirToTarget = toTarget.scale(1.0D / dist);
        if (forward.dotProduct(dirToTarget) < CANNON_CONE_COS) {
            return;
        }
        Vec3d targetVel = getTargetVelocity(radarTarget);
        double bulletSpeed = 8.0D; // Techguns GenericProjectile 速度单位（格/tick）
        double leadTicks = Math.min(10.0D, dist / bulletSpeed);
        Vec3d aimPoint = targetPos.add(targetVel.scale(leadTicks));
        Vec3d aimDir = aimPoint.subtract(bossPos);
        if (aimDir.lengthVector() < 1.0E-4D) {
            return;
        }
        aimDir = aimDir.normalize();
        if (forward.dotProduct(aimDir) < CANNON_CONE_COS) {
            return;
        }
        Vec3d muzzle = bossPos.add(forward.scale(3.0D));
        FBCannonBulletProjectile bullet = new FBCannonBulletProjectile(
                this.world, this, muzzle.x, muzzle.y, muzzle.z,
                aimDir.x, aimDir.y, aimDir.z,
                CANNON_DAMAGE, (float) bulletSpeed, 30, 0.6F, 80, 160, 1.0F, 0.2F,
                false, EnumBulletFirePos.CENTER);
        this.world.spawnEntity(bullet);
        cannonCooldown = CANNON_COOLDOWN_TICKS;
        this.world.playSound(null, this.posX, this.posY, this.posZ,
                SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.HOSTILE, 0.7F, 1.8F);
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[FB] 机炮开火 -> {} 距离={} 格 phase={}",
                    radarTarget.getName(), String.format("%.1f", dist), getCombatPhase());
        }
    }

    /** 过载：目标在自身前半球内才发射；远距离优先雷达弹，中近距红外弹。 */
    private void tryLaunchMissile() {
        if (this.world == null || this.world.isRemote || attackCooldown > 0
                || radarTarget == null || radarTarget.isDead) {
            return;
        }
        Vec3d forward = flightState.forward;
        if (forward == null || forward.lengthVector() < 1.0E-4D) {
            return;
        }
        forward = forward.normalize();
        Vec3d targetPos = new Vec3d(radarTarget.posX,
                radarTarget.posY + radarTarget.height * 0.5D, radarTarget.posZ);
        Vec3d bossPos = new Vec3d(this.posX, this.posY + 1.5D, this.posZ);
        Vec3d toTarget = targetPos.subtract(bossPos);
        double dist = toTarget.lengthVector();
        if (dist < MIN_LAUNCH_RANGE || dist > RADAR_RANGE) {
            return;
        }
        Vec3d dir = toTarget.scale(1.0D / dist);
        if (forward.dotProduct(dir) < LAUNCH_CONE_COS) {
            return; // 目标不在前半球发射锥内
        }
        int phase = getCombatPhase();
        boolean salvo = phase >= 3;
        boolean radarLock = radarLocked;
        double boresightDot = forward.dotProduct(dir);
        // 1.14.6：最后 1/3 血阶段全部改为红外弹（不再使用雷达弹）
        // 其余阶段：目标在 45° 以外的前半球时 IR 导引头看不到 → 用雷达弹（需雷达锁）
        boolean useRadar = !salvo && radarLock
                && (dist > RADAR_PREFER_RANGE || boresightDot < IR_SEEKER_COS);
        if (salvo) {
            if (boresightDot < IR_SEEKER_COS) {
                return;
            }
            if (dist > IR_MAX_LAUNCH_RANGE) {
                return;
            }
        } else if (!useRadar) {
            if (boresightDot < IR_SEEKER_COS) {
                return; // 等雷达锁定后用雷达弹，不在 IR 视场外乱射 IR
            }
            if (dist > IR_MAX_LAUNCH_RANGE) {
                return;
            }
            if (dist > RADAR_PREFER_RANGE && !radarLock) {
                return; // 远距没有雷达锁 → 等锁定后再发射雷达弹，不用 IR 远射
            }
        }

        Vec3d bossVel = flightState.velocity.scale(1.0D / 20.0D);
        Vec3d[] launchDirs;
        Vec3d launchRight = null;
        Vec3d launchUp = null;
        if (phase >= 2) {
            launchRight = flightState.right;
            launchUp = flightState.up;
            if (launchRight == null || launchRight.lengthVector() < 1.0E-4D
                    || launchUp == null || launchUp.lengthVector() < 1.0E-4D) {
                launchRight = forward.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
                if (launchRight.lengthVector() < 1.0E-4D) {
                    launchRight = new Vec3d(1.0D, 0.0D, 0.0D);
                }
                launchRight = launchRight.normalize();
                launchUp = launchRight.crossProduct(forward).normalize();
            } else {
                launchRight = launchRight.normalize();
                launchUp = launchUp.normalize();
            }
        }
        if (phase >= 3) {
            // 最后 1/3 血：一次四枚红外弹，上下左右各偏 25°
            double a = Math.toRadians(25.0D);
            launchDirs = new Vec3d[] {
                    FlightMath.rotateAroundAxis(forward, launchRight, a).normalize(),
                    FlightMath.rotateAroundAxis(forward, launchRight, -a).normalize(),
                    FlightMath.rotateAroundAxis(forward, launchUp, a).normalize(),
                    FlightMath.rotateAroundAxis(forward, launchUp, -a).normalize()
            };
        } else if (phase == 2) {
            // 1.14.8：中间 1/3 血：一次两枚，左右各偏 15°
            double a = Math.toRadians(15.0D);
            launchDirs = new Vec3d[] {
                    FlightMath.rotateAroundAxis(forward, launchUp, a).normalize(),
                    FlightMath.rotateAroundAxis(forward, launchUp, -a).normalize()
            };
        } else {
            launchDirs = new Vec3d[] { forward };
        }
        double salvoSpeed = Math.max(5.0D, bossVel.lengthVector() + 2.0D);
        int launched = 0;
        for (Vec3d launchDir : launchDirs) {
            Vec3d launchPos = bossPos.add(launchDir.scale(3.0D));
            if (useRadar) {
                A2ARadarMissileProjectile missile = new A2ARadarMissileProjectile(
                        this.world, this, radarTarget.getEntityId(), true);
                missile.setPosition(launchPos.x, launchPos.y, launchPos.z);
                Vec3d init;
                if (phase >= 2) {
                    init = launchDir.scale(salvoSpeed);
                } else {
                    init = bossVel.add(forward.scale(2.0D));
                    if (init.lengthVector() < 0.05D) {
                        init = forward.scale(0.05D);
                    }
                }
                missile.motionX = init.x;
                missile.motionY = init.y;
                missile.motionZ = init.z;
                this.world.spawnEntity(missile);
                launched++;
            } else {
                AirToAirMissileProjectile missile = new AirToAirMissileProjectile(
                        this.world, this, 60.0F, 1.5F, 300, 0.05F, 2, 4, 50, 0.25F, false,
                        EnumBulletFirePos.CENTER, 4.0F, 0.01D, radarTarget, false);
                missile.setPosition(launchPos.x, launchPos.y, launchPos.z);
                Vec3d init;
                if (phase >= 2) {
                    init = launchDir.scale(salvoSpeed);
                } else {
                    init = bossVel;
                    if (init.lengthVector() < 0.05D) {
                        init = forward.scale(0.05D);
                    }
                }
                missile.motionX = init.x;
                missile.motionY = init.y;
                missile.motionZ = init.z;
                this.world.spawnEntity(missile);
                launched++;
            }
        }
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[FB] 发射{}枚{} -> {} 距离={} 格",
                    launched, useRadar ? "雷达弹" : "红外弹", radarTarget.getName(),
                    String.format("%.1f", dist));
        }
        attackCooldown = ATTACK_COOLDOWN_TICKS;
    }

    /** 玩家发射红外弹时，附近 FB 自动抛射热诱弹（继承 FB 当前速度矢量）。 */
    public static void onPlayerInfraredLaunch(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        for (Entity obj : new ArrayList<>(player.world.loadedEntityList)) {
            if (obj instanceof EntityFB) {
                EntityFB fb = (EntityFB) obj;
                if (!fb.isDead && fb.getDistance(player) <= RADAR_RANGE) {
                    fb.triggerFlareResponse();
                }
            }
        }
    }

    /**
     * 1.14.5：被红外攻击时启动一轮反制：
     * 立即左右各弹 1 发；10 tick（0.5 秒）后再左右各弹 1 发。
     * 即每次攻击共 4 发（每侧 2 发），两次弹射都在 1 秒内完成。
     */
    public void triggerFlareResponse() {
        if (this.world == null || this.world.isRemote || this.isDead || flareStock < 2) {
            return;
        }
        // 第一轮：左右各一发
        spawnFlarePair();
        // 第二轮：0.5 秒后左右各一发（若还有足够库存）
        if (flareStock >= 2) {
            pendingFlareBursts++;
            if (pendingFlareBursts == 1) {
                nextFlareBurstTick = this.world.getTotalWorldTime() + FLARE_BURST_INTERVAL_TICKS;
            }
        }
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[FB] 探测到玩家红外弹 → 热诱弹轮次启动，剩余库存={}", flareStock);
        }
    }

    private void spawnFlarePair() {
        if (this.flareStock < 2) {
            return;
        }
        this.flareStock -= 2;
        EntityFlare.deployFrom(this.world, this, 0.15D, 2.5D);
        EntityFlare.deployFrom(this.world, this, 0.15D, -2.5D);
    }

    /** 处理第二轮热诱弹（0.5 秒后）；多轮攻击可叠加在同一个第二轮时刻。 */
    private void updateFlareResponse() {
        if (this.world == null || this.world.isRemote) {
            return;
        }
        if (pendingFlareBursts > 0 && this.world.getTotalWorldTime() >= nextFlareBurstTick) {
            int pairs = Math.min(pendingFlareBursts, this.flareStock / 2);
            for (int i = 0; i < pairs; i++) {
                spawnFlarePair();
            }
            pendingFlareBursts = 0;
            nextFlareBurstTick = -1L;
        }
    }

    public int getFlareStock() {
        return flareStock;
    }

    private void updateFBFlight() {
        ensureFlightInitialized();
        if (!pilot.isInitialized()) {
            pilot.init(this.posX, this.posY, this.posZ);
        }
        updateRadar();

        flightInput.manualPitch = 0.0D;
        flightInput.manualRoll = 0.0D;
        flightInput.throttleUp = false;
        flightInput.throttleDown = false;
        flightInput.gLimit = FBAIPilot.G_LIMIT;
        EntityLivingBase pilotTarget = radarTarget != null ? radarTarget : searchPlayer;
        pilot.tick(this, flightState, flightInput, PROFILE, 0.05D, pilotTarget, radarLocked, alertMode);
        applyFireControlSteer();
        updateTerrainAvoidance();

        FlightController.update(flightState, PROFILE, flightInput, 0.05D);
        Vec3d displacement = FlightPhysics.step(flightState, PROFILE, 0.05D, 4);

        double nx = this.posX + displacement.x;
        double ny = this.posY + displacement.y;
        double nz = this.posZ + displacement.z;

        // 1.14.7：地形保护 —— 前瞻地形（海/山）并限制最少 90 格高度；不允许穿入地形。
        if (ny < terrainSafeY) {
            // 每次最多抬升 4 格，避免悬崖前瞬间瞬移；前瞻采样会提前把机头拉起
            double floor = Math.min(terrainSafeY, this.posY + 4.0D);
            if (ny < floor) {
                ny = floor;
            }
            if (flightState.velocity.y < 12.0D) {
                flightState.velocity = new Vec3d(flightState.velocity.x, 12.0D, flightState.velocity.z);
            }
        }
        this.setPosition(nx, ny, nz);
        this.motionX = flightState.velocity.x / 20.0D;
        this.motionY = flightState.velocity.y / 20.0D;
        this.motionZ = flightState.velocity.z / 20.0D;
        this.onGround = false;
        this.fallDistance = 0.0F;

        float[] ypr = FlightMath.yawPitchRoll(flightState);
        this.rotationYaw = ypr[0];
        this.rotationPitch = ypr[1];

        float speed = (float) flightState.velocity.lengthVector();
        this.dataManager.set(DATA_VISUAL_SPEED, speed);
        this.dataManager.set(DATA_VISUAL_THROTTLE, (float) flightState.throttle);
        this.dataManager.set(DATA_VISUAL_BANK, (float) FlightMath.bankDegrees(flightState));

        tryLaunchMissile();
        tryFireCannon();

        if (TGCEAddon.DEBUG_IR && this.ticksExisted - lastDebugTick >= 10L) {
            lastDebugTick = this.ticksExisted;
            logAIDebugState();
        }
    }

    /**
     * 1.14.11：细化 FB AI 调试输出（每 10 tick 一行，带 [FB-AI] 前缀）。
     * 日志字段覆盖：模式/血量阶段/警戒/火控锁定/目标/搜索、雷达与视觉感知、
     * 目标距离与机头偏角、导弹/机炮可用条件、热诱弹库存、飞行姿态与地形安全高度。
     */
    private void logAIDebugState() {
        Vec3d forward = flightState.forward == null ? Vec3d.ZERO : flightState.forward;
        Vec3d aim = flightState.aimDir == null ? Vec3d.ZERO : flightState.aimDir;
        Vec3d bossPos = new Vec3d(this.posX, this.posY + 1.5D, this.posZ);
        String targetName = radarTarget != null ? radarTarget.getName() : "-";
        String searchName = searchPlayer != null ? searchPlayer.getName() : "-";
        String lockerName = fireControlLocker != null ? fireControlLocker.getName() : "-";
        double targetDist = -1.0D;
        double boresightDot = 0.0D;
        double aimErrDeg = -1.0D;
        boolean radarSees = false;
        boolean visualSees = false;
        boolean launchConeOk = false;
        boolean irFovOk = false;
        boolean irRangeOk = false;
        boolean cannonRangeOk = false;
        boolean cannonConeOk = false;
        boolean searchOwnSenses = false;
        if (radarTarget != null) {
            Vec3d targetPos = new Vec3d(radarTarget.posX,
                    radarTarget.posY + radarTarget.height * 0.5D, radarTarget.posZ);
            Vec3d toTarget = targetPos.subtract(bossPos);
            targetDist = toTarget.lengthVector();
            if (targetDist > 1.0E-4D) {
                boresightDot = forward.normalize().dotProduct(toTarget.scale(1.0D / targetDist));
            }
            radarSees = canRadarSee(radarTarget);
            visualSees = radarTarget instanceof EntityPlayer
                    && canSeePlayerVisually((EntityPlayer) radarTarget, currentVisualRange());
            launchConeOk = boresightDot >= LAUNCH_CONE_COS;
            irFovOk = boresightDot >= IR_SEEKER_COS;
            irRangeOk = targetDist <= IR_MAX_LAUNCH_RANGE;
            cannonRangeOk = targetDist <= CANNON_RANGE;
            cannonConeOk = boresightDot >= CANNON_CONE_COS;
        }
        if (searchPlayer != null) {
            searchOwnSenses = canRadarSee(searchPlayer)
                    || canSeePlayerVisually(searchPlayer, currentVisualRange());
        }
        if (forward.lengthVector() > 1.0E-4D && aim.lengthVector() > 1.0E-4D) {
            aimErrDeg = Math.toDegrees(Math.acos(FlightMath.clamp(
                    forward.normalize().dotProduct(aim.normalize()), -1.0D, 1.0D)));
        }
        TGCEAddon.getLogger().info(
                "[FB-AI] t={} mode={} phase={} alert={} hp={}/{} speed={} throttle={} G={} alt={} safeY={} "
                        + "pos=({},{},{}) vel=({},{},{}) fwd=({},{},{}) aim=({},{},{}) aimErrDeg={} "
                        + "fireCtlLocker={} searchPlayer={} pilotTarget={} "
                        + "target={} dist={} boresightDot={} radarLocked={} lockTicks={} notchTicks={} lostTicks={} "
                        + "canRadarSee={} canVisual={} visualRange={} searchOwnSenses={} "
                        + "launchConeOk={} irFovOk={} irRangeOk={} attackCooldown={} "
                        + "cannonRangeOk={} cannonConeOk={} cannonCooldown={} "
                        + "flareStock={} pendingFlare={} targetAlt={}",
                this.ticksExisted, pilot.getMode(), getCombatPhase(), alertMode,
                String.format("%.0f", this.getHealth()), String.format("%.0f", this.getMaxHealth()),
                String.format("%.1f", flightState.velocity.lengthVector()),
                String.format("%.2f", flightState.throttle), String.format("%.2f", flightState.lastGz),
                String.format("%.1f", this.posY), String.format("%.1f", terrainSafeY),
                String.format("%.1f", this.posX), String.format("%.1f", this.posY), String.format("%.1f", this.posZ),
                String.format("%.2f", flightState.velocity.x), String.format("%.2f", flightState.velocity.y),
                String.format("%.2f", flightState.velocity.z),
                String.format("%.2f", forward.x), String.format("%.2f", forward.y), String.format("%.2f", forward.z),
                String.format("%.2f", aim.x), String.format("%.2f", aim.y), String.format("%.2f", aim.z),
                String.format("%.1f", aimErrDeg),
                lockerName, searchName,
                radarTarget != null ? targetName : (searchPlayer != null ? "search:" + searchName : "-"),
                targetName, String.format("%.1f", targetDist), String.format("%.2f", boresightDot),
                radarLocked, radarLockTicks, radarNotchTicks, radarLostTicks,
                radarSees, visualSees, String.format("%.0f", currentVisualRange()), searchOwnSenses,
                launchConeOk, irFovOk, irRangeOk, attackCooldown,
                cannonRangeOk, cannonConeOk, cannonCooldown,
                flareStock, pendingFlareBursts, String.format("%.1f", pilot.getTargetAltitude()));
    }

    /**
     * 1.14.7：地形规避。
     * - 每 5 tick 在当前点及水平前进方向 18/38/65/90 格采样地形顶部（只查已加载区块），
     *   取“最高地形 + 24 格净空”和最低安全高度 90 格（高于海平面 63，防止入海）；
     * - 若当前/预测高度低于安全高度，则把机头额外拉起并把油门加到 100%；
     * - 同时 world.getHeight()-8 作为上限，防止爬到不可渲染超高处。
     */
    private void updateTerrainAvoidance() {
        if (this.world == null || this.world.isRemote) {
            return;
        }
        long now = this.world.getTotalWorldTime();
        if (now - lastTerrainCheckTick >= 5L) {
            lastTerrainCheckTick = now;
            Vec3d hdir = new Vec3d(flightState.velocity.x, 0.0D, flightState.velocity.z);
            if (hdir.lengthVector() < 0.5D) {
                hdir = new Vec3d(flightState.forward.x, 0.0D, flightState.forward.z);
            }
            if (hdir.lengthVector() < 1.0E-4D) {
                hdir = new Vec3d(0.0D, 0.0D, 1.0D);
            }
            hdir = hdir.normalize();
            double maxGround = 0.0D;
            boolean any = false;
            double[] distances = {0.0D, 18.0D, 38.0D, 65.0D, 90.0D};
            for (double d : distances) {
                int bx = (int) Math.floor(this.posX + hdir.x * d);
                int bz = (int) Math.floor(this.posZ + hdir.z * d);
                BlockPos base = new BlockPos(bx, 0, bz);
                if (!this.world.isBlockLoaded(base)) {
                    continue;
                }
                int gy = this.world.getTopSolidOrLiquidBlock(base).getY();
                if (!any || gy > maxGround) {
                    maxGround = gy;
                    any = true;
                }
            }
            double safe = any ? maxGround + TERRAIN_CLEARANCE : MIN_SAFE_ALTITUDE;
            safe = Math.max(safe, MIN_SAFE_ALTITUDE);
            double ceiling = this.world.getHeight() - 8.0D;
            if (safe > ceiling) {
                safe = ceiling;
            }
            terrainSafeY = safe;
        }
        double predY = this.posY + flightState.velocity.y * 0.75D;
        if (this.posY < terrainSafeY || predY < terrainSafeY) {
            Vec3d aim = flightState.aimDir;
            if (aim == null || aim.lengthVector() < 1.0E-4D) {
                aim = flightState.forward;
            }
            double climb = FlightMath.clamp(
                    (terrainSafeY - Math.min(this.posY, predY)) / 80.0D + 0.35D, 0.35D, 1.0D);
            flightState.aimDir = new Vec3d(aim.x, Math.max(aim.y, climb), aim.z).normalize();
            flightState.throttle = 1.0D;
        }
    }

    /**
     * 1.14.9：被火控锁定时，立即把机头指向锁定者方向（不依赖纯追踪的提前量计算），
     * 保证“被锁定就立刻回头转向”。这只是转向指令，开火仍需要 FB 自己的雷达/视觉建立目标。
     */
    private void applyFireControlSteer() {
        if (this.world == null || this.world.isRemote
                || fireControlLocker == null || fireControlLocker.isDead) {
            return;
        }
        Vec3d to = new Vec3d(
                fireControlLocker.posX - this.posX,
                fireControlLocker.posY + fireControlLocker.height * 0.5D - (this.posY + 1.5D),
                fireControlLocker.posZ - this.posZ);
        if (to.lengthVector() < 1.0E-4D) {
            return;
        }
        flightState.aimDir = to.normalize();
        flightState.throttle = 1.0D;
    }

    // ==================== 存档 ====================

    @Override
    public void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        compound.setBoolean("FBFlightInit", flightInitialized);
        if (flightInitialized) {
            compound.setDouble("FBVelX", flightState.velocity.x);
            compound.setDouble("FBVelY", flightState.velocity.y);
            compound.setDouble("FBVelZ", flightState.velocity.z);
            compound.setDouble("FBFwdX", flightState.forward.x);
            compound.setDouble("FBFwdY", flightState.forward.y);
            compound.setDouble("FBFwdZ", flightState.forward.z);
            compound.setDouble("FBRightX", flightState.right.x);
            compound.setDouble("FBRightY", flightState.right.y);
            compound.setDouble("FBRightZ", flightState.right.z);
            compound.setDouble("FBUpX", flightState.up.x);
            compound.setDouble("FBUpY", flightState.up.y);
            compound.setDouble("FBUpZ", flightState.up.z);
            compound.setDouble("FBThrottle", flightState.throttle);
        }
        pilot.writeToNBT(compound);
        compound.setInteger("FBFlareStock", flareStock);
        compound.setBoolean("FBAlert", alertMode);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        pilot.readFromNBT(compound);
        if (compound.hasKey("FBFlareStock")) {
            flareStock = Math.max(0, Math.min(FLARE_STOCK_MAX, compound.getInteger("FBFlareStock")));
        }
        alertMode = compound.getBoolean("FBAlert");
        if (compound.getBoolean("FBFlightInit")) {
            flightInitialized = true;
            flightState.velocity = new Vec3d(compound.getDouble("FBVelX"), compound.getDouble("FBVelY"),
                    compound.getDouble("FBVelZ"));
            flightState.forward = new Vec3d(compound.getDouble("FBFwdX"), compound.getDouble("FBFwdY"),
                    compound.getDouble("FBFwdZ"));
            flightState.right = new Vec3d(compound.getDouble("FBRightX"), compound.getDouble("FBRightY"),
                    compound.getDouble("FBRightZ"));
            flightState.up = new Vec3d(compound.getDouble("FBUpX"), compound.getDouble("FBUpY"),
                    compound.getDouble("FBUpZ"));
            flightState.prevForward = flightState.forward;
            flightState.aimDir = flightState.forward;
            flightState.throttle = compound.getDouble("FBThrottle");
            flightState.phase = FlightPhase.CUSTOM_POWERED;
            FlightMath.orthonormalize(flightState);
        }
    }
}
