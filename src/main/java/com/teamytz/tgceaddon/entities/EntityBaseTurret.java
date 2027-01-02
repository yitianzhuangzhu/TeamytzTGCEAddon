package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.IAnimals;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import techguns.factions.TGNpcFactions;

import java.util.List;
import java.util.UUID;

/**
 * 炮塔实体抽象基类（0.21.0 新增，供「一批新炮塔」共用；0.22.0 加入战斗框架）。
 *
 * 基类负责与基座耦合的公共部分 + 通用战斗框架，**具体武器由子类实现**：
 * - 每 tick 跟随所属基座 master 的位置与结构朝向，master 失效即自毁
 * - 卡片类型标识（{@link ITurretEntity#getTurretType()}）与基座派发对接
 * - 索敌（沿科技枪 {@code TurretEntityAINearestAttackableTarget} 的范式，过滤链与 BMPT 一致）
 * - 水平转向（限速逼近目标；无目标回正到结构方向）
 * - 开火节流、瞄准对准检查、视线检查、弹药按发数扣除、能量/红石门控
 * - 炮口世界坐标换算（复刻渲染器变换，含镜像；见 {@link #muzzlePos}）
 *
 * 子类只需实现：{@link #getAttackRange()}、{@link #getFireCooldown()}、{@link #tryFire}，
 * 以及各自的炮口常量。
 *
 * 与既有炮塔的关系：BMPT / 罗兰是各自独立实现的（行为已标定），本类只服务新炮塔。
 */
public abstract class EntityBaseTurret extends EntityCreature implements ITurretEntity, IManualAimTurret {

    /**
     * 渲染器上移像素数。**必须与 ClientProxy 注册的渲染器传入值一致**。
     * 25 = 模型最高点(24) + 1：配合实体锚点 +17/16，模型底部落在 master 上方 1.125 格。
     */
    public static final float RENDER_TRANSLATE_PX = 25.0F;

    private static final DataParameter<Integer> FACING =
            EntityDataManager.createKey(EntityBaseTurret.class, DataSerializers.VARINT);

    /**
     * 俯仰角同步参数。living 实体的 rotationPitch 由 SPacketEntityLook 同步，而 EntityTrackerEntry
     * 对 living 是「HeadLook / Look 交替」发送，转向中 head 每 2 tick 都在变 → pitch 包几乎不发。
     * 用 dataManager 每 tick 同步 float，渲染器读该值。
     */
    private static final DataParameter<Float> TURRET_PITCH =
            EntityDataManager.createKey(EntityBaseTurret.class, DataSerializers.FLOAT);

    /** 开火前水平对准容差（度）：转向是限速的，转动过程中不开火，避免光束扫出去 */
    public static final float YAW_ALIGN_TOLERANCE = 5.0F;

    /** 开火前俯仰对准容差（度） */
    public static final float PITCH_ALIGN_TOLERANCE = 5.0F;

    /**
     * 炮塔调试日志开关：true = 每 {@link #HEARTBEAT_INTERVAL} tick 打一行状态
     * （AI 是否注册 / 目标 / 附近生物 / 能量 / 红石 / canFire / 弹药）。
     * 排查"炮塔不索敌/不开火"时保持 true，稳定后可改 false。
     */
    public static final boolean DEBUG_TURRET = true;

    /** 心跳日志间隔（tick）：100 = 5 秒一行（以前是 400 tick/20 秒，短时间试炮等不到日志） */
    public static final int HEARTBEAT_INTERVAL = 100;

    /** 所属炮塔控制器(master)的位置 */
    protected BlockPos masterPos = null;
    /** 炮塔类型（必须与 TurretRegistry 注册的卡片类型、ItemTurretCard 的 NBT 一致） */
    protected final String turretType;

    /** 服务端累积俯仰角（度，正=低头）。LookHelper 每 tick 清零 rotationPitch，故必须独立累积 */
    protected float turretPitch = 0.0F;
    /** 服务端累积水平角（度）。同理不能直接用 rotationYawHead 做跨 tick 累积 */
    protected float turretYaw = 0.0F;

    /** 距上次"扣除一个弹药"以来已射击的发数（配合子类的每 N 发消耗一个） */
    protected int ammoShotCounter = 0;

    /** 索敌扫描间隔（tick）：与罗兰一致，5 tick 一扫，快速捕捉高速目标 */
    public static final int SCAN_INTERVAL = 5;

    /**
     * 目标被遮挡多久后放弃（tick）。与原版 {@code EntityAITarget.unseenMemoryTicks} 默认值一致（3 秒）。
     *
     * BMPT 走原版目标 AI：新目标必须**看得见**（checkSight=true），已有目标看不见超过这个时间就丢弃、
     * 转而搜索能打的目标。本基类的自研扫描必须自己实现这两条，否则会死抱一个打不到的目标，
     * 新敌人出现也不切换（实测症状）。
     */
    public static final int UNSEEN_MEMORY_TICKS = 60;

    /** 炮口/视线被方块持续遮挡多少 tick 后放弃该目标（换更近的可打目标） */
    public static final int BLOCKED_GIVEUP_TICKS = 40;

    /**
     * 炮塔自己的目标引用（服务端，**权威来源**）。
     *
     * 为什么不直接用 {@code getAttackTarget()}：部分整合包 mod（实测 DynamicStealth）会在实体入世界时
     * 注入自己的最高优先级 AI，并在其逻辑里调用 {@code clearAttackTargetAndCancelBadTasks()}，
     * 把原版攻击目标清空（实测每 5~6 tick 清一次）——于是炮塔"锁定→丢失"反复横跳，
     * 开火 AI 永远拿不到目标（现象就是完全不索敌不开火）。
     *
     * 炮塔是机器，不受那套潜行/威胁系统管辖，所以以本字段为准。
     * {@code setAttackTarget(...)} 仍会同步调用，保证其它系统（HUD/仇恨/击杀归属）正常工作。
     * 另一层保险：DynamicStealth 的配置里有 "Entity-Specific Full Bypass" 名单
     * （BMPT/罗兰早已在名单内），新炮塔也应加入，见 TURRET_GUIDE.md §13。
     */
    protected EntityLivingBase turretTarget = null;

