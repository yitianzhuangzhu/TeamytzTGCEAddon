package com.teamytz.tgceaddon.events;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.network.HitMarkerMessage;
import com.teamytz.tgceaddon.network.PacketHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.WeakHashMap;

/**
 * 玩家弹药命中反馈（1.13.9，服务端）。
 *
 * <p>判定规则：LivingHurtEvent 的 true source 是玩家，且伤害来自玩家弹药（直接来源是投射物，
 * 或爆炸类伤害；直接近战 / 空手 / 玩家自身不提示）。命中后向该玩家发送 {@link HitMarkerMessage}；
 * 同一玩家同一游戏 tick 至多发一次，避免霰弹/爆炸同时命中多个目标刷屏。</p>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class HitMarkerHandler {

    private static final WeakHashMap<EntityPlayer, Long> LAST_SENT_TICK = new WeakHashMap<>();

    private HitMarkerHandler() {
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event == null || event.getAmount() <= 0.0F) {
            return;
        }
        EntityLivingBase victim = event.getEntityLiving();
        if (victim == null || victim.world == null || victim.world.isRemote) {
            return;
        }
        DamageSource source = event.getSource();
        if (source == null) {
            return;
        }
        Entity trueSource = source.getTrueSource();
        if (!(trueSource instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) trueSource;
        if (victim == player) {
            return;
        }
        Entity immediate = source.getImmediateSource();
        String type = source.getDamageType() == null ? "" : source.getDamageType().toLowerCase();
        boolean explosive = source.isExplosion() || type.contains("explosion");
        // 弹药/导弹：直接来源不是玩家本人（子弹/弹丸/光束/火箭），或爆炸类伤害
        boolean ammo = (immediate != null && immediate != player) || explosive;
        if (!ammo) {
            return;
        }
        // 同一 tick 同一玩家只发一次（多目标命中/爆炸）
        World world = player.world;
        long now = world == null ? 0L : world.getTotalWorldTime();
        Long last = LAST_SENT_TICK.get(player);
        if (last != null && last.longValue() == now) {
            return;
        }
        LAST_SENT_TICK.put(player, now);
        if (player instanceof EntityPlayerMP) {
            PacketHandler.sendTo(new HitMarkerMessage(), (EntityPlayerMP) player);
        }
    }
}
