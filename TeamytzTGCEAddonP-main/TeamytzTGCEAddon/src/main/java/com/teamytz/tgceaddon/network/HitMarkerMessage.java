package com.teamytz.tgceaddon.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 玩家弹药命中反馈（1.13.9，服务端 → 客户端）。
 * 只通知客户端显示 1 秒“击中”提示，不带数据。
 */
public class HitMarkerMessage implements IMessage {

    public HitMarkerMessage() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<HitMarkerMessage, IMessage> {
        @Override
        public IMessage onMessage(HitMarkerMessage message, MessageContext ctx) {
            Minecraft.getMinecraft().addScheduledTask(
                    com.teamytz.tgceaddon.client.HitMarkerClientState::trigger);
            return null;
        }
    }
}
