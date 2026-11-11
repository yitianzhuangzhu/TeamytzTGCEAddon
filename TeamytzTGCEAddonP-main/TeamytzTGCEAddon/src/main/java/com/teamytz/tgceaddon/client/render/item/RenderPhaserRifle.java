package com.teamytz.tgceaddon.client.render.item;

import com.teamytz.tgceaddon.client.models.guns.ModelPhaserRifle;
import com.teamytz.tgceaddon.item.weapon.ItemPhaserRifle;
import com.teamytz.tgceaddon.item.weapon.mode.GunMode;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import techguns.client.render.item.RenderGunBase90;

/**
 * 相位步枪的枪械渲染器（0.42.0）。
 *
 * <p>继承科技枪的 {@link RenderGunBase90}，所以**后坐力动画、枪口火光、换弹动作全部保留**；
 * 只多做一件事：绘制前把物品当前档位写进 {@link ModelPhaserRifle#currentMode}，
 * 让 {@code geardisplay} 组的档位指示灯跟着切。</p>
 */
public class RenderPhaserRifle extends RenderGunBase90 {

    public RenderPhaserRifle(ModelPhaserRifle model, int part) {
        super(model, part);
    }

    @Override
    public void renderItem(TransformType type, ItemStack stack, EntityLivingBase entity, boolean offhand) {
        if (stack != null && !stack.isEmpty() && stack.getItem() instanceof ItemPhaserRifle) {
            GunMode mode = ((ItemPhaserRifle) stack.getItem()).getMode(stack);
            int idx = modeIndex(mode);
            if (idx != ModelPhaserRifle.currentMode) {
                // 诊断日志：确认渲染器确实收到了档位变化（排查"换挡模型不变"）
                com.teamytz.tgceaddon.TGCEAddon.getLogger().info(
                        "[相位步枪] 渲染档位切换 -> {}（mode={}）", idx, mode == null ? "null" : mode.id);
            }
            ModelPhaserRifle.currentMode = idx;
        } else {
            ModelPhaserRifle.currentMode = 0;
        }
        super.renderItem(type, stack, entity, offhand);
    }

    /** 档位 id → geardisplay 元素下标：0=击晕(knock) 1=击杀(kill) 2=挖掘(mining) */
    private static int modeIndex(GunMode mode) {
        if (mode == null) {
            return 0;
        }
        switch (mode.id) {
            case "kill":
                return 1;
            case "mine":
                return 2;
            case "stun":
            default:
                return 0;
        }
    }
}
