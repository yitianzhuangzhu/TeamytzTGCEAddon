package com.teamytz.tgceaddon.entities.partner;

/**
 * 动画状态机（v2 重建，M1 简版）。
 *
 * <p>移动通道与战斗通道**独立**（上轮教训：单通道被战斗状态长期占用，导致 walk/turn 永不触发）。</p>
 *
 * <h3>状态表（M6 全量）</h3>
 * <pre>
 * 移动通道：walkStop > 0 → WALK_STOP
 *           moving（8tick 滞回）→ WALK_START / WALK
 *           原地转身 → TURN_START(36t) / TURN
 *           其它 → IDLE
 * 战斗通道：SPIN_UP(20t) → FIRE → SPIN_DOWN(20t) → IDLE
 * </pre>
 *
 * <p>M1 只实现移动通道的 idle/walk + 移动滞回，其余状态常量先占位。</p>
 */
public class PartnerAnimator {

    // 移动通道状态
    public static final int ANIM_IDLE = 0;
    public static final int ANIM_WALK_START = 1;
    public static final int ANIM_WALK = 2;
    public static final int ANIM_WALK_STOP = 3;
    public static final int ANIM_TURN = 4;
    public static final int ANIM_TURN_START = 8;
    /** 原地转向收势动画（0.69.0） */
    public static final int ANIM_TURN_END = 9;

    // 战斗通道状态
    public static final int ANIM_SPIN_UP = 5;
    public static final int ANIM_FIRE = 6;
    public static final int ANIM_SPIN_DOWN = 7;

    private final EntityDreadnoughtPartner entity;

    private boolean wasMoving;
    /**
     * 移动倍率（0~1）：由**动画阶段**决定，供下半身乘到速度上。
     * 这样"动画没播就不位移"，不会再出现"平移一段后才出动画"。
     */
    private double motionFactor = 0.0D;
    private int walkStartTicks;
    private int walkStopTicks;

    public double getMotionFactor() {
        return this.motionFactor;
    }

    public PartnerAnimator(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    /**
     * 每 tick 推进（服务端调用），把结果写进 DataParameter 同步给客户端渲染。
     */
    public void tick(double prevX, double prevZ, int turnPhase) {
        // 0.68.0：走动判定改用**速度**（位置 delta 会被推挤/卡住/传送干扰，
        // 而自己驱动 motion 后速度是最可靠信号）+ 8 tick 滞回
        double dx = this.entity.motionX;
        double dz = this.entity.motionZ;
        boolean rawMoving = dx * dx + dz * dz > 2.5E-4D;
        if (rawMoving) {
            this.entity.movingHoldTicks = DreadnoughtRig.MOVE_HOLD_TICKS;
        } else if (this.entity.movingHoldTicks > 0) {
            this.entity.movingHoldTicks--;
        }
        boolean moving = this.entity.movingHoldTicks > 0;

        // 0.69.0：原地转向三段流程**压制**行走（动画与位移同步：只转不走）
        if (turnPhase != PartnerLowerBody.PHASE_IDLE) {
            this.wasMoving = moving;
            this.walkStartTicks = 0;
            this.walkStopTicks = 0;
            this.motionFactor = 0.0D;   // 转向流程中不位移
            int anim;
            if (turnPhase == PartnerLowerBody.PHASE_START) {
                anim = ANIM_TURN_START;
            } else if (turnPhase == PartnerLowerBody.PHASE_TURNING) {
                anim = ANIM_TURN;
            } else {
                anim = ANIM_TURN_END;
            }
            this.entity.syncMoveAnim(anim);
            return;
        }

        if (moving && !this.wasMoving) {
            this.walkStartTicks = 18;   // walk_start 0.9s
        } else if (!moving && this.wasMoving) {
            this.walkStopTicks = 20;    // walk_stop 1s
        }
        this.wasMoving = moving;

        int moveAnim;
        if (this.walkStopTicks > 0) {
            // 收步：随动画剩余量线性减速到 0（动画停了人也停）
            this.walkStopTicks--;
            moveAnim = ANIM_WALK_STOP;
            this.motionFactor = this.walkStopTicks / 20.0D;
        } else if (moving) {
            if (this.walkStartTicks > 0) {
                // 起步：随动画推进线性加速（动画没起来人先别窜）
                this.walkStartTicks--;
                moveAnim = ANIM_WALK_START;
                this.motionFactor = 0.35D + 0.65D * (1.0D - this.walkStartTicks / 18.0D);
            } else {
                moveAnim = ANIM_WALK;
                this.motionFactor = 1.0D;
            }
        } else {
            moveAnim = ANIM_IDLE;
            this.motionFactor = 0.0D;   // 没动画就不动
        }
        // M1 渲染端只认 ANIM_WALK / 其它（见 movementPredicate）；这里照常写全值，M6 无需改协议。
        this.entity.syncMoveAnim(moveAnim);
    }
}
