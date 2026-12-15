package com.teamytz.tgceaddon.client.models.armor;

import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import techguns.capabilities.TGExtendedPlayer;
import techguns.client.ClientProxy;
import techguns.client.models.armor.ModelAdditionalSlotBase;
import techguns.util.MathUtil;

/**
 * 鞘翅喷气背包背部模型(基于科技枪 ModelJetPack 复制)
 *
 * 与科技枪原版喷气背包模型的区别:粒子喷口位置针对"鞘翅飞行姿态"修正。
 * 鞘翅飞行时玩家身体前倾俯卧,背部喷口应在玩家后方偏下(而非原版的
 * "身体上方 Y+1.5" 站立喷射位置);粒子仅在鞘翅飞行中加速时生成。
 */
public class ModelElytraJetpack extends ModelAdditionalSlotBase {

    private final ModelRenderer BackBack;
    private final ModelRenderer RocketR;
    private final ModelRenderer RocketL;
    private final ModelRenderer RocketTopR;
    private final ModelRenderer RocketTopL;
    // 1.08.0：补齐科技枪 ModelJetPack(variant=0) 的机翼/翼片。之前复制模型时漏掉了这些部件，
    // 导致第三人称下喷气背包只有主体和火箭，没有左右机翼。
    private final ModelRenderer InnerR02;
    private final ModelRenderer TopR02;
    private final ModelRenderer MidR02;
    private final ModelRenderer InnerL02;
    private final ModelRenderer TopL02;
    private final ModelRenderer MidL02;
    private final int variant;

    public ModelElytraJetpack(int variant) {
        this.variant = variant;
        textureWidth = 32;
        textureHeight = 32;

        BackBack = new ModelRenderer(this, 16, 0);
        BackBack.addBox(-2F, 0F, 0F, 4, 7, 4);
        BackBack.setRotationPoint(0F, 1F, 2F);
        BackBack.setTextureSize(32, 32);
        BackBack.mirror = true;
        setRotation(BackBack, 0F, 0F, 0F);

        RocketR = new ModelRenderer(this, 0, 0);
        RocketR.addBox(-3F, 0F, 0F, 3, 9, 3);
        RocketR.setRotationPoint(-2F, -1F, 0.5F);
        RocketR.setTextureSize(32, 32);
        RocketR.mirror = true;
        setRotation(RocketR, 0F, 0F, 0F);
        this.BackBack.addChild(RocketR);

        RocketL = new ModelRenderer(this, 0, 0);
        RocketL.addBox(-3F, 0F, 0F, 3, 9, 3);
        RocketL.setRotationPoint(5F, -1F, 0.5F);
        RocketL.setTextureSize(32, 32);
        RocketL.mirror = true;
        setRotation(RocketL, 0F, 0F, 0F);
        this.BackBack.addChild(RocketL);

        RocketTopR = new ModelRenderer(this, 0, 13);
        RocketTopR.addBox(1F, 0F, -3.5F, 2, 2, 2);
        RocketTopR.setRotationPoint(-3.5F, -2F, 4F);
        RocketTopR.setTextureSize(32, 32);
        RocketTopR.mirror = true;
        setRotation(RocketTopR, 0F, 0F, 0F);
        this.RocketR.addChild(RocketTopR);

        RocketTopL = new ModelRenderer(this, 0, 13);
        RocketTopL.addBox(-6F, 0F, -3.5F, 2, 2, 2);
        RocketTopL.setRotationPoint(3.5F, -2F, 4F);
        RocketTopL.setTextureSize(32, 32);
        RocketTopL.mirror = true;
        setRotation(RocketTopL, 0F, 0F, 0F);
        this.RocketL.addChild(RocketTopL);

        if (this.variant == 0) {
            InnerR02 = new ModelRenderer(this, 0, 24);
            InnerR02.addBox(0F, -1F, -2F, 5, 6, 1);
            InnerR02.setRotationPoint(-10F, 2F, 3.5F);
            InnerR02.setTextureSize(32, 32);
            InnerR02.mirror = true;
            setRotation(InnerR02, 0F, 0F, 0F);
            this.BackBack.addChild(InnerR02);

            TopR02 = new ModelRenderer(this, 13, 15);
            TopR02.addBox(10F, -3F, -5.5F, 5, 1, 2);
            TopR02.setRotationPoint(-10F, 1F, 3F);
            TopR02.setTextureSize(32, 32);
            TopR02.mirror = true;
            setRotation(TopR02, 0F, 0F, 0F);
            this.InnerR02.addChild(TopR02);

            MidR02 = new ModelRenderer(this, 21, 19);
            MidR02.addBox(10F, -3F, -5.5F, 1, 6, 2);
            MidR02.setRotationPoint(-11F, 2F, 3F);
            MidR02.setTextureSize(32, 32);
            MidR02.mirror = true;
            setRotation(MidR02, 0F, 0F, 0F);
            this.InnerR02.addChild(MidR02);

            InnerL02 = new ModelRenderer(this, 0, 24);
            InnerL02.addBox(0F, -1F, -2F, 5, 6, 1);
            InnerL02.setRotationPoint(5F, 2F, 3.5F);
            InnerL02.setTextureSize(32, 32);
            InnerL02.mirror = true;
            setRotation(InnerL02, 0F, 0F, 0F);
            this.BackBack.addChild(InnerL02);

            TopL02 = new ModelRenderer(this, 13, 15);
            TopL02.addBox(-5F, -3F, -5.5F, 5, 1, 2);
            TopL02.setRotationPoint(5F, 1F, 3F);
            TopL02.setTextureSize(32, 32);
            TopL02.mirror = true;
            setRotation(TopL02, 0F, 0F, 0F);
            this.InnerL02.addChild(TopL02);

            MidL02 = new ModelRenderer(this, 21, 19);
            MidL02.addBox(-5F, -3F, -5.5F, 1, 6, 2);
            MidL02.setRotationPoint(10F, 2F, 3F);
            MidL02.setTextureSize(32, 32);
            MidL02.mirror = true;
            setRotation(MidL02, 0F, 0F, 0F);
            this.InnerL02.addChild(MidL02);
        } else {
            InnerR02 = null;
            TopR02 = null;
            MidR02 = null;
            InnerL02 = null;
            TopL02 = null;
            MidL02 = null;
        }
    }

