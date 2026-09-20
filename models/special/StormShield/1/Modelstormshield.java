// Made with Blockbench 5.1.4
// Exported for Minecraft version 1.17 or later with Mojang mappings
// Paste this class into your mod and generate all required imports


public class Modelstormshield<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(new ResourceLocation("modid", "modelstormshield"), "main");
	private final ModelPart main;
	private final ModelPart forcefield;
	private final ModelPart mainbody;
	private final ModelPart de;
	private final ModelPart handle;

	public Modelstormshield(ModelPart root) {
		this.main = root.getChild("main");
		this.forcefield = this.main.getChild("forcefield");
		this.mainbody = this.main.getChild("mainbody");
		this.de = this.mainbody.getChild("de");
		this.handle = this.mainbody.getChild("handle");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition main = partdefinition.addOrReplaceChild("main", CubeListBuilder.create(), PartPose.offsetAndRotation(0.0F, 24.0F, 0.0F, 0.0F, -1.5708F, 0.0F));

		PartDefinition forcefield = main.addOrReplaceChild("forcefield", CubeListBuilder.create().texOffs(0, 0).addBox(-12.0F, -53.0F, -17.0F, 1.0F, 53.0F, 34.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition mainbody = main.addOrReplaceChild("mainbody", CubeListBuilder.create().texOffs(70, 45).addBox(-1.0F, -20.0F, -8.0F, 2.0F, 20.0F, 16.0F, new CubeDeformation(0.0F))
		.texOffs(70, 0).addBox(-1.0F, -43.0F, -11.0F, 2.0F, 23.0F, 22.0F, new CubeDeformation(0.0F))
		.texOffs(70, 89).addBox(-1.0F, -48.0F, -8.0F, 2.0F, 5.0F, 16.0F, new CubeDeformation(0.0F))
		.texOffs(0, 94).addBox(-2.5F, -39.0F, 10.0F, 5.0F, 15.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(16, 94).addBox(-2.5F, -39.0F, -13.0F, 5.0F, 15.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(106, 93).addBox(-1.0F, -23.0F, 11.0F, 2.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(106, 87).addBox(-1.0F, -23.0F, -14.0F, 2.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(6, 115).addBox(-1.0F, -45.0F, -9.0F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(46, 115).addBox(-1.0F, -40.0F, -12.0F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(52, 115).addBox(-1.0F, -24.0F, -12.0F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(64, 115).addBox(-1.0F, -40.0F, 11.0F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(70, 115).addBox(-1.0F, -24.0F, 11.0F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(114, 61).addBox(-1.0F, -45.0F, 8.0F, 2.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(8, 112).addBox(-1.0F, -44.0F, 8.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(0, 112).addBox(-1.0F, -44.0F, -10.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 81).addBox(-1.0F, -43.0F, -14.0F, 2.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(106, 75).addBox(-1.0F, -43.0F, 11.0F, 2.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition de = mainbody.addOrReplaceChild("de", CubeListBuilder.create().texOffs(62, 94).addBox(-2.0F, -41.0F, -11.0F, 1.0F, 19.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(124, 0).addBox(-2.0F, -46.0F, -4.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(109, 0).addBox(-2.0F, -46.0F, 3.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(16, 112).addBox(-2.0F, -29.0F, 8.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(22, 112).addBox(-2.0F, -37.0F, -10.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(40, 114).addBox(-2.0F, -29.0F, -10.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(112, 111).addBox(-2.0F, -37.0F, 8.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(114, 51).addBox(1.0F, -37.0F, 8.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(114, 56).addBox(1.0F, -37.0F, -10.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(58, 114).addBox(1.0F, -29.0F, 8.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(0, 115).addBox(1.0F, -29.0F, -10.0F, 1.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(32, 94).addBox(-2.0F, -21.0F, -7.0F, 1.0F, 20.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(36, 94).addBox(-2.0F, -21.0F, 6.0F, 1.0F, 20.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(40, 94).addBox(-2.0F, -47.0F, -4.0F, 1.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(74, 120).addBox(-2.0F, -42.0F, -11.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(62, 120).addBox(-2.0F, -42.0F, 4.0F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(40, 109).addBox(-2.0F, -2.0F, 2.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(66, 110).addBox(-2.0F, -2.0F, -6.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(106, 63).addBox(-2.0F, -22.0F, 6.0F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(106, 69).addBox(-2.0F, -22.0F, -11.0F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(58, 94).addBox(-2.0F, -41.0F, 10.0F, 1.0F, 19.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(50, 109).addBox(-2.0F, -47.5F, -7.5F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(104, 111).addBox(-2.0F, -3.5F, -1.5F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(96, 110).addBox(-2.0F, -47.5F, 4.5F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition handle = mainbody.addOrReplaceChild("handle", CubeListBuilder.create().texOffs(106, 51).addBox(3.0F, -35.0F, -6.0F, 2.0F, 10.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 105).addBox(1.0F, -38.0F, -6.0F, 4.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 108).addBox(1.0F, -23.0F, -6.0F, 4.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(106, 99).addBox(1.0F, -22.0F, -6.0F, 3.0F, 4.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(40, 103).addBox(1.0F, -25.0F, -7.0F, 5.0F, 2.0F, 4.0F, new CubeDeformation(0.0F))
		.texOffs(106, 45).addBox(1.0F, -37.0F, -7.0F, 5.0F, 2.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		main.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
	}
}