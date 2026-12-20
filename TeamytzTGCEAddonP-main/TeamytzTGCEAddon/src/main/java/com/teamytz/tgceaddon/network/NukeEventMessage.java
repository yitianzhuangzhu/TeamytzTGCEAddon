package com.teamytz.tgceaddon.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 核弹重做（docs/18）：核爆事件开始通知（服务端 → 客户端，同维度广播）。
 *
 * <p>客户端用这组参数本地模拟冲击波前沿 {@code r(t) = min(rShock, speed*(worldTime-startWorldTime))}，
 * 与服务器破坏/点燃的时间轴完全一致（贴地粒子环、天空橙黄、白闪/震动都靠它）。</p>
 */
public class NukeEventMessage implements IMessage {

    public int eventId;
    public int dimension;
    public double x;
    public double y;
    public double z;
    public double rCore;
    public double rIgnite;
    public double rShock;
    public float speed;
    public long startWorldTime;

    public NukeEventMessage() {
    }

    public NukeEventMessage(int eventId, int dimension, double x, double y, double z,
                            double rCore, double rIgnite, double rShock, float speed, long startWorldTime) {
        this.eventId = eventId;
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.rCore = rCore;
        this.rIgnite = rIgnite;
        this.rShock = rShock;
        this.speed = speed;
        this.startWorldTime = startWorldTime;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.eventId = buf.readInt();
        this.dimension = buf.readInt();
        this.x = buf.readDouble();
        this.y = buf.readDouble();
        this.z = buf.readDouble();
        this.rCore = buf.readDouble();
        this.rIgnite = buf.readDouble();
        this.rShock = buf.readDouble();
        this.speed = buf.readFloat();
        this.startWorldTime = buf.readLong();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(eventId);
        buf.writeInt(dimension);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeDouble(rCore);
        buf.writeDouble(rIgnite);
        buf.writeDouble(rShock);
        buf.writeFloat(speed);
        buf.writeLong(startWorldTime);
    }

    public static class Handler implements IMessageHandler<NukeEventMessage, IMessage> {
        @Override
        public IMessage onMessage(NukeEventMessage message, MessageContext ctx) {
            Minecraft.getMinecraft().addScheduledTask(
                    () -> com.teamytz.tgceaddon.client.NukeClientState.onEvent(message));
            return null;
        }
    }
}
