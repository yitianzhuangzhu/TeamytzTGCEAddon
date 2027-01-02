package com.teamytz.tgceaddon.entities.partner;

/**
 * 无畏机甲伙伴 —— 单一事实源（v2 重建，PLAN.md §3）。
 *
 * <p>所有与模型几何、符号约定、射界、武器参数相关的"魔数"只在这里定义，
 * 模型渲染（客户端）与弹道计算（服务端）引用同一常量，禁止散落各处。</p>
 *
 * <p>【改动规则】改模型（枢轴/枪口位置/贴图）必须同步这里并重新跑 M2 验收。</p>
 */
public final class DreadnoughtRig {

    private DreadnoughtRig() {
    }

    // ==================== 资源路径 ====================
    public static final String GEO_LOCATION = "geo/dreadnought.geo.json";
    public static final String ANIMATION_LOCATION = "animations/dreadnought.animation.json";
    public static final String TEXTURE_LOCATION = "textures/entity/dreadnought.png";

    // ==================== 动画名（保留 Blockbench 导出原样，不做前缀剥离） ====================
    /** M1 只用这两个；M6 再接入三段式全量 */
    public static final String ANIM_IDLE = "animation.idle";
    public static final String ANIM_WALK = "animation.walk";
    public static final String ANIM_WALK_START = "animation.walk_start";
    public static final String ANIM_WALK_STOP = "animation.walk_stop";
    public static final String ANIM_TURN = "animation.turn";
    public static final String ANIM_TURN_STEP = "animation.turn_step";
    public static final String ANIM_SPIN_UP = "animation.spin_up";
    public static final String ANIM_MAIN_GUN_FIRE = "animation.main_gun_fire";
    public static final String ANIM_SPIN_DOWN = "animation.spin_down";

    // ==================== 骨骼名（等新模型导出后核对） ====================
    public static final String BONE_MAIN = "main";
    public static final String BONE_BODY = "body";
    public static final String BONE_ARM_L = "arm_l";
    public static final String BONE_ARM_R = "arm_r";
    public static final String BONE_MINIGUN = "arm_minigun";

    // ==================== 模型几何（模型单位，改模型必须同步） ====================
    /** 转管机枪枪口 */
    // 0.80.1：模型渲染与坐标的 X 轴方向相反（实测"弹丸从左手出"），枪口/枢轴的 x 全部取反
    public static final double[] MUZZLE_GUN = {31.0D, 30.0D, -40.0D};    // 枪管（渲染右侧），x 取反
    /** 火焰喷射器枪口 */
    public static final double[] MUZZLE_FLAME = {-31.0D, 24.0D, 4.0D};   // 火焰枪口（渲染左侧），x 取反
    /** 四连火箭发射器出口 */
    public static final double[] MUZZLE_ROCKET = {0.0D, 72.0D, 10.0D};   // 新模型发射器 y61..71 z10..18，出口顶部 y72 前缘 z10
    /** 躯干旋转中心（与 body 骨骼 pivot 一致） */
    public static final double[] PIVOT_BODY = {0.0D, 4.0D, 0.0D};        // body 骨骼枢轴实测 [0,4,0]
    /** 机枪俯仰枢轴（与 arm_minigun 骨骼 pivot 一致） */
    public static final double[] PIVOT_MINIGUN = {17.0D, 53.5D, 10.5D};  // arm_minigun 枢轴，x 取反
    /** 左臂俯仰枢轴（与 arm_l 骨骼 pivot 一致） */
    public static final double[] PIVOT_ARM_L = {-24.0D, 52.0D, 1.0D};    // arm_l 枢轴，x 取反

    // ==================== 符号与单位约定（渲染与弹道必须同号同单位） ====================
    /**
     * 模型 body.rotY = toRadians(TORSO_SIGN * (aimYaw - rotationYaw))，弧度单位。
     *
     * <p>【推导】GeckoLib 渲染整条链是 RotY(180 - rotationYaw) ∘ RotY(boneRotY)。
     * 要让躯干在世界里朝向 aimYaw，需 180 - rotationYaw + boneRotY = 180 - aimYaw，
     * 即 boneRotY = -(aimYaw - rotationYaw) → 符号 <b>-1</b>。</p>
     */
    public static final float TORSO_SIGN = -1.0F;
    /**
     * 模型 rotX = toRadians(PITCH_SIGN * aimPitch)，正 pitch = 抬。
     *
     * <p>【推导】OpenGL RotX(θx) 作用于模型前方 (0,0,-1) 得 y 分量 +sinθx；
     * 要"正 pitch 抬起来"，需 sinθx > 0 → θx = +aimPitch → 符号 <b>+1</b>。</p>
     */
    public static final float PITCH_SIGN = 1.0F;
    /** 模型正面 = -Z（Blockbench 实体模型约定） */
    public static final double MODEL_YAW_FWD = -1.0D;

