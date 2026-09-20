// Made with Blockbench 5.1.4
// Exported for Minecraft version 1.17 or later with Mojang mappings
// Paste this class into your mod and generate all required imports


public class ModelBolter<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(new ResourceLocation("modid", "modelbolter"), "main");
	private final ModelPart main;
	private final ModelPart scope;
	private final ModelPart grip;
	private final ModelPart magazine;
	private final ModelPart The Pure Sigil;

	public ModelBolter(ModelPart root) {
		this.main = root.getChild("main");
		this.scope = this.main.getChild("scope");
		this.grip = this.main.getChild("grip");
		this.magazine = this.main.getChild("magazine");
		this.The Pure Sigil = this.main.getChild("The Pure Sigil");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition main = partdefinition.addOrReplaceChild("main", CubeListBuilder.create().texOffs(-4, 0).addBox(-22.0F, -19.0F, -2.0F, 18.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(28, 10).addBox(0.0F, -19.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(20, 34).addBox(4.0F, -19.0F, -1.5F, 4.0F, 6.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(48, 41).addBox(8.0F, -18.0F, -1.5F, 1.0F, 5.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(44, 49).addBox(9.0F, -17.0F, -1.5F, 1.0F, 4.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(36, 0).addBox(-4.0F, -18.0F, -1.5F, 4.0F, 5.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(0, 10).addBox(-8.0F, -13.0F, -2.0F, 10.0F, 3.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(10, 35).addBox(-12.0F, -13.0F, -2.0F, 1.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(44, 8).addBox(-10.0F, -13.0F, -2.0F, 1.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(0, 47).addBox(-9.0F, -13.0F, -2.0F, 1.0F, 3.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(50, 4).addBox(-8.0F, -10.0F, -1.5F, 2.0F, 1.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(44, 16).addBox(-14.0F, -13.0F, -2.0F, 1.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(0, 60).addBox(-29.0F, -18.5F, -1.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(56, 62).addBox(-25.0F, -18.0F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(3, 17).addBox(-32.0F, -15.5F, -1.5F, 7.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(36, 8).addBox(-24.0F, -9.0F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(44, 25).addBox(-26.0F, -8.0F, -1.0F, 3.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(27, 20).addBox(-28.0F, -11.0F, -0.5F, 4.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(11, 51).addBox(-25.0F, -15.0F, -1.0F, 3.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(22, 43).addBox(-24.0F, -19.0F, -2.0F, 2.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(10, 43).addBox(-21.0F, -13.0F, -2.0F, 1.0F, 3.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(10, 43).addBox(-22.0F, -13.0F, -2.0F, 1.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(10, 43).addBox(-24.0F, -13.0F, -2.0F, 2.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(32, 41).addBox(-20.0F, -13.0F, -2.0F, 5.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(34, 34).addBox(-15.0F, -13.0F, -1.5F, 5.0F, 4.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.0F, -1.5708F, 0.0F));

		PartDefinition scope = main.addOrReplaceChild("scope", CubeListBuilder.create().texOffs(18, 51).addBox(-3.0F, -20.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(34, 49).addBox(-3.0F, -23.0F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(20, 28).addBox(-11.0F, -23.0F, -1.5F, 6.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(38, 28).addBox(0.0F, -23.0F, -1.5F, 5.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(50, 37).addBox(-3.5F, -20.5F, -1.0F, 3.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(26, 51).addBox(-5.0F, -22.5F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(52, 49).addBox(-1.0F, -22.5F, -1.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition grip = main.addOrReplaceChild("grip", CubeListBuilder.create().texOffs(0, 35).addBox(5.0F, -13.0F, -1.0F, 3.0F, 10.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(50, 34).addBox(2.0F, -11.0F, -1.0F, 3.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition magazine = main.addOrReplaceChild("magazine", CubeListBuilder.create().texOffs(20, 23).addBox(-6.5F, 0.0F, -2.0F, 8.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(0, 23).addBox(-6.0F, -9.0F, -1.5F, 7.0F, 9.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -1.0F, 0.0F));

		PartDefinition The Pure Sigil = main.addOrReplaceChild("The Pure Sigil", CubeListBuilder.create().texOffs(30, 59).addBox(-18.5F, -30.0F, -3.5F, 3.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(58, 47).addBox(-18.0F, -27.0F, -3.0F, 2.0F, 9.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 15.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override
	public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		main.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
	}
}