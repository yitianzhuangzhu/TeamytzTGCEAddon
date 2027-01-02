package com.teamytz.tgceaddon.network;

import com.teamytz.tgceaddon.flight.FlightManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 服务端 → 客户端：飞行背包燃料耐久值（服务端权威扣减/燃料罐补充后同步）。
 */
public class FlightFuelMessage implements IMessage {

    private int damage;

    public FlightFuelMessage() {
    }

    public FlightFuelMessage(int damage) {
        this.damage = damage;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.damage = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.damage);
    }

    public static class Handler implements IMessageHandler<FlightFuelMessage, IMessage> {
        @Override
        public IMessage onMessage(FlightFuelMessage message, MessageContext ctx) {
            if (ctx.side == Side.CLIENT) {
                Minecraft.getMinecraft().addScheduledTask(() -> {
                    EntityPlayer player = Minecraft.getMinecraft().player;
                    if (player != null) {
                        FlightManager.setClientFuelDamage(player, message.damage);
                    }
                });
            }
            return null;
        }
    }
}
