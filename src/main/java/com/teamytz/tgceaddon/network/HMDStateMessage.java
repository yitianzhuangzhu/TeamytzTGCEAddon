package com.teamytz.tgceaddon.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 头瞄控制状态同步（服务端 → 客户端，0.34.0）。
 *
 * <p>HUD 需要知道"头瞄火控是否开启"才能显示落点标记；状态真值在服务端，
 * 每次切换/自动关闭都会发这个包。</p>
 */
public class HMDStateMessage implements IMessage {

    private boolean active;

    public HMDStateMessage() {
    }

    public HMDStateMessage(boolean active) {
        this.active = active;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.active = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.active);
    }

    public static class Handler implements IMessageHandler<HMDStateMessage, IMessage> {

        @Override
        public IMessage onMessage(HMDStateMessage message, MessageContext ctx) {
            if (ctx.side == Side.CLIENT) {
                net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(
                        () -> com.teamytz.tgceaddon.client.HmdClientState.set(message.active));
            }
            return null;
        }
    }
}
