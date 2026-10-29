package com.teamytz.tgceaddon.network;

import com.teamytz.tgceaddon.entities.HeadTrackerControl;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 头瞄控制开关（客户端 → 服务端）
 *
 * 玩家按「头瞄控制开关」键位时发送；服务端校验饰品是否佩戴，切换后回一条状态栏提示。
 */
public class HMDToggleMessage implements IMessage {

    public HMDToggleMessage() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<HMDToggleMessage, IMessage> {

        @Override
        public IMessage onMessage(HMDToggleMessage message, MessageContext ctx) {
            if (ctx.side == Side.SERVER) {
                EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    boolean on = HeadTrackerControl.toggle(player);
                    player.sendStatusMessage(new TextComponentTranslation(
                            on ? "tgceaddon.hmd.toggle.on" : "tgceaddon.hmd.toggle.off"), true);
                });
            }
            return null;
        }
    }
}
