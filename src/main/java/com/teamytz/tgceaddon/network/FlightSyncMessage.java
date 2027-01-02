package com.teamytz.tgceaddon.network;

import com.teamytz.tgceaddon.flight.FlightManager;
import com.teamytz.tgceaddon.flight.FlightPhase;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 客户端 → 服务端：玩家背包的飞行阶段/油门/滑翔状态。
 * 服务端据此做燃料消耗、fallDistance 保护、TemperatureSystem 温度/红外热源查询。
 */
public class FlightSyncMessage implements IMessage {

    private byte phaseId;
    private float throttle;
    private boolean gliding;

    public FlightSyncMessage() {
    }

    public FlightSyncMessage(FlightPhase phase, double throttle, boolean gliding) {
        this.phaseId = (byte) phase.id;
        this.throttle = (float) throttle;
        this.gliding = gliding;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.phaseId = buf.readByte();
        this.throttle = buf.readFloat();
        this.gliding = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(this.phaseId);
        buf.writeFloat(this.throttle);
        buf.writeBoolean(this.gliding);
    }

    public static class Handler implements IMessageHandler<FlightSyncMessage, IMessage> {
        @Override
        public IMessage onMessage(FlightSyncMessage message, MessageContext ctx) {
            if (ctx.side == Side.SERVER) {
                EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> FlightManager.acceptClientState(
                        player, FlightPhase.fromId(message.phaseId & 0xFF),
                        message.throttle, message.gliding));
            }
            return null;
        }
    }
}
