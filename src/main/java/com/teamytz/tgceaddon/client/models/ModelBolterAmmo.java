package com.teamytz.tgceaddon.client.models;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 爆弹弹丸模型（0.77.0 —— **以实体原点为中心**）。
 *
 * <h3>关键修正：rotationPoint 必须归零</h3>
 * <p>Blockbench 导出实体模型时给的是「脚底贴地」坐标系：</p>
 * <pre>
 *   rotationPoint(0, 24, 0)          // 24 单位 = 1.5 格
 *   cube y 范围 -1..0
 * </pre>
 * <p>而 {@code ModelRenderer.render()} 会先做
 * {@code glTranslatef(rotationPointX*scale, rotationPointY*scale, rotationPointZ*scale)}，
 * 也就是<b>把整个模型向上平移 24×0.0625 = 1.5 格</b>！
 * 这正是"弹丸从比枪口高很多的地方飞出"、"朝地面射击时模型跑到地下"的根因 ——
 * 模型被抬高了 1.5 格，与实体真实位置脱节。</p>
 *
 * <p>弹丸需要的是"几何中心落在实体原点"，所以这里：</p>
 * <ul>
 *   <li>{@code rotationPoint} 归零</li>
 *   <li>cube 坐标改为以原点为中心：{@code x -0.5..0.5, y -0.5..0.5, z -1.5..1.5}</li>
 * </ul>
 * <p>渲染器因此**不需要任何补偿平移**，与科技枪 40mm 榴弹
 * （IBakedModel 居中后直接画）是同一套思路。</p>
 */
@SideOnly(Side.CLIENT)
public class ModelBolterAmmo extends ModelBase {

    private final ModelRenderer main;

    public ModelBolterAmmo() {
        this.textureWidth = 8;
        this.textureHeight = 8;

        // rotationPoint 归零 + cube 以原点为中心（长轴 3 单位沿 Z）
        this.main = new ModelRenderer(this);
        this.main.setRotationPoint(0.0F, 0.0F, 0.0F);
        this.main.cubeList.add(new ModelBox(this.main, 0, 0, -0.5F, -0.5F, -1.5F, 1, 1, 3, 0.0F, false));
    }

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
