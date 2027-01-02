package com.teamytz.tgceaddon.entities.partner;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

/**
 * 下半身 / 移动模块（v2，0.69.0 —— 原地转向三段流程）。
 *
 * <h3>两种转向，完全分开</h3>
 * <ol>
 *   <li><b>行走中的微调转向</b>：边走边以 {@link DreadnoughtRig#WALK_TURN_SPEED} 小步修正朝向。
 *       这段手感已确认良好，<b>保持不变</b>。</li>
 *   <li><b>原地转向</b>：偏差超过 {@link DreadnoughtRig#IN_PLACE_TURN_DEG} 时触发，
 *       走一个<b>不可打断的三段流程</b>，播完才回到正常行为：</li>
 * </ol>
 * <pre>
 *   PHASE_START   播 turn（转向开始），站住不动                （TURN_ANIM_START_TICKS）
 *   PHASE_TURNING 播 turn_step（转向中），**此期间进行实体转向** （转到对准或超时）
 *   PHASE_END     播 walk_stop 作为收势（转向结束），站住不动     （TURN_ANIM_END_TICKS）
 *   → PHASE_IDLE
 * </pre>
 *
 * <h3>与上半身的关系</h3>
 * <p>本模块只写 {@code rotationYaw}/{@code bodyYaw}，绝不触碰 {@code aimYaw/aimPitch}。
 * 渲染层对 main/body 的补偿也是分开的，因此下半身转身<b>不影响上半身</b>；
 * 转向流程期间 {@link PartnerAim} 还会冻结上半身（见其文档），上半身如同稳定炮塔。</p>
 */
public class PartnerLowerBody {

    // 原地转向流程阶段
    public static final int PHASE_IDLE = 0;
    public static final int PHASE_START = 1;
    public static final int PHASE_TURNING = 2;
    public static final int PHASE_END = 3;

    private final EntityDreadnoughtPartner entity;

    private int phase = PHASE_IDLE;
    private int phaseTicks;
    /** 转向中已持续 tick（超时保护） */
    private int turnElapsed;

    /** 卡住检测 */
    private int stuckTicks;
    /** 转完后强制行走的 tick（0.71.1）：防止玩家一直在动时"转完立刻又触发转向"无限循环，永远不走 */
    private int walkLockTicks;

    /** 跳跃冷却（tick），防止连续弹跳 */
    private int jumpCooldown;
    private double lastX;
    private double lastZ;
    private boolean hasLast;

