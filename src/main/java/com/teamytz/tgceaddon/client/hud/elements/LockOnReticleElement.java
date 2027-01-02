package com.teamytz.tgceaddon.client.hud.elements;

import com.teamytz.tgceaddon.client.hud.HudElement;
import com.teamytz.tgceaddon.item.weapon.ItemLockOnWeapon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/**
 * 锁定武器瞄准框（从 {@code ClientProxy.onRenderGameOverlay} 迁移到 HUD 框架，0.35.0）。
 *
 * <p>外观与原来**完全一致**（颜色、尺寸、闪烁逻辑都没动）：</p>
 * <ul>
 *   <li>索敌中：白色方框，透明度按 sin 波形在 35%~100% 之间呼吸闪烁</li>
 *   <li>已锁定：红色方框（{@code 0xFFFF3B30}），不再闪烁</li>
 * </ul>
 *
 * <p>只在手持 {@link ItemLockOnWeapon} 且处于索敌/锁定状态时显示。</p>
 */
public class LockOnReticleElement implements HudElement {

    @Override
    public String getId() {
        return "lockon_reticle";
    }

    @Override
    public int getPriority() {
        // 在落点标记之前画（先画的在下面）
        return 40;
    }

    @Override
    public boolean shouldRender(Minecraft mc, float partialTicks) {
        EntityPlayer player = mc.player;
        if (player == null) {
            return false;
        }
        ItemStack stack = player.getHeldItemMainhand();
        if (!(stack.getItem() instanceof ItemLockOnWeapon)) {
            return false;
        }
        ItemLockOnWeapon.LockState state = ItemLockOnWeapon.getState(player);
        return state != null && (state.searching || state.locked);
    }

    @Override
    public void render(Minecraft mc, float partialTicks, ScaledResolution res) {
        EntityPlayer player = mc.player;
        if (player == null) {
            return;
        }
        ItemLockOnWeapon.LockState state = ItemLockOnWeapon.getState(player);
        if (state == null) {
            return;
        }
        int cx = res.getScaledWidth() / 2;
        int cy = res.getScaledHeight() / 2;
        int size = 18;

        int color;
        if (state.locked) {
            color = 0xFFFF3B30; // 红:已锁定
        } else {
            // 白框透明度渐变闪烁:sin 波形在 35%~100% 之间平滑呼吸(不会完全消失)
            double phase = (player.world.getTotalWorldTime() % 40) / 40.0D * Math.PI * 2.0D;
            float alpha = 0.35f + 0.65f * (float) ((Math.sin(phase) + 1.0D) * 0.5D);
            int a = (int) (alpha * 255.0F) & 0xFF;
            color = (a << 24) | 0xFFFFFF;
        }
        int thick = 2;
        // 四条边
        Gui.drawRect(cx - size, cy - size, cx + size, cy - size + thick, color);
        Gui.drawRect(cx - size, cy + size - thick, cx + size, cy + size, color);
        Gui.drawRect(cx - size, cy - size, cx - size + thick, cy + size, color);
        Gui.drawRect(cx + size - thick, cy - size, cx + size, cy + size, color);
    }
}
