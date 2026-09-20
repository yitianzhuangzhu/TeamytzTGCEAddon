// Made with Blockbench 5.1.4
// Exported for Minecraft version 1.7 - 1.12
// Paste this class into your mod and generate all required imports


public class Modelstormshield extends ModelBase {
	private final ModelRenderer main;
	private final ModelRenderer dec;
	private final ModelRenderer forcefield;
	private final ModelRenderer mainbody;
	private final ModelRenderer handle;

	public Modelstormshield() {
		textureWidth = 16;
		textureHeight = 16;

		main = new ModelRenderer(this);
		main.setRotationPoint(0.0F, 24.0F, 0.0F);
		

		dec = new ModelRenderer(this);
		dec.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(dec);
		dec.cubeList.add(new ModelBox(dec, 1, 0, -2.0F, -16.0F, 5.0F, 1, 2, 2, 0.0F, false));
		dec.cubeList.add(new ModelBox(dec, 1, 0, 0.0F, -16.0F, 5.0F, 1, 2, 2, 0.0F, false));
		dec.cubeList.add(new ModelBox(dec, 1, 0, -2.0F, -12.0F, 5.0F, 1, 2, 2, 0.0F, false));
		dec.cubeList.add(new ModelBox(dec, 1, 0, 0.0F, -12.0F, 5.0F, 1, 2, 2, 0.0F, false));
		dec.cubeList.add(new ModelBox(dec, 1, 0, 0.0F, -12.0F, -7.0F, 1, 2, 2, 0.0F, false));
		dec.cubeList.add(new ModelBox(dec, 1, 0, 0.0F, -16.0F, -7.0F, 1, 2, 2, 0.0F, false));
		dec.cubeList.add(new ModelBox(dec, 1, 0, -2.0F, -12.0F, -7.0F, 1, 2, 2, 0.0F, false));
		dec.cubeList.add(new ModelBox(dec, 1, 0, -2.0F, -16.0F, -7.0F, 1, 2, 2, 0.0F, false));

		forcefield = new ModelRenderer(this);
		forcefield.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(forcefield);
		forcefield.cubeList.add(new ModelBox(forcefield, -14, -14, -3.0F, -22.0F, -8.0F, 0, 20, 16, 0.0F, false));

		mainbody = new ModelRenderer(this);
		mainbody.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(mainbody);
		mainbody.cubeList.add(new ModelBox(mainbody, -6, -6, -1.0F, -7.0F, -4.0F, 1, 7, 8, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, -10, -10, -1.0F, -18.0F, -6.0F, 1, 11, 12, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 0, 0, -1.0F, -19.0F, -6.0F, 1, 1, 2, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 1, 1, -1.0F, -9.0F, -7.0F, 1, 2, 1, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 1, 1, -1.0F, -9.0F, 6.0F, 1, 2, 1, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, -1, 0, -1.5F, -16.0F, 6.0F, 2, 6, 2, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, -1, 0, -1.5F, -16.0F, -8.0F, 2, 6, 2, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 1, 1, -1.0F, -19.0F, -7.0F, 1, 2, 1, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 1, 1, -1.0F, -19.0F, 6.0F, 1, 2, 1, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 0, 0, -1.0F, -19.0F, 4.0F, 1, 1, 2, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 1, 1, -1.0F, -20.0F, 4.0F, 1, 1, 1, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, 1, 1, -1.0F, -20.0F, -5.0F, 1, 1, 1, 0.0F, false));
		mainbody.cubeList.add(new ModelBox(mainbody, -6, -6, -1.0F, -21.0F, -4.0F, 1, 3, 8, 0.0F, false));

		handle = new ModelRenderer(this);
		handle.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(handle);
		handle.cubeList.add(new ModelBox(handle, -1, 0, 0.0F, -17.0F, -3.0F, 2, 1, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 1, 1, 1.0F, -16.0F, -2.5F, 1, 5, 1, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 1, 1, 0.0F, -10.0F, -2.5F, 2, 1, 1, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, -1, 0, 0.0F, -11.0F, -3.0F, 2, 1, 2, 0.0F, false));
	}

	@Override
	public void render(Entity entity, float f, float f1, float f2, float f3, float f4, float f5) {
		main.render(f5);
	}

	public void setRotationAngle(ModelRenderer modelRenderer, float x, float y, float z) {
		modelRenderer.rotateAngleX = x;
		modelRenderer.rotateAngleY = y;
		modelRenderer.rotateAngleZ = z;
	}
}