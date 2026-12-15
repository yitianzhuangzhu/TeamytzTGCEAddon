package com.teamytz.tgceaddon.flight;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.item.ItemElytraJetpack;
import com.teamytz.tgceaddon.network.FlightFuelMessage;
import com.teamytz.tgceaddon.network.PacketHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 服务端飞行处理：燃料权威扣减/燃料罐补充、fallDistance 保护、状态过期清理、
 * 向客户端同步燃料耐久。Phase 1（玩家背包 Host）。
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public final class ServerFlightHandler {

    private static final int STATE_TIMEOUT_TICKS = 10;

    private ServerFlightHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        EntityPlayer player = event.player;
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        FlightState s = FlightManager.getServerState(player);
        if (s == null) {
            return;
        }
        long now = player.world.getTotalWorldTime();
        if (s.phase != FlightPhase.OFF || s.gliding) {
            if (s.lastUpdateTick < 0L || now - s.lastUpdateTick > STATE_TIMEOUT_TICKS) {
                // 客户端停止上报（掉线/切换/异常）：回到 OFF
                s.phase = FlightPhase.OFF;
                s.gliding = false;
                s.throttle = 0.0D;
            }
        }
        if (s.phase == FlightPhase.OFF && !s.gliding) {
            maybeSendFuel(player, s, -1);
            return;
        }

        ItemStack back = FlightManager.getBackpack(player);
        if (back.isEmpty()) {
            s.phase = FlightPhase.OFF;
            s.gliding = false;
            s.throttle = 0.0D;
            return;
        }

        if (s.phase.isCustomFlight() || s.phase == FlightPhase.JETPACK_ASCENT || s.gliding) {
            player.fallDistance = 0.0F;
        }

        // 燃料消耗（服务端权威）
        int before = back.getItemDamage();
        if (!player.isCreative()) {
            double need = 0.0D;
            if (s.phase == FlightPhase.CUSTOM_POWERED) {
                need = FlightMath.clamp(s.throttle, 0.0D, 1.0D) * FlightConfig.FULL_THROTTLE_FUEL_PER_TICK;
            } else if (s.phase == FlightPhase.JETPACK_ASCENT) {
                need = FlightConfig.ASCENT_FUEL_PER_TICK;
            }
            if (need > 0.0D && before < back.getMaxDamage()) {
                s.fuelAccum += need;
                while (s.fuelAccum >= 1.0D && back.getItemDamage() < back.getMaxDamage()) {
                    s.fuelAccum -= 1.0D;
                    back.damageItem(1, player);
                }
            }
            // 动力飞行中不自动装填：燃油耗尽必须先进入滑翔（docs/13 v5）；
            // 进入滑翔后允许燃料罐自动装填/外部补充，客户端检测到燃料恢复会自动重新点火。
            if (back.getItemDamage() >= back.getMaxDamage()
                    && (s.phase == FlightPhase.OFF || s.phase == FlightPhase.JETPACK_ASCENT
                    || s.phase == FlightPhase.CUSTOM_GLIDE)) {
                ItemElytraJetpack.tryReloadFuel(back, player);
                if (back.getItemDamage() < back.getMaxDamage()) {
                    s.fuelAccum = 0.0D;
                }
            }
        }
        int after = back.getItemDamage();
        maybeSendFuel(player, s, after);
        if (FlightConfig.DEBUG_LOG && after != before && after % 250 == 0) {
            TGCEAddon.getLogger().info("[Flight] 燃料 {} -> {} phase={} throttle={}",
                    before, after, s.phase, String.format("%.2f", s.throttle));
        }
    }

    private static void maybeSendFuel(EntityPlayer player, FlightState s, int damage) {
        if (damage < 0) {
            return;
        }
        int phaseId = s.phase.id;
        if (s.lastSentFuelDamage != damage || s.lastSentPhase != phaseId) {
            s.lastSentFuelDamage = damage;
            s.lastSentPhase = phaseId;
            if (player instanceof EntityPlayerMP) {
                PacketHandler.sendTo(new FlightFuelMessage(damage), (EntityPlayerMP) player);
            }
        }
    }
}
