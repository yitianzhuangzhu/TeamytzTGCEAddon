package com.teamytz.tgceaddon.client.models;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 爆弹弹丸模型（Blockbench 导出，0.72.0）。
 *
 * <p>源文件：{@code models/ammo/bolter/bolter_ammo.bbmodel}（modded_entity / 1.12 格式）。
 * 单个方块，模型单位 1×1×3（1/16 格），长轴沿 Z：{@code from z=-1 to z=2}。</p>
 *
 * <p>贴图：{@code assets/tgceaddon/textures/entity/bolter_ammo.png}（16×16，UV 仅用左上 8×8）。</p>
 *
 * <p>渲染时由 {@code RenderBoltProjectile} 负责摆位与朝向，本类只管几何体。</p>
 */
@SideOnly(Side.CLIENT)
public class ModelBolterAmmo extends ModelBase {

    private final ModelRenderer main;

    public ModelBolterAmmo() {
        this.textureWidth = 8;
        this.textureHeight = 8;

        // Blockbench 1.12 导出：bb_main 的 rotationPoint 是 (0, 24, 0)（贴地修正）
        this.main = new ModelRenderer(this);
        this.main.setRotationPoint(0.0F, 24.0F, 0.0F);
        this.main.cubeList.add(new ModelBox(this.main, 0, 0, -0.5F, -1.0F, -1.0F, 1, 1, 3, 0.0F, false));
    }

    /** 模型长轴方向的前后偏移（格）：方块 z 范围 -1..2，中心在 0.5/16 处 */
    public static final float CENTER_Z_OFFSET = 0.5F / 16.0F;
    /** 模型高度方向的中心偏移（格）：y 范围 -1..0（相对 rotationPoint），中心 -0.5/16 */
    public static final float CENTER_Y_OFFSET = -0.5F / 16.0F;

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                       float netHeadYaw, float headPitch, float scale) {
        this.main.render(scale);
    }

    /** 只渲染模型（供实体渲染器直接调用） */
    public void renderAll(float scale) {
        this.main.render(scale);
    }
}