    // ==================== 射界 / 转速 ====================
    /** 上半身射界（基本无限） */
    public static final float TORSO_LIMIT = 179.0F;
    /** 仰角上限（无机械限位，89 避免 atan2 退化） */
    public static final float PITCH_LIMIT = 89.0F;
    /** 下半身转速（仅移动时使用，°/tick） */
    public static final float BODY_TURN_SPEED = 2.0F;
    /** 无目标时上半身回正速度（°/tick） */
    public static final float RETURN_SPEED = 8.0F;
    /** 开火方位容差（°） */
    public static final float AIM_YAW_TOL = 6.0F;
    /** 开火仰角容差（°） */
    public static final float AIM_PITCH_TOL = 8.0F;

    // ==================== 武器参数（0.77 定稿） ====================
    public static final int GATLING_INTERVAL = 2;
    public static final float GATLING_DAMAGE = 15.0F;
    public static final double FLAME_RANGE = 10.0D;
    /** 四联火箭最小交战距离（格） */
    public static final double ROCKET_MIN_RANGE = 30.0D;
    /** 四联火箭单发伤害 */
    public static final float ROCKET_DAMAGE = 40.0F;
    /** 四联火箭发射间隔（tick）：0.90.0 由 120 减半为 60（3 秒一发） */
    public static final int ROCKET_COOLDOWN = 60;

    // ==================== 火焰喷射器左臂抬起 ====================
    public static final float FLAME_RAISE_DEG = 62.0F;
    public static final float FLAME_RAISE_SIGN = 1.0F;
    public static final float FLAME_RAISE_SMOOTH = 0.25F;

    // ==================== 行为参数 ====================
    /** 跟随启动距离（格） */
    public static final double FOLLOW_START = 6.0D;
    /** 索敌半径（格） */
    public static final double TARGET_RANGE = 32.0D;
    /** 目标粘滞（tick） */
    public static final int TARGET_GRACE = 40;
    /** 移动判定滞回（tick） */
    public static final int MOVE_HOLD_TICKS = 8;
    /** 火焰喷射器离开关闭的滞回（格） */
    public static final double FLAME_OFF_RANGE = 12.0D;
    /** 上半身转速（°/tick）：参考 BMPT 炮塔的 approachAngle 限速，避免"瞬移式"瞄准（0.60.0） */
    public static final float TORSO_TURN_SPEED = 6.0F;
    /** 下半身原地转身触发角（°）：超过就开始转身动画流程 */
    public static final float TURN_TRIGGER_DEG = 12.0F;
    /** 转身完成判定角（°） */
    public static final float TURN_DONE_DEG = 5.0F;
    /** 转身起始动画时长（tick）：turn 1.8s */
    public static final int TURN_START_TICKS = 36;
    /** 原地转向：开始动画时长（tick）：turn 1.8s */
    public static final int TURN_ANIM_START_TICKS = 36;
    /** 原地转向：结束（收势）动画时长（tick） */
    /** 原地转向结束后强制行走的 tick（0.71.1，防无限转向循环） */
    public static final int TURN_WALK_LOCK_TICKS = 40;
    /** 原地转向：转向中阶段最长 tick（玩家绕圈时避免永远转不完） */
    public static final int TURN_MAX_TICKS = 60;
    public static final int TURN_ANIM_END_TICKS = 20;
    /** 原地转向：转向中阶段的转速（°/tick） */
    public static final float IN_PLACE_TURN_SPEED = 2.0F;
    /** 行走中的微调转速（°/tick）：手感已确认，保持 */
    public static final float WALK_TURN_SPEED = 2.0F;

    /** 跳跃初速：0.64 对应约 2.5 格高度（h = v²/2g, g=0.08） */
    public static final double JUMP_VELOCITY = 0.64D;
    /** 跳跃冷却（tick） */
    public static final int JUMP_COOLDOWN_TICKS = 40;

    /** 原地转身阈值（°）：偏差超过它就先站住转，再走（0.68.1） */
    public static final float IN_PLACE_TURN_DEG = 14.0F;

    /** 我们自己驱动的移动速度（格/tick；0.28 ≈ 5.6 格/秒，0.68.1 取中间值） */
    public static final double MOVE_SPEED_TICKS = 0.28D;
    /** 移动速度（地形属性，仅供属性面板展示） */
    public static final double MOVE_SPEED = 0.40D;
    /** 静止时面向主人的转速（°/tick，0.67.1） */
    public static final float TURN_TO_OWNER_SPEED = 8.0F;

    /** walk 动画 1.0 倍速对应的地面速度（格/秒）：实际速度 / 此值 = 播放倍速（0.65.2） */
    public static final double WALK_ANIM_BASE_SPEED = 1.30D;
    /** walk 动画倍速上下限 */
    public static final double WALK_ANIM_MIN_SPEED = 0.8D;
    public static final double WALK_ANIM_MAX_SPEED = 3.2D;

