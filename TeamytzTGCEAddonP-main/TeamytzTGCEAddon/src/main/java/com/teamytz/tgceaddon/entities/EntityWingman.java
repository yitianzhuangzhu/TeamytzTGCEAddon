package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.flight.FlightController;
import com.teamytz.tgceaddon.flight.FlightInput;
import com.teamytz.tgceaddon.flight.FlightMath;
import com.teamytz.tgceaddon.flight.FlightPhase;
import com.teamytz.tgceaddon.flight.FlightPhysics;
import com.teamytz.tgceaddon.flight.FlightProfile;
import com.teamytz.tgceaddon.flight.FlightState;
import com.teamytz.tgceaddon.flight.ai.WingmanPilot;
import com.teamytz.tgceaddon.entities.projectiles.WingmanLaserProjectile;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.common.ForgeChunkManager;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;
import techguns.TGSounds;
import techguns.entities.projectiles.EnumBulletFirePos;

import java.util.UUID;

/**
 * 1.29.0：FB 战斗机 Boss 的无人僚机（三架，模型相同、材质按 variant 1..3 区分）。
 *
 * <ul>
 *   <li>由 {@link EntityFB} 首次服务端 tick 时在自身周围生成 3 架，{@link #ownerUUID} 记录母机；母机被击毁后僚机自毁。</li>
 *   <li>AI：和玩家格斗 —— {@link WingmanPilot} 持续提前量追逐最近的玩家，不设脱离/僵持判定；
 *       没有目标时在自身锚点高空盘旋。飞行物理复用 {@code FlightController}/{@code FlightPhysics}（{@link FlightProfile#WINGMAN}）。</li>
 *   <li>武器：机背激光。一次射击扇射出 <b>三道</b> 科技枪 {@link LaserProjectile}（即时光束，构造即射线判定），
 *       三道绕瞄准方向随机平面散开：外侧两束各偏 {@link #LASER_SPREAD_DEG}°（共约 30° 大散布）+ 每束 ±{@link #LASER_JITTER_DEG}° 随机抖动；
 *       外观/命中特效/伤害类型沿用科技枪原版激光（能量伤害）。</li>
 *   <li>存在任意存活僚机时，{@link EntityFB} 只在高空盘旋（见 EntityFB.updateWingmen / updateFBFlight）；
 *       全部被击毁后 FB 才恢复与玩家的 1 对 1 行为。</li>
 * </ul>
 */
public class EntityWingman extends EntityLivingBase implements IAnimatable {

    public static final FlightProfile PROFILE = FlightProfile.WINGMAN;
    public static final float MAX_HEALTH = 80.0F;
    private static final double INITIAL_SPEED = 55.0D;

    /** 1.30.3：激光冷却 26 → 16 tick，攻击航路内可打出更多轮齐射 */
    public static final int LASER_COOLDOWN_TICKS = 16;
    public static final float LASER_DAMAGE = 8.0F;
    /** 科技枪激光 trace 长度 = speed 格（同时作为光束飞行视觉速度）；也是有效射程 */
    public static final float LASER_SPEED = 110.0F;
    public static final int LASER_TTL = 10;
    public static final float LASER_DROP_START = 110.0F;
    public static final float LASER_DROP_END = 160.0F;
    public static final float LASER_MIN_DAMAGE = 4.0F;
    public static final double LASER_MIN_RANGE = 6.0D;
    /** 开火所需机头指向锥（度）（1.30.3：24 → 30，放宽开火窗口） */
    public static final double LASER_FIRE_CONE_DEG = 30.0D;
    /** 三道激光的扇射扩散：外侧两束各相对瞄准方向 ±15°（总散布约 30°，较大） */
    public static final double LASER_SPREAD_DEG = 15.0D;
    /** 每束额外随机抖动 ±2.5° */
    public static final double LASER_JITTER_DEG = 2.5D;
    /** 机背激光炮口（wingman.geo.json 的 laser 骨骼最前端炮口中心；geo 单位 1/16 格） */
    private static final double LASER_GEO_X = 0.0D;
    private static final double LASER_GEO_Y = 76.0D;
    private static final double LASER_GEO_Z = -11.0D;

    private static final double MIN_SAFE_ALTITUDE = 90.0D;
    private static final double TERRAIN_CLEARANCE = 24.0D;

