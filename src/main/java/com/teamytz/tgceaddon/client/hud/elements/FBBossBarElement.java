package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.entities.EntityFB;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * FB Boss 血条（1.14.4）：屏幕顶部中央显示最近的一只 FB 的血条。
 * 血色按阶段变化：>2/3 绿、1/3~2/3 黄、≤1/3 红。
 */
@SideOnly(Side.CLIENT)
public class FBBossBarElement implements HudElement {

    private static final int BAR_WIDTH = 182;
    private static final int BAR_HEIGHT = 5;

    @Override
    public String getId() {
        return "fb_boss_bar";
    }

    @Override
    public int getPriority() {
        return 300;
    }

    private static EntityFB findNearestFB(Minecraft mc) {
        EntityPlayer player = mc.player;
        if (player == null || mc.world == null) {
            return null;
        }
        EntityFB best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : new java.util.ArrayList<>(mc.world.loadedEntityList)) {
            if (!(e instanceof EntityFB) || e.isDead) {
                continue;
            }
            EntityFB fb = (EntityFB) e;
            double d = fb.getDistanceSq(player.posX, player.posY, player.posZ);
            if (d < bestDist) {
                bestDist = d;
                best = fb;
            }
        }
        return best;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        return findNearestFB(mc) != null;
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution res) {
        EntityFB fb = findNearestFB(mc);
        if (fb == null) {
            return;
        }
        int screenW = res.getScaledWidth();
        int x = (screenW - BAR_WIDTH) / 2;
        int y = 12;

        float max = Math.max(1.0F, fb.getMaxHealth());
        float ratio = MathHelper.clamp(fb.getHealth() / max, 0.0F, 1.0F);
        int color = ratio > 2.0F / 3.0F ? 0xFF55FF55
                : (ratio > 1.0F / 3.0F ? 0xFFFFCC00 : 0xFFFF4444);

        String name = fb.getDisplayName().getUnformattedText();
        int nameW = mc.fontRenderer.getStringWidth(name);
        mc.fontRenderer.drawStringWithShadow(name, (screenW - nameW) / 2, y - 11, 0xFFFFFFFF);

        Gui.drawRect(x - 1, y - 1, x + BAR_WIDTH + 1, y + BAR_HEIGHT + 1, 0xCC000000);
        Gui.drawRect(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, 0xFF202020);
        int fill = (int) (BAR_WIDTH * ratio);
        if (fill > 0) {
            Gui.drawRect(x, y, x + fill, y + BAR_HEIGHT, color);
        }
    }
}
