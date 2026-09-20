// Made with Blockbench 5.1.6
// Exported for Minecraft version 1.17 or later with Mojang mappings
// Paste this class into your mod and generate all required imports


public class modelLASERturret<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(new ResourceLocation("modid", "modellaserturret"), "main");
	private final ModelPart base;
	private final ModelPart connection;

	public modelLASERturret(ModelPart root) {
		this.base = root.getChild("base");
		this.connection = root.getChild("connection");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition base = partdefinition.addOrReplaceChild("base", CubeListBuilder.create().texOffs(72, 85).addBox(-5.0F, -4.0F, -3.0F, 1.0F, 2.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(58, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 2.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(86, 23).addBox(4.0F, -4.0F, -3.0F, 1.0F, 2.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(64, 34).addBox(-2.0F, -6.0F, -5.0F, 4.0F, 2.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(86, 42).addBox(-1.0F, -8.0F, -5.0F, 2.0F, 2.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(0, 24).addBox(-8.0F, -2.0F, -8.0F, 16.0F, 2.0F, 16.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition connection = partdefinition.addOrReplaceChild("connection", CubeListBuilder.create().texOffs(48, 42).addBox(-1.0F, 0.0F, -9.0F, 2.0F, 1.0F, 17.0F, new CubeDeformation(0.0F))
		.texOffs(0, 42).addBox(-3.0F, -1.0F, -9.0F, 6.0F, 1.0F, 18.0F, new CubeDeformation(0.0F))
		.texOffs(86, 49).addBox(-2.0F, -1.0F, 9.0F, 4.0F, 1.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(54, 92).addBox(-1.0F, -1.0F, 12.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(0, 0).addBox(-3.0F, -2.0F, -10.0F, 6.0F, 1.0F, 23.0F, new CubeDeformation(0.0F))
		.texOffs(0, 61).addBox(-3.0F, -6.0F, -10.0F, 6.0F, 1.0F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(86, 32).addBox(-2.0F, -7.0F, -9.0F, 4.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(88, 89).addBox(2.0F, -7.0F, -8.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(54, 85).addBox(-2.0F, -8.0F, -8.0F, 4.0F, 2.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(48, 60).addBox(-1.0F, -7.0F, -3.0F, 2.0F, 1.0F, 13.0F, new CubeDeformation(0.0F))
		.texOffs(58, 11).addBox(-2.0F, -6.0F, -1.0F, 4.0F, 1.0F, 11.0F, new CubeDeformation(0.0F))
		.texOffs(84, 34).addBox(-1.0F, -6.0F, 10.0F, 2.0F, 1.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(30, 61).addBox(-4.0F, -2.0F, -9.0F, 1.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(0, 71).addBox(-3.0F, -3.0F, -1.0F, 1.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(66, 74).addBox(-2.0F, -4.0F, -1.0F, 1.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(22, 71).addBox(-3.0F, -5.0F, -1.0F, 1.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(32, 91).addBox(-4.0F, -4.0F, -9.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(88, 94).addBox(-3.0F, -5.0F, -10.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(4, 96).addBox(-3.0F, -4.0F, -8.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(16, 94).addBox(-4.0F, -4.0F, -7.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(56, 95).addBox(-3.0F, -4.0F, -5.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(62, 92).addBox(-4.0F, -4.0F, -4.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(26, 95).addBox(-3.0F, -4.0F, -2.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(0, 82).addBox(-4.0F, -5.0F, -9.0F, 1.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(68, 92).addBox(-4.0F, -5.0F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(44, 70).addBox(-4.0F, -4.0F, 0.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(48, 94).addBox(-3.0F, -5.0F, 9.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(88, 11).addBox(-2.0F, -3.0F, 10.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(88, 74).addBox(-2.0F, -4.0F, 10.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(88, 16).addBox(-2.0F, -5.0F, 10.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(92, 0).addBox(-2.0F, -5.0F, 14.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(60, 96).addBox(-2.0F, -5.0F, 16.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(42, 94).addBox(-1.0F, -5.0F, 15.0F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(78, 71).addBox(-2.0F, -2.0F, 13.0F, 4.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(86, 58).addBox(-1.0F, -2.0F, 15.0F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(36, 82).addBox(-1.0F, -3.0F, 15.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(64, 23).addBox(2.0F, -3.0F, -1.0F, 1.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(86, 53).addBox(1.0F, -3.0F, 10.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(88, 84).addBox(1.0F, -4.0F, 10.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(88, 79).addBox(1.0F, -5.0F, 10.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(80, 94).addBox(2.0F, -5.0F, 9.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(38, 94).addBox(3.0F, -5.0F, -1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(18, 82).addBox(3.0F, -5.0F, -9.0F, 1.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(22, 95).addBox(3.0F, -4.0F, -9.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(76, 94).addBox(2.0F, -4.0F, -11.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(22, 91).addBox(-2.0F, -4.0F, -11.0F, 4.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(90, 71).addBox(-2.0F, -1.0F, -11.0F, 4.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(10, 91).addBox(-2.0F, -5.0F, -11.0F, 4.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(84, 94).addBox(-3.0F, -4.0F, -11.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(52, 95).addBox(2.0F, -4.0F, -2.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(10, 94).addBox(3.0F, -4.0F, -4.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(0, 96).addBox(2.0F, -4.0F, -5.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(32, 94).addBox(3.0F, -4.0F, -7.0F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(96, 53).addBox(2.0F, -4.0F, -8.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(36, 85).addBox(3.0F, -2.0F, -9.0F, 1.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(44, 74).addBox(2.0F, -5.0F, -1.0F, 1.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(78, 60).addBox(1.0F, -4.0F, -1.0F, 1.0F, 1.0F, 10.0F, new CubeDeformation(0.0F))
		.texOffs(72, 94).addBox(3.0F, -4.0F, 0.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(96, 56).addBox(1.0F, -5.0F, 16.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(92, 5).addBox(1.0F, -5.0F, 14.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(0, 91).addBox(-3.0F, -7.0F, -8.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(92, 94).addBox(2.0F, -5.0F, -10.0F, 1.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 17.0F, -1.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		base.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
		connection.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
	}
}