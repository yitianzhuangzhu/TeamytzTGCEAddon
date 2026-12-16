package com.teamytz.tgceaddon.network;

import com.teamytz.tgceaddon.radar.PlayerRadarProvider;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 火控升级：请求锁定/切换当前目标（1.13.0，客户端 → 服务端）。
 * 服务端校验头显+火控升级后，在雷达探测到的空中目标中按准星接近度循环选择。
 */
public class FireControlLockMessage implements IMessage {

    public FireControlLockMessage() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<FireControlLockMessage, IMessage> {
        @Override
        public IMessage onMessage(FireControlLockMessage message, MessageContext ctx) {
            if (ctx.side == Side.SERVER) {
                EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> PlayerRadarProvider.cycleLock(player));
            }
            return null;
        }
    }
}
