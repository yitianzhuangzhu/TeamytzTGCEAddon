package com.teamytz.tgceaddon.gui.widgets;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.client.config.GuiUtils;

/**
 * 炮塔动物瞄准按钮（仿照科技枪 GuiButtonTargetAnimals）。
 *
 * <p>0.38.1 起图标**按贴图实际内容矩形**绘制并在按钮里居中：新贴图里图标不是按 16px 网格排的
 * （内容行 y=5 开 / y=20 关，列 x=178..191），旧的 {@code 6 + 16*mode} 公式会让第二行起偏移 2~4 像素。</p>
 */
public class GuiButtonTargetAnimals extends GuiButtonExt {

    public static final ResourceLocation texture =
            new ResourceLocation(TGCEAddon.MODID, "textures/gui/turret_base_gui.png");

    /** 图标内容矩形（贴图坐标 + 尺寸，实测） */
    private static final int ICON_U = 178;
    private static final int ICON_V_CHECK = 5;
    private static final int ICON_W_CHECK = 14;
    private static final int ICON_H_CHECK = 12;
    private static final int ICON_V_ATTACK = 20;
    private static final int ICON_W_ATTACK = 14;
    private static final int ICON_H_ATTACK = 13;

    protected TurretBaseTileEntMaster tile;

    public GuiButtonTargetAnimals(int id, int xPos, int yPos, int width, int height, TurretBaseTileEntMaster tile) {
        super(id, xPos, yPos, width, height, "");
        this.tile = tile;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY, float partial) {
        if (this.visible) {
            this.hovered = mouseX >= this.x && mouseY >= this.y
                    && mouseX < this.x + this.width && mouseY < this.y + this.height;
            int k = this.getHoverState(this.hovered);
            GuiUtils.drawContinuousTexturedBox(BUTTON_TEXTURES, this.x, this.y, 0, 46 + k * 20,
                    this.width, this.height, 200, 20, 2, 3, 2, 2, this.zLevel);
            this.mouseDragged(mc, mouseX, mouseY);

            Minecraft.getMinecraft().renderEngine.bindTexture(texture);
            boolean on = this.tile.attackAnimals;
            // 图标语义对齐科技枪原版：**上排(绿勾) = 不攻击动物(mode 0)**，**下排(红准星) = 攻击动物(mode 1)**。
            // 参考 techguns 的 GuiButtonTargetAnimals：mode = attackAnimals ? 1 : 0，v = 6 + 16*mode，
            // 即"开启"永远画下排。之前这里画反了 → 图标与实际状态相反。
            int v = on ? ICON_V_ATTACK : ICON_V_CHECK;
            int w = on ? ICON_W_ATTACK : ICON_W_CHECK;
            int h = on ? ICON_H_ATTACK : ICON_H_CHECK;
            this.drawTexturedModalRect(this.x + (this.width - w) / 2, this.y + (this.height - h) / 2,
                    ICON_U, v, w, h);
        }
    }
}
