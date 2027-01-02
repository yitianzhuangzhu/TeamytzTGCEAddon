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

import java.util.ArrayList;
import java.util.List;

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

    /**
     * 1.14.6：需要强制渲染的实体（玩家/FB/导弹/热诱弹）。
     * 同时供 MixinFrustumForceNearby 使用：这些实体所在的区块段即使被相机滚转/越界
     * 导致的视锥剔除排除，也必须保留在 RenderGlobal 的可见区块段列表里。
     */
    private static final List<Entity> FORCE_ENTITIES = new ArrayList<>();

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
        FORCE_ENTITIES.clear();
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
            if (e.ignoreFrustumCheck) {
                FORCE_ENTITIES.add(e);
            }
        }
        if (mc.player != null && !FORCE_ENTITIES.contains(mc.player)) {
            FORCE_ENTITIES.add(mc.player);
        }
    }

    /**
     * 1.14.6：判断一个渲染盒（区块段或实体包围盒）是否靠近强制渲染实体。
     * 对 y>255 的实体，Minecraft Chunk.addEntity 会把它们放到最上层区块段（y=240..256），
     * 因此这里把实体的 y 夹到 255 再做相交，确保高空时其所在区块段不被视锥剔除。
     */
    public static boolean isNearForcedBox(double minX, double minY, double minZ,
                                          double maxX, double maxY, double maxZ) {
        final double margin = 32.0D;
        for (Entity e : FORCE_ENTITIES) {
            if (e == null || e.isDead) {
                continue;
            }
            double ey = Math.min(e.posY, 255.0D);
            if (maxX >= e.posX - margin && minX <= e.posX + margin
                    && maxY >= ey - margin && minY <= ey + margin
                    && maxZ >= e.posZ - margin && minZ <= e.posZ + margin) {
                return true;
            }
        }
        return false;
    }
}
