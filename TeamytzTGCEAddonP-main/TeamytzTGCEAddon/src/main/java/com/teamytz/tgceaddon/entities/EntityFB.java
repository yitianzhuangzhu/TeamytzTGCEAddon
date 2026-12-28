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
import com.teamytz.tgceaddon.flight.FBState;
import com.teamytz.tgceaddon.radar.PlayerRadarProvider;
import com.teamytz.tgceaddon.util.AirborneTargetUtil;
import com.teamytz.tgceaddon.util.PlayerVelocityTracker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.EnumHandSide;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.event.ForgeEventFactory;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;
import techguns.entities.projectiles.EnumBulletFirePos;
import techguns.TGSounds;
import techguns.Techguns;
import techguns.TGRadiationSystem;
import techguns.api.damagesystem.DamageType;
import techguns.damagesystem.TGDamageSource;

import java.util.ArrayList;
import java.util.List;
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
    /** FB 雷达最大作用距离 500 格；覆盖角度由 FBSensors 按当前 AI 状态决定 */
    public static final double RADAR_RANGE = 500.0D;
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
    /** 1.23.1：死亡到引爆的等待 tick（与科技枪 AttackHelicopter.MAX_DEATH_TIME 一致：100 tick = 5 秒） */
    public static final int DEATH_EXPLODE_TICKS = 100;
    // ==================== 1.16.0：单环僵持脱离 / 加力对头 ====================
    /** 单环僵持判定：专注攻击但机头长时间无法指向目标且没有开火 */
    private static final int STALEMATE_TRIGGER_TICKS = 200;
    private static final double STALEMATE_AIM_ERR_DEG = 35.0D;
    private static final double STALEMATE_RANGE = 350.0D;
    private static final double DISENGAGE_DISTANCE = 350.0D;
    private static final int DISENGAGE_EXTEND_MAX_TICKS = 180;
    private static final int DISENGAGE_REACQUIRE_MAX_TICKS = 140;
    private static final int DISENGAGE_COOLDOWN_TICKS = 200;
    private static final double DISENGAGE_REACQUIRE_ANGLE_DEG = 30.0D;
    private static final double AFTERBURNER_MIN_SPEED = 65.0D;
    private static final double AFTERBURNER_MAX_SPEED = 180.0D;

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
    /** 1.15.0：AI 状态（SEARCH 索敌 / ALERT 警戒 / ATTACK 攻击）。 */
    private FBState aiState = FBState.SEARCH;
    /** 最近一次多传感器扫描结果（供状态机与调试输出使用）。 */
    private FBSensors.Scan lastScan = new FBSensors.Scan();
    /** 当前控制锁定 FB 的玩家（来自 FBSensors 火控被动通道；用于直接转向）。 */
    private EntityPlayer fireControlLocker;
    /** 单环僵持 / 脱离状态 */
    private int stalemateTicks = 0;
    private EntityLivingBase stalemateTarget;
    private boolean disengaging = false;
    /** 0=未脱离, 1=加力拉开距离(EXTEND), 2=回头对头(REACQUIRE) */
    private int disengagePhase = 0;
    private int disengageTicks = 0;
    private int disengageCooldown = 0;
    private Vec3d disengageAim;
    private Vec3d lastKnownTargetPos;
    private double afterburnerTargetSpeed = 0.0D;
    /**
     * 1.24.3：按需强制加载（FBChunkLoader）状态：持有的 ForgeChunkManager ticket 及上次强制加载的
     * 区块中心/邻域半径（同包 package-private，由 FBChunkLoader 读写）。
     */
    ForgeChunkManager.Ticket chunkTicket;
    int chunkForcedCx = Integer.MIN_VALUE;
    int chunkForcedCz = Integer.MIN_VALUE;
    int chunkForcedRadius = -1;
    // ==================== 1.29.0：三架无人僚机 ====================
    /** 是否已经生成过僚机（NBT 持久化，避免重载重复生成） */
    private boolean wingmenSpawned = false;
    /** 当前是否存在存活的己方僚机（每 tick 刷新）；true 时 FB 仅高空盘旋，全部被击毁后恢复 1v1 */
    private boolean wingmenAlive = false;
    // 1.30.3：护航盘旋高度 = 玩家近 10 秒平均高度 + 100（每 10 秒重算一次）
    private static final int ESCORT_HEIGHT_WINDOW_TICKS = 200;
    private final double[] escortHeightSamples = new double[ESCORT_HEIGHT_WINDOW_TICKS];
    private int escortHeightSampleIndex = 0;
    private int escortHeightSampleCount = 0;
    private java.util.UUID escortHeightPlayerId = null;
    private long escortHeightLastAverageTick = -1L;
    private double escortPatrolAltitude = 180.0D;

    public EntityFB(World worldIn) {
        super(worldIn);
        this.setSize(9.0F, 3.2F);
        this.setNoGravity(true);
        // 1.24.3：FB 不受火焰伤害，也不会被点燃（isImmuneToFire 同时阻止 setFire/燃烧与火焰类伤害）
        this.isImmuneToFire = true;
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
        // 1.24.1：死亡滑翔阶段（getHealth()<=0 且尚未 setDead）不再跑 AI/感知/武器/热诱弹，也不再坠落，
        // 保持死亡瞬间的飞行姿态与速度矢量直线滑翔，直到 onDeathUpdate 在 100 tick 时引爆。
        if (!this.world.isRemote && !this.isDead) {
            // 1.24.3：有玩家在 512 格内时保持本实体所在区块强加载（含死亡滑翔阶段）；无玩家时释放 ticket 让其休眠
            FBChunkLoader.maintain(this);
            if (this.getHealth() > 0.0F) {
                updateFlareResponse();
                updateFBFlight();
            } else if (this.deathTime < DEATH_EXPLODE_TICKS) {
                updateDeathGlide();
            }
        }
    }

    // ==================== 1.24.3：辐射/火焰免疫 + 按需强制加载辅助 ====================

    /**
     * 1.24.3：FB 免疫辐射与火焰伤害（仍正常承受子弹/导弹/爆炸等其它伤害）。
     * <ul>
     *   <li>原版火焰类 DamageSource（IN_FIRE/ON_FIRE/LAVA/HOT_FLOOR 及 isFireDamage）直接免疫；</li>
     *   <li>科技枪 TGDamageSource 的 FIRE / RADIATION 类型直接免疫（TGDamageSource 不覆写 isFireDamage，
     *       只能按它的伤害类型字段判断；辐射药水伤害即 TGDamageSource.causeRadiationDamage）。</li>
     * </ul>
     */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        // 1.30.0：无人机僚机尚存时 FB 处于护航保护状态，不会受到任何伤害（先打僚机再打本体）
        if (isEscortProtected()) {
            return false;
        }
        if (isRadiationOrFireDamage(source)) {
            return false;
        }
        return super.attackEntityFrom(source, amount);
    }

    /** 1.30.0：是否处于“僚机存活”的护航保护状态（此时 FB 无敌、无限热诱弹、只高空盘旋）。 */
    public boolean isEscortProtected() {
        return wingmenAlive || hasLivingWingmenNow();
    }

    /** 扫描已加载实体，判断是否还存在属于本 FB 的存活僚机。 */
    private boolean hasLivingWingmenNow() {
        if (this.world == null || this.world.isRemote) {
            return false;
        }
        java.util.UUID id = this.getUniqueID();
        for (Object o : this.world.loadedEntityList) {
            if (o instanceof EntityWingman) {
                EntityWingman w = (EntityWingman) o;
                if (w != null && !w.isDead && w.getHealth() > 0.0F && id.equals(w.getOwnerUUID())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 判断伤害源是否属于 FB 免疫的辐射或火焰伤害。 */
    public static boolean isRadiationOrFireDamage(DamageSource source) {
        if (source == null) {
            return false;
        }
        if (source.isFireDamage()) {
            return true;
        }
        if (source == DamageSource.IN_FIRE || source == DamageSource.ON_FIRE
                || source == DamageSource.LAVA || source == DamageSource.HOT_FLOOR) {
            return true;
        }
        if (source instanceof TGDamageSource) {
            DamageType type = ((TGDamageSource) source).field_76373_n;
            return type == DamageType.FIRE || type == DamageType.RADIATION;
        }
        return false;
    }

    /** 1.24.3：科技枪辐射药水效果不适用于 FB（即使在核爆辐射场或 /effect 下也不会获得辐射）。 */
    @Override
    public boolean isPotionApplicable(PotionEffect effect) {
        if (effect != null && TGRadiationSystem.radiation_effect != null
                && effect.getPotion() == TGRadiationSystem.radiation_effect) {
            return false;
        }
        return super.isPotionApplicable(effect);
    }

    /**
     * 存活：自定义飞行完全接管移动（updateFBFlight 写回位置），原版 travel 不再施加走路/重力/摩擦。
     * 死亡滑翔（1.24.1）改由 {@link #updateDeathGlide()} 在 onLivingUpdate 中直接推进，travel 保持 no-op。
     */
    @Override
    public void travel(float strafe, float vertical, float forward) {
        // no-op：位置由 updateFBFlight（存活）或 updateDeathGlide（死亡滑翔）写回
    }

    /**
     * 1.24.1：死亡滑翔 —— 移除重力坠落。保持死亡瞬间的飞行姿态（rotationYaw/rotationPitch/滚转不变）
     * 与当前速度矢量，沿最后方向匀速直线滑翔；只有撞到地形/建筑时由 move 的碰撞停止。
     * 客户端由服务端位置同步；机头朝向/滚转不再变化，也不会再执行任何 AI 机动。
     */
    private void updateDeathGlide() {
        Vec3d v = flightState.velocity;
        if (v == null) {
            return;
        }
        double dx = v.x / 20.0D;
        double dy = v.y / 20.0D;
        double dz = v.z / 20.0D;
        if (dx * dx + dy * dy + dz * dz < 1.0E-8D) {
            return;
        }
        this.move(MoverType.SELF, dx, dy, dz);
    }

    /**
     * 1.23.1：死亡爆炸 —— 完整复刻科技枪原版 AttackHelicopter.onDeathUpdate：
     * <ul>
     *   <li>死亡第 1 tick 播放 {@link TGSounds#HELICOPTER_DEATH}（音量 6，音高 1）；</li>
     *   <li>100 tick（5 秒）后：掉落经验（与原版同条件 + Forge 经验事件）、setDead、
     *       播放 {@link TGSounds#HELICOPTER_EXPLODE}（音量 6，音高 1），并在
     *       (x, y-8, z) 生成科技枪自带的 "HelicopterDeathExplosion" 粒子
     *       （冲击波、烟团、火球、爆炸环、碎片，见 techguns fxlist）；</li>
     *   <li>1.24.1：死亡后不再坠落，而是保持最后一刻的飞行姿态匀速直线滑翔（见 {@link #updateDeathGlide()}）；
     *       若滑翔途中撞上地形/水面停住，"y-8" 会在地表以下，此处取地表高度作下限，避免爆炸效果被地形掩埋
     *       （仍在空中时与科技枪完全一致）。</li>
     * </ul>
     */
    @Override
    protected void onDeathUpdate() {
        if (this.deathTime == 0) {
            if (!this.world.isRemote) {
                // 清零油门/速度数据：模型自身的尾焰骨骼（FB1Model FLAME_BONES）与喷气尾焰停止，
                // 死亡滑翔期间的“起火”尾焰由 FB1Renderer 按 getHealth()<=0 单独生成
                this.dataManager.set(DATA_VISUAL_THROTTLE, 0.0F);
                this.dataManager.set(DATA_VISUAL_SPEED, 0.0F);
            }
            this.world.playSound(null, this.posX, this.posY, this.posZ,
                    TGSounds.HELICOPTER_DEATH, SoundCategory.HOSTILE, 6.0F, 1.0F);
        }
        ++this.deathTime;
        if (this.deathTime == DEATH_EXPLODE_TICKS) {
            if (!this.world.isRemote && (this.isPlayer() || (this.recentlyHit > 0 && this.canDropLoot()
                    && this.world.getGameRules().getBoolean("doMobLoot")))) {
                int xp = this.getExperiencePoints(this.attackingPlayer);
                xp = ForgeEventFactory.getExperienceDrop(this, this.attackingPlayer, xp);
                while (xp > 0) {
                    int split = EntityXPOrb.getXPSplit(xp);
                    xp -= split;
                    this.world.spawnEntity(new EntityXPOrb(this.world, this.posX, this.posY, this.posZ, split));
                }
            }
            if (!this.world.isRemote) {
                // 1.24.3：爆炸时立即释放按需强制加载 ticket
                FBChunkLoader.release(this);
            }
            this.setDead();
            this.world.playSound(null, this.posX, this.posY, this.posZ,
                    TGSounds.HELICOPTER_EXPLODE, SoundCategory.HOSTILE, 6.0F, 1.0F);
            // 与原版直升机一致：爆炸粒子原点为机体下方 8 格；已坠地时不低于地表，避免埋入地形。
            double fxY = this.posY - 8.0D;
            int surfaceY = this.world.getHeight((int) Math.floor(this.posX), (int) Math.floor(this.posZ));
            if (fxY < surfaceY) {
                fxY = surfaceY;
            }
            // 服务端 CommonProxy.createFX 为空实现，客户端 ClientProxy 创建粒子（与科技枪直升机同一调用）
            Techguns.proxy.createFX("HelicopterDeathExplosion", this.world,
                    this.posX, fxY, this.posZ, 0.0D, 0.0D, 0.0D);
            if (TGCEAddon.DEBUG_IR) {
                TGCEAddon.getLogger().info("[FB] 死亡爆炸 HelicopterDeathExplosion at ({},{},{})",
                        String.format("%.1f", this.posX), String.format("%.1f", fxY),
                        String.format("%.1f", this.posZ));
            }
        }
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

    // ==================== 1.15.0：多传感器感知 + 三态状态机 ====================

    /** 供传感器使用的机体前向（飞行姿态前向，退化时取实体视线）。 */
    public Vec3d getForwardDir() {
        Vec3d f = flightState.forward;
        if (f == null || f.lengthVector() < 1.0E-4D) {
            f = this.getLook(1.0F);
        }
        return f;
    }

    public FBState getAIState() {
        return aiState;
    }

    /**
     * RWR/外部查询：当前状态下 FB 的雷达是否覆盖该目标。
     * SEARCH 全向 500、ALERT 前半球 180°、ATTACK 前 120°；SEARCH/ALERT 不会锁定。
     */
    public boolean canRadarSee(Entity target) {
        return FBSensors.radarSees(this, aiState, target);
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

    private void resetRadarLock() {
        radarLocked = false;
        radarLockTicks = 0;
        radarNotchTicks = 0;
    }

    private void setAIState(FBState newState) {
        if (newState == null || newState == aiState) {
            return;
        }
        FBState old = aiState;
        aiState = newState;
        if (newState != FBState.ATTACK) {
            clearRadarTarget();
        }
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[FB] 状态 {} -> {}", old, newState);
        }
    }

    /** 多传感器独立扫描后统一选目标：当前目标仍被任意一路看到则保留；否则火控锁定者优先，其次最近。 */
    private EntityLivingBase pickTarget(FBSensors.Scan scan) {
        if (scan == null) {
            return null;
        }
        if (radarTarget != null && scan.contains(radarTarget)) {
            return radarTarget;
        }
        if (!scan.fireControl.isEmpty()) {
            EntityPlayer best = null;
            double bestDist = Double.MAX_VALUE;
            for (EntityPlayer p : scan.fireControl) {
                if (p == null || p.isDead) {
                    continue;
                }
                double d = p.getDistance(this.posX, this.posY, this.posZ);
                if (d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
            if (best != null) {
                return best;
            }
        }
        EntityPlayer best = null;
        double bestDist = Double.MAX_VALUE;
        for (EntityPlayer p : scan.visual) {
            if (p == null || p.isDead) {
                continue;
            }
            double d = p.getDistance(this.posX, this.posY, this.posZ);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        for (EntityPlayer p : scan.radar) {
            if (p == null || p.isDead) {
                continue;
            }
            double d = p.getDistance(this.posX, this.posY, this.posZ);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    private void acquireTargetFromScan(FBSensors.Scan scan) {
        EntityLivingBase chosen = pickTarget(scan);
        if (chosen != null) {
            if (chosen != radarTarget) {
                radarTarget = chosen;
                resetRadarLock();
            }
            radarLostTicks = 0;
            if (TGCEAddon.DEBUG_IR) {
                TGCEAddon.getLogger().info("[FB] 发现目标 {} 距离={} 格 (state={})",
                        chosen.getName(), String.format("%.1f", chosen.getDistance(this.posX, this.posY, this.posZ)), aiState);
            }
        }
    }

    /** 只有 ATTACK 状态才使用攻击雷达（前 120°）更新锁定/39 脱锁。 */
    private void updateRadarLock(FBSensors.Scan scan) {
        boolean radarSees;
        if (radarTarget instanceof EntityPlayer && scan != null) {
            radarSees = scan.radar.contains(radarTarget);
        } else {
            radarSees = FBSensors.radarSees(this, FBState.ATTACK, radarTarget);
        }
        if (!radarSees) {
            resetRadarLock();
            return;
        }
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
    }

    /**
     * 1.15.0 每 tick 感知/状态机：
     * - SEARCH：全向 500 搜索雷达只能发现接触 → ALERT；视觉/火控被动直接提供位置 → ALERT→ATTACK；
     * - ALERT：视觉 180 + 前半球 180 雷达 + 火控被动提供位置 → ATTACK；搜索雷达不再使用；
     * - ATTACK：多路位置信息维持目标，80 tick 全部丢失 → ALERT；目标死亡 → SEARCH；
     * - 雷达锁定只在 ATTACK 状态更新，SEARCH/ALERT 永远不锁定。
     */
    private void updateRadar() {
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (cannonCooldown > 0) {
            cannonCooldown--;
        }
        if (this.world == null || this.world.isRemote) {
            return;
        }
        List<EntityPlayer> players = new ArrayList<>();
        for (EntityPlayer p : new ArrayList<>(this.world.playerEntities)) {
            if (p != null && !p.isDead) {
                players.add(p);
            }
        }
        // 每一路传感器独立扫描：视觉 / 当前状态雷达 / 玩家火控被动
        FBSensors.Scan scan = FBSensors.scan(this, aiState, players);
        this.lastScan = scan;
        this.fireControlLocker = scan.fireControl.isEmpty() ? null : scan.fireControl.get(0);

        if (aiState == FBState.SEARCH) {
            if (scan.hasPositionInfo()) {
                // 视觉/火控被动提供精确位置：先进入警戒，再进入攻击
                setAIState(FBState.ALERT);
                setAIState(FBState.ATTACK);
                acquireTargetFromScan(scan);
            } else if (!scan.searchContacts.isEmpty()) {
                // 全向搜索雷达只负责“发现有人”；进入警戒后搜索雷达停用
                setAIState(FBState.ALERT);
                if (TGCEAddon.DEBUG_IR) {
                    TGCEAddon.getLogger().info("[FB] 全向搜索雷达发现接触 {} 个 → 进入警戒（不锁定）",
                            scan.searchContacts.size());
                }
                resetRadarLock();
                return;
            } else {
                resetRadarLock();
                return;
            }
        } else if (aiState == FBState.ALERT) {
            resetRadarLock();
            if (!scan.hasPositionInfo()) {
                return;
            }
            setAIState(FBState.ATTACK);
            acquireTargetFromScan(scan);
        }

        if (aiState != FBState.ATTACK) {
            return;
        }
        // 目标死亡：确认击杀 → 回索敌
        if (radarTarget != null && radarTarget.isDead) {
            clearRadarTarget();
            setAIState(FBState.SEARCH);
            return;
        }
        EntityLivingBase chosen = pickTarget(scan);
        if (chosen != null) {
            if (chosen != radarTarget) {
                radarTarget = chosen;
                resetRadarLock();
            }
            radarLostTicks = 0;
            updateRadarLock(scan);
        } else if (radarTarget != null) {
            // 所有传感器都暂时失去位置：保留最后位置 80 tick 再转警戒
            radarLostTicks++;
            resetRadarLock();
            if (radarLostTicks > 80) {
                clearRadarTarget();
                setAIState(FBState.ALERT);
            }
        } else {
            setAIState(FBState.ALERT);
        }
    }

    // ==================== 1.16.0：单环僵持脱离 + 加力对头 ====================

    private static Vec3d targetPosOf(EntityLivingBase target) {
        return new Vec3d(target.posX, target.posY + target.height * 0.5D, target.posZ);
    }

    /** 机头前向与目标（或给定位置）的夹角（度），用于僵持/回头判定。 */
    private double boresightErrorDeg(Vec3d targetPos) {
        if (targetPos == null) {
            return 180.0D;
        }
        Vec3d f = flightState.forward;
        if (f == null || f.lengthVector() < 1.0E-4D) {
            return 180.0D;
        }
        Vec3d to = targetPos.subtract(new Vec3d(this.posX, this.posY + 1.5D, this.posZ));
        if (to.lengthVector() < 1.0E-4D) {
            return 0.0D;
        }
        return Math.toDegrees(Math.acos(FlightMath.clamp(
                f.normalize().dotProduct(to.normalize()), -1.0D, 1.0D)));
    }

    /**
     * 加力目标速度：必须高于玩家当前速度和玩家背包额定最大速度。
     * T1≈65、T2≈70、T3≈110 m/s（玩家当前速度更快时还会 +20，钳制到 180）。
     */
    private double computeAfterburnerTargetSpeed(EntityLivingBase target) {
        double playerVmax = 60.0D;
        double playerCurrent = 0.0D;
        if (target instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) target;
            FlightProfile pp = FlightManager.getFlightProfile(p);
            if (pp != null) {
                playerVmax = pp.vMaxTarget;
            }
            playerCurrent = PlayerVelocityTracker.getVelocity(p).lengthVector() * 20.0D;
        } else if (target != null) {
            playerCurrent = new Vec3d(target.motionX, target.motionY, target.motionZ).lengthVector() * 20.0D;
        }
        double speed = Math.max(AFTERBURNER_MIN_SPEED, playerVmax + 30.0D);
        speed = Math.max(speed, playerCurrent + 20.0D);
        return Math.min(AFTERBURNER_MAX_SPEED, speed);
    }

    private void rememberTargetPosition() {
        if (radarTarget != null && !radarTarget.isDead) {
            lastKnownTargetPos = targetPosOf(radarTarget);
        }
    }

    private void startDisengage(EntityLivingBase target) {
        disengaging = true;
        disengagePhase = 1;
        disengageTicks = 0;
        stalemateTicks = 0;
        stalemateTarget = null;
        lastKnownTargetPos = target != null ? targetPosOf(target) : null;
        afterburnerTargetSpeed = computeAfterburnerTargetSpeed(target);
        Vec3d bossPos = new Vec3d(this.posX, this.posY + 1.5D, this.posZ);
        Vec3d away = lastKnownTargetPos != null
                ? bossPos.subtract(lastKnownTargetPos) : flightState.forward;
        if (away.lengthVector() < 1.0E-4D) {
            away = flightState.forward;
        }
        away = away.normalize();
        Vec3d fwd = flightState.forward == null || flightState.forward.lengthVector() < 1.0E-4D
                ? away : flightState.forward.normalize();
        disengageAim = fwd.dotProduct(away) > 0.15D ? fwd : away;
        flightState.afterburner = true;
        flightState.afterburnerTargetSpeed = afterburnerTargetSpeed;
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info(
                    "[FB] 单环僵持 {} tick，无开火且机头无法指向目标 → 加力脱离 (目标速度={} m/s, distance={})",
                    STALEMATE_TRIGGER_TICKS, String.format("%.1f", afterburnerTargetSpeed),
                    lastKnownTargetPos == null ? "?" : String.format("%.0f",
                            Math.sqrt(bossPos.squareDistanceTo(lastKnownTargetPos))));
        }
    }

    private void endDisengage() {
        boolean was = disengaging;
        disengaging = false;
        disengagePhase = 0;
        disengageTicks = 0;
        disengageCooldown = DISENGAGE_COOLDOWN_TICKS;
        disengageAim = null;
        lastKnownTargetPos = null;
        afterburnerTargetSpeed = 0.0D;
        flightState.afterburner = false;
        flightState.afterburnerTargetSpeed = 0.0D;
        stalemateTicks = 0;
        stalemateTarget = null;
        if (was && TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[FB] 脱离结束 → 恢复正常空战/索敌");
        }
    }

    /**
     * 1.16.0 脱离流程：
     * 1) EXTEND：机头朝远离玩家的方向 + 加力，直到距离≥350 或 180 tick 超时；
     * 2) REACQUIRE：关闭加力，回头朝玩家/最后已知位置，进入 30° 对头或 140 tick 超时；
     * 3) 结束：若目标已丢失，交回现有 ALERT/SEARCH 状态机，不依赖“继续看到玩家”才能结束。
     * 单环僵持判定：ATTACK + 目标 20~350 格 + 机头误差≥35° 持续 200 tick 且期间无开火。
     */
    private void updateDisengage() {
        if (this.world == null || this.world.isRemote) {
            return;
        }
        if (disengageCooldown > 0) {
            disengageCooldown--;
        }
        if (!disengaging) {
            flightState.afterburner = false;
            flightState.afterburnerTargetSpeed = 0.0D;
            if (aiState != FBState.ATTACK || radarTarget == null || radarTarget.isDead) {
                stalemateTicks = 0;
                stalemateTarget = null;
                return;
            }
            if (radarTarget != stalemateTarget) {
                stalemateTarget = radarTarget;
                stalemateTicks = 0;
            }
            Vec3d targetPos = targetPosOf(radarTarget);
            double dist = this.getDistance(radarTarget);
            double aimErr = boresightErrorDeg(targetPos);
            if (dist >= 20.0D && dist <= STALEMATE_RANGE && aimErr >= STALEMATE_AIM_ERR_DEG) {
                stalemateTicks++;
            } else if (aimErr < 20.0D || dist > STALEMATE_RANGE + 50.0D) {
                stalemateTicks = 0;
            }
            if (stalemateTicks >= STALEMATE_TRIGGER_TICKS && disengageCooldown <= 0) {
                startDisengage(radarTarget);
            }
            return;
        }

        // 目标被击杀/状态机已回 SEARCH → 立即中止脱离
        if ((radarTarget != null && radarTarget.isDead) || aiState == FBState.SEARCH) {
            endDisengage();
            return;
        }
        rememberTargetPosition();
        Vec3d targetPos = radarTarget != null && !radarTarget.isDead
                ? targetPosOf(radarTarget) : lastKnownTargetPos;
        Vec3d bossPos = new Vec3d(this.posX, this.posY + 1.5D, this.posZ);

        if (disengagePhase == 1) {
            disengageTicks++;
            if (radarTarget != null && !radarTarget.isDead) {
                // 玩家换背包/速度变化时实时更新加力目标
                afterburnerTargetSpeed = computeAfterburnerTargetSpeed(radarTarget);
            }
            flightState.afterburner = true;
            flightState.afterburnerTargetSpeed = afterburnerTargetSpeed;
            Vec3d away = targetPos != null ? bossPos.subtract(targetPos) : flightState.forward;
            if (away.lengthVector() < 1.0E-4D) {
                away = flightState.forward;
            }
            away = away.normalize();
            Vec3d fwd = flightState.forward == null || flightState.forward.lengthVector() < 1.0E-4D
                    ? away : flightState.forward.normalize();
            disengageAim = fwd.dotProduct(away) > 0.15D ? fwd : away;
            double dist = targetPos == null ? 0.0D : bossPos.distanceTo(targetPos);
            if (dist >= DISENGAGE_DISTANCE || disengageTicks >= DISENGAGE_EXTEND_MAX_TICKS) {
                disengagePhase = 2;
                disengageTicks = 0;
                flightState.afterburner = false;
                flightState.afterburnerTargetSpeed = 0.0D;
                if (TGCEAddon.DEBUG_IR) {
                    TGCEAddon.getLogger().info("[FB] 脱离拉开结束 (dist={}, ticks={}) → 回头对头",
                            String.format("%.0f", dist), disengageTicks);
                }
            }
        } else if (disengagePhase == 2) {
            disengageTicks++;
            flightState.afterburner = false;
            flightState.afterburnerTargetSpeed = 0.0D;
            if (targetPos != null) {
                Vec3d to = targetPos.subtract(bossPos);
                if (to.lengthVector() > 1.0E-4D) {
                    disengageAim = to.normalize();
                }
            } else if (disengageAim == null) {
                disengageAim = flightState.forward;
            }
            boolean targetKnown = radarTarget != null && !radarTarget.isDead;
            double err = targetPos == null ? 180.0D : boresightErrorDeg(targetPos);
            if (disengageTicks >= DISENGAGE_REACQUIRE_MAX_TICKS
                    || (targetKnown && err <= DISENGAGE_REACQUIRE_ANGLE_DEG)) {
                endDisengage();
            }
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
                || getCombatPhase() < 2 || radarTarget == null || radarTarget.isDead || disengaging) {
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
        stalemateTicks = 0;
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
                || radarTarget == null || radarTarget.isDead || disengaging) {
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
        stalemateTicks = 0;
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
        if (this.world == null || this.world.isRemote || this.isDead) {
            return;
        }
        // 1.30.3：无人机僚机阶段 FB 不再释放热诱弹（护航阶段只盘旋、不放热诱弹、无敌）
        if (isEscortProtected()) {
            return;
        }
        if (flareStock < 2) {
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
        // 1.30.3：僚机护航阶段不释放热诱弹（同时清掉任何遗留的待发射轮次）
        if (isEscortProtected()) {
            pendingFlareBursts = 0;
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
        // 1.29.0：三架无人僚机 —— 首次服务端 tick 生成；只要还有僚机存活，FB 只在高空盘旋、不参与攻击
        updateWingmenStatus();
        boolean escortOnly = wingmenAlive;
        if (escortOnly) {
            // 1.30.0：僚机尚存 —— FB 无敌 + 无限热诱弹 + 围绕玩家高空盘旋（保持玩家在探测雷达覆盖内）。
            // 感知/雷达继续运行（跟踪玩家，不丢失目标信息），但禁止脱离、火控直瞄与一切武器发射。
            if (disengaging) {
                endDisengage();
            }
            updateRadar();
            stalemateTicks = 0;
            stalemateTarget = null;
            flightInput.manualPitch = 0.0D;
            flightInput.manualRoll = 0.0D;
            flightInput.throttleUp = false;
            flightInput.throttleDown = false;
            flightInput.gLimit = FBAIPilot.G_LIMIT;
            // target=null、alert=false → FBAIPilot 进入 PATROL 高空盘旋（目标高度 ≥160 格）
            pilot.tick(this, flightState, flightInput, PROFILE, 0.05D, null, false, false, false, null);
            // 盘旋锚点跟随最近的玩家：FB 始终围绕玩家区域盘旋，玩家不会离开探测雷达范围（防止越绕越远跟丢）
            EntityPlayer watched = findNearestPlayer();
            if (watched != null) {
                // 1.30.1：即使玩家落地/传感器暂未看到，也把最近玩家保留为跟踪目标（防止盘旋期间跟丢，
                // 僚机全部被击毁后可立刻转入 1v1 攻击）
                if (radarTarget == null || radarTarget.isDead) {
                    radarTarget = watched;
                    radarLostTicks = 0;
                }
                // 1.30.3：盘旋高度与玩家近 10 秒平均高度挂钩（每 10 秒判定一次：平均高度 + 100）
                double highAlt = updateEscortPatrolAltitude(watched);
                pilot.setEscortAnchor(watched.posX, watched.posZ, highAlt);
            }
        } else {
            updateRadar();
            updateDisengage();

            flightInput.manualPitch = 0.0D;
            flightInput.manualRoll = 0.0D;
            flightInput.throttleUp = false;
            flightInput.throttleDown = false;
            flightInput.gLimit = FBAIPilot.G_LIMIT;
            // 1.15.0：SEARCH 用高空盘旋；ALERT 用 100 格警戒盘旋；ATTACK 追踪目标。
            pilot.tick(this, flightState, flightInput, PROFILE, 0.05D, radarTarget, radarLocked,
                    aiState != FBState.SEARCH, disengaging, disengageAim);
            if (!disengaging) {
                applyFireControlSteer();
            }
        }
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

        if (!escortOnly) {
            tryLaunchMissile();
            tryFireCannon();
        }

        if (TGCEAddon.DEBUG_IR && this.ticksExisted - lastDebugTick >= 10L) {
            lastDebugTick = this.ticksExisted;
            logAIDebugState();
        }
    }

    /**
     * 1.29.0：无人僚机管理（服务端，updateFBFlight 每 tick 调用）。
     * <ul>
     *   <li>首次调用：在 FB 周围生成 3 架 {@link EntityWingman}（variant 1..3，ownerUUID=本 FB），
     *       {@code wingmenSpawned} 写入 NBT，避免区块重载后重复生成；</li>
     *   <li>刷新 {@code wingmenAlive}：世界中存在属于本 FB 且存活（!isDead && health>0）的僚机 → true；</li>
     *   <li>ESCORT 期间 FB 只保持高空盘旋不攻击；全部僚机被击毁 → wingmenAlive=false → 恢复原有 1v1 空战。</li>
     * </ul>
     */
    private void updateWingmenStatus() {
        if (this.world == null || this.world.isRemote) {
            return;
        }
        if (!wingmenSpawned) {
            wingmenSpawned = true;
            spawnWingmen();
        }
        boolean anyAlive = hasLivingWingmenNow();
        if (anyAlive != wingmenAlive) {
            wingmenAlive = anyAlive;
            if (TGCEAddon.DEBUG_IR) {
                TGCEAddon.getLogger().info("[FB] 僚机状态: {}",
                        anyAlive ? "存在存活僚机 → 高空盘旋（无敌+无限热诱弹+不攻击）" : "全部僚机被击毁 → 恢复 1v1 空战");
            }
        }
    }

    /** 1.30.0：最近的存活玩家（排除旁观者），用于护航盘旋的锚点跟随。 */
    private EntityPlayer findNearestPlayer() {
        if (this.world == null) {
            return null;
        }
        EntityPlayer best = null;
        double bestSq = Double.MAX_VALUE;
        for (EntityPlayer p : this.world.playerEntities) {
            if (p == null || p.isDead || p.isSpectator() || p.getHealth() <= 0.0F) {
                continue;
            }
            double d2 = p.getDistanceSq(this.posX, this.posY, this.posZ);
            if (d2 < bestSq) {
                bestSq = d2;
                best = p;
            }
        }
        return best;
    }

    /**
     * 1.30.3：护航盘旋高度 —— 逐 tick 采样玩家高度，保存最近 10 秒（200 tick）的滑动窗口；
     * 每 10 秒重算一次窗口平均值，盘旋高度 = 平均高度 + 100 格（钳制 90..400）。
     * 切换跟踪玩家时重置窗口；进入护航的首个 tick 立即以“当前高度 + 100”作为初始目标。
     */
    private double updateEscortPatrolAltitude(EntityPlayer player) {
        long now = this.world.getTotalWorldTime();
        if (escortHeightPlayerId == null || !escortHeightPlayerId.equals(player.getUniqueID())) {
            escortHeightPlayerId = player.getUniqueID();
            escortHeightSampleIndex = 0;
            escortHeightSampleCount = 0;
            escortHeightLastAverageTick = -1L;
            escortPatrolAltitude = FlightMath.clamp(player.posY + 100.0D, 90.0D, 400.0D);
        }
        escortHeightSamples[escortHeightSampleIndex] = player.posY;
        escortHeightSampleIndex = (escortHeightSampleIndex + 1) % escortHeightSamples.length;
        if (escortHeightSampleCount < escortHeightSamples.length) {
            escortHeightSampleCount++;
        }
        if (escortHeightLastAverageTick < 0L
                || now - escortHeightLastAverageTick >= ESCORT_HEIGHT_WINDOW_TICKS) {
            double sum = 0.0D;
            for (int i = 0; i < escortHeightSampleCount; i++) {
                sum += escortHeightSamples[i];
            }
            double avg = escortHeightSampleCount > 0 ? sum / escortHeightSampleCount : player.posY;
            double before = escortPatrolAltitude;
            escortPatrolAltitude = FlightMath.clamp(avg + 100.0D, 90.0D, 400.0D);
            escortHeightLastAverageTick = now;
            if (TGCEAddon.DEBUG_IR) {
                TGCEAddon.getLogger().info(
                        "[FB] 护航盘旋高度重算: 玩家近10秒平均高度={} → 盘旋高度=平均+100={}（原 {}，样本数={}）",
                        String.format("%.1f", avg), String.format("%.1f", escortPatrolAltitude),
                        String.format("%.1f", before), escortHeightSampleCount);
            }
        }
        return escortPatrolAltitude;
    }

    /** 在 FB 周围生成 3 架无人僚机（左右各一架、后上方一架），朝向继承 FB。 */
    private void spawnWingmen() {
        Vec3d fwd = FlightMath.lookVec(this.rotationYaw, 0.0F);
        double yawRad = Math.toRadians(this.rotationYaw);
        Vec3d right = new Vec3d(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));
        // 1.30.2：出生位置更分散，并给各自不同的初始航向（左前方 / 右前方 / 后上方），
        // 出生后立即散开形成多方向包抄，不再像编队同向飞行。
        // {前向偏移, 右侧偏移, 高度偏移}
        double[][] offsets = {
                {10.0D, -20.0D, 3.0D}, {8.0D, 20.0D, 1.0D}, {-18.0D, 0.0D, 8.0D}
        };
        float[] yawOffsets = {-22.0F, 22.0F, 0.0F};
        for (int i = 0; i < 3; i++) {
            EntityWingman w = new EntityWingman(this.world);
            double x = this.posX + fwd.x * offsets[i][0] + right.x * offsets[i][1];
            double y = this.posY + offsets[i][2];
            double z = this.posZ + fwd.z * offsets[i][0] + right.z * offsets[i][1];
            w.setLocationAndAngles(x, y, z, this.rotationYaw + yawOffsets[i], 0.0F);
            w.setVariant(i + 1);
            w.setOwnerUUID(this.getUniqueID());
            if (!this.world.spawnEntity(w)) {
                TGCEAddon.getLogger().warn("[FB] 僚机 {} 生成失败（位置 {}, {}, {}）", i + 1, x, y, z);
            }
        }
        if (TGCEAddon.DEBUG_IR) {
            TGCEAddon.getLogger().info("[FB] 已生成 3 架无人僚机（variant 1..3）；僚机全部被击毁前 FB 只在高空盘旋");
        }
    }

    /**
     * 1.14.11：细化 FB AI 调试输出（每 10 tick 一行，带 [FB-AI] 前缀）。
     * 日志字段覆盖：模式/血量阶段/警戒/火控锁定/目标/搜索、雷达与视觉感知、
     * 目标距离与机头偏角、导弹/机炮可用条件、热诱弹库存、飞行姿态与地形安全高度。
     */
    private static String playerNames(java.util.List<EntityPlayer> players) {
        if (players == null || players.isEmpty()) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        for (EntityPlayer p : players) {
            if (p == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(p.getName());
        }
        return sb.length() == 0 ? "-" : sb.toString();
    }

    private void logAIDebugState() {
        Vec3d forward = flightState.forward == null ? Vec3d.ZERO : flightState.forward;
        Vec3d aim = flightState.aimDir == null ? Vec3d.ZERO : flightState.aimDir;
        Vec3d bossPos = new Vec3d(this.posX, this.posY + 1.5D, this.posZ);
        String targetName = radarTarget != null ? radarTarget.getName() : "-";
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
        if (radarTarget != null) {
            Vec3d targetPos = new Vec3d(radarTarget.posX,
                    radarTarget.posY + radarTarget.height * 0.5D, radarTarget.posZ);
            Vec3d toTarget = targetPos.subtract(bossPos);
            targetDist = toTarget.lengthVector();
            if (targetDist > 1.0E-4D) {
                boresightDot = forward.normalize().dotProduct(toTarget.scale(1.0D / targetDist));
            }
            radarSees = lastScan != null && radarTarget instanceof EntityPlayer
                    && lastScan.radar.contains(radarTarget);
            visualSees = lastScan != null && radarTarget instanceof EntityPlayer
                    && lastScan.visual.contains(radarTarget);
            launchConeOk = boresightDot >= LAUNCH_CONE_COS;
            irFovOk = boresightDot >= IR_SEEKER_COS;
            irRangeOk = targetDist <= IR_MAX_LAUNCH_RANGE;
            cannonRangeOk = targetDist <= CANNON_RANGE;
            cannonConeOk = boresightDot >= CANNON_CONE_COS;
        }
        if (forward.lengthVector() > 1.0E-4D && aim.lengthVector() > 1.0E-4D) {
            aimErrDeg = Math.toDegrees(Math.acos(FlightMath.clamp(
                    forward.normalize().dotProduct(aim.normalize()), -1.0D, 1.0D)));
        }
        TGCEAddon.getLogger().info(
                "[FB-AI] t={} state={} mode={} phase={} hp={}/{} speed={} throttle={} G={} alt={} safeY={} "
                        + "pos=({},{},{}) vel=({},{},{}) fwd=({},{},{}) aim=({},{},{}) aimErrDeg={} "
                        + "fireCtlLocker={} sensorFC=[{}] sensorVisual=[{}] sensorRadar=[{}] sensorSearch=[{}] "
                        + "pilotTarget={} target={} dist={} boresightDot={} radarLocked={} lockTicks={} notchTicks={} lostTicks={} "
                        + "canRadarSee={} canVisual={} visualRange={} "
                        + "launchConeOk={} irFovOk={} irRangeOk={} attackCooldown={} "
                        + "cannonRangeOk={} cannonConeOk={} cannonCooldown={} "
                        + "flareStock={} pendingFlare={} disengaging={} disengagePhase={} disengageTicks={} "
                        + "stalemateTicks={} afterburner={} afterburnerSpeed={} targetAlt={}",
                this.ticksExisted, aiState, pilot.getMode(), getCombatPhase(),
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
                lockerName,
                playerNames(lastScan == null ? null : lastScan.fireControl),
                playerNames(lastScan == null ? null : lastScan.visual),
                playerNames(lastScan == null ? null : lastScan.radar),
                playerNames(lastScan == null ? null : lastScan.searchContacts),
                radarTarget != null ? targetName : "-",
                targetName, String.format("%.1f", targetDist), String.format("%.2f", boresightDot),
                radarLocked, radarLockTicks, radarNotchTicks, radarLostTicks,
                radarSees, visualSees, String.format("%.0f", FBSensors.visualRange(aiState)),
                launchConeOk, irFovOk, irRangeOk, attackCooldown,
                cannonRangeOk, cannonConeOk, cannonCooldown,
                flareStock, pendingFlareBursts, disengaging, disengagePhase, disengageTicks,
                stalemateTicks, flightState.afterburner, String.format("%.1f", flightState.afterburnerTargetSpeed),
                String.format("%.1f", pilot.getTargetAltitude()));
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
                || fireControlLocker == null || fireControlLocker.isDead
                || fireControlLocker != radarTarget) {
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
        compound.setInteger("FBState", aiState.ordinal());
        compound.setBoolean("FBWingmenSpawned", wingmenSpawned);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        pilot.readFromNBT(compound);
        wingmenSpawned = compound.getBoolean("FBWingmenSpawned");
        if (compound.hasKey("FBFlareStock")) {
            flareStock = Math.max(0, Math.min(FLARE_STOCK_MAX, compound.getInteger("FBFlareStock")));
        }
        if (compound.hasKey("FBState")) {
            int ord = compound.getInteger("FBState");
            FBState[] states = FBState.values();
            aiState = ord >= 0 && ord < states.length ? states[ord] : FBState.SEARCH;
        } else {
            // 旧存档兼容：FBAlert=true 表示曾发现玩家 → 警戒，否则索敌
            aiState = compound.getBoolean("FBAlert") ? FBState.ALERT : FBState.SEARCH;
        }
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