    private static final DataParameter<Float> DATA_VISUAL_SPEED = EntityDataManager.createKey(
            EntityWingman.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> DATA_VISUAL_THROTTLE = EntityDataManager.createKey(
            EntityWingman.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> DATA_VISUAL_BANK = EntityDataManager.createKey(
            EntityWingman.class, DataSerializers.FLOAT);
    /** 材质编号 1..3（相应贴图 wingman1/2/3.png） */
    private static final DataParameter<Integer> DATA_VARIANT = EntityDataManager.createKey(
            EntityWingman.class, DataSerializers.VARINT);

    private final AnimationFactory factory = new AnimationFactory(this);
    private final FlightState flightState = new FlightState();
    private final FlightInput flightInput = new FlightInput();
    private final WingmanPilot pilot = new WingmanPilot();
    private boolean flightInitialized = false;
    private int laserCooldown = 0;
    private EntityPlayer target;
    private UUID ownerUUID;
    private int ownerCheckTimer = 0;
    private long lastTerrainCheckTick = -100L;
    private double terrainSafeY = MIN_SAFE_ALTITUDE;
    private long lastDebugTick = -100L;
    /** 1.30.0：按需强制加载（FBChunkLoader）状态，与 EntityFB 同一套逻辑/字段名 */
    ForgeChunkManager.Ticket chunkTicket;
    int chunkForcedCx = Integer.MIN_VALUE;
    int chunkForcedCz = Integer.MIN_VALUE;
    int chunkForcedRadius = -1;

    public EntityWingman(World worldIn) {
        super(worldIn);
        this.setSize(8.0F, 3.0F);
        this.setNoGravity(true);
        this.ignoreFrustumCheck = true;
        this.setHealth(MAX_HEALTH);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(DATA_VISUAL_SPEED, 0.0F);
        this.dataManager.register(DATA_VISUAL_THROTTLE, 0.0F);
        this.dataManager.register(DATA_VISUAL_BANK, 0.0F);
        this.dataManager.register(DATA_VARIANT, 1);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(MAX_HEALTH);
        this.getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0D);
    }

    @Override
    public EnumHandSide getPrimaryHand() {
        return EnumHandSide.RIGHT;
    }

    @Override
    public Iterable<ItemStack> getArmorInventoryList() {
        return java.util.Collections.emptyList();
    }

    @Override
    public ItemStack getItemStackFromSlot(EntityEquipmentSlot slotIn) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemStackToSlot(EntityEquipmentSlot slotIn, ItemStack stack) {
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        return true;
    }

    // ==================== GeckoLib ====================

    @Override
    public void registerControllers(AnimationData data) {
        // 模型自带尾焰骨骼闪烁由 WingmanModel.setLivingAnimations 按油门驱动，不依赖动画控制器
    }

    @Override
    public AnimationFactory getFactory() {
        return this.factory;
    }

    // ==================== 数据/属性 ====================

    public int getVariant() {
        int v = this.dataManager.get(DATA_VARIANT);
        return v < 1 || v > 3 ? 1 : v;
    }

    public void setVariant(int variant) {
        this.dataManager.set(DATA_VARIANT, MathHelper.clamp(variant, 1, 3));
    }

    public UUID getOwnerUUID() {
        return ownerUUID;
    }

    public void setOwnerUUID(UUID ownerUUID) {
        this.ownerUUID = ownerUUID;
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

    public float getLaserCooldownFraction() {
        return laserCooldown / (float) LASER_COOLDOWN_TICKS;
    }

    /** 1.30.3：火控雷达氛围 —— 是否处于攻击航路（用于 RWR 显示“？”跟踪/敌跟踪） */
    public boolean isRadarTrackingPlayer(EntityPlayer player) {
        return pilot != null && pilot.isOnAttackRun();
    }

    @SideOnly(Side.CLIENT)
    public void setVelocityToMotionForRender() {
        // 占位：客户端渲染插值由渲染同步负责
    }

    // ==================== 服务端飞行/战斗 ====================

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.world.isRemote && !this.isDead) {
            if (this.getHealth() > 0.0F) {
                updateWingmanFlight();
            }
        }
    }

    /** 自定义飞行写回位置；原版 travel 不施加走路/重力/摩擦 */
    @Override
    public void travel(float strafe, float vertical, float forward) {
        // no-op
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
        flightState.throttle = 0.80D;
        flightState.rollRate = 0.0D;
        flightState.pitchRate = 0.0D;
        flightState.yawRate = 0.0D;
        flightState.controlLocked = false;
        flightState.invertedMode = false;
        flightState.phase = FlightPhase.CUSTOM_POWERED;
        flightInitialized = true;
    }

