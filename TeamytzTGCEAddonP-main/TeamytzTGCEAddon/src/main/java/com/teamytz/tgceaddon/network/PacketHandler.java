package com.teamytz.tgceaddon.network;

import com.teamytz.tgceaddon.TGCEAddon;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.relauncher.Side;

import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;

/**
 * 网络包处理器
 */
public class PacketHandler
{
    private static SimpleNetworkWrapper network;
    private static int discriminator = 0;

    public static void init()
    {
        network = new SimpleNetworkWrapper(TGCEAddon.MODID);

        // 导弹死亡同步包(服务端 → 客户端)
        network.registerMessage(MissileDeathMessage.Handler.class, MissileDeathMessage.class, discriminator++, Side.CLIENT);
        // 启动鞘翅飞行包(客户端 → 服务端)
        network.registerMessage(ElytraStartMessage.Handler.class, ElytraStartMessage.class, discriminator++, Side.SERVER);
        // 结束鞘翅飞行包(客户端 → 服务端)
        network.registerMessage(ElytraStopMessage.Handler.class, ElytraStopMessage.class, discriminator++, Side.SERVER);
        // 加速状态包(客户端 → 服务端)
        network.registerMessage(BoostStateMessage.Handler.class, BoostStateMessage.class, discriminator++, Side.SERVER);
        // 锁定武器:索敌开始(客户端 → 服务端)
        network.registerMessage(LockOnStartMessage.Handler.class, LockOnStartMessage.class, discriminator++, Side.SERVER);
        // 锁定武器:锁定状态同步(服务端 → 客户端)
        network.registerMessage(LockStateMessage.Handler.class, LockStateMessage.class, discriminator++, Side.CLIENT);
        // 锁定武器:发射请求(客户端 → 服务端)
        network.registerMessage(IRFireMessage.Handler.class, IRFireMessage.class, discriminator++, Side.SERVER);
        // 头瞄控制器:开关控制模式(客户端 → 服务端)
        network.registerMessage(HMDToggleMessage.Handler.class, HMDToggleMessage.class, discriminator++, Side.SERVER);
        // 头瞄控制器:开火请求(客户端 → 服务端)
        network.registerMessage(HMDFireMessage.Handler.class, HMDFireMessage.class, discriminator++, Side.SERVER);
        // 头瞄控制器:控制状态同步(服务端 → 客户端,HUD 用)
        network.registerMessage(HMDStateMessage.Handler.class, HMDStateMessage.class, discriminator++, Side.CLIENT);
        // RWR 雷达告警（服务端 → 客户端，0.51.0）
        network.registerMessage(RadarWarningMessage.Handler.class, RadarWarningMessage.class, discriminator++, Side.CLIENT);
        // 伙伴模式提示（v2 重建）：切换跟随/留守后的 HUD 文字
        network.registerMessage(PartnerHintMessage.Handler.class, PartnerHintMessage.class, discriminator++, Side.CLIENT);
        // 全新飞行机制：客户端飞行阶段/油门同步（客户端 → 服务端）
        network.registerMessage(FlightSyncMessage.Handler.class, FlightSyncMessage.class, discriminator++, Side.SERVER);
        // 全新飞行机制：服务端燃料耐久同步（服务端 → 客户端）
        network.registerMessage(FlightFuelMessage.Handler.class, FlightFuelMessage.class, discriminator++, Side.CLIENT);
        // 1.13.0：空对空雷达接触点同步（服务端 → 客户端）
        network.registerMessage(RadarContactsMessage.Handler.class, RadarContactsMessage.class, discriminator++, Side.CLIENT);
        // 1.13.0：火控锁定/切换目标请求（客户端 → 服务端）
        network.registerMessage(FireControlLockMessage.Handler.class, FireControlLockMessage.class, discriminator++, Side.SERVER);
        // 1.13.9：玩家弹药命中反馈（服务端 → 客户端）
        network.registerMessage(HitMarkerMessage.Handler.class, HitMarkerMessage.class, discriminator++, Side.CLIENT);
        // 核弹重做（docs/18）：核爆事件开始（服务端 -> 客户端）
        network.registerMessage(NukeEventMessage.Handler.class, NukeEventMessage.class, discriminator++, Side.CLIENT);
    }

    public static void sendToServer(IMessage message)
    {
        network.sendToServer(message);
    }

    public static void sendTo(IMessage message, EntityPlayerMP player)
    {
        network.sendTo(message, player);
    }

    public static void sendToAll(IMessage message)
    {
        network.sendToAll(message);
    }

    public static void sendToAllAround(IMessage message, net.minecraftforge.fml.common.network.NetworkRegistry.TargetPoint point)
    {
        network.sendToAllAround(message, point);
    }

    public static void sendToDimension(IMessage message, int dimensionId)
    {
        network.sendToDimension(message, dimensionId);
    }
}
