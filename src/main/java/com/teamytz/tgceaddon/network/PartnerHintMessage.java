package com.teamytz.tgceaddon.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 伙伴状态提示（服务端 → 客户端，v2 重建沿用）。
 *
 * <p>切换 跟随/留守 后在 HUD 显示一行提示（照 TeamytzViewPoint 的写法）。</p>
 */
public class PartnerHintMessage implements IMessage {

    private String translateKey = "";
    private int durationMs = 1200;

    public PartnerHintMessage() {
    }

    public PartnerHintMessage(String translateKey, int durationMs) {
        this.translateKey = translateKey;
        this.durationMs = durationMs;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.translateKey = ByteBufUtils.readUTF8String(buf);
        this.durationMs = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, this.translateKey == null ? "" : this.translateKey);
        buf.writeInt(this.durationMs);
    }

    public static class Handler implements IMessageHandler<PartnerHintMessage, IMessage> {
        @Override
        @SideOnly(Side.CLIENT)
        public IMessage onMessage(PartnerHintMessage message, MessageContext ctx) {
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(
                    () -> com.teamytz.tgceaddon.client.hud.PartnerHintHud.show(
                            message.translateKey, message.durationMs));
            return null;
        }
    }
}
