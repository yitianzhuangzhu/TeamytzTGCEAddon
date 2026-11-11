package com.teamytz.tgceaddon.client.models.guns;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.entity.Entity;
import techguns.client.models.ModelMultipart;

import java.util.ArrayList;
import java.util.List;

/**
 * 相位步枪枪体模型（0.47.0）—— 由 Blockbench 的 .bbmodel **直接生成**，不经过 json 导出。
 *
 * <p>逐面 UV = Blockbench 里的像素坐标 / resolution(64x64)，所以和建模软件里看到的完全一致。</p>
 * <p>{@code geardisplay} 组的 kill / knock / mining 三个元素是档位指示灯，由 {@link #currentMode} 决定画哪个。</p>
 * <p>结构照科技枪的 {@link ModelMultipart}：每个 element 一个 {@link PhaserPart}（逐面 UV 盒体）。</p>
 */
public class ModelPhaserRifle extends ModelMultipart {

    /** 0=击晕(knock) 1=击杀(kill) 2=挖掘(mining) */
    public static int currentMode = 0;

    /** 握把在模型坐标里的位置：平移到原点后枪才落在手心 */
    public static final float GRIP_X = 7.5F;
    public static final float GRIP_Y = 8.5F;
    public static final float GRIP_Z = 14.0F;

    private final List<PhaserPart> baseParts = new ArrayList<>();
    private final List<PhaserPart>[] modeParts = new List[3];

    @SuppressWarnings("unchecked")
    public ModelPhaserRifle() {
        this.textureWidth = 64;
        this.textureHeight = 64;
        for (int i = 0; i < modeParts.length; i++) {
            modeParts[i] = new ArrayList<>();
        }
        build();
    }

    private void add(PhaserPart part, String name) {
        switch (name) {
            case "knock":
                modeParts[0].add(part);
                break;
            case "kill":
                modeParts[1].add(part);
                break;
            case "mining":
                modeParts[2].add(part);
                break;
            default:
                baseParts.add(part);
                break;
        }
    }

