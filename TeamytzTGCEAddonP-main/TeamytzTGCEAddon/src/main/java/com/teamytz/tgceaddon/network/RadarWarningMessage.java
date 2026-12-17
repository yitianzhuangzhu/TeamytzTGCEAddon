package com.teamytz.tgceaddon.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * RWR 雷达告警同步（服务端 → 客户端，0.51.0 / 0.52.0 加 tracking）。
 *
 * <p>每个接触点：方位（世界 atan2(dx,dz)）、距离、类型、是否接近、是否已被锁定。</p>
 */
public class RadarWarningMessage implements IMessage {

    /** 接触点类型 */
    public static final byte TYPE_RADAR = 0;
    public static final byte TYPE_MISSILE = 1;
    /** 1.14.2：FB 战斗机机载雷达（RWR 上用“？”显示，仍参与 tracking/敌跟踪） */
    public static final byte TYPE_FB_RADAR = 2;
    /** 1.14.3：非罗兰的普通炮塔雷达模块（RWR 上显示“AI”） */
    public static final byte TYPE_AI_RADAR = 3;

    public float[] bearing = new float[0];      // 世界方位（弧度，atan2(dx,dz)）
    public float[] distance = new float[0];     // 距玩家距离（格）
    public byte[] type = new byte[0];           // TYPE_RADAR / TYPE_MISSILE
    public boolean[] incoming = new boolean[0]; // 导弹是否在接近
    public boolean[] tracking = new boolean[0]; // 该雷达是否已把玩家当目标（显示"敌跟踪"）
    /** 1.09.0：信号源稳定 ID（客户端据此判断“新的信号源”并播放 new 音效）。 */
    public int[] sourceId = new int[0];

    public RadarWarningMessage() {
    }

    public RadarWarningMessage(float[] bearing, float[] distance, byte[] type,
                               boolean[] incoming, boolean[] tracking) {
        this(bearing, distance, type, incoming, tracking, new int[type.length]);
    }

    public RadarWarningMessage(float[] bearing, float[] distance, byte[] type,
                               boolean[] incoming, boolean[] tracking, int[] sourceId) {
        this.bearing = bearing;
        this.distance = distance;
        this.type = type;
        this.incoming = incoming;
        this.tracking = tracking;
        this.sourceId = sourceId != null ? sourceId : new int[type.length];
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int n = buf.readByte();
        this.bearing = new float[n];
        this.distance = new float[n];
        this.type = new byte[n];
        this.incoming = new boolean[n];
        this.tracking = new boolean[n];
        this.sourceId = new int[n];
        for (int i = 0; i < n; i++) {
            this.bearing[i] = buf.readFloat();
            this.distance[i] = buf.readFloat();
            this.type[i] = buf.readByte();
            this.incoming[i] = buf.readBoolean();
            this.tracking[i] = buf.readBoolean();
            this.sourceId[i] = buf.readInt();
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
            buf.writeBoolean(i < this.tracking.length && this.tracking[i]);
            buf.writeInt(i < this.sourceId.length ? this.sourceId[i] : 0);
        }
    }

    /** 空包（玩家没戴齐饰品时用来立刻清空 HUD） */
    public static RadarWarningMessage empty() {
        return new RadarWarningMessage(new float[0], new float[0], new byte[0],
                new boolean[0], new boolean[0], new int[0]);
    }

    public static class Handler implements IMessageHandler<RadarWarningMessage, IMessage> {

        @Override
        public IMessage onMessage(RadarWarningMessage message, MessageContext ctx) {
            if (ctx.side == Side.CLIENT) {
                final float[] b = message.bearing.clone();
                final float[] d = message.distance.clone();
                final byte[] t = message.type.clone();
                final boolean[] in = message.incoming.clone();
                final boolean[] tr = message.tracking.clone();
                final int[] sid = message.sourceId.clone();
                net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(
                        () -> com.teamytz.tgceaddon.client.RwrClientState.update(b, d, t, in, tr, sid));
            }
            return null;
        }
    }
}
