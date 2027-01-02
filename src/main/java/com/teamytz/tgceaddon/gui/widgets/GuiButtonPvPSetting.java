package com.teamytz.tgceaddon.gui.widgets;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.client.config.GuiUtils;

/**
 * 炮塔 PVP 设置按钮（0..4 五种状态）。
 *
 * <p>0.38.1 起图标按贴图实际内容矩形绘制并在按钮里居中：五种状态的内容行分别是
 * y=6 / 20 / 36 / 52 / 68（不是等距 16px），列 x=194..208；
 * 旧的 {@code 6 + 16*mode} 会让状态 1~4 偏移 2~4 像素。</p>
 */
public class GuiButtonPvPSetting extends GuiButtonExt {

    public static final ResourceLocation texture =
            new ResourceLocation(TGCEAddon.MODID, "textures/gui/turret_base_gui.png");

    /** 五种状态的图标内容：{u, v, w, h}，实测 */
    private static final int[][] ICONS = {
            {194, 6, 15, 11},
            {194, 20, 15, 12},
            {194, 36, 15, 12},
            {194, 52, 15, 12},
            {194, 68, 15, 12}
    };

    protected TurretBaseTileEntMaster tile;

    public GuiButtonPvPSetting(int id, int xPos, int yPos, int width, int height, TurretBaseTileEntMaster tile) {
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
            int mode = Math.max(0, Math.min(ICONS.length - 1, this.tile.getPvpSetting()));
            int[] icon = ICONS[mode];
            this.drawTexturedModalRect(this.x + (this.width - icon[2]) / 2, this.y + (this.height - icon[3]) / 2,
                    icon[0], icon[1], icon[2], icon[3]);
        }
    }
}
