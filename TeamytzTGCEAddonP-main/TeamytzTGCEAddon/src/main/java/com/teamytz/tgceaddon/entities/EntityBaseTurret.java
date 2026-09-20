package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import net.minecraft.entity.EntityCreature;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * 炮塔实体抽象基类（0.21.0 新增，供「一批新炮塔」共用）。
 *
 * 只负责与基座耦合的公共部分，**不含任何武器逻辑**：
 * - 每 tick 跟随所属基座 master 的位置与结构朝向，master 失效即自毁
 * - 卡片类型标识（{@link ITurretEntity#getTurretType()}）与基座派发对接
 * - 同步参数 FACING / TURRET_PITCH，以及渲染器帧级补间用的公开字段
 * - 不可摧毁、不自然消失、NBT 持久化
 *
 * 与既有炮塔的关系：BMPT / 罗兰是各自独立实现的（历史遗留，行为已标定），
 * 本类只服务新炮塔；后续若要统一，可让它们也继承本类（需回归验证，勿顺手改）。
 *
 * 新炮塔需要自己提供：
 * - {@code applyEntityAttributes()}（血量/射程等静态常量）
 * - {@code initEntityAI()}（索敌 + 开火 AI，待武器效果确定后实现）
 * - 模型里的俯仰组与炮口坐标（参考 TURRET_GUIDE.md 第 3、4 节）
 */
public abstract class EntityBaseTurret extends EntityCreature implements ITurretEntity {

    private static final DataParameter<Integer> FACING =
            EntityDataManager.createKey(EntityBaseTurret.class, DataSerializers.VARINT);

    /**
     * 俯仰角同步参数。
     * living 实体的 rotationPitch 由 SPacketEntityLook 同步，而 EntityTrackerEntry 对 living
     * 是「HeadLook(仅 yawHead) / Look(含 pitch) 交替」发送——转向中 yawHead 每 2 tick 都在变，
     * 永远走 HeadLook 分支，pitch 包几乎不发，客户端 pitch 严重滞后。
     * 用 dataManager 每 tick 同步 float（无量化），渲染器改读该值。
     */
    private static final DataParameter<Float> TURRET_PITCH =
            EntityDataManager.createKey(EntityBaseTurret.class, DataSerializers.FLOAT);

    /** 所属炮塔控制器(master)的位置 */
    protected BlockPos masterPos = null;
    /** 炮塔类型（必须与 TurretRegistry 注册的卡片类型、ItemTurretCard 的 NBT 一致） */
    protected final String turretType;

    /** 服务端累积俯仰角（度，正=低头）。LookHelper 每 tick 清零 rotationPitch，故必须独立累积 */
    protected float turretPitch = 0.0F;
    /** 服务端累积水平角（度）。同理不能直接用 rotationYawHead 做跨 tick 累积 */
    protected float turretYaw = 0.0F;

    // ===== 客户端帧级补间状态（状态放实体上，渲染器实例按实体类共享，多座炮塔会串味）=====
    /** 渲染用平滑 yawHead（Float.NaN=尚未初始化，渲染器首帧直接对准同步值） */
    public float renderYawHead = Float.NaN;
    /** 渲染用平滑 pitch（Float.NaN=尚未初始化） */
    public float renderPitch = Float.NaN;
    /** 上一次渲染帧的时间戳（Minecraft.getSystemTime() 毫秒，-1=尚无） */
    public long renderLastTime = -1L;

    protected EntityBaseTurret(World world, String turretType) {
        super(world);
        this.turretType = turretType;
        this.setSize(1.5F, 2.0F);
        this.noClip = true;
    }

    protected EntityBaseTurret(World world, BlockPos masterPos, EnumFacing facing, String turretType) {
        this(world, turretType);
        this.masterPos = masterPos;
        this.dataManager.set(FACING, facing.getIndex());
        // 必须在 spawn 前定位：World.spawnEntity 会按坐标判断 chunk 是否加载，
        // 若还在默认 (0,0,0) 而 chunk(0,0) 未加载，spawnEntity 会返回 false，实体进不了世界。
        this.setPosition(masterPos.getX() + 0.5D, masterPos.getY() + getAnchorHeight(), masterPos.getZ() + 0.5D);
        this.rotationYaw = yawForFacing(facing);
        this.rotationYawHead = this.rotationYaw;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(FACING, EnumFacing.SOUTH.getIndex());
        this.dataManager.register(TURRET_PITCH, 0.0F);
    }

    /**
     * 实体在 master 上方的高度偏移（格）。
     * 1.0625 = 17/16，与 BMPT 相同：配合渲染器上移 25px 使模型底部落在 master 上方 1.125 格
     * （基座结构的上表面）。改这个值必须同时改渲染器的 translate 像素数，见 TURRET_GUIDE.md 第 2 节。
     */
    protected double getAnchorHeight() {
        return 1.0625D;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.world.isRemote) {
            return;
        }
        // ===== 服务端：跟随 master =====
        TurretBaseTileEntMaster master = getMasterTile();
        if (master == null || !master.isFormed()) {
            this.setDead();
            return;
        }
        BlockPos mp = master.getPos();
        EnumFacing dir = master.getMultiblockDirection();
        this.setPosition(mp.getX() + 0.5D, mp.getY() + getAnchorHeight(), mp.getZ() + 0.5D);
        if (this.dataManager.get(FACING) != dir.getIndex()) {
            this.dataManager.set(FACING, dir.getIndex());
        }
        // 无 AI 阶段：朝向固定为结构方向。
        // 后续接入索敌后，这里改为「有目标则限速逼近目标方向，无目标回正到结构方向」，
        // 并写回 rotationYawHead / dataManager 的 TURRET_PITCH（参考 EntityBMPTTurret.onUpdate）。
        this.turretYaw = yawForFacing(dir);
        this.turretPitch = 0.0F;
        this.rotationYaw = this.turretYaw;
        this.rotationYawHead = this.turretYaw;
        this.rotationPitch = this.turretPitch;
        this.dataManager.set(TURRET_PITCH, this.turretPitch);
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean isEntityInvulnerable(DamageSource source) {
        return true;
    }

    /** 客户端位置同步：只更新位置与朝向，不碰 rotationYawHead（那是服务端瞄准值） */
    @Override
    public void setPositionAndRotationDirect(double x, double y, double z,
                                             float yaw, float pitch,
                                             int posRotationIncrements, boolean teleport) {
        this.setPosition(x, y, z);
        this.setRotation(yaw, pitch);
    }

    // ===== ITurretEntity =====

    @Override
    public TurretBaseTileEntMaster getMasterTile() {
        if (this.masterPos == null) {
            return null;
        }
        TileEntity te = this.world.getTileEntity(this.masterPos);
        return te instanceof TurretBaseTileEntMaster ? (TurretBaseTileEntMaster) te : null;
    }

    @Override
    public boolean isRedstoneAllowed() {
        TurretBaseTileEntMaster master = getMasterTile();
        return master != null && master.isRedstoneEnabled();
    }

    @Override
    public String getTurretType() {
        return this.turretType;
    }

    // ===== 工具方法 =====

    public EnumFacing getTurretFacing() {
        return EnumFacing.getFront(this.dataManager.get(FACING));
    }

    /** 渲染用俯仰角：读 dataManager 同步值，不要读 rotationPitch（同步滞后） */
    public float getTurretPitch() {
        return this.dataManager.get(TURRET_PITCH);
    }

    /**
     * 结构方向对应的 MC 朝向角（yaw）
     * MC yaw 语义：0=南(+Z)、90=西(-X)、180/-180=北(-Z)、-90=东(+X)
     */
    public static float yawForFacing(EnumFacing facing) {
        switch (facing) {
            case SOUTH: return 0.0F;
            case WEST: return 90.0F;
            case EAST: return -90.0F;
            case NORTH: default: return 180.0F;
        }
    }

    /** 角度插值（处理 -180/180 环绕） */
    protected static float lerpAngle(float current, float target, float t) {
        float d = MathHelper.wrapDegrees(target - current);
        return MathHelper.wrapDegrees(current + d * t);
    }

    /** 普通线性插值 */
    protected static float lerpFloat(float current, float target, float t) {
        return current + (target - current) * t;
    }

    /** 角度限速逼近（处理 -180/180 环绕）：每 tick 最多转 maxDelta 度 */
    protected static float approachAngle(float current, float target, float maxDelta) {
        float diff = MathHelper.wrapDegrees(target - current);
        if (maxDelta <= 0.0F || Math.abs(diff) <= maxDelta) {
            return target;
        }
        return MathHelper.wrapDegrees(current + (diff > 0.0F ? maxDelta : -maxDelta));
    }

    // ===== NBT 持久化 =====

    @Override
    public void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        if (this.masterPos != null) {
            compound.setInteger("masterX", this.masterPos.getX());
            compound.setInteger("masterY", this.masterPos.getY());
            compound.setInteger("masterZ", this.masterPos.getZ());
        }
        compound.setString("turretType", this.turretType);
        compound.setInteger("facing", this.dataManager.get(FACING));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        if (compound.hasKey("masterX")) {
            this.masterPos = new BlockPos(compound.getInteger("masterX"),
                    compound.getInteger("masterY"), compound.getInteger("masterZ"));
        }
        if (compound.hasKey("facing")) {
            this.dataManager.set(FACING, compound.getInteger("facing"));
        }
        // turretType 是 final 且由构造器给定（写进 NBT 只为可读性/排障），不再从 NBT 覆盖
    }
}