    /** 机炮弹速（格/tick，同 M1 机枪） */
    public static final float GATLING_SPEED = 6.0F;
    /** 机炮存活 tick */
    public static final int GATLING_TTL = 40;
    /** 机炮散布（科技枪 spread 0.012 ≈ ±0.5°，很小） */
    public static final float GATLING_SPREAD = 0.012F;

    /** 机枪起转动画时长（tick）：animation.spin_up 长度 1s */
    public static final int SPIN_UP_TICKS = 20;
    /** 机枪停转动画时长（tick）：animation.spin_down 长度 1s */
    public static final int SPIN_DOWN_TICKS = 20;

    /** 火焰喷射器参数（与科技枪原版一致，PLAN M5） */
    public static final float FLAME_DAMAGE = 8.0F;
    public static final float FLAME_SPEED = 0.5F;
    public static final int FLAME_TTL = 16;
    public static final float FLAME_SPREAD = 0.05F;
    public static final float FLAME_DROP_START = 4.0F;
    public static final float FLAME_DROP_END = 16.0F;
    public static final float FLAME_DROP_MIN = 4.0F;
    public static final double FLAME_GRAVITY = 0.01D;
    /** 火焰喷射间隔（tick） */
    public static final int FLAME_INTERVAL = 1;

    /** 火焰喷射时左臂抬起的角度（度） */
    public static final double FLAME_ARM_PITCH = 62.0D;
    /** 机甲导弹转向率（度/tick）：垂发后要快速转向目标，4°/tick 会飞出大圈 */
    public static final double ROCKET_TURN_DEG_PER_TICK = 12.0D;

    /** 火箭垂直发射仰角（MC 约定负=向上；-85 度≈近垂直，制导 4°/tick 会转向目标） */
    public static final float ROCKET_LAUNCH_PITCH = -85.0F;
    /** 火焰音效播放间隔（tick）：每 tick 播会糊成噪音 */
    public static final int FLAME_SOUND_INTERVAL = 4;

    /** 四联火箭参数（PLAN M5） */
    public static final float ROCKET_SPEED = 3.0F;
    public static final int ROCKET_TTL = 400;
    public static final float ROCKET_DROP_START = 40.0F;
    public static final float ROCKET_DROP_END = 120.0F;
    public static final float ROCKET_DROP_MIN = 30.0F;
    public static final float ROCKET_BLAST = 40.0F;
    public static final float ROCKET_BLAST_MIN = 20.0F;

    /** 瞄准调试：M2 验收期开启（每 20 tick 打日志） */
    public static final boolean DEBUG_AIM = true;

    // ==================== 变换工具（渲染与弹道共用的唯一实现） ====================

    /**
     * 把「模型坐标的枪口」换算成世界坐标。
     *
     * <p>变换链（与服务端弹道、客户端骨骼旋转三者共用同一套约定）：</p>
     * <ol>
     *   <li>相对枢轴平移</li>
     *   <li>绕 X 轴按 {@code PITCH_SIGN * aimPitch} 抬降（正 pitch = 抬）</li>
     *   <li>加回枢轴</li>
     *   <li>模型 -Z（正面）映射到实体前方，再绕 Y 轴按 {@code aimYaw} 旋转（上半身绝对朝向）</li>
     *   <li>单位从模型（1/16 格）换成格，并平移实体位置</li>
     * </ol>
     */
    public static net.minecraft.util.math.Vec3d muzzleWorld(
            EntityDreadnoughtPartner entity, double[] muzzle, double[] pivot,
            float aimYaw, float aimPitch) {
        double rx = muzzle[0] - pivot[0];
        double ry = muzzle[1] - pivot[1];
        double rz = muzzle[2] - pivot[2];

        double radP = Math.toRadians(PITCH_SIGN * aimPitch);
        double cp = Math.cos(radP);
        double sp = Math.sin(radP);
        double ry2 = ry * cp - rz * sp;
        double rz2 = ry * sp + rz * cp;

        double mx = pivot[0] + rx;
        double my = pivot[1] + ry2;
        double mz = pivot[2] + rz2;

        // 与 GeckoLib 渲染完全一致的世界变换：RotY(180 - aimYaw)
        // （OpenGL: x' = x·cosφ + z·sinφ, z' = -x·sinφ + z·cosφ, φ = 180 - aimYaw）
        double phi = Math.toRadians(180.0D - aimYaw);
        double c = Math.cos(phi);
        double s = Math.sin(phi);

        double bx = mx / 16.0D;
        double by = my / 16.0D;
        double bz = mz / 16.0D;

        return new net.minecraft.util.math.Vec3d(
                entity.posX + bx * c + bz * s,
                entity.posY + by,
                entity.posZ - bx * s + bz * c);
    }
}