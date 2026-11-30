// Made with Blockbench 5.2.2
// Exported for Minecraft version 1.17 or later with Mojang mappings
// Paste this class into your mod and generate all required imports


public class test<T extends Entity> extends EntityModel<T> {
	// This layer location should be baked with EntityRendererProvider.Context in the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(new ResourceLocation("modid", "test"), "main");
	private final ModelPart hips;
	private final ModelPart torso;
	private final ModelPart backpack;
	private final ModelPart head;
	private final ModelPart shoulder_r;
	private final ModelPart arm_r_upper;
	private final ModelPart arm_r_fore;
	private final ModelPart shoulder_l;
	private final ModelPart arm_l_upper;
	private final ModelPart arm_l_fore;
	private final ModelPart leg_r;
	private final ModelPart shin_r;
	private final ModelPart foot_r;
	private final ModelPart leg_l;
	private final ModelPart shin_l;
	private final ModelPart foot_l;

	public test(ModelPart root) {
		this.hips = root.getChild("hips");
		this.torso = this.hips.getChild("torso");
		this.backpack = this.torso.getChild("backpack");
		this.head = this.torso.getChild("head");
		this.shoulder_r = this.torso.getChild("shoulder_r");
		this.arm_r_upper = this.shoulder_r.getChild("arm_r_upper");
		this.arm_r_fore = this.arm_r_upper.getChild("arm_r_fore");
		this.shoulder_l = this.torso.getChild("shoulder_l");
		this.arm_l_upper = this.shoulder_l.getChild("arm_l_upper");
		this.arm_l_fore = this.arm_l_upper.getChild("arm_l_fore");
		this.leg_r = this.hips.getChild("leg_r");
		this.shin_r = this.leg_r.getChild("shin_r");
		this.foot_r = this.shin_r.getChild("foot_r");
		this.leg_l = this.hips.getChild("leg_l");
		this.shin_l = this.leg_l.getChild("shin_l");
		this.foot_l = this.shin_l.getChild("foot_l");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition hips = partdefinition.addOrReplaceChild("hips", CubeListBuilder.create().texOffs(2, 2).addBox(-5.0F, -2.5F, -4.0F, 10.0F, 5.5F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-4.2F, -2.1F, -4.9F, 8.4F, 4.6F, 0.9F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-4.6F, -1.7F, 4.0F, 9.2F, 4.2F, 0.7F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-2.2F, 1.5F, -4.4F, 4.4F, 2.8F, 1.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-6.7F, -2.1F, -3.2F, 1.7F, 4.2F, 6.4F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-6.9F, -2.6F, -3.4F, 1.9F, 0.5F, 6.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(5.0F, -2.1F, -3.2F, 1.7F, 4.2F, 6.4F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(5.0F, -2.6F, -3.4F, 1.9F, 0.5F, 6.8F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-5.3F, -2.9F, -4.3F, 10.6F, 0.7F, 8.6F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-1.3F, -0.9F, -4.55F, 2.6F, 2.8F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 66).addBox(-0.7F, -0.1F, -4.85F, 1.4F, 1.0F, 0.3F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 4.5F, 0.0F));

		PartDefinition torso = hips.addOrReplaceChild("torso", CubeListBuilder.create().texOffs(66, 2).addBox(-4.6F, -4.0F, -3.6F, 9.2F, 4.5F, 7.2F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-4.8F, -0.7F, -3.9F, 9.6F, 0.5F, 7.8F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-4.8F, -1.85F, -3.9F, 9.6F, 0.5F, 7.8F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-4.8F, -3.0F, -3.9F, 9.6F, 0.5F, 7.8F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-7.0F, -13.0F, -4.6F, 14.0F, 9.0F, 9.2F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-6.0F, -12.2F, -5.4F, 12.0F, 7.6F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-5.2F, -12.9F, -5.2F, 10.4F, 1.3F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-2.6F, -10.1F, -5.9F, 5.2F, 4.2F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 66).addBox(-1.9F, -9.4F, -6.2F, 3.8F, 2.8F, 0.3F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(2.2F, -10.6F, -6.1F, 0.8F, 5.2F, 0.25F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-3.0F, -10.6F, -6.1F, 0.8F, 5.2F, 0.25F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(5.4F, -12.0F, -5.55F, 0.8F, 7.2F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-6.2F, -12.0F, -5.55F, 0.8F, 7.2F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-5.2F, -14.4F, -3.8F, 10.4F, 1.6F, 7.6F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-2.6F, -14.9F, -2.6F, 5.2F, 1.5F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-6.4F, -12.6F, 4.6F, 12.8F, 8.4F, 0.7F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-5.6F, -6.7F, 5.3F, 11.2F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-5.6F, -8.7F, 5.3F, 11.2F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-5.6F, -10.7F, 5.3F, 11.2F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-7.3F, -13.2F, -2.6F, 0.8F, 3.8F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(6.5F, -13.2F, -2.6F, 0.8F, 3.8F, 5.2F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -2.5F, 0.0F));

		PartDefinition backpack = torso.addOrReplaceChild("backpack", CubeListBuilder.create().texOffs(2, 2).addBox(-5.6F, -4.0F, 0.3F, 11.2F, 8.0F, 2.7F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-5.2F, -5.0F, 0.6F, 10.4F, 1.0F, 2.1F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-5.2F, -5.1F, 0.85F, 10.4F, 0.8F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-5.2F, -5.1F, 1.45F, 10.4F, 0.8F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-5.2F, -5.1F, 2.05F, 10.4F, 0.8F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-6.6F, -3.0F, 0.8F, 1.0F, 5.0F, 1.8F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(5.6F, -3.0F, 0.8F, 1.0F, 5.0F, 1.8F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-6.95F, 1.0F, 1.0F, 0.35F, 0.6F, 1.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(6.6F, 1.0F, 1.0F, 0.35F, 0.6F, 1.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-6.95F, -0.5F, 1.0F, 0.35F, 0.6F, 1.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(6.6F, -0.5F, 1.0F, 0.35F, 0.6F, 1.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-6.95F, -2.0F, 1.0F, 0.35F, 0.6F, 1.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(6.6F, -2.0F, 1.0F, 0.35F, 0.6F, 1.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-1.3F, -3.6F, 3.0F, 2.6F, 7.2F, 0.7F, new CubeDeformation(0.0F))
		.texOffs(2, 98).addBox(-3.2F, -4.6F, 2.7F, 6.4F, 0.7F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(2.4F, -2.6F, 2.6F, 2.2F, 3.2F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-4.6F, -2.6F, 2.6F, 2.2F, 3.2F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(2, 98).addBox(2.7F, 0.5F, 2.9F, 1.6F, 0.4F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(2, 98).addBox(-4.3F, 0.5F, 2.9F, 1.6F, 0.4F, 0.5F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -8.0F, 5.0F));

		PartDefinition exhaust_cap_l_r1 = backpack.addOrReplaceChild("exhaust_cap_l_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.8F, -0.35F, -0.8F, 1.6F, 0.7F, 1.6F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-1.0F, 0.35F, -1.0F, 2.0F, 5.9F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.5F, -8.75F, 2.1F, 0.0F, -0.7854F, 0.0F));

		PartDefinition exhaust_cap_r_r1 = backpack.addOrReplaceChild("exhaust_cap_r_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.8F, -0.35F, -0.8F, 1.6F, 0.7F, 1.6F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-1.0F, 0.35F, -1.0F, 2.0F, 5.9F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.5F, -8.75F, 2.1F, 0.0F, -0.7854F, 0.0F));

		PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create().texOffs(66, 34).addBox(-1.8F, -1.0F, -1.8F, 3.6F, 1.8F, 3.6F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-3.2F, -6.6F, -3.0F, 6.4F, 6.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-3.6F, -7.7F, -3.3F, 7.2F, 1.5F, 6.6F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-2.9F, -8.3F, -2.7F, 5.8F, 0.6F, 5.4F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-2.9F, -6.1F, -3.6F, 5.8F, 4.1F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-3.0F, -6.1F, -3.7F, 6.0F, 0.6F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 66).addBox(-2.5F, -5.2F, -3.75F, 5.0F, 1.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-2.3F, -2.2F, -3.6F, 4.6F, 1.4F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-4.0F, -5.4F, -1.4F, 0.8F, 3.2F, 2.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-4.35F, -4.8F, -1.0F, 0.35F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(3.2F, -5.4F, -1.4F, 0.8F, 3.2F, 2.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(4.0F, -4.8F, -1.0F, 0.35F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-0.45F, -8.7F, -2.2F, 0.9F, 1.0F, 4.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-2.5F, -9.8F, 2.0F, 0.6F, 1.8F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(2, 98).addBox(-2.35F, -10.4F, 2.15F, 0.3F, 0.6F, 0.3F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -14.4F, 0.0F));

		PartDefinition shoulder_r = torso.addOrReplaceChild("shoulder_r", CubeListBuilder.create().texOffs(2, 2).addBox(-7.0F, -3.5F, -4.8F, 7.4F, 7.0F, 9.6F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-6.6F, -4.7F, -4.2F, 6.6F, 1.2F, 8.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-5.8F, -5.4F, -3.6F, 5.0F, 0.7F, 7.2F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-7.8F, -2.9F, -4.2F, 0.8F, 5.6F, 8.4F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-8.0F, 2.1F, -4.5F, 1.2F, 1.2F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-6.4F, -2.7F, -5.2F, 6.0F, 5.8F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-5.8F, 1.2F, -5.4F, 4.8F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-5.8F, -0.2F, -5.4F, 4.8F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-5.8F, -1.6F, -5.4F, 4.8F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-8.3F, 0.8F, -2.85F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-8.3F, 0.8F, 2.35F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-8.3F, -1.6F, -2.85F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-8.3F, -1.6F, 2.35F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(2, 98).addBox(-4.8F, -4.8F, 1.0F, 3.2F, 1.1F, 2.2F, new CubeDeformation(0.0F)), PartPose.offset(-7.6F, -11.5F, 0.0F));

		PartDefinition arm_r_upper = shoulder_r.addOrReplaceChild("arm_r_upper", CubeListBuilder.create().texOffs(2, 2).addBox(-2.6F, -0.5F, -2.6F, 4.4F, 7.0F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-2.2F, 0.1F, -3.2F, 3.6F, 5.4F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-3.3F, 0.5F, -2.2F, 0.7F, 5.0F, 4.4F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-2.6F, 5.7F, -3.4F, 4.4F, 0.8F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(-3.0F, 2.0F, 0.0F));

		PartDefinition shoulder_ball_r_r1 = arm_r_upper.addOrReplaceChild("shoulder_ball_r_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-2.0F, -2.0F, -2.4F, 4.0F, 4.0F, 4.8F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.0F, -1.1F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition arm_r_fore = arm_r_upper.addOrReplaceChild("arm_r_fore", CubeListBuilder.create().texOffs(2, 2).addBox(-3.05F, 0.6F, -4.2F, 6.0F, 6.6F, 7.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-2.65F, -0.5F, -3.8F, 5.2F, 1.1F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-3.75F, 1.2F, -3.6F, 0.7F, 5.4F, 6.6F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-1.85F, 1.2F, 3.6F, 4.8F, 3.2F, 1.8F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-1.05F, 1.6F, 5.4F, 3.2F, 1.8F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-2.85F, 1.0F, -7.0F, 5.7F, 5.7F, 2.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-2.45F, 0.2F, -6.6F, 4.9F, 0.8F, 2.2F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-2.85F, 6.6F, -7.0F, 5.7F, 0.6F, 2.8F, new CubeDeformation(0.0F)), PartPose.offset(-0.15F, 7.9F, 0.0F));

		PartDefinition bore_r_6_r1 = arm_r_fore.addOrReplaceChild("bore_r_6_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.32F, -0.32F, -0.2F, 0.64F, 0.64F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-0.75F, -0.75F, -0.05F, 1.5F, 1.5F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.075F, 5.712F, -12.95F, 0.0F, 0.0F, 0.7854F));

		PartDefinition bore_r_5_r1 = arm_r_fore.addOrReplaceChild("bore_r_5_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.32F, -0.32F, -0.2F, 0.64F, 0.64F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-0.75F, -0.75F, -0.05F, 1.5F, 1.5F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.075F, 5.712F, -12.95F, 0.0F, 0.0F, 0.7854F));

		PartDefinition bore_r_4_r1 = arm_r_fore.addOrReplaceChild("bore_r_4_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.32F, -0.32F, -0.2F, 0.64F, 0.64F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-0.75F, -0.75F, -0.05F, 1.5F, 1.5F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.15F, 3.85F, -12.95F, 0.0F, 0.0F, 0.7854F));

		PartDefinition bore_r_3_r1 = arm_r_fore.addOrReplaceChild("bore_r_3_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.32F, -0.32F, -0.2F, 0.64F, 0.64F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-0.75F, -0.75F, -0.05F, 1.5F, 1.5F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.075F, 1.988F, -12.95F, 0.0F, 0.0F, 0.7854F));

		PartDefinition bore_r_2_r1 = arm_r_fore.addOrReplaceChild("bore_r_2_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.32F, -0.32F, -0.2F, 0.64F, 0.64F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-0.75F, -0.75F, -0.05F, 1.5F, 1.5F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.075F, 1.988F, -12.95F, 0.0F, 0.0F, 0.7854F));

		PartDefinition bore_r_1_r1 = arm_r_fore.addOrReplaceChild("bore_r_1_r1", CubeListBuilder.create().texOffs(66, 98).addBox(-0.32F, -0.32F, -0.2F, 0.64F, 0.64F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-0.75F, -0.75F, -0.05F, 1.5F, 1.5F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.15F, 3.85F, -12.95F, 0.0F, 0.0F, 0.7854F));

		PartDefinition ring_r_2_r1 = arm_r_fore.addOrReplaceChild("ring_r_2_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-2.2F, -2.2F, -0.3F, 4.4F, 4.4F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-2.35F, -2.35F, 3.8F, 4.7F, 4.7F, 0.6F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 3.85F, -11.4F, 0.0F, 0.0F, 0.7854F));

		PartDefinition elbow_r_r1 = arm_r_fore.addOrReplaceChild("elbow_r_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-2.6F, -2.0F, -2.4F, 5.2F, 4.0F, 4.8F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.25F, -0.8F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition shoulder_l = torso.addOrReplaceChild("shoulder_l", CubeListBuilder.create().texOffs(2, 2).addBox(-0.4F, -3.5F, -4.8F, 7.4F, 7.0F, 9.6F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(0.0F, -4.7F, -4.2F, 6.6F, 1.2F, 8.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(0.8F, -5.4F, -3.6F, 5.0F, 0.7F, 7.2F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(7.0F, -2.9F, -4.2F, 0.8F, 5.6F, 8.4F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(6.8F, 2.1F, -4.5F, 1.2F, 1.2F, 9.0F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(0.4F, -2.7F, -5.2F, 6.0F, 5.8F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(1.0F, 1.2F, -5.4F, 4.8F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(1.0F, -0.2F, -5.4F, 4.8F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(1.0F, -1.6F, -5.4F, 4.8F, 0.7F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(7.8F, 0.8F, -2.85F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(7.8F, 0.8F, 2.35F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(7.8F, -1.6F, -2.85F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(7.8F, -1.6F, 2.35F, 0.5F, 0.5F, 0.5F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(0.8F, -8.5F, -3.2F, 4.6F, 3.6F, 6.4F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(0.6F, -5.4F, -3.4F, 5.0F, 0.7F, 6.8F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(1.2F, -9.0F, -2.8F, 3.8F, 0.5F, 5.6F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(3.6F, -6.8F, -3.55F, 1.3F, 1.1F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(3.6F, -8.2F, -3.55F, 1.3F, 1.1F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(1.7F, -6.8F, -3.55F, 1.3F, 1.1F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(1.7F, -8.2F, -3.55F, 1.3F, 1.1F, 0.4F, new CubeDeformation(0.0F)), PartPose.offset(7.6F, -11.5F, 0.0F));

		PartDefinition arm_l_upper = shoulder_l.addOrReplaceChild("arm_l_upper", CubeListBuilder.create().texOffs(2, 2).addBox(-1.8F, -0.5F, -2.6F, 4.4F, 7.0F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-1.4F, 0.1F, -3.2F, 3.6F, 5.4F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(2.6F, 0.5F, -2.2F, 0.7F, 5.0F, 4.4F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-1.8F, 5.7F, -3.4F, 4.4F, 0.8F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(3.0F, 2.0F, 0.0F));

		PartDefinition shoulder_ball_l_r1 = arm_l_upper.addOrReplaceChild("shoulder_ball_l_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-2.0F, -2.0F, -2.4F, 4.0F, 4.0F, 4.8F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.0F, -1.1F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition arm_l_fore = arm_l_upper.addOrReplaceChild("arm_l_fore", CubeListBuilder.create().texOffs(2, 2).addBox(-2.65F, 0.6F, -3.2F, 5.4F, 6.6F, 6.4F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(2.75F, 1.2F, -2.8F, 0.7F, 5.4F, 5.6F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-2.55F, 6.1F, -3.5F, 6.2F, 0.9F, 0.7F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(3.4F, 4.4F, -1.8F, 0.2F, 0.8F, 3.6F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(3.4F, 3.2F, -1.8F, 0.2F, 0.8F, 3.6F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(3.4F, 2.0F, -1.8F, 0.2F, 0.8F, 3.6F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-2.25F, 6.8F, -2.6F, 4.6F, 2.4F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-2.45F, 6.6F, -2.85F, 5.0F, 0.6F, 5.7F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-2.45F, 8.6F, -2.9F, 5.0F, 4.4F, 5.8F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-2.55F, 8.6F, -3.7F, 5.2F, 3.6F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-2.65F, 11.6F, -3.95F, 5.4F, 0.7F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(1.15F, 12.2F, -3.5F, 1.4F, 3.2F, 3.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-0.35F, 12.2F, -3.5F, 1.4F, 3.2F, 3.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-1.85F, 12.2F, -3.5F, 1.4F, 3.2F, 3.8F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-3.45F, 8.8F, -1.2F, 1.0F, 2.6F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(0.15F, 7.9F, 0.0F));

		PartDefinition elbow_l_r1 = arm_l_fore.addOrReplaceChild("elbow_l_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-2.6F, -2.0F, -2.4F, 5.2F, 4.0F, 4.8F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.25F, -0.8F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition leg_r = hips.addOrReplaceChild("leg_r", CubeListBuilder.create().texOffs(2, 2).addBox(-3.6F, 0.4F, -3.1F, 6.0F, 9.6F, 6.2F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-4.0F, 1.4F, -3.7F, 6.8F, 7.6F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-4.3F, 1.2F, -2.6F, 0.7F, 7.3F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(2.4F, 1.6F, -2.6F, 0.7F, 6.4F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-3.3F, 6.6F, -3.9F, 5.4F, 0.8F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-3.3F, 4.9F, -3.9F, 5.4F, 0.8F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-4.1F, 8.8F, -3.9F, 7.0F, 3.8F, 1.2F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-3.9F, 8.7F, -4.15F, 6.6F, 0.7F, 0.3F, new CubeDeformation(0.0F)), PartPose.offset(-4.6F, -0.5F, 0.0F));

		PartDefinition knee_joint_r_r1 = leg_r.addOrReplaceChild("knee_joint_r_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-3.1F, -1.6F, -2.2F, 6.2F, 3.2F, 4.4F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.6F, 10.5F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition hipball_r_r1 = leg_r.addOrReplaceChild("hipball_r_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-3.1F, -1.7F, -2.3F, 6.2F, 3.4F, 4.6F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.6F, -0.1F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition shin_r = leg_r.addOrReplaceChild("shin_r", CubeListBuilder.create().texOffs(2, 2).addBox(-3.3F, 0.8F, -2.8F, 5.4F, 4.8F, 5.4F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-3.6F, 1.2F, -3.4F, 6.0F, 4.0F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-3.1F, 2.4F, -3.75F, 5.0F, 2.2F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-2.9F, 3.95F, -3.85F, 4.6F, 0.35F, 0.15F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-2.9F, 3.35F, -3.85F, 4.6F, 0.35F, 0.15F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-2.9F, 2.75F, -3.85F, 4.6F, 0.35F, 0.15F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-3.1F, 1.4F, 2.6F, 5.0F, 4.0F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-3.1F, -5.6F, 3.0F, 0.9F, 8.0F, 0.9F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-3.15F, -6.0F, 2.95F, 1.05F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 11.0F, 0.0F));

		PartDefinition foot_r = shin_r.addOrReplaceChild("foot_r", CubeListBuilder.create().texOffs(66, 34).addBox(-2.9F, -0.8F, -1.6F, 4.6F, 2.0F, 3.2F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-4.4F, 0.2F, -5.6F, 7.6F, 3.0F, 9.4F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-4.0F, -0.5F, -4.8F, 6.8F, 0.7F, 7.8F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-4.5F, 3.0F, -5.8F, 7.8F, 0.6F, 9.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-4.1F, 1.2F, -6.9F, 7.0F, 2.0F, 1.3F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(0.7F, 2.3F, -7.7F, 1.6F, 1.1F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-1.2F, 2.3F, -7.7F, 1.6F, 1.1F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-3.1F, 2.3F, -7.7F, 1.6F, 1.1F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-3.1F, 1.2F, 3.8F, 5.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 5.4F, 0.0F));

		PartDefinition leg_l = hips.addOrReplaceChild("leg_l", CubeListBuilder.create().texOffs(2, 2).addBox(-2.4F, 0.4F, -3.1F, 6.0F, 9.6F, 6.2F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-2.8F, 1.4F, -3.7F, 6.8F, 7.6F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(3.6F, 1.2F, -2.6F, 0.7F, 7.3F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-3.1F, 1.6F, -2.6F, 0.7F, 6.4F, 5.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-2.1F, 6.6F, -3.9F, 5.4F, 0.8F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-2.1F, 4.9F, -3.9F, 5.4F, 0.8F, 0.2F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-2.9F, 8.8F, -3.9F, 7.0F, 3.8F, 1.2F, new CubeDeformation(0.0F))
		.texOffs(2, 66).addBox(-2.7F, 8.7F, -4.15F, 6.6F, 0.7F, 0.3F, new CubeDeformation(0.0F)), PartPose.offset(4.6F, -0.5F, 0.0F));

		PartDefinition knee_joint_l_r1 = leg_l.addOrReplaceChild("knee_joint_l_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-3.1F, -1.6F, -2.2F, 6.2F, 3.2F, 4.4F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.6F, 10.5F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition hipball_l_r1 = leg_l.addOrReplaceChild("hipball_l_r1", CubeListBuilder.create().texOffs(66, 34).addBox(-3.1F, -1.7F, -2.3F, 6.2F, 3.4F, 4.6F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.6F, -0.1F, 0.0F, -0.7854F, 0.0F, 0.0F));

		PartDefinition shin_l = leg_l.addOrReplaceChild("shin_l", CubeListBuilder.create().texOffs(2, 2).addBox(-2.1F, 0.8F, -2.8F, 5.4F, 4.8F, 5.4F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-2.4F, 1.2F, -3.4F, 6.0F, 4.0F, 0.6F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-1.9F, 2.4F, -3.75F, 5.0F, 2.2F, 0.4F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-1.7F, 3.95F, -3.85F, 4.6F, 0.35F, 0.15F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-1.7F, 3.35F, -3.85F, 4.6F, 0.35F, 0.15F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(-1.7F, 2.75F, -3.85F, 4.6F, 0.35F, 0.15F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-1.9F, 1.4F, 2.6F, 5.0F, 4.0F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(66, 34).addBox(2.2F, -5.6F, 3.0F, 0.9F, 8.0F, 0.9F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(2.1F, -6.0F, 2.95F, 1.05F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 11.0F, 0.0F));

		PartDefinition foot_l = shin_l.addOrReplaceChild("foot_l", CubeListBuilder.create().texOffs(66, 34).addBox(-1.7F, -0.8F, -1.6F, 4.6F, 2.0F, 3.2F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-3.2F, 0.2F, -5.6F, 7.6F, 3.0F, 9.4F, new CubeDeformation(0.0F))
		.texOffs(2, 2).addBox(-2.8F, -0.5F, -4.8F, 6.8F, 0.7F, 7.8F, new CubeDeformation(0.0F))
		.texOffs(66, 98).addBox(-3.3F, 3.0F, -5.8F, 7.8F, 0.6F, 9.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-2.9F, 1.2F, -6.9F, 7.0F, 2.0F, 1.3F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-2.3F, 2.3F, -7.7F, 1.6F, 1.1F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(-0.4F, 2.3F, -7.7F, 1.6F, 1.1F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(2, 34).addBox(1.5F, 2.3F, -7.7F, 1.6F, 1.1F, 0.8F, new CubeDeformation(0.0F))
		.texOffs(66, 2).addBox(-1.9F, 1.2F, 3.8F, 5.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 5.4F, 0.0F));

		return LayerDefinition.create(meshdefinition, 128, 128);
	}

	@Override
	public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {

	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		hips.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
	}
}