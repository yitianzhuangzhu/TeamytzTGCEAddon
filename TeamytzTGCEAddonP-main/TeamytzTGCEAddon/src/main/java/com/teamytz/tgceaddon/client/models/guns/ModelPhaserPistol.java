package com.teamytz.tgceaddon.client.models.guns;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.entity.Entity;
import techguns.client.models.ModelMultipart;

import java.util.ArrayList;
import java.util.List;

/**
 * 相位手枪模型（0.49.0）—— 由 Blockbench .bbmodel 直接生成（resolution 32x32）。
 * 逐面 UV = Blockbench 像素 / resolution，与建模软件一致。
 * geardisplay 的 kill / knock / mining 为档位指示灯。
 */
public class ModelPhaserPistol extends ModelMultipart {

    public static int currentMode = 0;

    public static final float GRIP_X = 8.0F;
    public static final float GRIP_Y = 3.0F;
    public static final float GRIP_Z = 9.0F;

    private final List<PhaserPart> baseParts = new ArrayList<>();
    private final List<PhaserPart>[] modeParts = new List[3];

    @SuppressWarnings("unchecked")
    public ModelPhaserPistol() {
        this.textureWidth = 32;
        this.textureHeight = 32;
        for (int i = 0; i < modeParts.length; i++) { modeParts[i] = new ArrayList<>(); }
        build();
    }

    private void add(PhaserPart part, String name) {
        switch (name) {
            case "knock": modeParts[0].add(part); break;
            case "kill": modeParts[1].add(part); break;
            case "mining": modeParts[2].add(part); break;
            default: baseParts.add(part); break;
        }
    }

