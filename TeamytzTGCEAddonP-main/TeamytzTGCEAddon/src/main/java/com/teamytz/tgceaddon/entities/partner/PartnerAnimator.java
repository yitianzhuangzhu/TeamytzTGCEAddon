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

    public double getMotionFactor() {
        return this.motionFactor;
    }

    /** 战斗通道状态：0=闲置 5=起转 6=持续转动(可开火) 7=停转 */
    private int combatState = 0;
    /** 战斗通道阶段剩余 tick */
    private int combatTicks = 0;

    /** 机炮是否已进入"持续转动"状态（只有此时才允许发射） */
    public boolean isGatlingReady() {
        return this.combatState == ANIM_FIRE;
    }

    /** @return 战斗通道当前动画状态（供 DataParameter 同步） */
    public int getCombatState() {
        return this.combatState;
    }
    public PartnerAnimator(EntityDreadnoughtPartner entity) {
        this.entity = entity;
    }

    /**
     * 每 tick 推进（服务端调用），把结果写进 DataParameter 同步给客户端渲染。
     */
    public void tick(double prevX, double prevZ, int turnPhase, boolean wantMove, boolean useGatling) {
        // 0.70.3：走动判定用**意图**（wantMove），绝不能再用实际速度！
        // 否则死锁：速度 = 基础速度 × motionFactor，而 motionFactor 又由"有没有速度"决定
        //   → factor=0 → 速度为 0 → 判定"没在走" → factor 保持 0 → 机甲永远不动。
        boolean rawMoving = wantMove;
        if (rawMoving) {
            this.entity.movingHoldTicks = DreadnoughtRig.MOVE_HOLD_TICKS;
        } else if (this.entity.movingHoldTicks > 0) {
            this.entity.movingHoldTicks--;
        }
        boolean moving = this.entity.movingHoldTicks > 0;

        // 0.69.0：原地转向三段流程**压制**行走（动画与位移同步：只转不走）
        if (turnPhase != PartnerLowerBody.PHASE_IDLE) {
            this.wasMoving = moving;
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

        // 0.71.0：**去掉起步/收步动画**（walk_start / walk_stop），直接 walk ⇄ idle。
        // 用户反馈起止过渡不自然，简化为两态；位移仍由 motionFactor 驱动（走=1、站=0），
        // 保证"动画在播才有位移"。
        if (moving && !this.wasMoving) {
            this.wasMoving = true;
        } else if (!moving && this.wasMoving) {
            this.wasMoving = false;
        }

        int moveAnim;
        if (moving) {
            moveAnim = ANIM_WALK;
            this.motionFactor = 1.0D;
        } else {
            moveAnim = ANIM_IDLE;
            this.motionFactor = 0.0D;   // 没动画就不动
        }
        // M1 渲染端只认 ANIM_WALK / 其它（见 movementPredicate）；这里照常写全值，M6 无需改协议。
        this.entity.syncMoveAnim(moveAnim);

        // ===== 战斗通道：机炮三段旋转（起转 -> 持续 -> 停转）=====
        // 0.84.0：只有**使用机炮**时才推进（火焰/火箭时枪管不该转）。
        // 只有 PHASE_FIRE 才允许发射弹药（由 PartnerWeapons 通过 isGatlingReady 判断）
        if (useGatling) {
            switch (this.combatState) {
                case 0:   // 闲置 -> 起转
                    this.combatState = ANIM_SPIN_UP;
                    this.combatTicks = DreadnoughtRig.SPIN_UP_TICKS;
                    break;
                case ANIM_SPIN_UP:
                    if (--this.combatTicks <= 0) {
                        this.combatState = ANIM_FIRE;   // 起转完成 -> 进入持续转动
                    }
                    break;
                case ANIM_SPIN_DOWN:  // 停转中又出现目标 -> 重新起转
                    this.combatState = ANIM_SPIN_UP;
                    this.combatTicks = DreadnoughtRig.SPIN_UP_TICKS;
                    break;
                default:  // FIRE：保持
                    break;
            }
        } else {
            switch (this.combatState) {
                case ANIM_FIRE:
                case ANIM_SPIN_UP:
                    this.combatState = ANIM_SPIN_DOWN;
                    this.combatTicks = DreadnoughtRig.SPIN_DOWN_TICKS;
                    break;
                case ANIM_SPIN_DOWN:
                    if (--this.combatTicks <= 0) {
                        this.combatState = 0;   // 停转完成 -> 闲置
                    }
                    break;
                default:
                    break;
            }
        }
        this.entity.syncCombatAnim(this.combatState);
    }
}