    private void updateWingmanFlight() {
        ensureFlightInitialized();
        // 1.30.0：有玩家在 512 格内时强制加载僚机所在区块（与 FB 同一策略），防止僚机追丢后卡在未加载区块
        // 导致“永远杀不完僚机 → FB 永远无敌护航”的死局
        FBChunkLoader.maintain(this);
        if (!pilot.isInitialized()) {
            pilot.init(this.posX, this.posY, this.posZ);
        }
        if (laserCooldown > 0) {
            laserCooldown--;
        }
        // 母机自毁检测（每 10 tick）
        if (++ownerCheckTimer >= 10) {
            ownerCheckTimer = 0;
            if (ownerUUID != null && !world.isRemote) {
                EntityFB owner = null;
                for (Object o : this.world.loadedEntityList) {
                    if (o instanceof EntityFB && this.ownerUUID.equals(((EntityFB) o).getUniqueID())) {
                        owner = (EntityFB) o;
                        break;
                    }
                }
                if (owner != null && (owner.isDead || owner.getHealth() <= 0.0F)) {
                    // 母机已被击毁 → 无人僚机失控自毁，不留下永久敌对单位
                    this.attackEntityFrom(DamageSource.OUT_OF_WORLD, Float.MAX_VALUE);
                    return;
                }
            }
        }
        // 目标：最近的玩家（旁观者除外）
        EntityPlayer nearest = null;
        double bestDistSq = 500.0D * 500.0D;
        for (EntityPlayer p : new java.util.ArrayList<>(this.world.playerEntities)) {
            if (p == null || p.isDead || p.isSpectator() || p.getHealth() <= 0.0F) {
                continue;
            }
            double d2 = p.getDistanceSq(this.posX, this.posY, this.posZ);
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                nearest = p;
            }
        }
        target = nearest;

        flightInput.manualPitch = 0.0D;
        flightInput.manualRoll = 0.0D;
        flightInput.throttleUp = false;
        flightInput.throttleDown = false;
        flightInput.gLimit = WingmanPilot.G_LIMIT;
        // 1.30.2：按 variant 配置各自的环绕层/攻击波次错峰参数（1.30.2 多方向包抄）
        pilot.configureSlot(getVariant(), this.rand);
        pilot.tick(this, flightState, flightInput, PROFILE, 0.05D, target);
        updateTerrainAvoidance();

        FlightController.update(flightState, PROFILE, flightInput, 0.05D);
        Vec3d displacement = FlightPhysics.step(flightState, PROFILE, 0.05D, 4);

        double nx = this.posX + displacement.x;
        double ny = this.posY + displacement.y;
        double nz = this.posZ + displacement.z;
        if (ny < terrainSafeY) {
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
        this.rotationYawHead = ypr[0];

        float speed = (float) flightState.velocity.lengthVector();
        this.dataManager.set(DATA_VISUAL_SPEED, speed);
        this.dataManager.set(DATA_VISUAL_THROTTLE, (float) flightState.throttle);
        this.dataManager.set(DATA_VISUAL_BANK, (float) FlightMath.bankDegrees(flightState));

        if (target != null) {
            tryFireLaser(target);
        }

        if (TGCEAddon.DEBUG_IR && this.ticksExisted - lastDebugTick >= 20L) {
            lastDebugTick = this.ticksExisted;
            TGCEAddon.getLogger().info(
                    "[WINGMAN] id={} variant={} mode={} attacking={} atkCD={} hp={} target={} dist={} speed={} alt={} G={} cd={} pos=({},{},{})",
                    this.getEntityId(), getVariant(), pilot.getMode(),
                    pilot.isOnAttackRun(), pilot.getAttackCooldown(),
                    String.format("%.0f", this.getHealth()),
                    target != null ? target.getName() : "-",
                    target != null ? String.format("%.1f", this.getDistance(target)) : "-",
                    String.format("%.1f", speed), String.format("%.1f", this.posY),
                    String.format("%.2f", flightState.lastGz), laserCooldown,
                    String.format("%.1f", this.posX), String.format("%.1f", this.posY), String.format("%.1f", this.posZ));
        }
    }

    /** 地形前瞻规避（与 FB 1.14.7 相同的逻辑：前方采样 + 最低安全高度 90）。 */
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

