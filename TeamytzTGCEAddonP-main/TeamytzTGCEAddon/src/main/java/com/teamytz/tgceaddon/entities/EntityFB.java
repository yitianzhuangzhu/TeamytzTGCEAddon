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
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.EnumHandSide;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;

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

    private void updateFBFlight() {
        ensureFlightInitialized();
        if (!pilot.isInitialized()) {
            pilot.init(this.posX, this.posY, this.posZ);
        }

        flightInput.manualPitch = 0.0D;
        flightInput.manualRoll = 0.0D;
        flightInput.throttleUp = false;
        flightInput.throttleDown = false;
        flightInput.gLimit = FBAIPilot.G_LIMIT;
        pilot.tick(this, flightState, flightInput, PROFILE, 0.05D);

        FlightController.update(flightState, PROFILE, flightInput, 0.05D);
        Vec3d displacement = FlightPhysics.step(flightState, PROFILE, 0.05D, 4);

        double nx = this.posX + displacement.x;
        double ny = this.posY + displacement.y;
        double nz = this.posZ + displacement.z;

        // 地形保护：不允许穿入地表以下（Phase A 靶机仍然能被玩家看到/打到）。
        // 1.13.3：每 20 tick 才采样一次地面高度，并且只查询已加载区块，避免每 tick
        // getTopSolidOrLiquidBlock 触发同步区块加载导致服务端/客户端卡顿。
        if (this.ticksExisted - lastGroundCheckTick >= 20L) {
            lastGroundCheckTick = this.ticksExisted;
            BlockPos groundPos = new BlockPos((int) Math.floor(nx), 0, (int) Math.floor(nz));
            if (this.world.isBlockLoaded(groundPos)) {
                cachedGroundY = this.world.getTopSolidOrLiquidBlock(groundPos).getY();
            }
        }
        if (ny < cachedGroundY + 6.0D) {
            ny = cachedGroundY + 6.0D;
            if (flightState.velocity.y < 8.0D) {
                flightState.velocity = new Vec3d(flightState.velocity.x, 8.0D, flightState.velocity.z);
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

        if (TGCEAddon.DEBUG_IR && this.ticksExisted - lastDebugTick >= 100L) {
            lastDebugTick = this.ticksExisted;
            TGCEAddon.getLogger().info("[FB] state=PATROL speed={} m/s throttle={} alt={} targetAlt={} G={} pos=({},{},{})",
                    String.format("%.1f", speed), String.format("%.2f", flightState.throttle),
                    String.format("%.1f", this.posY), String.format("%.1f", pilot.getTargetAltitude()),
                    String.format("%.2f", flightState.lastGz),
                    String.format("%.1f", this.posX), String.format("%.1f", this.posY), String.format("%.1f", this.posZ));
        }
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
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        pilot.readFromNBT(compound);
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
