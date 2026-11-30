package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 火焰弹丸发光（0.94.2）。
 *
 * <h3>为什么不用 EntityJoinWorldEvent</h3>
 * <p>事件只触发一次，而火焰弹每 tick 都要生成一枚新的光源（{@code EntityMuzzleLight} 只有 4 tick
 * 存活，必须持续续期）。用一个 {@link TickEvent.ClientTickEvent} 扫当前世界的实体列表更直接，
 * 不需要额外注册实体，也不会因为事件遗漏而失效。</p>
 *
 * <h3>为什么扫实体列表而不是自己的集合</h3>
 * <p>火焰弹由科技枪的枪械发射，我们没有发射时机；客户端每 tick 扫一遍世界实体，
 * 按类名匹配 {@code FlamethrowerProjectile} 即可。火焰弹数量很少（存活 16 tick），
 * 遍历开销可忽略。</p>
 */
@Mod.EventBusSubscriber(Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class FlameLightHandler {

    /** 科技枪火焰弹的类名（避免编译期强依赖，也兼容 2.2.x 的包路径变化） */
    private static final String FLAME_CLASS = "techguns.entities.projectiles.FlamethrowerProjectile";

    /** 上一 tick 缓存，清空世界时用 */
    private static final List<Entity> BUFFER = new ArrayList<>();

    private FlameLightHandler() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.isGamePaused()) {
            BUFFER.clear();
            return;
        }
        if (!com.teamytz.tgceaddon.config.ConfigHandler.tracerLightEnabled) {
            return;
        }

        BUFFER.clear();
        BUFFER.addAll(mc.world.getLoadedEntityList());
        for (Entity e : BUFFER) {
            if (e == null || e.isDead) {
                continue;
            }
            if (!FLAME_CLASS.equals(e.getClass().getName())) {
                continue;
            }
            try {
                TracerHelper.flameLight(mc.world, e.posX, e.posY, e.posZ);
            } catch (Throwable t) {
                TGCEAddon.getLogger().error("[曳光] 火焰光源失败", t);
            }
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        BUFFER.clear();
    }
}