    /** 模型局部点（geo 坐标 1/16 格，含渲染器 S(0.75)·T(0,-1.625,1.65625)）→ 世界坐标（服务端当前 tick）。 */
    private Vec3d modelPointToWorld(double gx, double gy, double gz) {
        double px = (gx / 16.0D) * 0.75D;
        double py = (gy / 16.0D - 1.625D) * 0.75D;
        double pz = (gz / 16.0D + 1.65625D) * 0.75D;
        Vec3d right = flightState.right;
        Vec3d up = flightState.up;
        Vec3d fwd = flightState.forward;
        if (right == null || up == null || fwd == null) {
            return new Vec3d(this.posX, this.posY, this.posZ);
        }
        return new Vec3d(this.posX, this.posY, this.posZ)
                .add(right.scale(px))
                .add(up.scale(py))
                .add(fwd.scale(-pz));
    }

    /** 开火条件：冷却完、距离在射程内、机头在指向锥内。 */
    private void tryFireLaser(EntityPlayer p) {
        if (laserCooldown > 0 || p == null || p.isDead) {
            return;
        }
        Vec3d eye = new Vec3d(this.posX, this.posY + this.getEyeHeight(), this.posZ);
        Vec3d toTarget = new Vec3d(p.posX, p.posY + p.height * 0.5D, p.posZ).subtract(eye);
        double dist = toTarget.lengthVector();
        if (dist < LASER_MIN_RANGE || dist > LASER_SPEED) {
            return;
        }
        Vec3d dir = toTarget.scale(1.0D / dist);
        Vec3d fwd = flightState.forward == null ? this.getLookVec().normalize() : flightState.forward.normalize();
        double minDot = Math.cos(Math.toRadians(LASER_FIRE_CONE_DEG));
        if (fwd.dotProduct(dir) < minDot) {
            return;
        }
        fireTripleBeams(p);
        laserCooldown = LASER_COOLDOWN_TICKS;
    }

    /**
     * 1.29.0：一次射击射出三道分散的科技枪激光（构造即命中）。
     * 瞄准方向 = 机背炮口 → 玩家身体中心；三道光束在“过瞄准方向的一个随机平面”内呈扇形散开：
     * 外侧两束分别绕垂直轴旋转 ±{@link #LASER_SPREAD_DEG}°，中束 0°，每束再叠加 ±{@link #LASER_JITTER_DEG}° 随机抖动。
     */
    private void fireTripleBeams(EntityPlayer p) {
        Vec3d muzzle = modelPointToWorld(LASER_GEO_X, LASER_GEO_Y, LASER_GEO_Z);
        Vec3d targetPos = new Vec3d(p.posX, p.posY + p.height * 0.5D, p.posZ);
        Vec3d aimDir = targetPos.subtract(muzzle);
        if (aimDir.lengthVector() < 1.0E-4D) {
            return;
        }
        aimDir = aimDir.normalize();
        // 构造垂直于瞄准方向的正交基
        Vec3d ref = Math.abs(aimDir.y) > 0.9D ? new Vec3d(1.0D, 0.0D, 0.0D) : new Vec3d(0.0D, 1.0D, 0.0D);
        Vec3d axisA = aimDir.crossProduct(ref).normalize();
        Vec3d axisB = aimDir.crossProduct(axisA).normalize();
        // 随机扇面朝向（每 shot 随机翻滚），让三道激光时而横向扇开、时而纵向/斜向扇开
        double phi = this.rand.nextDouble() * Math.PI * 2.0D;
        Vec3d spreadAxis = axisA.scale(Math.cos(phi)).add(axisB.scale(Math.sin(phi))).normalize();
        double[] offsets = {-LASER_SPREAD_DEG, 0.0D, LASER_SPREAD_DEG};

        double ox = this.posX;
        double oy = this.posY;
        double oz = this.posZ;
        float oYawHead = this.rotationYawHead;
        float oPitch = this.rotationPitch;
        try {
            for (double off : offsets) {
                double jitter = (this.rand.nextDouble() * 2.0D - 1.0D) * LASER_JITTER_DEG;
                Vec3d dir = FlightMath.rotateAroundAxis(aimDir, spreadAxis, Math.toRadians(off + jitter)).normalize();
                float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
                float pitch = (float) Math.toDegrees(-Math.asin(FlightMath.clamp(dir.y, -1.0D, 1.0D)));
                // 科技枪激光构造器以 shooter.pos + eyeHeight、rotationYawHead、rotationPitch 为起点/方向，
                // 构造时立即 raycast 结算，因此临时把本实体摆到机背炮口并对准该道光束方向（与炮塔同做法），
                // 三束生成后立刻复位。
                this.setPosition(muzzle.x, muzzle.y - this.getEyeHeight() + 0.1D, muzzle.z);
                this.rotationYawHead = yaw;
                this.rotationPitch = pitch;
                WingmanLaserProjectile beam = new WingmanLaserProjectile(this.world, this,
                        LASER_DAMAGE, LASER_SPEED, LASER_TTL, 0.0F,
                        LASER_DROP_START, LASER_DROP_END, LASER_MIN_DAMAGE, 0.0F,
                        false, EnumBulletFirePos.CENTER);
                this.world.spawnEntity(beam);
            }
        } finally {
            this.setPosition(ox, oy, oz);
            this.rotationYawHead = oYawHead;
            this.rotationPitch = oPitch;
        }
        // 1.30.0：激光音效检查并加强 —— 每一发（三道光束一组）在炮口位置播放一次科技枪原版激光炮声。
        // 科技枪炮塔原用音量 3.0（仅约 48 格可闻），僚机射程 110 格 -> 提到 8.0（可闻半径 16×8=128 格），
        // 音高 0.9~1.1 随机。
        this.world.playSound(null, ox, oy, oz, TGSounds.LASERGUN_FIRE, SoundCategory.HOSTILE, 8.0F,
                0.9F + this.rand.nextFloat() * 0.2F);
    }

