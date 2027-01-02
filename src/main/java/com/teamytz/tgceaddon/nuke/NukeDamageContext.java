package com.teamytz.tgceaddon.nuke;

/**
 * 核弹重做（docs/18）：标记「当前正在同步结算核弹伤害」的线程级上下文。
 *
 * <p>DynamicStealth 适配（{@code mixin.ds.MixinDynamicStealthNuke}）在 LivingHurtEvent /
 * LivingDeathEvent 回调里检查本标记：核弹（第一次原版爆心爆炸 + 冲击波点燃带/冲击带伤害）
 * 结算期间，跳过 DS 的近战/潜行攻击分支与刺杀（一击必杀）增益分支。</p>
 *
 * <p>只在伤害真正调用 {@code attackEntityFrom} 的同步窗口内为 true（服务端主线程）；
 * 粒子/天空/白闪/震动/音效/辐射/方块破坏等其它环节不进入该上下文，不受任何影响。</p>
 */
public final class NukeDamageContext {

    /** 用 ThreadLocal 计数支持嵌套调用（例如爆炸伤害触发另一个核弹伤害的极端情况） */
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private NukeDamageContext() {
    }

    public static void enter() {
        DEPTH.get()[0]++;
    }

    public static void leave() {
        int[] depth = DEPTH.get();
        if (depth[0] > 0) {
            depth[0]--;
        }
    }

    /** 当前线程是否正在结算核弹伤害 */
    public static boolean isActive() {
        return DEPTH.get()[0] > 0;
    }
}