    @Override
    public void render(float scale, Entity entityIn) {
        BackBack.render(scale);

        if (entityIn != null && entityIn instanceof EntityPlayer) {
            EntityPlayer entityPlayer = (EntityPlayer) entityIn;

            // 粒子条件（1.04.0 全新飞行机制）：
            //   CUSTOM_POWERED 中 throttle>0 喷焰；普通喷气上升（空格）也喷焰；
            //   旧验证版逻辑仅在禁用新机制时保留。
            boolean showFlames = false;
            TGExtendedPlayer props = TGExtendedPlayer.get(entityPlayer);
            com.teamytz.tgceaddon.flight.FlightState flight =
                    com.teamytz.tgceaddon.flight.FlightManager.getClientState(entityPlayer);
            if (flight != null) {
                if (flight.phase == com.teamytz.tgceaddon.flight.FlightPhase.JETPACK_ASCENT) {
                    showFlames = true;
                } else if (flight.phase == com.teamytz.tgceaddon.flight.FlightPhase.CUSTOM_POWERED
                        && flight.throttle > 0.001D) {
                    showFlames = true;
                }
            }
            if (!com.teamytz.tgceaddon.flight.FlightManager.isCustomEnabled() && props != null) {
                showFlames = props.isJumpkeyPressed() && entityPlayer.isElytraFlying();
            }

            if (showFlames) {
                float rot = -entityPlayer.renderYawOffset;

                // 鞘翅飞行姿态:喷口在玩家身后偏下(而非原版的"身体上方 Y+1.5")
                double dZ = 0.6;   // 身后距离
                double dX = 0.25;  // 左右喷口偏移

                double offsetZ = dZ * MathUtil.cos360(rot) - dX * MathUtil.sin360(rot);
                double offsetX = dZ * MathUtil.sin360(rot) + dX * MathUtil.cos360(rot);
                double offsetZ2 = dZ * MathUtil.cos360(rot) - (dX * -1) * MathUtil.sin360(rot);
                double offsetX2 = dZ * MathUtil.sin360(rot) + (dX * -1) * MathUtil.cos360(rot);

                float offsetY = 0.7f;  // 背部高度(身体中心略上)

                float motiony = -0.025f;
                ClientProxy.get().createFX("FlamethrowerTrailFlames", entityPlayer.world,
                        entityPlayer.posX + offsetX, entityPlayer.posY + offsetY, entityPlayer.posZ + offsetZ, 0, motiony, 0);
                ClientProxy.get().createFX("FlamethrowerTrailFlames", entityPlayer.world,
                        entityPlayer.posX + offsetX2, entityPlayer.posY + offsetY, entityPlayer.posZ + offsetZ2, 0, motiony, 0);
            }
        }
    }

    @Override
    public void copyRotateAngles() {
        BackBack.rotateAngleX = this.bipedBody.rotateAngleX;
    }
}
