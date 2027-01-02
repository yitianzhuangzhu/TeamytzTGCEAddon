package com.teamytz.tgceaddon.client;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.init.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import techguns.client.audio.TGSound;
import techguns.client.audio.TGSoundCategory;

/**
 * RWR 雷达告警音效控制器（1.09.0，纯客户端）。
 *
 * <ul>
 *   <li>{@code rwr_new}：RWR 首次接收到某个新信号源时播放一次（每个新源一次）；</li>
 *   <li>{@code rwr_lock}：被炮塔锁定（tracking）且没有导弹时循环播放；</li>
 *   <li>{@code rwr_msl}：有雷达制导导弹来袭时循环播放（导弹优先于锁定音）；</li>
 *   <li>没有 RWR 数据/数据过期/退出存档时停止所有循环音。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class RwrSoundController {

    private static TGSound lockLoop;
    private static TGSound mslLoop;
    private static EntityPlayer soundOwner;

    private RwrSoundController() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || mc.world == null) {
            stopAllLoops();
            soundOwner = null;
            RwrClientState.clearPendingNewSources();
            return;
        }
        if (soundOwner != player) {
            stopAllLoops();
            soundOwner = player;
        }
        if (RwrClientState.isStale() || RwrClientState.count() <= 0) {
            stopAllLoops();
            RwrClientState.clearPendingNewSources();
            return;
        }

        // 新信号源提示（一个包内出现多个新源时逐个播放，最多 3 次防止叠音过响）
        int newSources = RwrClientState.consumeNewSources();
        for (int i = 0; i < Math.min(newSources, 3); i++) {
            playOneShot(mc, player, ModSounds.RWR_NEW, 1.0F);
        }

        boolean missile = RwrClientState.hasMissile();
        if (missile) {
            // 导弹来袭优先：停锁定循环，循环 msl
            if (lockLoop != null) {
                lockLoop.setDonePlaying();
                lockLoop = null;
            }
            if (mslLoop == null) {
                mslLoop = startLoop(mc, player, ModSounds.RWR_MSL);
            }
        } else {
            if (mslLoop != null) {
                mslLoop.setDonePlaying();
                mslLoop = null;
            }
            if (RwrClientState.hasTracking()) {
                if (lockLoop == null) {
                    lockLoop = startLoop(mc, player, ModSounds.RWR_LOCK);
                }
            } else if (lockLoop != null) {
                lockLoop.setDonePlaying();
                lockLoop = null;
            }
        }
    }

    private static TGSound startLoop(Minecraft mc, EntityPlayer player, SoundEvent event) {
        TGSound sound = new TGSound(event, player, 1.0F, 1.0F, true, true, false,
                TGSoundCategory.PLAYER_EFFECT);
        mc.getSoundHandler().playSound(sound);
        return sound;
    }

    private static void playOneShot(Minecraft mc, EntityPlayer player, SoundEvent event, float pitch) {
        TGSound sound = new TGSound(event, player, 1.0F, pitch, false, false, false,
                TGSoundCategory.PLAYER_EFFECT);
        mc.getSoundHandler().playSound(sound);
    }

    private static void stopAllLoops() {
        if (lockLoop != null) {
            lockLoop.setDonePlaying();
            lockLoop = null;
        }
        if (mslLoop != null) {
            mslLoop.setDonePlaying();
            mslLoop = null;
        }
    }
}
