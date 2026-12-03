package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.IAnimationTickable;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.builder.AnimationBuilder;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;

import java.util.UUID;

/**
 * 无畏机甲伙伴（v2 重建，M1 骨架）。
 *
 * <p>实体只做装配：数据同步、交互、生命周期。行为逻辑拆在
 * {@link PartnerAnimator}（动画状态机）、{@link PartnerLowerBody}（M3）、
 * {@link PartnerAim}（M2）、{@link PartnerWeapons}（M4+）。</p>
 *
 * <h3>M1 范围</h3>
 * <ul>
 *   <li>召唤 / 收回（召唤器右键方块生成，手持召唤器 Shift+右键收回）</li>
 *   <li>跟随 / 留守（Shift+右键切换）</li>
 *   <li>idle / walk 动画（移动滞回 8 tick）</li>
 *   <li>下半身仅移动时转向（M3 细化）</li>
 * </ul>
 */
public class EntityDreadnoughtPartner extends net.minecraft.entity.EntityCreature
        implements IAnimatable, IAnimationTickable {

    // ==================== 同步数据 ====================
    public static final int MODE_FOLLOW = 0;
    public static final int MODE_STAY = 1;

    private static final DataParameter<Integer> DATA_MOVE_ANIM = EntityDataManager.createKey(
            EntityDreadnoughtPartner.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> DATA_COMBAT_ANIM = EntityDataManager.createKey(
            EntityDreadnoughtPartner.class, DataSerializers.VARINT);
    private static final DataParameter<Float> DATA_AIM_YAW = EntityDataManager.createKey(
            EntityDreadnoughtPartner.class, DataSerializers.FLOAT);
    private static final DataParameter<Float> DATA_AIM_PITCH = EntityDataManager.createKey(
            EntityDreadnoughtPartner.class, DataSerializers.FLOAT);
    private static final DataParameter<Boolean> DATA_FLAME_ACTIVE = EntityDataManager.createKey(
            EntityDreadnoughtPartner.class, DataSerializers.BOOLEAN);
    /** 身体绝对朝向（0.64.0）：绕开原版朝向同步阈值（约 11° 才发一次包），用于平滑渲染 */
    private static final DataParameter<Float> DATA_BODY_YAW = EntityDataManager.createKey(
            EntityDreadnoughtPartner.class, DataSerializers.FLOAT);
    /** 是否有瞄准目标（客户端据此决定是否做上半身补偿，0.63.1） */
    private static final DataParameter<Boolean> DATA_HAS_TARGET = EntityDataManager.createKey(
            EntityDreadnoughtPartner.class, DataSerializers.BOOLEAN);

    private final AnimationFactory factory = new AnimationFactory(this);
    private final PartnerAnimator animator = new PartnerAnimator(this);
    private final PartnerAim aim = new PartnerAim(this);
    private final PartnerLowerBody lowerBody = new PartnerLowerBody(this);
    private final PartnerWeapons weapons = new PartnerWeapons(this);

    /**
     * 身体朝向（服务端权威，0.65.0）。
     *
     * <p>为什么不用 {@code rotationYaw}：原版实体 yaw 同步有约 11° 的阈值，
     * 慢速转身时客户端会"卡几秒突然跳一段"。所以把 {@code rotationYaw} 冻结（不再改），
     * 朝向完全用本字段 + DataParameter 同步 + 客户端帧插值，渲染也全部在骨骼层完成。</p>
     */
    public float bodyYaw = 0.0F;

    /** 下半身转身动画剩余 tick（M6 播 turn_step 用，M3 只负责置位） */
    public int turnTicks;

    private int mode = MODE_FOLLOW;
    private UUID ownerId;
    private double prevPosX;
    private double prevPosZ;
    /** 移动滞回计数（PartnerAnimator 读写，包内可见） */
    int movingHoldTicks;

    /** 交互节流：1.12.2 按住右键时客户端每 tick 发一次实体交互包（0.57.3） */
    private long lastInteractTick = -1000L;
    private static final int INTERACT_COOLDOWN_TICKS = 10;

    // M2/M4 占位：瞄准与武器模块接入点
    public float aimYaw = 0.0F;
    public float aimPitch = 0.0F;
    public boolean flameActive = false;

    // ==================== 渲染缓存（0.94.3，客户端专用）====================
    //
    // ⚠️ 这些字段必须放在**实体**上，不能放在 DreadnoughtModel 上。
    // GeckoLib 的模型实例由渲染器持有、全类实体共用（DreadnoughtRenderer 里 new 一次），
    // 把平滑量存在模型上会导致同屏多台机甲每帧互相覆盖 → 平滑失效、渲染抽搐。
    // 炮塔族（EntityBaseTurret）一直是这个做法，这里对齐。

    /** 平滑追踪 getBodyYaw() 的渲染角度（度） */
    public float renderBodyYaw = 0.0F;
    /** 平滑追踪上半身相对角（度） */
    public float renderTorsoRel = 0.0F;
    /** 平滑追踪 getAimPitch()（度） */
    public float renderPitch = 0.0F;
    /** 是否已完成首帧初始化（首帧直接对齐，不做平滑） */
    public boolean renderInit = false;

    public EntityDreadnoughtPartner(World world) {
        super(world);
        this.setSize(1.8F, 4.2F);   // 0.67.1 收窄：2.6 宽在树林/门口容易卡住寻路
        this.experienceValue = 0;
        // 0.67.0：**不再替换 MoveHelper**。原版 MoveHelper 会把 rotationYaw 拉向寻路方向，
        // 而 travel() 依赖 rotationYaw 决定移动方向 —— 替换掉或每 tick 覆盖都会让寻路失效
        // （实测 motion≈0，机甲原地蹭/绕圈）。视觉平滑改由客户端渲染层帧插值处理。
        this.bodyYaw = this.rotationYaw;
    }

    public EntityDreadnoughtPartner(World world, EntityPlayer owner) {
        this(world);
        this.ownerId = owner.getUniqueID();
        this.setPosition(owner.posX, owner.posY, owner.posZ);
        this.rotationYaw = owner.rotationYaw;
        this.prevPosX = owner.posX;
        this.prevPosZ = owner.posZ;
    }

    // ==================== 注册 ====================

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(DATA_MOVE_ANIM, PartnerAnimator.ANIM_IDLE);
        this.dataManager.register(DATA_COMBAT_ANIM, PartnerAnimator.ANIM_IDLE);
        this.dataManager.register(DATA_AIM_YAW, 0.0F);
        this.dataManager.register(DATA_AIM_PITCH, 0.0F);
        this.dataManager.register(DATA_FLAME_ACTIVE, false);
        this.dataManager.register(DATA_HAS_TARGET, false);
        this.dataManager.register(DATA_BODY_YAW, 0.0F);
    }

    @Override
    protected void initEntityAI() {
        // v2：不挂 EntityAIWander / EntityAILookIdle（它们会改写 rotationYaw，是上轮"身体自转"的元凶）。
        // 移动由 onUpdate 里对 owner 的导航完成，朝向由 PartnerLowerBody 统一控制。
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        this.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(300.0D);
        this.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(DreadnoughtRig.MOVE_SPEED);
        this.getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0D);
        this.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(DreadnoughtRig.TARGET_RANGE);
    }

    // ===================== 动画 =====================

    @Override
    public void registerControllers(AnimationData data) {
        data.addAnimationController(new AnimationController<>(this, "movement", 3, this::movementPredicate));
        // 0.81.4：transition 必须为 0。
        // spin_down 结束时 roll 角度是 360°，而"无动画"时骨骼默认是 0°；
        // 有 transition 时 GeckoLib 会在两者之间插值 → 反向转一整圈（用户看到的"快速往回转一圈"）。
        // 360° 与 0° 视觉上完全相同，所以不插值反而无感。
        data.addAnimationController(new AnimationController<>(this, "combat", 0, this::combatPredicate));
    }

    /**
     * 移动通道谓词（0.60.1 补全）：按同步过来的状态选动画。
     *
     * <p>0.60.0 加了转身状态但这里只判断了 ANIM_WALK，导致 turn/turn_start/
     * walk_start/walk_stop 全部落到 idle —— 转身动画"不出来"就是这个原因。</p>
     */
    private <E extends IAnimatable> PlayState movementPredicate(AnimationEvent<E> event) {
        AnimationController<?> c = event.getController();

        // 0.65.2：walk 播放倍速跟随**实际移动速度**。
        // 固定 1.0 倍速时，8 格/秒的位移 vs walk 动画 2.4 秒一个循环 → 严重滑步（看起来像平移）。
        double speed = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ) * 20.0D;
        double walkSpeed = net.minecraft.util.math.MathHelper.clamp(
                speed / DreadnoughtRig.WALK_ANIM_BASE_SPEED,
                DreadnoughtRig.WALK_ANIM_MIN_SPEED, DreadnoughtRig.WALK_ANIM_MAX_SPEED);

        switch (this.getMoveAnim()) {
            case PartnerAnimator.ANIM_TURN_START:
                c.setAnimationSpeed(1.0D);
                c.setAnimation(new AnimationBuilder().playOnce(DreadnoughtRig.ANIM_TURN));
                break;
            case PartnerAnimator.ANIM_TURN:
                c.setAnimationSpeed(1.0D);
                c.setAnimation(new AnimationBuilder().loop(DreadnoughtRig.ANIM_TURN_STEP));
                break;
            case PartnerAnimator.ANIM_TURN_END:
                c.setAnimationSpeed(1.0D);
                c.setAnimation(new AnimationBuilder().playOnce(DreadnoughtRig.ANIM_WALK_STOP));
                break;
            case PartnerAnimator.ANIM_WALK_START:
                c.setAnimationSpeed(walkSpeed);
                c.setAnimation(new AnimationBuilder().playOnce(DreadnoughtRig.ANIM_WALK_START));
                break;
            case PartnerAnimator.ANIM_WALK:
                c.setAnimationSpeed(walkSpeed);
                c.setAnimation(new AnimationBuilder().loop(DreadnoughtRig.ANIM_WALK));
                break;
            case PartnerAnimator.ANIM_WALK_STOP:
                c.setAnimationSpeed(walkSpeed);
                c.setAnimation(new AnimationBuilder().playOnce(DreadnoughtRig.ANIM_WALK_STOP));
                break;
            default:
                c.setAnimation(new AnimationBuilder().loop(DreadnoughtRig.ANIM_IDLE));
                break;
        }
        return PlayState.CONTINUE;
    }

    /**
     * 战斗通道：机炮三段旋转（起转 -> 持续转动 -> 停转）。
     *
     * <h3>0.81.3：停转结束不再 STOP</h3>
     * <p>之前 IDLE 状态返回 {@code PlayState.STOP}，会立刻清空该通道的动画 →
     * 枪管/滚轴这些骨骼回到"无动画驱动"的默认姿态 = 用户看到的"抖回去"。</p>
     * <p>现在：{@code spin_down} 用 {@code playAndHold} 停在最后一帧（静止姿态），
     * IDLE 时也返回 CONTINUE 保持该姿态。只有从没播过动画时通道才是空的。</p>
     */
    private <E extends IAnimatable> PlayState combatPredicate(AnimationEvent<E> event) {
        AnimationController<?> c = event.getController();
        switch (this.getCombatAnim()) {
            case PartnerAnimator.ANIM_SPIN_UP:
                c.setAnimation(new AnimationBuilder().playOnce(DreadnoughtRig.ANIM_SPIN_UP));
                break;
            case PartnerAnimator.ANIM_FIRE:
                c.setAnimation(new AnimationBuilder().loop(DreadnoughtRig.ANIM_MAIN_GUN_FIRE));
                break;
            case PartnerAnimator.ANIM_SPIN_DOWN:
                // 0.81.4：用 playOnce（不用 playAndHold）。
                // spin_down 动画本身就是"0° → 360°"整一圈，结束角度 360° ≡ 0°，
                // 播完后骨骼回默认 0° 视觉上完全相同 → 不会有任何跳动。
                c.setAnimation(new AnimationBuilder().playOnce(DreadnoughtRig.ANIM_SPIN_DOWN));
                break;
            default:
                // 停转结束后保持最后一帧（不再 STOP → 不再抖回默认姿态）
                return PlayState.CONTINUE;
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimationFactory getFactory() {
        return this.factory;
    }

    @Override
    public int tickTimer() {
        // 双端都推进：客户端用它驱动 GeckoLib 动画时钟（上轮"动画不播"的根因）
        return this.ticksExisted;
    }

    @Override
    public void tick() {
    }

    // ===================== 同步访问器 =====================

    public int getMoveAnim() {
        return this.dataManager.get(DATA_MOVE_ANIM);
    }

    public int getCombatAnim() {
        return this.dataManager.get(DATA_COMBAT_ANIM);
    }

    public void syncMoveAnim(int state) {
        if (!this.world.isRemote && this.dataManager.get(DATA_MOVE_ANIM) != state) {
            this.dataManager.set(DATA_MOVE_ANIM, state);
        }
    }

    public void syncCombatAnim(int state) {
        if (!this.world.isRemote && this.dataManager.get(DATA_COMBAT_ANIM) != state) {
            this.dataManager.set(DATA_COMBAT_ANIM, state);
        }
    }

    /** 上半身绝对世界方位（度） */
    public float getAimYaw() {
        return this.dataManager.get(DATA_AIM_YAW);
    }

    /** 仰角（正 = 抬） */
    public float getAimPitch() {
        return this.dataManager.get(DATA_AIM_PITCH);
    }

    /** 机炮是否已进入持续转动（只有此时开火） */
    public boolean isGatlingReady() {
        return this.animator.isGatlingReady();
    }

    /** 身体绝对朝向（客户端渲染用，每 tick 同步，不受原版包阈值影响） */
    public float getBodyYaw() {
        return this.dataManager.get(DATA_BODY_YAW);
    }

    /** 动画状态机（下半身读取移动倍率用，0.70.1） */
    public PartnerAnimator getAnimator() {
        return this.animator;
    }

    /** 下半身是否处于原地转向流程中（上半身在此期间冻结，0.69.0） */
    public boolean isBodyTurning() {
        return this.lowerBody.isTurning();
    }

    /** 是否有瞄准目标（客户端渲染用） */
    public boolean hasAimTarget() {
        return this.dataManager.get(DATA_HAS_TARGET);
    }

    public void syncHasTarget(boolean has) {
        if (!this.world.isRemote && this.dataManager.get(DATA_HAS_TARGET) != has) {
            this.dataManager.set(DATA_HAS_TARGET, has);
        }
    }

    public boolean isFlameActive() {
        return this.dataManager.get(DATA_FLAME_ACTIVE);
    }

    public void syncAim(float yaw, float pitch, boolean flame) {
        if (this.world.isRemote) {
            return;
        }
        this.dataManager.set(DATA_AIM_YAW, yaw);
        this.dataManager.set(DATA_AIM_PITCH, pitch);
        this.dataManager.set(DATA_FLAME_ACTIVE, flame);
    }

    // ===================== 每 tick =====================

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.world.isRemote) {
            return;
        }

        EntityPlayer owner = this.getOwner();

        // M2：上半身瞄准（先算目标，供 M3 的下半身决定"立定还是移动"）
        this.aim.tick(owner);
        EntityLivingBase target = this.aim.getTarget();

        // M3：下半身（导航 + 朝向），与上半身完全解耦
        boolean wantMove = this.lowerBody.tick(owner, target);

        // 0.64.0：每 tick 同步**身体绝对朝向**。
        // 原版实体 yaw 的同步有阈值（约 11° 才发一次包），慢速转动时客户端会
        // "不动 → 突然跳一段"，这就是"播完动画直接到位"的真相。
        // 走 DataParameter 每 tick 精确同步，再由客户端做帧插值。
        // 0.88.0：**rotationYaw 必须跟随 bodyYaw**。
        // 之前两者互不同步：渲染以 rotationYaw 为基准（原版同步包用它），
        // 而枪口/瞄准算的是 bodyYaw → 上半身补偿方向错位，
        // 表现为"枪管朝一个方向、弹丸朝另一个方向"。
        // 统一后 main 骨骼补偿恒为 0，body.rotY 直接就是 aimYaw - bodyYaw。
        this.rotationYaw = this.bodyYaw;
        this.rotationYawHead = this.bodyYaw;
        if (this.dataManager.get(DATA_BODY_YAW) != this.bodyYaw) {
            this.dataManager.set(DATA_BODY_YAW, this.bodyYaw);
        }

        // M4：武器（机炮）——在瞄准之后调用，用的是本 tick 最新的 aimYaw/aimPitch
        this.weapons.tick(target);

        // 动画状态机（M1 简版：idle/walk）
        // 只有中距离（机炮射程）且目标是活体时才推进机炮旋转动画；
        // 火焰（<=10 格）与火箭（>=30 格）阶段枪管保持静止。
        boolean useGatling = target != null && target.isEntityAlive()
                && this.getDistance(target) > DreadnoughtRig.FLAME_RANGE
                && this.getDistance(target) < DreadnoughtRig.ROCKET_MIN_RANGE;
        this.animator.tick(this.prevPosX, this.prevPosZ, this.lowerBody.getPhase(), wantMove, useGatling);

        // 0.85.0 站桩：没有行走意图时强制水平速度为 0。
        // 放在 onUpdate 末尾（此时 super.onUpdate 的 travel/碰撞推挤都已执行完），
        // 确保击退、碰撞、流体推动都不会让无畏滑走 —— 它只会站桩。
        // 0.87.0 站桩：**只要存在战斗目标就绝对不移动**，不看 wantMove。
        // 日志实测：身体 yaw 与枪口坐标在战斗中持续漂移（147->126->182，枪口 235->238->230），
        // 说明无论 wantMove 怎么算，机甲都在动。这里用目标做最终闸门。
        boolean inCombat = target != null && target.isEntityAlive();
        if (!wantMove || inCombat) {
            this.motionX = 0.0D;
            this.motionZ = 0.0D;
        }
        // 战斗中锁定朝向：bodyYaw 不再追主人（否则目标在身边时身体会一直左右摆）
        if (inCombat) {
            this.lowerBody.lockBodyYaw(this);
        }
        this.prevPosX = this.posX;
        this.prevPosZ = this.posZ;
    }

    // ===================== 交互 =====================

    @Override
    public boolean processInteract(EntityPlayer player, EnumHand hand) {
        if (this.world.isRemote) {
            return super.processInteract(player, hand);
        }
        // 0.57.3：**交互节流**。
        // 1.12.2 的 Minecraft.rightClickMouse() 对**实体**交互不设置 rightClickDelayTimer
        // （只有方块分支设置），所以按住右键时客户端每 tick 都发一次 CPacketUseEntity，
        // 这里每 tick 都会进来 → 模式在一秒内来回切十几次，最终状态随机（日志实证）。
        long nowTick = this.world.getTotalWorldTime();
        if (nowTick - this.lastInteractTick < INTERACT_COOLDOWN_TICKS) {
            return true;
        }
        this.lastInteractTick = nowTick;

        boolean isOwner = this.ownerId != null && this.ownerId.equals(player.getUniqueID());
        ItemStack held = player.getHeldItem(hand);
        boolean holdingBeacon = !held.isEmpty() && held.getItem() == ModItems.dreadnoughtPartner;
        // 诊断（0.57.2）：交互分支到底走了哪条、sneaking 是否同步到服务端
        TGCEAddon.getLogger().info("[机甲][交互] owner={} sneaking={} held={} mode={}",
                isOwner, player.isSneaking(),
                holdingBeacon ? "召唤器" : (held.isEmpty() ? "空手" : held.getItem().getRegistryName().toString()),
                this.mode);
        if (!isOwner) {
            return true;
        }
        // 切换跟随/留守：Shift+右键，或**空手普通右键**（兜底：服务端 sneaking 可能还没同步到）
        if (player.isSneaking() || !holdingBeacon) {
            this.mode = (this.mode == MODE_FOLLOW) ? MODE_STAY : MODE_FOLLOW;
            if (player instanceof EntityPlayerMP) {
                String key = this.mode == MODE_FOLLOW
                        ? "item.tgceaddon.dreadnought.mode.follow"
                        : "item.tgceaddon.dreadnought.mode.stay";
                com.teamytz.tgceaddon.network.PacketHandler.sendTo(
                        new com.teamytz.tgceaddon.network.PartnerHintMessage(key, 1200),
                        (EntityPlayerMP) player);
            }
            TGCEAddon.getLogger().info("[机甲][交互] 切换模式 -> {}", this.mode == MODE_FOLLOW ? "跟随" : "留守");
            return true;
        }
        // 手持召唤器普通右键 → 收回：**把手里那个空召唤器变满**（不发新的）
        this.clearHunters();
        this.setDead();
        if (!this.refillHeldOrInventoryBeacon(player, hand)) {
            // 兜底：玩家把空召唤器丢了 → 给一个新的满召唤器
            ItemStack captured = new ItemStack(ModItems.dreadnoughtPartner);
            if (!player.inventory.addItemStackToInventory(captured)) {
                player.dropItem(captured, false);
            }
        }
        if (player instanceof EntityPlayerMP) {
            com.teamytz.tgceaddon.network.PacketHandler.sendTo(
                    new com.teamytz.tgceaddon.network.PartnerHintMessage(
                            "item.tgceaddon.dreadnought.mode.recall", 1200),
                    (EntityPlayerMP) player);
        }
        TGCEAddon.getLogger().info("[机甲][交互] 收回：召唤器已装满");
        return true;
    }

    /**
     * 把玩家手里的（或背包里第一个）**空召唤器变满**（0.57.4）。
     *
     * @return true 表示成功装满了一个已有召唤器；false 表示玩家没有任何召唤器
     */
    private boolean refillHeldOrInventoryBeacon(EntityPlayer player, EnumHand hand) {
        for (EnumHand h : EnumHand.values()) {
            ItemStack s = player.getHeldItem(h);
            if (!s.isEmpty() && s.getItem() == ModItems.dreadnoughtPartner
                    && !com.teamytz.tgceaddon.item.ItemDreadnoughtPartner.isFilled(s)) {
                com.teamytz.tgceaddon.item.ItemDreadnoughtPartner.setFilled(s, true);
                return true;
            }
        }
        for (ItemStack s : player.inventory.mainInventory) {
            if (!s.isEmpty() && s.getItem() == ModItems.dreadnoughtPartner
                    && !com.teamytz.tgceaddon.item.ItemDreadnoughtPartner.isFilled(s)) {
                com.teamytz.tgceaddon.item.ItemDreadnoughtPartner.setFilled(s, true);
                return true;
            }
        }
        for (ItemStack s : player.inventory.offHandInventory) {
            if (!s.isEmpty() && s.getItem() == ModItems.dreadnoughtPartner
                    && !com.teamytz.tgceaddon.item.ItemDreadnoughtPartner.isFilled(s)) {
                com.teamytz.tgceaddon.item.ItemDreadnoughtPartner.setFilled(s, true);
                return true;
            }
        }
        return false;
    }

    /** 收回/死亡前清掉认我为目标的生物（科技枪 NPC 对消失目标 NPE 的兼容，上轮已验证） */
    private void clearHunters() {
        if (this.world == null || this.world.isRemote) {
            return;
        }
        for (net.minecraft.entity.Entity e : new java.util.ArrayList<>(this.world.loadedEntityList)) {
            if (e instanceof net.minecraft.entity.EntityLiving) {
                net.minecraft.entity.EntityLiving living = (net.minecraft.entity.EntityLiving) e;
                if (living.getAttackTarget() == this) {
                    living.setAttackTarget(null);
                }
            }
        }
    }

    @Override
    public void onDeath(DamageSource cause) {
        this.clearHunters();
        super.onDeath(cause);
    }

    // ===================== 数据 =====================

    public int getMode() {
        return this.mode;
    }

    public EntityPlayer getOwner() {
        if (this.ownerId == null || this.world == null) {
            return null;
        }
        for (EntityPlayer p : this.world.playerEntities) {
            if (p.getUniqueID().equals(this.ownerId)) {
                return p;
            }
        }
        return null;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("PartnerMode", this.mode);
        tag.setString("PartnerOwner", this.ownerId == null ? "" : this.ownerId.toString());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.mode = tag.getInteger("PartnerMode");
        String owner = tag.getString("PartnerOwner");
        if (!owner.isEmpty()) {
            try {
                this.ownerId = UUID.fromString(owner);
            } catch (IllegalArgumentException ignored) {
                this.ownerId = null;
            }
        }
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        // 免疫主人伤害 / 摔落
        if (source.getTrueSource() != null && this.ownerId != null
                && this.ownerId.equals(source.getTrueSource().getUniqueID())) {
            return false;
        }
        if (source == DamageSource.FALL) {
            return false;
        }
        boolean result = super.attackEntityFrom(source, amount);
        // 0.86.0：受击后立刻把水平速度清零 —— 站桩单位不接受任何位移
        this.motionX = 0.0D;
        this.motionZ = 0.0D;
        return result;
    }

    // ==================================================================
    // 站桩特性（0.85.0）
    // ==================================================================

    /**
     * **不被任何实体推动**。
     *
     * <p>问题：玩家/怪物与无畏的碰撞体积重叠时，原版 {@code applyEntityCollision} 会把
     * 双方互相推开 → 无畏位置每 tick 抖动 → 方向计算 (ownerYaw/bodyYaw) 跟着抖 →
     * 表现为"原地快速左右转"。</p>
     *
     * <p>做法：先记录自己的位置，让父类去推**对方**（对方仍然会被挡开），
     * 然后把位置还原 —— 无畏纹丝不动，别人也不再被我们推得来回弹。</p>
     */
    @Override
    public void applyEntityCollision(Entity entityIn) {
        if (this.world.isRemote || entityIn == null) {
            super.applyEntityCollision(entityIn);
            return;
        }
        double keepX = this.posX;
        double keepZ = this.posZ;
        super.applyEntityCollision(entityIn);
        // 还原位置（不动），但对方已被 super 推开
        this.setPosition(keepX, this.posY, keepZ);
    }
}