    private void build() {
        add(new PhaserPart(7.5000F, 1.0000F, 11.5000F, -0.785398F, 0.000000F, 0.000000F,
                6.5000F, 0.0000F, 11.0000F, 9.5000F, 3.0000F, 13.0000F,
                new float[]{0.43750F, 0.12500F, 0.53125F, 0.18750F, 0.40625F, 0.31250F, 0.50000F, 0.37500F, 0.00000F, 0.25000F, 0.09375F, 0.34375F, 0.09375F, 0.25000F, 0.18750F, 0.34375F, 0.40625F, 0.21875F, 0.46875F, 0.31250F, 0.18750F, 0.40625F, 0.25000F, 0.50000F}), "cube");
        add(new PhaserPart(7.5000F, 2.4717F, 9.6485F, 0.392699F, 0.000000F, 0.000000F,
                6.5000F, 1.9717F, 7.6485F, 9.5000F, 3.9717F, 10.6485F,
                new float[]{0.28125F, 0.00000F, 0.37500F, 0.09375F, 0.18750F, 0.25000F, 0.28125F, 0.34375F, 0.25000F, 0.43750F, 0.34375F, 0.50000F, 0.43750F, 0.37500F, 0.53125F, 0.43750F, 0.43750F, 0.43750F, 0.53125F, 0.50000F, 0.34375F, 0.43750F, 0.43750F, 0.50000F}), "cube");
        add(new PhaserPart(8.0000F, 3.6229F, 7.3748F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 2.6229F, 6.3748F, 9.5000F, 4.6229F, 8.3748F,
                new float[]{0.46875F, 0.18750F, 0.56250F, 0.25000F, 0.09375F, 0.46875F, 0.18750F, 0.53125F, 0.00000F, 0.46875F, 0.09375F, 0.53125F, 0.46875F, 0.00000F, 0.56250F, 0.06250F, 0.53125F, 0.37500F, 0.59375F, 0.43750F, 0.53125F, 0.12500F, 0.59375F, 0.18750F}), "cube");
        add(new PhaserPart(8.0000F, 3.6229F, 4.8748F, 0.000000F, 0.000000F, 0.000000F,
                5.5000F, 2.6229F, 3.3748F, 10.5000F, 4.6229F, 6.3748F,
                new float[]{0.00000F, 0.09375F, 0.15625F, 0.18750F, 0.00000F, 0.00000F, 0.15625F, 0.09375F, 0.00000F, 0.18750F, 0.15625F, 0.25000F, 0.15625F, 0.18750F, 0.31250F, 0.25000F, 0.50000F, 0.50000F, 0.59375F, 0.56250F, 0.40625F, 0.50000F, 0.50000F, 0.56250F}), "cube");
        add(new PhaserPart(8.0000F, 4.1229F, 2.3748F, 0.000000F, 0.000000F, 0.000000F,
                6.0000F, 2.6229F, 1.3748F, 10.0000F, 5.6229F, 3.3748F,
                new float[]{0.28125F, 0.25000F, 0.40625F, 0.31250F, 0.28125F, 0.09375F, 0.40625F, 0.15625F, 0.15625F, 0.00000F, 0.28125F, 0.09375F, 0.15625F, 0.09375F, 0.28125F, 0.18750F, 0.25000F, 0.50000F, 0.31250F, 0.59375F, 0.18750F, 0.50000F, 0.25000F, 0.59375F}), "cube");
        add(new PhaserPart(6.0000F, 4.6229F, 4.3748F, 0.000000F, 0.000000F, 0.000000F,
                5.5000F, 3.6229F, 3.3748F, 6.5000F, 5.6229F, 5.3748F,
                new float[]{0.18750F, 0.59375F, 0.21875F, 0.65625F, 0.15625F, 0.59375F, 0.18750F, 0.65625F, 0.12500F, 0.59375F, 0.15625F, 0.65625F, 0.59375F, 0.12500F, 0.62500F, 0.18750F, 0.37500F, 0.56250F, 0.43750F, 0.62500F, 0.31250F, 0.56250F, 0.37500F, 0.62500F}), "cube");
        add(new PhaserPart(10.0000F, 4.6229F, 4.3748F, 0.000000F, 0.000000F, 0.000000F,
                9.5000F, 3.6229F, 3.3748F, 10.5000F, 5.6229F, 5.3748F,
                new float[]{0.59375F, 0.31250F, 0.62500F, 0.37500F, 0.28125F, 0.59375F, 0.31250F, 0.65625F, 0.21875F, 0.59375F, 0.25000F, 0.65625F, 0.25000F, 0.59375F, 0.28125F, 0.65625F, 0.50000F, 0.56250F, 0.56250F, 0.62500F, 0.43750F, 0.56250F, 0.50000F, 0.62500F}), "cube");
        add(new PhaserPart(8.0000F, 4.6229F, 3.8748F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 3.6229F, 3.3748F, 9.5000F, 5.6229F, 4.3748F,
                new float[]{0.56250F, 0.56250F, 0.65625F, 0.59375F, 0.31250F, 0.21875F, 0.40625F, 0.25000F, 0.00000F, 0.53125F, 0.09375F, 0.59375F, 0.09375F, 0.53125F, 0.18750F, 0.59375F, 0.59375F, 0.43750F, 0.62500F, 0.50000F, 0.59375F, 0.37500F, 0.62500F, 0.43750F}), "cube");
        add(new PhaserPart(8.0000F, 4.1623F, 0.3748F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 3.1623F, -0.6252F, 9.5000F, 5.1623F, 1.3748F,
                new float[]{0.50000F, 0.31250F, 0.59375F, 0.37500F, 0.31250F, 0.50000F, 0.40625F, 0.56250F, 0.46875F, 0.25000F, 0.56250F, 0.31250F, 0.50000F, 0.06250F, 0.59375F, 0.12500F, 0.56250F, 0.00000F, 0.62500F, 0.06250F, 0.53125F, 0.43750F, 0.59375F, 0.50000F}), "cube");
        add(new PhaserPart(8.0000F, 4.1229F, -1.1252F, 0.000000F, 0.000000F, 0.000000F,
                7.0000F, 3.6229F, -1.6252F, 9.0000F, 4.6229F, -0.6252F,
                new float[]{0.59375F, 0.09375F, 0.65625F, 0.12500F, 0.59375F, 0.06250F, 0.65625F, 0.09375F, 0.00000F, 0.59375F, 0.06250F, 0.62500F, 0.06250F, 0.59375F, 0.12500F, 0.62500F, 0.25000F, 0.34375F, 0.28125F, 0.37500F, 0.28125F, 0.15625F, 0.31250F, 0.18750F}), "cube");
        add(new PhaserPart(8.0000F, 4.1229F, -2.1252F, 0.000000F, 0.000000F, 0.000000F,
                7.5000F, 3.6229F, -2.6252F, 8.5000F, 4.6229F, -1.6252F,
                new float[]{0.56250F, 0.59375F, 0.59375F, 0.62500F, 0.59375F, 0.53125F, 0.62500F, 0.56250F, 0.37500F, 0.06250F, 0.40625F, 0.09375F, 0.43750F, 0.18750F, 0.46875F, 0.21875F, 0.59375F, 0.50000F, 0.62500F, 0.53125F, 0.40625F, 0.12500F, 0.43750F, 0.15625F}), "cube");
        add(new PhaserPart(8.0000F, 4.2367F, 4.9479F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 2.7367F, 4.9479F, 9.5000F, 5.7367F, 4.9479F,
                new float[]{0.00000F, 0.00000F, 0.09375F, 0.00000F, 0.00000F, 0.00000F, 0.09375F, 0.00000F, 0.37500F, 0.00000F, 0.46875F, 0.06250F, 0.25000F, 0.37500F, 0.34375F, 0.43750F, 0.00000F, 0.00000F, 0.00000F, 0.06250F, 0.00000F, 0.00000F, 0.00000F, 0.06250F}), "kill");
        add(new PhaserPart(8.0000F, 4.2367F, 4.9479F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 2.7367F, 4.9479F, 9.5000F, 5.7367F, 4.9479F,
                new float[]{0.00000F, 0.00000F, 0.09375F, 0.00000F, 0.00000F, 0.00000F, 0.09375F, 0.00000F, 0.34375F, 0.37500F, 0.43750F, 0.43750F, 0.00000F, 0.40625F, 0.09375F, 0.46875F, 0.00000F, 0.00000F, 0.00000F, 0.06250F, 0.00000F, 0.00000F, 0.00000F, 0.06250F}), "mining");
        add(new PhaserPart(8.0000F, 4.6987F, 4.7566F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 2.6987F, 4.7566F, 9.5000F, 5.6987F, 4.7566F,
                new float[]{0.00000F, 0.00000F, 0.09375F, 0.00000F, 0.00000F, 0.00000F, 0.09375F, 0.00000F, 0.40625F, 0.06250F, 0.50000F, 0.12500F, 0.09375F, 0.40625F, 0.18750F, 0.46875F, 0.00000F, 0.00000F, 0.00000F, 0.06250F, 0.00000F, 0.00000F, 0.00000F, 0.06250F}), "knock");
    }

