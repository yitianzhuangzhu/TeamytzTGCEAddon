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
        ItemStack back = FlightManager.getBackpack(player);
        // 1.14.5：TG 原版喷气背包设计 —— 只要燃料耗尽且有 FUEL_TANK，
        // 无论当前处于地面/停机/动力/滑翔/普通上升，立即更换燃料罐（消耗满罐、返还空罐）。
        if (!back.isEmpty()) {
            tryAutoReloadFuel(player, s, back);
        }
        if (s.phase == FlightPhase.OFF && !s.gliding) {
            maybeSendFuel(player, s, back.isEmpty() ? -1 : back.getItemDamage());
            return;
        }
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
            // 耗尽即换罐（包括 CUSTOM_POWERED 动力段；不再强制先滑翔）。
            tryAutoReloadFuel(player, s, back);
        }
        int after = back.getItemDamage();
        maybeSendFuel(player, s, after);
        if (FlightConfig.DEBUG_LOG && after != before && after % 250 == 0) {
            TGCEAddon.getLogger().info("[Flight] 燃料 {} -> {} phase={} throttle={}",
                    before, after, s.phase, String.format("%.2f", s.throttle));
        }
    }

    /** 1.14.5：燃料耗尽时自动消耗背包里的满 FUEL_TANK、返还空罐（三个背包共用）。 */
    private static void tryAutoReloadFuel(EntityPlayer player, FlightState s, ItemStack back) {
        if (player == null || player.isCreative() || back == null || back.isEmpty()) {
            return;
        }
        if (back.getItemDamage() >= back.getMaxDamage()) {
            ItemElytraJetpack.tryReloadFuel(back, player);
            if (back.getItemDamage() < back.getMaxDamage()) {
                s.fuelAccum = 0.0D;
            }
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
