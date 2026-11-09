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
    private static final int ICON_V_ON = 5;
    private static final int ICON_W_ON = 14;
    private static final int ICON_H_ON = 12;
    private static final int ICON_V_OFF = 20;
    private static final int ICON_W_OFF = 14;
    private static final int ICON_H_OFF = 13;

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
            int v = on ? ICON_V_ON : ICON_V_OFF;
            int w = on ? ICON_W_ON : ICON_W_OFF;
            int h = on ? ICON_H_ON : ICON_H_OFF;
            this.drawTexturedModalRect(this.x + (this.width - w) / 2, this.y + (this.height - h) / 2,
                    ICON_U, v, w, h);
        }
    }
}
