package com.teamytz.tgceaddon.network;

import com.teamytz.tgceaddon.entities.HeadTrackerControl;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 头瞄开火请求（客户端 → 服务端）
 *
 * 玩家按「头瞄开火」键位时发送。服务端沿玩家视线找最近的生物，
 * 让范围内所有受控炮塔各自对它开火（各炮塔冷却独立）。
 */
public class HMDFireMessage implements IMessage {

    public HMDFireMessage() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<HMDFireMessage, IMessage> {

        @Override
        public IMessage onMessage(HMDFireMessage message, MessageContext ctx) {
            if (ctx.side == Side.SERVER) {
                EntityPlayerMP player = ctx.getServerHandler().player;
                com.teamytz.tgceaddon.TGCEAddon.getLogger().debug("[头瞄] 服务端收到开火请求: {}", player.getName());
                player.getServerWorld().addScheduledTask(() -> HeadTrackerControl.fire(player));
            }
            return null;
        }
    }
}
