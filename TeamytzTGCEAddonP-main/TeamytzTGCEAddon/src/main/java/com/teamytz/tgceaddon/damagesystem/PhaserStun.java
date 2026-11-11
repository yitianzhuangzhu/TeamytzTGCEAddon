package com.teamytz.tgceaddon.damagesystem;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 相位击晕：**临时移除生物 AI**（0.44.0）。
 *
 * <p>需求：相位武器的击晕档命中后，非玩家生物在 {@value #STUN_TICKS} tick（5 秒）内「AI 被移除」，
 * 时间到了自动恢复；**玩家保持原样**（失明/缓慢/挖掘疲劳 + 0.5 伤害）。</p>
 *
 * <p>实现要点：</p>
 * <ul>
 *   <li>用 {@code EntityLiving.setNoAI(true)} —— 这是原版自带的"停 AI"开关，
 *       既停寻路/攻击，也停目标选择，且不会影响生物的血量、掉落与死亡逻辑。</li>
 *   <li>同时清空攻击目标（{@code setAttackTarget(null)}），否则恢复 AI 的瞬间它会立刻扑过来。</li>
 *   <li>刷新式计时：命中一次就重置为满时长（和原来药水效果"每次命中刷新"的手感一致）。</li>
 *   <li>用 {@link WeakHashMap} 记录，实体被卸载/死亡不会造成泄漏；
 *       另外监听死亡/世界卸载事件立即恢复，避免尸体或多世界串状态。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class PhaserStun {

    /** 击晕时长（tick）：5 秒 */
    public static final int STUN_TICKS = 100;

    /** 实体 → 恢复时刻（world.getTotalWorldTime()） */
    private static final Map<EntityLiving, Long> STUNNED = new WeakHashMap<>();

    /**
     * 对目标施加相位击晕。
     *
     * @return true 表示"AI 已被移除"（生物）；false 表示走原来的药水路线（玩家等）
     */
    public static boolean apply(EntityLivingBase target) {
        if (target == null || target.isDead) {
            return false;
        }
        // 玩家保持原样：仍然走药水效果 + 伤害
        if (target instanceof EntityPlayer) {
            return false;
        }
        // 只处理"有 AI"的生物；被其他模组做成非 EntityLiving 的生物实体不强行改
        if (!(target instanceof EntityLiving)) {
            return false;
        }
        EntityLiving living = (EntityLiving) target;
        if (living.world == null || living.world.isRemote) {
            return false;
        }

        living.setNoAI(true);
        living.setAttackTarget(null);
        living.setRevengeTarget(null);
        STUNNED.put(living, living.world.getTotalWorldTime() + STUN_TICKS);
        return true;
    }

    /** 是否处于击晕中（供其它逻辑查询，例如 HUD 或防重复施加） */
    public static boolean isStunned(EntityLivingBase entity) {
        return entity instanceof EntityLiving && STUNNED.containsKey(entity);
    }

    /** 每 tick 检查到期的实体并恢复 AI（服务端） */
    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote || STUNNED.isEmpty()) {
            return;
        }
        long now = event.world.getTotalWorldTime();
        List<EntityLiving> expired = new ArrayList<>();
        for (Iterator<Map.Entry<EntityLiving, Long>> it = STUNNED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<EntityLiving, Long> e = it.next();
            EntityLiving living = e.getKey();
            if (living == null || living.isDead) {
                it.remove();
                continue;
            }
            if (now >= e.getValue()) {
                expired.add(living);
                it.remove();
            }
        }
        for (EntityLiving living : expired) {
            living.setNoAI(false);
            if (living.isAIDisabled()) {
                // 双保险：某些模组会自己再置一次，这里强制回正
                living.setNoAI(false);
            }
        }
    }

    /** 生物死亡：立刻清掉记录（AI 状态随实体一起消失，不用再恢复） */
    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityLiving) {
            STUNNED.remove(event.getEntityLiving());
        }
    }

    /** 世界卸载：清空记录，避免跨世界/重进存档残留 */
    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) {
            STUNNED.clear();
        }
    }

    /** 调试用：当前被击晕的实体数 */
    public static int stunnedCount() {
        return STUNNED.size();
    }

    static {
        TGCEAddon.getLogger().info("[相位] 击晕机制：非玩家生物移除 AI {} tick，玩家保持药水效果", STUN_TICKS);
    }

}
