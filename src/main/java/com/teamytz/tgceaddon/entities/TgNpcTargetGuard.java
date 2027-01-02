package com.teamytz.tgceaddon.entities;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;

/**
 * 科技枪 NPC 的"失效攻击目标"清理（v2 重建，沿用上轮已验证方案）。
 *
 * <p>科技枪 {@code EntityAIAttackTGMelee.updateTask()} 在攻击目标被移除（死亡/收回/退服）后
 * 仍可能继续运行并 NPE 崩服。这里每 20 tick 扫一遍科技枪 NPC，
 * 目标已死亡或包围盒为空时清空其攻击目标。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class TgNpcTargetGuard {

    private static final int INTERVAL = 20;
    private static long lastScan = Long.MIN_VALUE;

    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        long now = event.world.getTotalWorldTime();
        if (lastScan != Long.MIN_VALUE && now - lastScan < INTERVAL) {
            return;
        }
        lastScan = now;

        int cleared = 0;
        for (Entity e : new ArrayList<>(event.world.loadedEntityList)) {
            if (!(e instanceof techguns.entities.npcs.GenericNPC)) {
                continue;
            }
            EntityLiving npc = (EntityLiving) e;
            EntityLivingBase target = npc.getAttackTarget();
            if (target != null && (target.isDead || target.getEntityBoundingBox() == null)) {
                npc.setAttackTarget(null);
                cleared++;
            }
        }
        if (cleared > 0) {
            TGCEAddon.getLogger().debug("[兼容] 清理了 {} 个科技枪 NPC 的失效攻击目标", cleared);
        }
    }
}
