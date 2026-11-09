package com.teamytz.tgceaddon.gui.widgets;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.client.config.GuiUtils;

/**
 * 炮塔"是否攻击敌对生物"按钮（0.38.0，仿照 {@link GuiButtonTargetAnimals} / PVP 按钮）。
 *
 * <p>图标取自 {@code turret_base_gui.png} 右侧图标列（x 196 起）：</p>
 * <ul>
 *   <li>开：僵尸 + 绿色对勾 → UV (196, 87) 13×11</li>
 *   <li>关：僵尸 + 红框橙色准星 → UV (196, 100) 13×12</li>
 * </ul>
 */
public class GuiButtonAttackMobs extends GuiButtonExt {

    public static final ResourceLocation texture =
            new ResourceLocation(TGCEAddon.MODID, "textures/gui/turret_base_gui.png");

    /** 图标在贴图里的坐标（按实际内容测出来的，不是 16×16 整格） */
    private static final int ICON_U = 196;
    private static final int ICON_V_CHECK = 87;   // 绿勾 = 开启
    private static final int ICON_V_ATTACK = 100; // 红色 ✕ = 关闭
    private static final int ICON_W = 13;
    private static final int ICON_H = 12;

    protected TurretBaseTileEntMaster tile;

    public GuiButtonAttackMobs(int id, int xPos, int yPos, int width, int height, TurretBaseTileEntMaster tile) {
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
            // 贴图语义（用户确认）：绿勾 = 开启攻击，红色 ✕ = 关闭
            int v = this.tile.attackMobs ? ICON_V_CHECK : ICON_V_ATTACK;
            // 13×12 的图标在 20×20 按钮里居中
            this.drawTexturedModalRect(this.x + (this.width - ICON_W) / 2,
                    this.y + (this.height - ICON_H) / 2, ICON_U, v, ICON_W, ICON_H);
        }
    }
}