    private void build() {
        add(new PhaserPart(8.0000F, 8.0000F, -4.5000F, 0.000000F, 0.000000F, 0.000000F,
                7.0000F, 7.0000F, -16.0000F, 9.0000F, 9.0000F, 7.0000F,
                new float[]{0.03125F, 0.06250F, 0.06250F, 0.42188F, 0.00000F, 0.06250F, 0.03125F, 0.42188F, 0.26562F, 0.48438F, 0.29688F, 0.51562F, 0.48438F, 0.40625F, 0.51562F, 0.43750F, 0.00000F, 0.03125F, 0.35938F, 0.06250F, 0.00000F, 0.00000F, 0.35938F, 0.03125F}), "cube");
        add(new PhaserPart(8.0000F, 7.0000F, 0.0000F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 6.5000F, -6.0000F, 9.5000F, 7.5000F, 6.0000F,
                new float[]{0.10938F, 0.06250F, 0.15625F, 0.26562F, 0.06250F, 0.06250F, 0.10938F, 0.26562F, 0.51562F, 0.17188F, 0.56250F, 0.18750F, 0.51562F, 0.25000F, 0.56250F, 0.26562F, 0.29688F, 0.34375F, 0.50000F, 0.35938F, 0.31250F, 0.14062F, 0.51562F, 0.15625F}), "cube");
        add(new PhaserPart(8.0000F, 4.5858F, 13.2426F, -0.785398F, 0.000000F, 0.000000F,
                7.0000F, 0.5858F, 12.2426F, 9.0000F, 8.5858F, 14.2426F,
                new float[]{0.50000F, 0.06250F, 0.53125F, 0.09375F, 0.50000F, 0.03125F, 0.53125F, 0.06250F, 0.12500F, 0.26562F, 0.15625F, 0.39062F, 0.23438F, 0.26562F, 0.26562F, 0.39062F, 0.26562F, 0.26562F, 0.29688F, 0.39062F, 0.20312F, 0.26562F, 0.23438F, 0.39062F}), "cube");
        add(new PhaserPart(8.0000F, 8.0000F, 9.0000F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 6.5000F, 7.0000F, 9.5000F, 9.5000F, 11.0000F,
                new float[]{0.29688F, 0.35938F, 0.34375F, 0.42188F, 0.15625F, 0.35938F, 0.20312F, 0.42188F, 0.25000F, 0.39062F, 0.29688F, 0.43750F, 0.39062F, 0.37500F, 0.43750F, 0.42188F, 0.35938F, 0.04688F, 0.42188F, 0.09375F, 0.35938F, 0.00000F, 0.42188F, 0.04688F}), "cube");
        add(new PhaserPart(8.0000F, 7.3787F, 7.0000F, 0.785398F, 0.000000F, 0.000000F,
                6.5000F, 5.8787F, 5.5000F, 9.5000F, 8.8787F, 7.5000F,
                new float[]{0.48438F, 0.37500F, 0.53125F, 0.40625F, 0.48438F, 0.21875F, 0.53125F, 0.25000F, 0.34375F, 0.42188F, 0.39062F, 0.46875F, 0.39062F, 0.42188F, 0.43750F, 0.46875F, 0.23438F, 0.48438F, 0.26562F, 0.53125F, 0.07812F, 0.48438F, 0.10938F, 0.53125F}), "cube");
        add(new PhaserPart(8.0000F, 6.4645F, 9.7929F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 5.9645F, 6.2929F, 9.5000F, 6.9645F, 13.2929F,
                new float[]{0.15625F, 0.17188F, 0.20312F, 0.28125F, 0.15625F, 0.06250F, 0.20312F, 0.17188F, 0.51562F, 0.26562F, 0.56250F, 0.28125F, 0.51562F, 0.28125F, 0.56250F, 0.29688F, 0.46875F, 0.09375F, 0.57812F, 0.10938F, 0.42188F, 0.31250F, 0.53125F, 0.32812F}), "cube");
        add(new PhaserPart(8.0000F, 4.5858F, 9.2426F, -0.785398F, 0.000000F, 0.000000F,
                7.0000F, 3.5858F, 8.2426F, 9.0000F, 7.5858F, 9.2426F,
                new float[]{0.43750F, 0.25000F, 0.46875F, 0.26562F, 0.12500F, 0.39062F, 0.15625F, 0.40625F, 0.00000F, 0.46875F, 0.03125F, 0.53125F, 0.46875F, 0.03125F, 0.50000F, 0.09375F, 0.39062F, 0.50000F, 0.40625F, 0.56250F, 0.50000F, 0.25000F, 0.51562F, 0.31250F}), "cube");
        add(new PhaserPart(8.0000F, 3.6716F, 11.2426F, 0.000000F, 0.000000F, 0.000000F,
                7.0000F, 3.1716F, 9.2426F, 9.0000F, 4.1716F, 13.2426F,
                new float[]{0.17188F, 0.46875F, 0.20312F, 0.53125F, 0.14062F, 0.46875F, 0.17188F, 0.53125F, 0.10938F, 0.51562F, 0.14062F, 0.53125F, 0.20312F, 0.51562F, 0.23438F, 0.53125F, 0.40625F, 0.50000F, 0.46875F, 0.51562F, 0.50000F, 0.34375F, 0.56250F, 0.35938F}), "cube");
        add(new PhaserPart(8.0000F, 2.2776F, 17.0204F, -0.392699F, 0.000000F, 0.000000F,
                7.0000F, 1.7776F, 15.0204F, 9.0000F, 2.7776F, 24.0204F,
                new float[]{0.09375F, 0.26562F, 0.12500F, 0.40625F, 0.06250F, 0.26562F, 0.09375F, 0.40625F, 0.26562F, 0.51562F, 0.29688F, 0.53125F, 0.51562F, 0.29688F, 0.54688F, 0.31250F, 0.39062F, 0.35938F, 0.53125F, 0.37500F, 0.37500F, 0.32812F, 0.51562F, 0.34375F}), "cube");
        add(new PhaserPart(8.0000F, 6.6163F, 21.5709F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 4.1163F, 20.0709F, 9.5000F, 7.1163F, 23.0709F,
                new float[]{0.29688F, 0.42188F, 0.34375F, 0.46875F, 0.42188F, 0.26562F, 0.46875F, 0.31250F, 0.42188F, 0.04688F, 0.46875F, 0.09375F, 0.15625F, 0.42188F, 0.20312F, 0.46875F, 0.42188F, 0.15625F, 0.46875F, 0.20312F, 0.42188F, 0.09375F, 0.46875F, 0.14062F}), "cube");
        add(new PhaserPart(8.0000F, 6.6163F, 21.5709F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 4.1163F, 23.0709F, 9.5000F, 8.1163F, 25.0709F,
                new float[]{0.48438F, 0.18750F, 0.53125F, 0.21875F, 0.03125F, 0.48438F, 0.07812F, 0.51562F, 0.34375F, 0.35938F, 0.39062F, 0.42188F, 0.37500F, 0.15625F, 0.42188F, 0.21875F, 0.35938F, 0.46875F, 0.39062F, 0.53125F, 0.32812F, 0.46875F, 0.35938F, 0.53125F}), "cube");
        add(new PhaserPart(8.0000F, 6.1716F, 9.8284F, 0.392699F, 0.000000F, 0.000000F,
                7.0000F, 4.1716F, 9.8284F, 9.0000F, 8.1716F, 9.8284F,
                new float[]{0.00000F, 0.00000F, 0.03125F, 0.00000F, 0.00000F, 0.00000F, 0.03125F, 0.00000F, 0.46875F, 0.25000F, 0.50000F, 0.31250F, 0.29688F, 0.46875F, 0.32812F, 0.53125F, 0.00000F, 0.00000F, 0.00000F, 0.06250F, 0.00000F, 0.00000F, 0.00000F, 0.06250F}), "cube");
        add(new PhaserPart(8.0000F, 8.0000F, 17.0000F, 0.000000F, 0.000000F, 0.000000F,
                7.0000F, 7.0000F, 15.0000F, 9.0000F, 9.0000F, 19.0000F,
                new float[]{0.20312F, 0.45312F, 0.23438F, 0.51562F, 0.10938F, 0.45312F, 0.14062F, 0.51562F, 0.48438F, 0.43750F, 0.51562F, 0.46875F, 0.48438F, 0.46875F, 0.51562F, 0.50000F, 0.46875F, 0.00000F, 0.53125F, 0.03125F, 0.04688F, 0.45312F, 0.10938F, 0.48438F}), "cube");
        add(new PhaserPart(8.0000F, 7.8500F, 21.5000F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 6.3500F, 18.0000F, 9.5000F, 9.3500F, 25.0000F,
                new float[]{0.25000F, 0.15625F, 0.29688F, 0.26562F, 0.20312F, 0.15625F, 0.25000F, 0.26562F, 0.06250F, 0.40625F, 0.10938F, 0.45312F, 0.10938F, 0.40625F, 0.15625F, 0.45312F, 0.20312F, 0.10938F, 0.31250F, 0.15625F, 0.20312F, 0.06250F, 0.31250F, 0.10938F}), "cube");
        add(new PhaserPart(8.0000F, 7.5000F, 16.5000F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 6.5000F, 15.0000F, 9.5000F, 8.5000F, 18.0000F,
                new float[]{0.42188F, 0.00000F, 0.46875F, 0.04688F, 0.00000F, 0.42188F, 0.04688F, 0.46875F, 0.46875F, 0.10938F, 0.51562F, 0.14062F, 0.39062F, 0.46875F, 0.43750F, 0.50000F, 0.43750F, 0.46875F, 0.48438F, 0.50000F, 0.46875F, 0.15625F, 0.51562F, 0.18750F}), "cube");
        add(new PhaserPart(8.0000F, 8.0000F, 13.0000F, 0.000000F, 0.000000F, 0.000000F,
                6.5000F, 6.5000F, 11.0000F, 9.5000F, 9.5000F, 15.0000F,
                new float[]{0.20312F, 0.39062F, 0.25000F, 0.45312F, 0.37500F, 0.26562F, 0.42188F, 0.32812F, 0.43750F, 0.37500F, 0.48438F, 0.42188F, 0.43750F, 0.42188F, 0.48438F, 0.46875F, 0.37500F, 0.21875F, 0.43750F, 0.26562F, 0.35938F, 0.09375F, 0.42188F, 0.14062F}), "cube");
        add(new PhaserPart(8.0000F, 8.6882F, 9.9598F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 7.1882F, 8.4598F, 9.5000F, 10.1882F, 13.4598F,
                new float[]{0.31250F, 0.06250F, 0.35938F, 0.14062F, 0.15625F, 0.28125F, 0.20312F, 0.35938F, 0.43750F, 0.20312F, 0.48438F, 0.25000F, 0.25000F, 0.43750F, 0.29688F, 0.48438F, 0.29688F, 0.29688F, 0.37500F, 0.34375F, 0.29688F, 0.25000F, 0.37500F, 0.29688F}), "cube");
        add(new PhaserPart(8.0000F, 8.6882F, 9.9598F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 8.1882F, 13.4598F, 9.5000F, 9.1882F, 13.4598F,
                new float[]{0.00000F, 0.00000F, 0.04688F, 0.00000F, 0.00000F, 0.00000F, 0.04688F, 0.00000F, 0.46875F, 0.50000F, 0.51562F, 0.51562F, 0.03125F, 0.51562F, 0.07812F, 0.53125F, 0.00000F, 0.00000F, 0.00000F, 0.01562F, 0.00000F, 0.00000F, 0.00000F, 0.01562F}), "kill");
        add(new PhaserPart(8.0000F, 8.6882F, 9.9598F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 8.1882F, 13.4598F, 9.5000F, 9.1882F, 13.4598F,
                new float[]{0.00000F, 0.00000F, 0.04688F, 0.00000F, 0.00000F, 0.00000F, 0.04688F, 0.00000F, 0.51562F, 0.10938F, 0.56250F, 0.12500F, 0.51562F, 0.12500F, 0.56250F, 0.14062F, 0.00000F, 0.00000F, 0.00000F, 0.01562F, 0.00000F, 0.00000F, 0.00000F, 0.01562F}), "knock");
        add(new PhaserPart(8.0000F, 8.6882F, 9.9598F, -0.392699F, 0.000000F, 0.000000F,
                6.5000F, 8.1882F, 13.4598F, 9.5000F, 9.1882F, 13.4598F,
                new float[]{0.00000F, 0.00000F, 0.04688F, 0.00000F, 0.00000F, 0.00000F, 0.04688F, 0.00000F, 0.51562F, 0.14062F, 0.56250F, 0.15625F, 0.51562F, 0.15625F, 0.56250F, 0.17188F, 0.00000F, 0.00000F, 0.00000F, 0.01562F, 0.00000F, 0.00000F, 0.00000F, 0.01562F}), "mining");
        add(new PhaserPart(5.0000F, 8.6882F, 7.9598F, -0.392699F, 0.000000F, 0.000000F,
                1.5000F, 7.1882F, 11.4598F, 6.5000F, 10.1882F, 11.4598F,
                new float[]{0.00000F, 0.00000F, 0.07812F, 0.00000F, 0.00000F, 0.00000F, 0.07812F, 0.00000F, 0.29688F, 0.15625F, 0.37500F, 0.20312F, 0.29688F, 0.20312F, 0.37500F, 0.25000F, 0.00000F, 0.00000F, 0.00000F, 0.04688F, 0.00000F, 0.00000F, 0.00000F, 0.04688F}), "dis");
    }

    @Override
    public void render(Entity entityIn, float limbSwing, float limbSwingAmount, float ageInTicks,
                       float netHeadYaw, float headPitch, float scale, int ammoLeft,
                       float reloadProgress, TransformType transformType, int part,
                       float fireProgress, float chargeProgress) {
        GlStateManager.pushMatrix();
        // 长轴 Z -> 科技枪的 X；用旋转（180° 绕 Z）把 Y 翻向下，而不是 scale 镜像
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