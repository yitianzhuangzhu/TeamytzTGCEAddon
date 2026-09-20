// Made with Blockbench 5.1.4
// Exported for Minecraft version 1.7 - 1.12
// Paste this class into your mod and generate all required imports


public class ModelChainsaw extends ModelBase {
	private final ModelRenderer chainsword;
	private final ModelRenderer blade1;
	private final ModelRenderer blade1_r1;
	private final ModelRenderer blade2;
	private final ModelRenderer blade2_r1;
	private final ModelRenderer main;
	private final ModelRenderer d_r1;
	private final ModelRenderer heat;

	public ModelChainsaw() {
		textureWidth = 128;
		textureHeight = 128;

		chainsword = new ModelRenderer(this);
		chainsword.setRotationPoint(0.0F, 24.0F, 0.0F);
		

		blade1 = new ModelRenderer(this);
		blade1.setRotationPoint(13.0F, -40.5F, -3.0F);
		chainsword.addChild(blade1);
		setRotationAngle(blade1, 0.0F, 1.5708F, 0.0F);
		

		blade1_r1 = new ModelRenderer(this);
		blade1_r1.setRotationPoint(0.0F, 20.5F, -31.0F);
		blade1.addChild(blade1_r1);
		setRotationAngle(blade1_r1, -1.5708F, 0.0F, -1.5708F);
		blade1_r1.cubeList.add(new ModelBox(blade1_r1, 0, 0, 12.0F, -27.5F, -4.0F, 36, 8, 1, 0.0F, false));

		blade2 = new ModelRenderer(this);
		blade2.setRotationPoint(13.0F, -46.5F, -3.0F);
		chainsword.addChild(blade2);
		setRotationAngle(blade2, 0.0F, 1.5708F, 0.0F);
		

		blade2_r1 = new ModelRenderer(this);
		blade2_r1.setRotationPoint(0.0F, 26.5F, -31.0F);
		blade2.addChild(blade2_r1);
		setRotationAngle(blade2_r1, -1.5708F, 0.0F, -1.5708F);
		blade2_r1.cubeList.add(new ModelBox(blade2_r1, 0, 9, 12.0F, -27.5F, -4.0F, 36, 8, 1, 0.0F, false));

		main = new ModelRenderer(this);
		main.setRotationPoint(1.0F, 0.0F, 0.0F);
		chainsword.addChild(main);
		setRotationAngle(main, 0.0F, 3.1416F, 0.0F);
		main.cubeList.add(new ModelBox(main, 40, 41, -6.0F, -30.5F, -4.5F, 2, 2, 8, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 68, 69, -4.0F, -28.0F, -2.5F, 1, 4, 4, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 83, 19, -6.0F, -22.0F, -3.0F, 3, 1, 5, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 28, 37, -2.0F, -18.0F, -2.0F, 3, 17, 3, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 40, 51, -3.0F, -3.0F, -3.0F, 5, 3, 5, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 0, 18, -6.4F, -68.0F, -1.5F, 8, 36, 2, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 20, 18, 0.83F, -66.0F, -1.5F, 2, 33, 2, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 39, 36, -8.0F, -33.0F, -2.0F, 11, 2, 3, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 20, 57, -7.0F, -18.0F, -2.5F, 1, 10, 4, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 28, 18, -3.0F, -31.0F, -3.5F, 5, 13, 6, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 50, 18, -7.0F, -31.0F, -3.5F, 4, 3, 6, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 50, 27, -7.0F, -21.0F, -3.5F, 4, 3, 6, 0.0F, false));
		main.cubeList.add(new ModelBox(main, 54, 69, -2.0F, -28.0F, -5.5F, 3, 7, 2, 0.0F, false));

		d_r1 = new ModelRenderer(this);
		d_r1.setRotationPoint(0.5F, -41.6F, -1.0F);
		main.addChild(d_r1);
		setRotationAngle(d_r1, 0.0F, 0.0F, -0.3508F);
		d_r1.cubeList.add(new ModelBox(d_r1, 0, 56, 2.5F, -26.9F, -0.5F, 8, 5, 2, 0.0F, false));

		heat = new ModelRenderer(this);
		heat.setRotationPoint(-1.0F, -20.0F, 10.0F);
		main.addChild(heat);
		setRotationAngle(heat, 0.0F, 1.5708F, 0.0F);
		heat.cubeList.add(new ModelBox(heat, 62, 43, 7.0F, -1.0F, -1.5F, 1, 1, 4, 0.0F, false));
		heat.cubeList.add(new ModelBox(heat, 2, 65, 7.0F, -5.0F, -1.5F, 1, 1, 4, 0.0F, false));
		heat.cubeList.add(new ModelBox(heat, 48, 61, 7.0F, -7.0F, -1.5F, 1, 1, 4, 0.0F, false));
		heat.cubeList.add(new ModelBox(heat, 14, 63, 7.0F, -9.0F, -1.5F, 1, 9, 1, 0.0F, false));
		heat.cubeList.add(new ModelBox(heat, 14, 63, 7.0F, -9.0F, 1.5F, 1, 9, 1, 0.0F, false));
		heat.cubeList.add(new ModelBox(heat, 32, 67, 7.0F, -9.0F, -1.5F, 1, 1, 4, 0.0F, false));
		heat.cubeList.add(new ModelBox(heat, 62, 64, 7.0F, -3.0F, -1.5F, 1, 1, 4, 0.0F, false));
	}

	@Override
	public void render(Entity entity, float f, float f1, float f2, float f3, float f4, float f5) {
		chainsword.render(f5);
	}

	public void setRotationAngle(ModelRenderer modelRenderer, float x, float y, float z) {
		modelRenderer.rotateAngleX = x;
		modelRenderer.rotateAngleY = y;
		modelRenderer.rotateAngleZ = z;
	}
}