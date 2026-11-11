package com.teamytz.tgceaddon.damagesystem;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 相位击晕：**临时移除生物 AI**（0.44.1）。
 *
 * <p>需求：相位武器的击晕档命中后，非玩家生物在 5 秒内「AI 被移除」，到时自动恢复；
 * <b>玩家保持原样</b>（失明/缓慢/挖掘疲劳 + 伤害）。</p>
 *
 * <h3>0.44.1 修的两个坑</h3>
 * <ul>
 *   <li><b>弱引用被回收</b>：原来用 {@code WeakHashMap<EntityLiving, Long>} 做键，
 *       记录可能被 GC 掉，AI 就永远停着。现在改成 <b>实体 id → 到期 tick</b> 的强引用表，
 *       到期再用 {@code world.getEntityByID} 找回实体。</li>
 *   <li><b>光束续命</b>：光束实体存活期间会每 tick 重复命中并刷新计时，
 *       所以"停火"后还在飞的光束会继续续命。现在加 {@link #MAX_TICKS} 硬上限，
 *       并在恢复时打印日志，能直观确认恢复逻辑执行了。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class PhaserStun {

    /** 击晕时长（tick）：5 秒 */
    public static final int STUN_TICKS = 100;

    /** 单次击晕的硬上限（tick）：防止被无限刷新导致永久冻住 */
    public static final int MAX_TICKS = 300;

    /** 实体 id → 到期 tick */
    private static final Map<Integer, Long> STUNNED = new HashMap<>();
    /** 实体 id → 所在世界（到期找回实体） */
    private static final Map<Integer, World> STUN_WORLD = new HashMap<>();
    /** 实体 id → 首次被击晕的 tick（用于 MAX_TICKS） */
    private static final Map<Integer, Long> STUN_START = new HashMap<>();

    /**
     * 对目标施加相位击晕。
     *
     * @return true 表示"AI 已被移除"（生物）；false 表示走原来的药水路线（玩家等）
     */
    public static boolean apply(EntityLivingBase target) {
        if (target == null || target.isDead) {
            return false;
        }
        if (target instanceof EntityPlayer) {
            return false;   // 玩家保持原样
        }
        if (!(target instanceof EntityLiving)) {
            return false;
        }
        EntityLiving living = (EntityLiving) target;
        if (living.world == null || living.world.isRemote) {
            return false;
        }

        int id = living.getEntityId();
        long now = living.world.getTotalWorldTime();
        long end = now + STUN_TICKS;

        Long start = STUN_START.get(id);
        if (start == null) {
            STUN_START.put(id, now);
        } else {
            long hardEnd = start + MAX_TICKS;
            if (end > hardEnd) {
                end = hardEnd;
            }
        }

        boolean first = !STUNNED.containsKey(id);
        living.setNoAI(true);
        living.setAttackTarget(null);
        living.setRevengeTarget(null);
        STUNNED.put(id, end);
        STUN_WORLD.put(id, living.world);
        if (first) {
            TGCEAddon.getLogger().info("[相位] 击晕开始（移除 AI {} tick）：{}（id={}）",
                    STUN_TICKS, living.getName(), id);
        }
        return true;
    }

    public static boolean isStunned(EntityLivingBase entity) {
        return entity != null && STUNNED.containsKey(entity.getEntityId());
    }

    /** 立即解除某实体的击晕（供其它逻辑调用） */
    public static void release(EntityLivingBase entity) {
        if (entity instanceof EntityLiving && entity.world != null && !entity.world.isRemote) {
            restore((EntityLiving) entity);
        }
    }

    private static void restore(EntityLiving living) {
        living.setNoAI(false);
        int id = living.getEntityId();
        STUNNED.remove(id);
        STUN_WORLD.remove(id);
        STUN_START.remove(id);
    }

    /** 每 tick 检查到期（服务端）。<b>必须是 static</b>：@Mod.EventBusSubscriber 注册的是 Class，只扫描静态 @SubscribeEvent。 */
    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote || STUNNED.isEmpty()) {
            return;
        }
        World world = event.world;
        long now = world.getTotalWorldTime();
        List<Integer> due = new ArrayList<>();
        for (Iterator<Map.Entry<Integer, Long>> it = STUNNED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Long> e = it.next();
            World w = STUN_WORLD.get(e.getKey());
            if (w != null && w != world) {
                continue;   // 实体在别的世界，交给那个世界 tick 处理
            }
            if (now >= e.getValue()) {
                due.add(e.getKey());
                it.remove();
            }
        }
        for (Integer id : due) {
            Entity entity = world.getEntityByID(id);
            if (entity instanceof EntityLiving) {
                EntityLiving living = (EntityLiving) entity;
                living.setNoAI(false);
                TGCEAddon.getLogger().info("[相位] 击晕结束，恢复 AI：{}（id={}）", living.getName(), id);
            }
            STUN_WORLD.remove(id);
            STUN_START.remove(id);
        }
    }

    /** 生物死亡：清掉记录 */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (e != null) {
            STUNNED.remove(e.getEntityId());
            STUN_WORLD.remove(e.getEntityId());
            STUN_START.remove(e.getEntityId());
        }
    }

    /** 世界卸载：清空（下次进入时 AI 由存档/实体重建，不需要我们维护） */
    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) {
            STUNNED.clear();
            STUN_WORLD.clear();
            STUN_START.clear();
        }
    }

    public static int stunnedCount() {
        return STUNNED.size();
    }
}
