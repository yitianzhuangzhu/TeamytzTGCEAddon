package com.teamytz.tgceaddon.util;

import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * 原版粒子发射小工具（服务端调一次 → 附近所有玩家都看得到）。
 *
 * 为什么要它：炮塔开火烟 / HE 爆炸一开始走的是科技枪的 FX 包
 * （{@code TGPackets.wrapper.sendToAllAround(new PacketSpawnParticle("..."))}），
 * 实测在本整合包里**发了但看不到**（炮口烟、爆炸都没体现出来；本模组的照明弹
 * 最后也是改用原版 LAVA 粒子解决的）。所以可见性走原版粒子，科技枪 FX 只当额外装饰。
 *
 * 关键点：原版粒子在服务端是 {@link WorldServer} 广播，
 * 而且 WorldServer 的重载比 World 多一个 {@code longDistance} 参数——
 * 默认只发给 **32 格**内的玩家，给 true 才扩到 **512 格**。
 * 炮塔射程 64 格、远距离命中时玩家离爆点可能几十格，不放大范围就什么都看不见。
 */
public final class ModParticles {

    private ModParticles() {
    }

    /**
     * 在 (x,y,z) 撒一团 count 颗粒子：位置抖动 ±spread 格，速度 speed（原版"随机方向"语义）。
     * 服务端 → 一次网络包发 512 格内所有玩家；客户端 → 本地循环生成（观感一致）。
     */
    public static void burst(World world, EnumParticleTypes type, double x, double y, double z,
                             int count, double spread, double speed) {
        if (world == null || type == null || count <= 0) {
            return;
        }
        if (world instanceof WorldServer) {
            ((WorldServer) world).spawnParticle(type, true, x, y, z, count, spread, spread, spread, speed);
            return;
        }
        for (int i = 0; i < count; i++) {
            double vx = (world.rand.nextDouble() - 0.5D) * 2.0D * speed;
            double vy = (world.rand.nextDouble() - 0.5D) * 2.0D * speed;
            double vz = (world.rand.nextDouble() - 0.5D) * 2.0D * speed;
            world.spawnParticle(type,
                    x + (world.rand.nextDouble() - 0.5D) * 2.0D * spread,
                    y + (world.rand.nextDouble() - 0.5D) * 2.0D * spread,
                    z + (world.rand.nextDouble() - 0.5D) * 2.0D * spread,
                    vx, vy, vz);
        }
    }

    /**
     * 沿方向 (dx,dy,dz)（单位向量）喷出一串粒子：第 i 颗放在起点 + 方向 × 距离，
     * 用于"炮口烟往外冲"这种有方向的效果。length = 最远喷出距离（格）。
     */
    public static void jet(World world, EnumParticleTypes type, double x, double y, double z,
                           double dx, double dy, double dz, int count, double length,
                           double spread, double speed) {
        if (world == null || count <= 0) {
            return;
        }
        for (int i = 0; i < count; i++) {
            double d = length * (i + 1.0D) / count;
            burst(world, type, x + dx * d, y + dy * d, z + dz * d, 1, spread, speed);
        }
    }
}