    @Override
    public void onDeath(DamageSource cause) {
        // 1.30.0：僚机死亡/自毁时释放强制加载 ticket
        if (!this.world.isRemote) {
            FBChunkLoader.release(this);
        }
        super.onDeath(cause);
    }

    // ==================== NBT ====================

    @Override
    public void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        compound.setInteger("WMVariant", this.getVariant());
        compound.setInteger("WMLaserCooldown", laserCooldown);
        if (ownerUUID != null) {
            compound.setString("WMOwner", ownerUUID.toString());
        }
        pilot.writeToNBT(compound);
        compound.setBoolean("WMFlightInit", flightInitialized);
        if (flightInitialized) {
            compound.setDouble("WMVelX", flightState.velocity.x);
            compound.setDouble("WMVelY", flightState.velocity.y);
            compound.setDouble("WMVelZ", flightState.velocity.z);
            compound.setDouble("WMFwdX", flightState.forward.x);
            compound.setDouble("WMFwdY", flightState.forward.y);
            compound.setDouble("WMFwdZ", flightState.forward.z);
            compound.setDouble("WMRightX", flightState.right.x);
            compound.setDouble("WMRightY", flightState.right.y);
            compound.setDouble("WMRightZ", flightState.right.z);
            compound.setDouble("WMUpX", flightState.up.x);
            compound.setDouble("WMUpY", flightState.up.y);
            compound.setDouble("WMUpZ", flightState.up.z);
            compound.setDouble("WMThrottle", flightState.throttle);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        pilot.readFromNBT(compound);
        laserCooldown = compound.getInteger("WMLaserCooldown");
        this.setVariant(compound.hasKey("WMVariant") ? compound.getInteger("WMVariant") : 1);
        if (compound.hasKey("WMOwner") && !compound.getString("WMOwner").isEmpty()) {
            try {
                ownerUUID = UUID.fromString(compound.getString("WMOwner"));
            } catch (Throwable ignored) {
                ownerUUID = null;
            }
        }
        if (compound.getBoolean("WMFlightInit")) {
            flightInitialized = true;
            flightState.velocity = new Vec3d(compound.getDouble("WMVelX"), compound.getDouble("WMVelY"),
                    compound.getDouble("WMVelZ"));
            flightState.forward = new Vec3d(compound.getDouble("WMFwdX"), compound.getDouble("WMFwdY"),
                    compound.getDouble("WMFwdZ"));
            flightState.right = new Vec3d(compound.getDouble("WMRightX"), compound.getDouble("WMRightY"),
                    compound.getDouble("WMRightZ"));
            flightState.up = new Vec3d(compound.getDouble("WMUpX"), compound.getDouble("WMUpY"),
                    compound.getDouble("WMUpZ"));
            flightState.prevForward = flightState.forward;
            flightState.aimDir = flightState.forward;
            flightState.throttle = compound.getDouble("WMThrottle");
            flightState.phase = FlightPhase.CUSTOM_POWERED;
            FlightMath.orthonormalize(flightState);
        }
    }
}
