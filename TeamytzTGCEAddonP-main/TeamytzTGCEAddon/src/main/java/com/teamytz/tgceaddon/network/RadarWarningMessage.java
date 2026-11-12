package com.teamytz.tgceaddon.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * RWR 雷达告警同步（服务端 → 客户端，0.51.0）。
 *
 * <p>每次扫描把当前所有"正在照射玩家的雷达"和"朝玩家飞来的导弹"打包发过去：
 * 每个接触点 = 方位（相对世界 +Z 的弧度）+ 距离 + 类型 + 是否接近。</p>
 */
public class RadarWarningMessage implements IMessage {

    /** 接触点类型 */
    public static final byte TYPE_RADAR = 0;
    public static final byte TYPE_MISSILE = 1;

    public float[] bearing = new float[0];     // 世界方位（弧度，atan2(dx,dz)）
    public float[] distance = new float[0];    // 距玩家距离（格）
    public byte[] type = new byte[0];          // TYPE_RADAR / TYPE_MISSILE
    public boolean[] incoming = new boolean[0];

    public RadarWarningMessage() {
    }

    public RadarWarningMessage(float[] bearing, float[] distance, byte[] type, boolean[] incoming) {
        this.bearing = bearing;
        this.distance = distance;
        this.type = type;
        this.incoming = incoming;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int n = buf.readByte();
        this.bearing = new float[n];
        this.distance = new float[n];
        this.type = new byte[n];
        this.incoming = new boolean[n];
        for (int i = 0; i < n; i++) {
            this.bearing[i] = buf.readFloat();
            this.distance[i] = buf.readFloat();
            this.type[i] = buf.readByte();
            this.incoming[i] = buf.readBoolean();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        int n = Math.min(this.bearing.length, 24);
        buf.writeByte(n);
        for (int i = 0; i < n; i++) {
            buf.writeFloat(this.bearing[i]);
            buf.writeFloat(this.distance[i]);
            buf.writeByte(this.type[i]);
            buf.writeBoolean(this.incoming[i]);
        }
    }

    public static class Handler implements IMessageHandler<RadarWarningMessage, IMessage> {

        @Override
        public IMessage onMessage(RadarWarningMessage message, MessageContext ctx) {
            if (ctx.side == Side.CLIENT) {
                final float[] b = message.bearing.clone();
                final float[] d = message.distance.clone();
                final byte[] t = message.type.clone();
                final boolean[] in = message.incoming.clone();
                net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(
                        () -> com.teamytz.tgceaddon.client.RwrClientState.update(b, d, t, in));
            }
            return null;
        }
    }
}
