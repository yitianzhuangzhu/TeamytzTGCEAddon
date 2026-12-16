package com.teamytz.tgceaddon.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 玩家空对空雷达接触点同步（1.13.0，服务端 → 客户端，每 5 tick）。
 *
 * <p>无实体引用，只发可控数组；最多 16 个接触点。坐标是实体脚部世界坐标，velocity 单位格/tick。</p>
 */
public class RadarContactsMessage implements IMessage {

    public static final int MAX_CONTACTS = 16;

    public int[] ids = new int[0];
    public float[] px = new float[0];
    public float[] py = new float[0];
    public float[] pz = new float[0];
    public float[] vx = new float[0];
    public float[] vy = new float[0];
    public float[] vz = new float[0];
    public int lockedId = -1;

    public RadarContactsMessage() {
    }

    public RadarContactsMessage(int[] ids, float[] px, float[] py, float[] pz,
                                float[] vx, float[] vy, float[] vz, int lockedId) {
        this.ids = ids;
        this.px = px;
        this.py = py;
        this.pz = pz;
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.lockedId = lockedId;
    }

    public static RadarContactsMessage empty() {
        return new RadarContactsMessage(new int[0], new float[0], new float[0], new float[0],
                new float[0], new float[0], new float[0], -1);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int n = Math.max(0, Math.min(MAX_CONTACTS, buf.readInt()));
        ids = new int[n];
        px = new float[n];
        py = new float[n];
        pz = new float[n];
        vx = new float[n];
        vy = new float[n];
        vz = new float[n];
        for (int i = 0; i < n; i++) {
            ids[i] = buf.readInt();
            px[i] = buf.readFloat();
            py[i] = buf.readFloat();
            pz[i] = buf.readFloat();
            vx[i] = buf.readFloat();
            vy[i] = buf.readFloat();
            vz[i] = buf.readFloat();
        }
        lockedId = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        int n = Math.min(MAX_CONTACTS, ids.length);
        buf.writeInt(n);
        for (int i = 0; i < n; i++) {
            buf.writeInt(ids[i]);
            buf.writeFloat(px[i]);
            buf.writeFloat(py[i]);
            buf.writeFloat(pz[i]);
            buf.writeFloat(vx[i]);
            buf.writeFloat(vy[i]);
            buf.writeFloat(vz[i]);
        }
        buf.writeInt(lockedId);
    }

    public static class Handler implements IMessageHandler<RadarContactsMessage, IMessage> {
        @Override
        public IMessage onMessage(RadarContactsMessage message, MessageContext ctx) {
            final int[] ids = message.ids.clone();
            final float[] px = message.px.clone();
            final float[] py = message.py.clone();
            final float[] pz = message.pz.clone();
            final float[] vx = message.vx.clone();
            final float[] vy = message.vy.clone();
            final float[] vz = message.vz.clone();
            final int locked = message.lockedId;
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(
                    () -> com.teamytz.tgceaddon.client.RadarClientState.update(
                            ids, px, py, pz, vx, vy, vz, locked));
            return null;
        }
    }
}