    // ===== 头瞄手动控制（0.33.0）=====
    /** true 时不受 AI 控制：朝向跟随头瞄控制器的玩家视线，开火只由玩家按键触发 */
    protected boolean manualAim = false;
    /** 手动瞄准的目标角度（世界 yaw / pitch，度；与 {@link #aimYawTo} 同语义） */
    protected float manualAimYaw = 0.0F;
    protected float manualAimPitch = 0.0F;
    /** 手动开火冷却（tick）；与 AI 的射击间隔互相独立 */
    protected int manualFireCooldown = 0;

    /**
     * initEntityAI() 是否已执行（诊断用：确认 AI 真的注册到了这个实例上）。
     * **不要给本字段写初始值**：initEntityAI() 是在 super() 期间（EntityLiving 构造函数末尾）被调用的，
     * 而实例字段初始化器在 super() 之后才执行 —— 写 `= false` 会把 initEntityAI 里的赋值冲掉
     * （0.25.0 实测日志里一直显示 AI已注册=false 就是这个原因）。
     */
    protected boolean aiReady;

    // ===== 客户端帧级补间状态（状态放实体上，渲染器实例按实体类共享，多座炮塔会串味）=====
    public float renderYawHead = Float.NaN;
    public float renderPitch = Float.NaN;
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
        this.turretYaw = this.rotationYaw;
    }

    // ==================================================================
    // 子类必须/可覆写
    // ==================================================================

    /** 索敌与开火距离（格） */
    protected abstract double getAttackRange();

    /** 开火间隔（tick） */
    protected abstract int getFireCooldown();

    /**
     * 实际开火。返回 true 表示本次射击成功（会进入冷却）。
     * 子类在此检查/扣除弹药并生成弹丸，不要在这里做转向或目标判定。
     */
    protected abstract boolean tryFire(EntityLivingBase target);

    /** 实体在 master 上方的高度偏移（格）。1.0625 = 17/16，与 BMPT 相同 */
    protected double getAnchorHeight() {
        return 1.0625D;
    }

    /** 水平转向速度（度/tick） */
    protected float getYawTurnSpeed() {
        return 6.0F;
    }

    /** 俯仰转向速度（度/tick） */
    protected float getPitchTurnSpeed() {
        return 8.0F;
    }

    /**
     * 最大仰角（度，正值；MC 语义 pitch 为负表示抬头，故实际限制区间是 [-俯仰上限, +俯角上限]）。
     * 由用户按模型给出的俯仰数据设定。想"不设限制"就返回 90。
     */
    protected float getPitchMaxUp() {
        return 90.0F;
    }

    /** 最大俯角（度，正值） */
    protected float getPitchMaxDown() {
        return 90.0F;
    }

    /**
     * 索敌俯仰筛选用的上限/下限（度）。
     *
     * <p>默认与炮塔俯仰限幅相同。**多武器炮塔**（例如 M1 的机枪仰角 50°、主炮只有 15°）
     * 应覆写成副武器的范围，否则主炮打不到的高空目标根本不会被锁定，副武器等于没有。</p>
     */
    protected float getTargetPitchMaxUp() {
        return getPitchMaxUp();
    }

    protected float getTargetPitchMaxDown() {
        return getPitchMaxDown();
    }

    /**
     * 模型俯仰符号（默认 +1）。
     *
     * 当俯仰分组自身带 180° 组旋转时（例如模型方向建反了、作者把整组绕 Y 转 180° 修正），
     * MC 的 `Rz*Ry*Rx` 复合会让该分组的俯仰方向反掉：此时必须返回 **-1**。
     * `bbmodel2java.js` 会在生成的模型类头部提示是否需要返回 -1
     * （判据：俯仰分组的组旋转把局部 X 轴翻向 -X）。
     *
     * 该符号同时用于模型动画（RenderBaseTurret 传入的俯仰角）与炮口坐标换算（muzzlePos），
     * 两者必须一致，否则炮口会与模型倾斜方向脱节。
     * 渲染器在另一个包，故为 public。
     */
    public float getModelPitchSign() {
        return 1.0F;
    }

    @Override
    protected void initEntityAI() {
        // ===== 索敌：自研雷达扫描（与罗兰同一范式，mutex=0）=====
        // **不要改回原版 EntityAINearestAttackableTarget / 科技枪 TurretEntityAINearestAttackableTarget**：
        // 那条路走 EntityPredicate 且互斥位=1，在装了 DynamicStealth 这类"往实体 tasks 注入最高
        // 优先级常驻任务"的整合包里会被永久拦截 —— 现象就是炮塔完全不索敌。
        // 罗兰一直是自研扫描（mutex=0）所以正常；本基类原先照 BMPT 用原版 AI，现已统一为自研扫描。
        this.targetTasks.addTask(2, new TurretTargetSearchAI());

        // ===== 开火（同样 mutex=0）=====
        this.tasks.addTask(1, new TurretAttackAI());

        this.aiReady = true;
    }

    /**
     * 雷达扫描索敌 AI（与罗兰 AIRolandTargetSearch 同范式）：
     * 每 {@link #SCAN_INTERVAL} tick 扫描一次周围的 EntityLivingBase，取最近的有效目标。
     * 自研扫描的好处：不依赖原版 EntityPredicate 与互斥位，整合包里不会被其它 mod 的常驻任务挡住。
     */
    protected class TurretTargetSearchAI extends EntityAIBase {

        private int scanTimer = 0;
        /** 当前目标连续看不见的 tick 数（超过 UNSEEN_MEMORY_TICKS 就放弃换目标） */
        private int unseenTicks = 0;

        public TurretTargetSearchAI() {
            // mutex=0：见 initEntityAI 注释
            this.setMutexBits(0);
        }

        @Override
        public boolean shouldExecute() {
            return true;
        }

        @Override
        public void updateTask() {
            // 头瞄手动控制期间不自动索敌（朝向与开火都由玩家接管）
            if (EntityBaseTurret.this.manualAim) {
                if (EntityBaseTurret.this.turretTarget != null) {
                    EntityBaseTurret.this.turretTarget = null;
                    setAttackTarget(null);
                }
                this.unseenTicks = 0;
                return;
            }
            // 没电/红石不允许时：不索敌、不开火，直接清空目标（转向会在 onUpdate 里回正）
            if (!canFire()) {
                if (EntityBaseTurret.this.turretTarget != null) {
                    EntityBaseTurret.this.turretTarget = null;
                    setAttackTarget(null);
                }
                this.unseenTicks = 0;
                return;
            }
            if (this.scanTimer > 0) {
                --this.scanTimer;
                return;
            }
            this.scanTimer = SCAN_INTERVAL;

            // 已有目标：先看是否仍然合格（探测范围/俯仰/目标类型/红石），再看传感器还能不能探测到。
            // 与原版 EntityAITarget 一致：短暂丢失先留着（绕墙后会恢复），超过记忆窗口就放弃、重新索敌。
            EntityLivingBase current = EntityBaseTurret.this.turretTarget;
            if (current != null && !current.isDead && isSuitableTarget(current)
                    && TurretSensors.canDetectAny(EntityBaseTurret.this, EntityBaseTurret.this, current,
                            EntityBaseTurret.this.world.getTotalWorldTime())) {
                this.unseenTicks = 0;
                return;                           // 传感器仍能探测到 → 维持锁定
            }
            if (current != null && ++this.unseenTicks <= UNSEEN_MEMORY_TICKS) {
                return;                           // 短暂丢失：先留着
            }
            this.unseenTicks = 0;
            scanForTarget();
        }
    }

    /**
     * 扫描并锁定有效目标（无有效目标则清空），按本炮塔的**索敌方式**（视觉/红外/雷达）走
     * {@link TurretSensors} 的规则：
     * <ul>
     *   <li>探测范围：视觉 100 / 红外 100 / 雷达 400 格（不再用开火射程当索敌范围）</li>
     *   <li>探测条件：视觉=视线可达；红外=有热信号；雷达=空中目标 + 有接近率</li>
     *   <li>目标优先级：视觉/雷达取最近，红外取热源最大</li>
     * </ul>
     */
    protected void scanForTarget() {
        TurretSensorType sensor = getSensorType();
        double range = TurretSensors.maxRangeOf(this);
        if (range <= 0.0D) {
            if (this.turretTarget != null) {
                this.turretTarget = null;
                setAttackTarget(null);
            }
            return;
        }
        long now = this.world.getTotalWorldTime();
        AxisAlignedBB box = new AxisAlignedBB(
                this.posX - range, this.posY - range, this.posZ - range,
                this.posX + range, this.posY + range, this.posZ + range);
        // ===== 第一步：探测（传感器各自收集名单，先只做敌我识别/俯仰过滤）=====
        List<EntityLivingBase> candidates = this.world.getEntitiesWithinAABB(EntityLivingBase.class, box,
                e -> e != null && e.isEntityAlive() && isSuitableTarget(e));
        TurretSensorScan scan = TurretSensors.scan(this, this, candidates, now);
        // ===== 第二步：炮塔自己从名单里挑目标（策略见 TurretTargetSelector）=====
        EntityLivingBase best = TurretTargetSelector.pick(this, scan, this.turretTarget, getAttackRange());
        if (this.ticksExisted % 100 == 0) {
            TurretSensors.pruneTracks(now);
        }
        this.turretTarget = best;
        // 同步给原版字段（HUD/仇恨/击杀归属等仍能看到目标）；变化时由 setAttackTarget 打日志
        setAttackTarget(best);
    }

    // ==================================================================
    // 生命周期
    // ==================================================================

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.world.isRemote) {
            return;
        }
        TurretBaseTileEntMaster master = getMasterTile();
        if (master == null || !master.isFormed()) {
            this.turretTarget = null;
            this.setDead();
            return;
        }
        BlockPos mp = master.getPos();
        EnumFacing dir = master.getMultiblockDirection();
        this.setPosition(mp.getX() + 0.5D, mp.getY() + getAnchorHeight(), mp.getZ() + 0.5D);
        if (this.dataManager.get(FACING) != dir.getIndex()) {
            this.dataManager.set(FACING, dir.getIndex());
        }

        // ===== 转向：有目标且可开火时限速逼近瞄准方向，否则回正到结构方向 =====
        // 放在 onUpdate 而不是 AI 里：AI 的 shouldExecute 在能量不足时会返回 false，
        // 若把转向放进去，炮塔会僵在原地（BMPT 踩过的坑）。
        EntityLivingBase target = this.turretTarget;
        // 0.36.0：目标已经死亡就**立刻**清掉，不再"对着尸体转头/开火"。
        // 以前只在扫描 AI 重新扫描时才清理，中间会卡一段（表现为击杀后炮塔发愣/继续打空气）。
        if (target != null && (!target.isEntityAlive() || target.isDead)) {
            this.turretTarget = null;
            setAttackTarget(null);
            target = null;
        }
        if (this.manualFireCooldown > 0) {
            --this.manualFireCooldown;
        }
        // 头瞄控制：不索敌，朝向跟随玩家视线（限速转动，与自动索敌同一套手感）
        if (this.manualAim) {
            this.turretTarget = null;
            if (getAttackTarget() != null) {
                setAttackTarget(null);
            }
            if (canFire()) {
                this.turretYaw = approachAngle(this.turretYaw, this.manualAimYaw, getYawTurnSpeed());
                this.turretPitch = MathHelper.clamp(
                        approachAngle(this.turretPitch, this.manualAimPitch, getPitchTurnSpeed()),
                        -getPitchMaxUp(), getPitchMaxDown());
            } else {
                this.turretYaw = lerpAngle(this.turretYaw, yawForFacing(dir), 0.15F);
                this.turretPitch = lerpFloat(this.turretPitch, 0.0F, 0.15F);
            }
        } else if (target != null && canFire()) {
            float aimYaw = aimYawTo(target);
            this.turretYaw = approachAngle(this.turretYaw, aimYaw, getYawTurnSpeed());
            float aimPitch = aimPitchTo(aimPointOf(target));
            // 俯仰限幅：模型只能转到用户给的角度范围（仰角 -> 负 pitch，俯角 -> 正 pitch）
            this.turretPitch = MathHelper.clamp(
                    approachAngle(this.turretPitch, aimPitch, getPitchTurnSpeed()),
                    -getPitchMaxUp(), getPitchMaxDown());
        } else {
            this.turretYaw = lerpAngle(this.turretYaw, yawForFacing(dir), 0.15F);
            this.turretPitch = lerpFloat(this.turretPitch, 0.0F, 0.15F);
        }
        this.rotationYaw = yawForFacing(dir);
        this.rotationYawHead = this.turretYaw;
        this.rotationPitch = this.turretPitch;
        this.dataManager.set(TURRET_PITCH, this.turretPitch);

        // 心跳日志：确认实体在跑、AI 是否注册、有没有索敌，以及是否被能量/红石/弹药门控挡住。
        // 间隔 100 tick（5 秒）——以前是 400 tick（20 秒），短时间试炮（挂上卡片看两眼）根本等不到一行，
        // 排查时日志里什么都没有；现在挂上 5 秒内必有输出。开服 1 秒（tick=20）额外打一行，
        // 便于确认"实体确实起来了"。
        if (DEBUG_TURRET && (this.ticksExisted == 20 || this.ticksExisted % HEARTBEAT_INTERVAL == 0)) {
            double range = getAttackRange();
            int near = 0, pass = 0;
            if (range > 0.0D) {
                AxisAlignedBB box = new AxisAlignedBB(
                        this.posX - range, this.posY - range, this.posZ - range,
                        this.posX + range, this.posY + range, this.posZ + range);
                List<EntityLivingBase> all = this.world.getEntitiesWithinAABB(EntityLivingBase.class, box);
                near = all.size();
                for (EntityLivingBase e : all) {
                    if (isSuitableTarget(e)) {
                        pass++;
                    }
                }
            }
            TGCEAddon.getLogger().info("[debug][炮塔] " + this.turretType
                    + " tick=" + this.ticksExisted
                    + " 索敌=" + TurretSensors.activeSensors(this)
                    + " AI已注册=" + this.aiReady
                    + " 目标=" + (target != null ? target.getName() : "无")
                    + " 附近生物=" + near + " 通过筛选=" + pass
                    + " 能量=" + master.getEnergyStorage().getEnergyStored()
                    + " 已成形=" + master.isFormed()
                    + " 红石允许=" + isRedstoneAllowed()
                    + " canFire=" + canFire()
                    + " 射程=" + range
                    + describeAmmo());
        }
    }

    /**
     * 心跳日志里的弹药描述（默认空）。带弹药的炮塔覆写它，
     * 让"为什么不开火"一眼可见——没有弹药是**堵在子类 tryFire 里的**，
     * 基类的 canFire() 看不到这一层。
     */
    protected String describeAmmo() {
        return "";
    }

    /**
     * 是否满足开火前置条件：红石需求满足 + 基座有能量（与 BMPT/罗兰 同口径）。
     * 具体每次射击扣多少 RF 由子类的 tryFire 用 {@code master.consumeTurretPower(n)} 负责。
     */
    protected boolean canFire() {
        TurretBaseTileEntMaster master = getMasterTile();
        return master != null && master.isFormed()
                && master.getEnergyStorage().getEnergyStored() > 0
                && isRedstoneAllowed();
    }

    /**
     * 索敌状态变化时打一条日志（便于确认"炮塔到底有没有在索敌"）。
     * 只在目标变化时输出，不刷屏；附带开火前置条件的状态，一次测试即可定位是
     * 没索敌、还是被能量/红石门控挡住。
     */
    @Override
    public void setAttackTarget(EntityLivingBase target) {
        EntityLivingBase old = this.getAttackTarget();
        super.setAttackTarget(target);
        if (!this.world.isRemote && old != target) {
            TurretBaseTileEntMaster master = getMasterTile();
            if (target == null) {
                TGCEAddon.getLogger().info("[debug][炮塔] " + this.turretType + " 失去目标 (master@"
                        + this.masterPos + ")");
            } else {
                TGCEAddon.getLogger().info("[debug][炮塔] " + this.turretType + " 锁定目标 "
                        + target.getName() + " 距离="
                        + String.format("%.1f", MathHelper.sqrt(target.getDistanceSq(this)))
                        + " 索敌=" + TurretSensors.activeSensors(this)
                        + " 能量=" + (master != null ? master.getEnergyStorage().getEnergyStored() : -1)
                        + " 已成形=" + (master != null && master.isFormed())
                        + " 红石允许=" + isRedstoneAllowed()
                        + " canFire=" + canFire());
            }
        }
    }

    // ==================================================================
    // 索敌过滤（与 BMPT 同口径）
    // ==================================================================

    /**
     * 传感器能否感知到该目标（0.31.0 新增的接线口，**当前不改变任何行为**）。
     *
     * <p>每种索敌方式里"看得见"的定义不同：</p>
     * <ul>
     *   <li><b>视觉 VISUAL</b>：射程内 + 看得到 —— 现有实现已由 {@code canEntityBeSeen} 覆盖，这里直接 true。</li>
     *   <li><b>红外 INFRARED</b>：目标必须有红外信号（热源）；待实现，接 {@code tracking/HeatSourceManager}。</li>
     *   <li><b>雷达 RADAR</b>：目标必须有雷达回波；待实现（当前为占位）。</li>
     *   <li><b>雷达信号 RADAR_SIGNAL / 玩家指导 PLAYER_GUIDED</b>：被动引导，不自己搜索，由外部写入目标；待实现。</li>
     * </ul>
     *
     * <p>下一步实现索敌机制时，只改这一个方法（或各炮塔对它的覆写），索敌链路的其余部分不用动。</p>
     */
    protected boolean canSensorPerceive(EntityLivingBase target) {
        // TODO(索敌机制 0.32.0)：红外/雷达/两种被动在这里分支；视觉维持现状
        return true;
    }

    protected boolean isSuitableTarget(EntityLivingBase entity) {
        if (entity == null || !entity.isEntityAlive()) {
            return false;
        }
        // 不攻击其他炮塔
        if (entity instanceof ITurretEntity) {
            return false;
        }
        // 传感器能不能感知到它（视觉=看得到 / 红外=有热信号 / 雷达=有回波；见 canSensorPerceive）
        if (!canSensorPerceive(entity)) {
            return false;
        }
        if (!isRedstoneAllowed()) {
            return false;
        }
        // 探测距离按**索敌方式**算（视觉/红外 100、雷达 400），开火距离仍由 getAttackRange() 在开火 AI 里限制
        double range = TurretSensors.maxRangeOf(this);
        if (entity.getDistanceSq(this) > range * range) {
            return false;
        }
        // 俯仰够不着的目标不锁定：锁定只会让炮塔空转抖动（同 BMPT）
        float reqPitch = aimPitchTo(aimPointOf(entity));
        if (reqPitch < -getTargetPitchMaxUp() || reqPitch > getTargetPitchMaxDown()) {
            return false;
        }
        // 敌对生物：是否攻击由 GUI 按钮「是否攻击敌对生物」控制（0.38.0，默认开）
        if (entity instanceof IMob) {
            TurretBaseTileEntMaster m = getMasterTile();
            return m == null || m.getAttackMobs();
        }
        TurretBaseTileEntMaster master = getMasterTile();
        if (master == null) {
            return false;
        }
        // 玩家：自然结构/模组生成的炮塔视为敌对建筑打一切玩家；玩家放置的按 PVP 设置与所有者
        if (entity instanceof EntityPlayer) {
            UUID plyId = ((EntityPlayer) entity).getGameProfile().getId();
            if (plyId == null) {
                return false;
            }
            if (!master.isPlayerPlaced()) {
                return true;
            }
            UUID owner = master.getOwner();
            if (owner == null) {
                return true;
            }
            byte pvp = master.getPvpSetting();
            if (pvp == 0) {
                return false;
            }
            return !owner.equals(plyId) && TGNpcFactions.shouldAttack(owner, plyId, pvp);
        }
        // 动物：按 GUI 的"攻击动物"开关
        if (master.attackAnimals && entity instanceof IAnimals) {
            if (entity instanceof EntityTameable) {
                return !((EntityTameable) entity).isTamed();
            }
            if (entity instanceof EntityHorse) {
                return !((EntityHorse) entity).isTame();
            }
            if (entity instanceof IEntityOwnable) {
                return ((IEntityOwnable) entity).getOwner() == null;
            }
            return true;
        }
        return false;
    }

    // ==================================================================
    // 瞄准与炮口
    // ==================================================================

    /** 目标瞄准点（中心 + 半眼高，与科技枪弹道取向一致） */
    protected Vec3d aimPointOf(EntityLivingBase target) {
        return new Vec3d(target.posX, target.posY + target.getEyeHeight() * 0.5D, target.posZ);
    }

    /** 瞄准给定点所需的水平角（度，MC yaw 语义） */
    protected float aimYawTo(Vec3d aim) {
        return (float) (MathHelper.atan2(aim.z - this.posZ, aim.x - this.posX) * 180.0D / Math.PI) - 90.0F;
    }

    protected float aimYawTo(EntityLivingBase target) {
        return aimYawTo(aimPointOf(target));
    }

    /** 瞄准给定点所需的俯仰角（度，负=抬头、正=低头；与 EntityLookHelper.updateLook 同式） */
    protected float aimPitchTo(Vec3d aim) {
        double dx = aim.x - this.posX;
        double dz = aim.z - this.posZ;
        double dy = aim.y - (this.posY + this.getEyeHeight());
        double dist = MathHelper.sqrt(dx * dx + dz * dz);
        return (float) (-(MathHelper.atan2(dy, dist) * 180.0D / Math.PI));
    }

    /**
     * 从**任意世界点**瞄准目标点所需的 {yaw, pitch}（度）。
     *
     * 开火必须用它逐炮口计算，不能用炮塔当前朝向（turretYaw/turretPitch）：
     * 朝向允许 {@link #YAW_ALIGN_TOLERANCE} 度的对准误差，且多管炮塔的炮口相距 1~2 格，
     * 若各管平行射出（都用同一个朝向），每根管子都会整体偏出目标 —— 表现为"命中率低"。
     */
    protected static float[] aimAnglesFrom(double fromX, double fromY, double fromZ, Vec3d aim) {
        double dx = aim.x - fromX;
        double dy = aim.y - fromY;
        double dz = aim.z - fromZ;
        float yaw = (float) (MathHelper.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
        float pitch = (float) (-(MathHelper.atan2(dy, MathHelper.sqrt(dx * dx + dz * dz)) * 180.0D / Math.PI));
        return new float[]{yaw, pitch};
    }

    // ==================================================================
    // 头瞄手动控制（0.33.0）
    // ==================================================================

    /**
     * 让炮塔瞄准世界中的某个点（头瞄控制器每 tick 调用）。
     *
     * <p>进入手动模式后：不再自动索敌、AI 不开火；朝向在
     * {@link #onUpdate()} 里限速转向这个角度。要恢复自动索敌调用 {@link #clearManualAim()}。</p>
     */
    @Override
    public void setManualAimTo(Vec3d worldPoint) {
        this.manualAim = true;
        this.manualAimYaw = aimYawTo(worldPoint);
        this.manualAimPitch = aimPitchTo(worldPoint);
    }

    /** 退出头瞄手动控制，恢复自动索敌 */
    @Override
    public void clearManualAim() {
        this.manualAim = false;
    }

    @Override
    public boolean isManualAim() {
        return this.manualAim;
    }

    /**
     * 头瞄手动开火：**按方向射击**，不需要锁定实体。
     *
     * <p>做法：把玩家视线落点夹到本炮塔射程内，构造一个不进世界的虚拟瞄点
     * （{@link EntityAimPoint}）交给原有的 {@link #tryFire(EntityLivingBase)} ——
     * 各炮塔的炮弹/光束逻辑完全复用，命中谁由弹道碰撞决定。</p>
     *
     * <p>自己维护冷却（{@code getFireCooldown()}），与 AI 的射击间隔互不干扰。</p>
     */
    @Override
    public IManualAimTurret.FireResult manualFireAt(Vec3d aimPoint) {
        if (!this.manualAim || aimPoint == null) {
            return IManualAimTurret.FireResult.BLOCKED;
        }
        if (!canFire()) {
            TurretBaseTileEntMaster m = getMasterTile();
            TGCEAddon.getLogger().debug("[头瞄][炮塔] {} 无法开火: 成形={} 能量={} 红石允许={}",
                    this.turretType, m != null && m.isFormed(),
                    m != null ? m.getEnergyStorage().getEnergyStored() : -1, isRedstoneAllowed());
            return IManualAimTurret.FireResult.BLOCKED;
        }
        Vec3d point = clampAimToRange(aimPoint);

        // 1) 副武器（例如 M1 的机枪）：各自维护冷却，不受主武器冷却影响
        boolean fired = manualFireExtra(point);

        // 2) 主武器：走本炮塔的射击间隔
        if (this.manualFireCooldown > 0) {
            return fired ? IManualAimTurret.FireResult.FIRED : IManualAimTurret.FireResult.COOLDOWN;
        }
        if (tryFire(new EntityAimPoint(this.world, point))) {
            this.manualFireCooldown = Math.max(1, getFireCooldown());
            return IManualAimTurret.FireResult.FIRED;
        }
        TGCEAddon.getLogger().debug("[头瞄][炮塔] {} tryFire 返回 false（多半是弹药/能量不足）", this.turretType);
        return fired ? IManualAimTurret.FireResult.FIRED : IManualAimTurret.FireResult.BLOCKED;
    }

    /**
     * 手动开火时的**副武器**（默认没有）。子类覆写即可让副武器跟着头瞄一起打，
     * 例如 M1 的机枪：自己维护冷却，不占用主炮的射击间隔。
     *
     * @return 是否真的打出去了
     */
    protected boolean manualFireExtra(Vec3d aimPoint) {
        return false;
    }

    /** 把任意瞄准点夹到本炮塔射程内（手动开火按方向射击时用，避免瞄点远到打不到） */
    protected Vec3d clampAimToRange(Vec3d aimPoint) {
        Vec3d from = new Vec3d(this.posX, this.posY + this.getEyeHeight(), this.posZ);
        Vec3d dir = aimPoint.subtract(from);
        double len = dir.lengthVector();
        double max = getAttackRange() > 0.0D ? getAttackRange() * 0.95D : 128.0D;
        return (len > max && len > 1.0E-4D) ? from.add(dir.scale(max / len)) : aimPoint;
    }

    /** 开火诊断（受 DEBUG_TURRET 控制、每 10 tick 最多一行）：炮口→目标距离 vs 实际弹道距离，用于判断是否命中 */
    protected void logShot(EntityLivingBase target, Vec3d aim, double[] muzzle, double beamDistance) {
        if (!DEBUG_TURRET || this.ticksExisted % 10 != 0) {
            return;
        }
        double dx = aim.x - muzzle[0];
        double dy = aim.y - muzzle[1];
        double dz = aim.z - muzzle[2];
        double muzzleToTarget = Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean hit = beamDistance >= muzzleToTarget - 0.75D;   // 弹道长度接近"到目标"即为命中（否则是打在方块上）
        TGCEAddon.getLogger().info("[debug][炮塔] " + this.turretType + " 开火 目标=" + target.getName()
                + " 目标距离=" + String.format("%.1f", Math.sqrt(target.getDistanceSq(this)))
                + " 炮口→目标=" + String.format("%.2f", muzzleToTarget)
                + " 弹道=" + String.format("%.2f", beamDistance)
                + " 命中=" + (hit ? "是" : "否"));
    }

    /**
     * 模型像素坐标 → 世界坐标。**必须复刻渲染器的变换**，否则光束不会从模型炮口出来：
     * 渲染器 = translate(实体) → translate(0, RENDER_TRANSLATE_PX/16, 0) → scale(-1,-1,1) → rotate(yaw-180)
     * 与 EntityRolandTurret.getMuzzlePos 同式（该实现是权威参照）。
     *
     * @param muzzlePx 炮口在 **Java 模型空间**的像素坐标（= bbmodel 坐标经 A(x,y,z)=(-x,24-y,z) 变换）
     * @param pivotPx  俯仰旋转中心（同为 Java 模型空间像素；俯仰角为 0 时不影响结果）
     */
    protected double[] muzzlePos(float[] muzzlePx, float[] pivotPx) {
        float p = (float) Math.toRadians(this.turretPitch * getModelPitchSign());
        float cosP = MathHelper.cos(p);
        float sinP = MathHelper.sin(p);
        float lx = pivotPx[0], ly = pivotPx[1], lz = pivotPx[2];
        float mx = muzzlePx[0], my = muzzlePx[1], mz = muzzlePx[2];
        float dy = my - ly;
        float dz = mz - lz;
        float y3 = ly + (dy * cosP - dz * sinP);
        float z3 = lz + (dy * sinP + dz * cosP);

        float angle = (float) Math.toRadians(this.turretYaw - 180.0F);
        float cos = MathHelper.cos(angle);
        float sin = MathHelper.sin(angle);
        double wx = -((mx / 16.0D) * cos + (z3 / 16.0D) * sin);
        double wz = -((mx / 16.0D) * sin - (z3 / 16.0D) * cos);
        double wy = (RENDER_TRANSLATE_PX - y3) / 16.0D;
        return new double[]{this.posX + wx, this.posY + wy, this.posZ + wz};
    }

    /**
     * 把实体临时摆到指定世界点并同步朝向，供"以射手为基准"的科技枪弹丸构造器使用
     * （科技枪激光/特斯拉弹**在构造时就 raycast 完伤害**，起始点事后无法修正）。
     *
     * 科技枪起始点 = (shooter.x, shooter.y + eyeHeight - 0.1, shooter.z)，故补偿量 = -eyeHeight + 0.1。
     * 用完必须调用 {@link #restoreFromMuzzle} 复位，否则实体本 tick 的位置会错。
     */
    protected void alignToMuzzleForSpawn(double[] muzzle, float aimYaw, float aimPitch) {
        this.setPosition(muzzle[0], muzzle[1] - this.getEyeHeight() + 0.1D, muzzle[2]);
        this.rotationYawHead = aimYaw;
        this.rotationPitch = aimPitch;
    }

    /** 与 {@link #alignToMuzzleForSpawn} 配对的位置复位 */
    protected void restoreFromMuzzle(double x, double y, double z) {
        this.setPosition(x, y, z);
    }

    // ==================================================================
    // 弹药（按发数扣除：每 N 发消耗一个）
    // ==================================================================

    /**
     * 每 shotsPerItem 发消耗一个指定弹药（当前无炮塔使用；新炮塔若要弹药可直接调用）。
     *
     * @return false 表示"该扣弹药但槽里没有" → 本次不开火；true 表示可以开火
     */
    protected boolean consumeAmmoEvery(int shotsPerItem, ItemStack template) {
        TurretBaseTileEntMaster master = getMasterTile();
        if (master == null) {
            return false;
        }
        if (this.ammoShotCounter + 1 >= shotsPerItem) {
            if (!master.hasAmmo(template)) {
                return false;
            }
            if (!master.consumeAmmo(template)) {
                return false;
            }
            this.ammoShotCounter = 0;
            return true;
        }
        this.ammoShotCounter++;
        return true;
    }

    // ==================================================================
    // 开火 AI
    // ==================================================================

    /** 通用开火 AI：节流 + 对准检查 + 视线检查，实际弹丸生成交给 {@link #tryFire} */
    protected class TurretAttackAI extends EntityAIBase {

        private int cooldown = 0;
        /** 当前目标弹道被方块持续遮挡的 tick 数（超过阈值就放弃该目标） */
        private int blockedTicks = 0;
        /** 已经"对准并可见"连续保持的 tick 数：满 {@link #getAimSettleTicks()} 才开火 */
        private int aimSettleTicks = 0;

        public TurretAttackAI() {
            // mutex=0：整合包里其他 mod 会往 tasks 注入最高优先级常驻任务，
            // 带互斥位的 AI 会被 canUse 永久拦截、永远不开火（历史问题，勿改）
            this.setMutexBits(0);
        }

        @Override
        public boolean shouldExecute() {
            // 用炮塔自己的目标字段（见 turretTarget 注释）：外部 mod 清空原版目标不影响开火
            EntityLivingBase target = turretTarget;
            if (target == null || !canFire()) {
                return false;
            }
            // 0.36.0：目标已死就不开火（否则会朝尸体继续打，直到下一 tick 被清理）
            if (!target.isEntityAlive() || target.isDead) {
                return false;
            }
            double range = getAttackRange();
            return target.getDistanceSq(EntityBaseTurret.this) <= range * range;
        }

        @Override
        public void resetTask() {
            this.cooldown = 0;
            this.aimSettleTicks = 0;
        }

        @Override
        public void updateTask() {
            EntityLivingBase target = turretTarget;
            if (target == null) {
                this.blockedTicks = 0;
                this.aimSettleTicks = 0;
                return;
            }
            if (this.cooldown > 0) {
                --this.cooldown;
                this.aimSettleTicks = 0;
                return;
            }
            // 水平对准检查：转动过程中不开火（否则光束随炮塔扫出去）
            float aimYaw = aimYawTo(target);
            if (Math.abs(MathHelper.wrapDegrees(turretYaw - aimYaw)) > YAW_ALIGN_TOLERANCE) {
                this.aimSettleTicks = 0;
                return;
            }
            // 俯仰对准检查：俯仰也在限速转动，未对准就开火会让光束脱离炮口指向
            float aimPitch = aimPitchTo(aimPointOf(target));
            float wantPitch = MathHelper.clamp(aimPitch, -getPitchMaxUp(), getPitchMaxDown());
            if (Math.abs(MathHelper.wrapDegrees(turretPitch - wantPitch)) > PITCH_ALIGN_TOLERANCE) {
                this.aimSettleTicks = 0;
                return;
            }
            // 传感器还能探测到才开火（0.35.3）：视觉=视线可达；红外=热信号（玻璃/树叶不挡）；
            // 雷达=只要还有雷达回波（无视遮挡）。以前这里是硬编码 canEntityBeSeen，
            // 导致红外/雷达明明锁定了目标却永远不扣扳机（叶子/玻璃后面的目标"只转头不开火"）。
            if (!TurretSensors.canDetectAny(EntityBaseTurret.this, EntityBaseTurret.this, target,
                    EntityBaseTurret.this.world.getTotalWorldTime())) {
                this.aimSettleTicks = 0;
                return;
            }
            // 弹道通视检查：炮口到瞄准点的直线上若有方块，光速弹丸会打在方块上（实测日志里"弹道 < 炮口→目标"）。
            // 挡住就停火；持续被挡 BLOCKED_GIVEUP_TICKS 则**放弃该目标**，让扫描去找看得见打得着的目标。
            if (isShotBlocked(target)) {
                this.aimSettleTicks = 0;
                if (++this.blockedTicks > BLOCKED_GIVEUP_TICKS) {
                    this.blockedTicks = 0;
                    EntityBaseTurret.this.turretTarget = null;
                    setAttackTarget(null);
                }
                return;
            }
            this.blockedTicks = 0;
            // 目标跑出射程就丢弃（换更近的目标），避免空转跟随
            double range = getAttackRange();
            if (target.getDistanceSq(EntityBaseTurret.this) > range * range) {
                this.aimSettleTicks = 0;
                EntityBaseTurret.this.turretTarget = null;
                setAttackTarget(null);
                return;
            }
            // 对准并保持：要求连续这么多 tick 都满足对准/可见/通视才开火。
            // 目的：转向是限速的，刚进容差时炮口其实还在动，立刻开火看起来像"甩狙"；
            // 蓄够 tick 再打，视觉上就是"稳稳瞄住了再开炮"。0 = 老行为（进容差即开火）。
            int settle = getAimSettleTicks();
            if (settle > 0 && ++this.aimSettleTicks < settle) {
                return;
            }
            if (tryFire(target)) {
                this.aimSettleTicks = 0;
                this.cooldown = getFireCooldown();
            }
        }
    }

    /**
     * 开火前要求"瞄准保持"多少 tick（默认 0 = 进对准容差即可开火）。
     * 普通炮塔覆写为 5：炮口停稳再打，避免看起来像甩狙。
     * 注意这会把实际射速拉长（冷却 + 保持时间），短冷却炮塔不要随手打开。
     */
    protected int getAimSettleTicks() {
        return 0;
    }

    /**
     * 炮口（用眼睛位置近似）到目标瞄准点的直线是否被方块挡住。
     * 比 {@code canEntityBeSeen}（眼→眼）更贴近真实弹道：激光/闪电是命中即判定的光束，
     * 打中了中间的方块就完全打不到目标。
     */
    /**
     * 弹道是否被方块挡住（0.35.3 起按索敌方式区分）：
     * <ul>
     *   <li><b>视觉</b>：任何方块都算挡住（原版行为）</li>
     *   <li><b>红外</b>：只有**不透明方块与液体**算挡住；玻璃、树叶这类透明方块不挡
     *       （与热信号穿透规则一致，见 {@link TurretSensors#hasHeatSight}）</li>
     *   <li><b>雷达</b>：不因遮挡拒绝开火（雷达本来就无视地形，能否命中交给弹道碰撞）</li>
     * </ul>
     */
    protected boolean isShotBlocked(EntityLivingBase target) {
        // 用"真正探测到它的那一路传感器"决定遮挡规则（0.39.0 传感器叠加后不能再只看主传感器）
        TurretSensorType sensor = TurretSensors.detectingSensor(this, this, target,
                this.world.getTotalWorldTime());
        if (sensor == TurretSensorType.RADAR) {
            return false;
        }
        if (sensor == TurretSensorType.INFRARED) {
            return !TurretSensors.hasHeatSight(this, target);
        }
        Vec3d from = new Vec3d(this.posX, this.posY + this.getEyeHeight(), this.posZ);
        RayTraceResult hit = this.world.rayTraceBlocks(from, aimPointOf(target), false, true, false);
        return hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK;
    }

    // ==================================================================
    // 基础覆写
    // ==================================================================

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(FACING, EnumFacing.SOUTH.getIndex());
        this.dataManager.register(TURRET_PITCH, 0.0F);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.0D);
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

    // ==================================================================
    // ITurretEntity
    // ==================================================================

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

    /**
     * 实际生效的索敌方式（0.35.0）：装了雷达/红外传感器模块就以模块为准，
     * 否则用注册表里该炮塔类型的默认值。见 {@link TurretSensors#resolve}。
     */
    @Override
    public TurretSensorType getSensorType() {
        return TurretSensors.resolve(this);
    }
    public String getTurretType() {
        return this.turretType;
    }

    /**
     * 升级槽里是否装了炮塔升级卡。
     *
     * 升级卡是**单一通用卡**（0.26.1 起）：装了卡就由本实体自行解锁它的专属强化，
     * 具体解锁什么由各子类的 {@code fireWeapon()/getFireCooldown()/getAimPoint()} 决定。
     */
    protected boolean hasUpgrade() {
        TurretBaseTileEntMaster master = getMasterTile();
        return master != null && master.hasUpgrade();
    }

    // ==================================================================
    // 工具方法
    // ==================================================================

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

    // ==================================================================
    // NBT 持久化
    // ==================================================================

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
        // turretType 是 final 且由构造器给定（写进 NBT 只为排障），不再从 NBT 覆盖
    }
}