    public PartnerLowerBody(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    public boolean isTurning() {
        return this.phase != PHASE_IDLE;
    }

    /** 供动画状态机使用：见 PHASE_* */
    public int getPhase() {
        return this.phase;
    }

    /**
     * 每 tick（服务端）。
     *
     * @return 本 tick 是否"想移动"（供动画状态机判定走/站，避免用实际速度造成死锁）
     */
    public boolean tick(EntityPlayer owner, EntityLivingBase target) {
        EntityDreadnoughtPartner e = this.entity;

        // 原版导航只清不用（它会以 90°/tick 抢 rotationYaw）
        e.getNavigator().clearPath();

        // ===== 1. 交战：立定（打断转向流程）=====
        if (target != null) {
            this.resetPhase();
            this.stopMoving(e);
            this.hasLast = false;
            return false;
        }

        // ===== 2. 目标方向 = 主人方位 =====
        float ownerYaw = e.bodyYaw;
        double dist = -1.0D;
        if (owner != null) {
            ownerYaw = (float) (Math.atan2(owner.posZ - e.posZ, owner.posX - e.posX)
                    * 180.0D / Math.PI) - 90.0F;
            dist = e.getDistance(owner);
        }
        // 0.86.0：**战斗中站桩**。
        // 之前只要 FOLLOW 模式 + 主人距离 > FOLLOW_START 就会走过去；
        // 玩家站在机甲身后时，这个移动看起来就是"被打就向后滑行"，
        // 目标死掉后还在走（因为还在追主人）。
        // 现在有目标时禁止一切移动与转身 —— 无畏是站桩战斗单位。
        boolean wantMove = e.getMode() == EntityDreadnoughtPartner.MODE_FOLLOW
                && owner != null && dist > DreadnoughtRig.FOLLOW_START
                && target == null;
        float off = Math.abs(MathHelper.wrapDegrees(ownerYaw - e.bodyYaw));

        // ===== 3. 原地转向流程（跑完才做别的事）=====
        // 0.87.0：**不想移动时必须立刻中止流程**。
        // 之前这里只判 phase != IDLE 就把流程跑完（朝主人转），
        // 战斗中目标出现后流程还在转主人 → 身体一直左右摆。
        if (this.phase != PHASE_IDLE) {
            if (!wantMove) {
                this.resetPhase();
                this.hasLast = false;
                this.stopMoving(e);
                this.log(e, ownerYaw, dist, off, false);
                return false;
            }
            this.stopMoving(e);       // 流程中不走
            this.hasLast = false;
            this.runTurnPhase(e, ownerYaw);
            this.log(e, ownerYaw, dist, off, false);
            return false;
        }

        // ===== 4. 决定是否进入原地转向 =====
        // 0.71.1：转完后有 walkLockTicks 的"强制行走"窗口，避免玩家一直移动时
        // 转完→角度又变→再转 的无限循环（表现就是原地一直转却从不走路）。
        if (this.walkLockTicks > 0) {
            this.walkLockTicks--;
        }
        if (wantMove && off > DreadnoughtRig.IN_PLACE_TURN_DEG && this.walkLockTicks == 0) {
            this.phase = PHASE_START;
            this.phaseTicks = DreadnoughtRig.TURN_ANIM_START_TICKS;
            this.stopMoving(e);
            this.log(e, ownerYaw, dist, off, false);
            return false;
        }

        // ===== 5. 正常行为 =====
        if (wantMove) {
            // 行走中的微调转向（手感已确认，保持）
            e.bodyYaw = approachAngle(e.bodyYaw, ownerYaw, DreadnoughtRig.WALK_TURN_SPEED);
            float off2 = Math.abs(MathHelper.wrapDegrees(ownerYaw - e.bodyYaw));
            double align = Math.cos(Math.toRadians(off2));
            // 0.70.1：速度再乘"动画倍率"—— 动画没起来就先别窜（起步/收步渐变，闲置为0）
            double speed = DreadnoughtRig.MOVE_SPEED_TICKS * align * e.getAnimator().getMotionFactor();
            e.motionX = -MathHelper.sin(e.bodyYaw * 0.017453292F) * speed;
            e.motionZ = MathHelper.cos(e.bodyYaw * 0.017453292F) * speed;
            this.stuckCheck(e);
        } else {
            this.stopMoving(e);
            this.stuckTicks = 0;
            // 0.71.2：**移除了"始终朝向玩家"**。
            // 静止时保持当前朝向不动（用户要求），只在需要移动时才转身。
        }

        return wantMove;
    }

    // ==================== 原地转向三段流程 ====================

    private void runTurnPhase(EntityDreadnoughtPartner e, float ownerYaw) {
        switch (this.phase) {
            case PHASE_START:
                // 播 turn，站住不动；播完进入转向中
                if (--this.phaseTicks <= 0) {
                    this.phase = PHASE_TURNING;
                }
                break;

            case PHASE_TURNING:
                // 播 turn_step，**此期间进行实体转向**
                e.bodyYaw = approachAngle(e.bodyYaw, ownerYaw,
                        DreadnoughtRig.IN_PLACE_TURN_SPEED);
                if (Math.abs(MathHelper.wrapDegrees(ownerYaw - e.bodyYaw))
                        <= DreadnoughtRig.TURN_DONE_DEG) {
                    this.phase = PHASE_END;
                    this.phaseTicks = DreadnoughtRig.TURN_ANIM_END_TICKS;
                }
                break;

            case PHASE_END:
                // 播收势动画，站住不动；播完结束流程
                if (--this.phaseTicks <= 0) {
                    this.phase = PHASE_IDLE;
                    // 0.71.1：结束后强制行走一段时间，避免"转完立刻又触发转向"无限循环
                    this.walkLockTicks = DreadnoughtRig.TURN_WALK_LOCK_TICKS;
                }
                break;

            default:
                this.phase = PHASE_IDLE;
                break;
        }
    }

    private void resetPhase() {
        this.phase = PHASE_IDLE;
        this.phaseTicks = 0;
    }

    // ==================== 内部 ====================

    /**
     * 停下：0.85.0 改为**硬归零**。
     * <p>原来只做 {@code motion *= 0.4} 让惯性自然衰减，结果被攻击/被碰撞推挤产生的
     * motion 会持续几拍，表现为"被打就往后滑退"、以及"目标死了还在后撤"。</p>
     * <p>无畏是站桩单位：不需要保留任何水平惯性。</p>
     */
    private void stopMoving(EntityDreadnoughtPartner e) {
        e.motionX = 0.0D;
        e.motionZ = 0.0D;
    }

    /**
     * 卡住检测（0.70.2 重写，修"原地跳"）。
     *
     * <p>旧实现只要位置不动 20 tick 就跳 → 起步/收步（动画倍率低、速度接近 0）也被当成卡住，
     * 于是一直在原地弹跳。</p>
     *
     * <p>现在必须同时满足：<b>动画确实在走</b>（motionFactor≥0.5）+ <b>被横向阻挡</b>
     * （{@code collidedHorizontally}）+ 冷却结束，才跳一次。
     * 跳跃初速 {@code 0.64} 对应约 2.5 格高度（h = v²/2g，g=0.08）。</p>
     */
    private void stuckCheck(EntityDreadnoughtPartner e) {
        if (this.jumpCooldown > 0) {
            this.jumpCooldown--;
        }
        if (!this.hasLast) {
            this.lastX = e.posX;
            this.lastZ = e.posZ;
            this.hasLast = true;
            return;
        }
        double dx = e.posX - this.lastX;
        double dz = e.posZ - this.lastZ;
        this.lastX = e.posX;
        this.lastZ = e.posZ;

        // 只有"真的在走却没挪动"才算卡住
        boolean tryingToWalk = e.getAnimator().getMotionFactor() >= 0.5D;
        boolean blocked = e.collidedHorizontally;
        if (tryingToWalk && blocked && dx * dx + dz * dz < 1.0E-4D) {
            if (++this.stuckTicks > 12 && this.jumpCooldown == 0 && e.onGround) {
                e.motionY = DreadnoughtRig.JUMP_VELOCITY;   // ≈ 2.5 格
                this.jumpCooldown = DreadnoughtRig.JUMP_COOLDOWN_TICKS;
                this.stuckTicks = 0;
            }
        } else {
            this.stuckTicks = 0;
        }
    }

    private void log(EntityDreadnoughtPartner e, float ownerYaw, double dist, float off, boolean moving) {
        if (DreadnoughtRig.DEBUG_AIM && e.ticksExisted % 20 == 0) {
            TGCEAddon.getLogger().info(
                    "[机甲][下半身] id={} 阶段={} 身体yaw={} 主人方向={} 偏差={} 走动={} 距离={} motion=({},{})",
                    e.getEntityId(), this.phase,
                    String.format("%.1f", e.bodyYaw),
                    String.format("%.1f", ownerYaw),
                    String.format("%.1f", off),
                    moving,
                    dist < 0 ? "-" : String.format("%.1f", dist),
                    String.format("%.3f", e.motionX), String.format("%.3f", e.motionZ));
        }
    }

    /** 角度限速逼近（-180/180 环绕安全） */
    private static float approachAngle(float current, float target, float maxDelta) {
        float diff = MathHelper.wrapDegrees(target - current);
        if (maxDelta <= 0.0F || Math.abs(diff) <= maxDelta) {
            return target;
        }
        return current + Math.signum(diff) * maxDelta;
    }

    /**
     * 战斗中锁定下半身朝向（0.87.0）。
     *
     * <p>战斗中 bodyYaw 必须保持不动 —— 只要它还在追主人/目标，
     * 渲染出来的躯干就会一直在左右摆（日志里 bodyYaw 147→126→182 就是这么来的）。</p>
     * <p>同时把转向流程强制复位，避免流程继续改写 bodyYaw。</p>
     */
    public void lockBodyYaw(EntityDreadnoughtPartner e) {
        if (this.phase != PHASE_IDLE) {
            this.resetPhase();
        }
        this.walkLockTicks = 0;
        this.stopMoving(e);
    }
}