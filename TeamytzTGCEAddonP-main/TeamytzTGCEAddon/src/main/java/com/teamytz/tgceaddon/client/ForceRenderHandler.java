package com.teamytz.tgceaddon.client;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import techguns.entities.projectiles.RocketProjectile;

/**
 * 1.13.6：客户端强制渲染兜底。
 *
 * <p>用户反馈飞行时玩家偶尔不渲染，玩家附近/前方的导弹也偶发不渲染。日志没有异常，
 * 机器安装了 OptiFine；除第三人称越顶相机归一化外，这里再把所有玩家和导弹实体标记为
 * 不参与视锥剔除（ignoreFrustumCheck），避免实体剔除/相机滚转导致的目标消失。</p>
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class ForceRenderHandler {

    private ForceRenderHandler() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.world == null) {
            return;
        }
        if (mc.player != null) {
            mc.player.ignoreFrustumCheck = true;
        }
        for (EntityPlayer p : mc.world.playerEntities) {
            if (p != null) {
                p.ignoreFrustumCheck = true;
            }
        }
        for (Entity e : mc.world.loadedEntityList) {
            if (e instanceof RocketProjectile) {
                e.ignoreFrustumCheck = true;
            }
            // 1.14.3：强制渲染热诱弹
            if (e instanceof com.teamytz.tgceaddon.entities.EntityFlare) {
                e.ignoreFrustumCheck = true;
            }
        }
    }
}
