package com.teamytz.tgceaddon.client.render.item;

import com.teamytz.tgceaddon.client.models.guns.ModelPhaserPistol;
import com.teamytz.tgceaddon.item.weapon.ItemPhaserPistol;
import com.teamytz.tgceaddon.item.weapon.mode.GunMode;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import techguns.client.render.item.RenderGunBase90;

/**
 * 相位手枪的枪械渲染器（0.49.0）。
 *
 * <p>继承科技枪 {@link RenderGunBase90}（后坐力/换弹动画保留），绘制前按物品 NBT 档位
 * 写入 {@link ModelPhaserPistol#currentMode}，让 geardisplay 的档位指示灯跟着切。</p>
 */
public class RenderPhaserPistol extends RenderGunBase90 {

    public RenderPhaserPistol(ModelPhaserPistol model, int part) {
        super(model, part);
    }

    @Override
    public void renderItem(TransformType type, ItemStack stack, EntityLivingBase entity, boolean offhand) {
        if (stack != null && !stack.isEmpty() && stack.getItem() instanceof ItemPhaserPistol) {
            GunMode mode = ((ItemPhaserPistol) stack.getItem()).getMode(stack);
            ModelPhaserPistol.currentMode = modeIndex(mode);
        } else {
            ModelPhaserPistol.currentMode = 0;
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