    @Override
    public void render(Entity entityIn, float limbSwing, float limbSwingAmount, float ageInTicks,
                       float netHeadYaw, float headPitch, float scale, int ammoLeft,
                       float reloadProgress, TransformType transformType, int part,
                       float fireProgress, float chargeProgress) {
        GlStateManager.pushMatrix();
        GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.translate(-GRIP_X * scale, -GRIP_Y * scale, -GRIP_Z * scale);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(org.lwjgl.opengl.GL11.GL_GREATER, 0.1F);
        GlStateManager.enablePolygonOffset();
        int drawn = 0;
        for (PhaserPart p : baseParts) {
            GlStateManager.doPolygonOffset(-1.0F, -2.0F * (++drawn));
            p.render(this, scale);
        }
        int mode = Math.max(0, Math.min(modeParts.length - 1, currentMode));
        for (PhaserPart p : modeParts[mode]) {
            GlStateManager.doPolygonOffset(-1.0F, -2.0F * (++drawn));
            p.render(this, scale);
        }
        GlStateManager.doPolygonOffset(0.0F, 0.0F);
        GlStateManager.disablePolygonOffset();
        GlStateManager.alphaFunc(org.lwjgl.opengl.GL11.GL_GREATER, 0.1F);
        GlStateManager.popMatrix();
    }
}