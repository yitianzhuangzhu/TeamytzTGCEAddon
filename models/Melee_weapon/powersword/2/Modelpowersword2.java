// Made with Blockbench 5.1.4
// Exported for Minecraft version 1.7 - 1.12
// Paste this class into your mod and generate all required imports


public class Modelpowersword2 extends ModelBase {
	private final ModelRenderer main;
	private final ModelRenderer lightning1;
	private final ModelRenderer lightning2;
	private final ModelRenderer blade;
	private final ModelRenderer handle;

	public Modelpowersword2() {
		textureWidth = 64;
		textureHeight = 64;

		main = new ModelRenderer(this);
		main.setRotationPoint(0.0F, 24.0F, 0.0F);
		setRotationAngle(main, 0.0F, 3.1416F, 0.0F);
		

		lightning1 = new ModelRenderer(this);
		lightning1.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(lightning1);
		lightning1.cubeList.add(new ModelBox(lightning1, 27, 31, -3.0F, -49.0F, -1.5F, 6, 29, 3, 0.0F, false));

		lightning2 = new ModelRenderer(this);
		lightning2.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(lightning2);
		lightning2.cubeList.add(new ModelBox(lightning2, 46, 31, -3.0F, -49.0F, -1.5F, 6, 29, 3, 0.0F, false));

		blade = new ModelRenderer(this);
		blade.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(blade);
		blade.cubeList.add(new ModelBox(blade, 0, 0, -2.5F, -37.0F, -0.5F, 5, 18, 1, 0.0F, false));
		blade.cubeList.add(new ModelBox(blade, 20, 7, -2.0F, -42.0F, -0.5F, 4, 5, 1, 0.0F, false));
		blade.cubeList.add(new ModelBox(blade, 22, 24, -1.5F, -45.0F, -0.5F, 3, 3, 1, 0.0F, false));
		blade.cubeList.add(new ModelBox(blade, 30, 7, -1.0F, -47.0F, -0.5F, 2, 2, 1, 0.0F, false));
		blade.cubeList.add(new ModelBox(blade, 24, 22, -0.5F, -48.0F, -0.5F, 1, 1, 1, 0.0F, false));

		handle = new ModelRenderer(this);
		handle.setRotationPoint(0.0F, 0.0F, 0.0F);
		main.addChild(handle);
		handle.cubeList.add(new ModelBox(handle, 20, 3, -2.0F, -2.0F, -1.0F, 4, 2, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 12, 3, -1.0F, -13.0F, -1.0F, 2, 11, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 20, 13, -2.0F, -14.0F, -1.0F, 4, 1, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 12, 0, -4.0F, -15.0F, -1.0F, 8, 1, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 12, 24, -2.0F, -16.0F, 1.0F, 4, 2, 1, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 24, 19, -2.0F, -16.0F, -2.0F, 4, 2, 1, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 12, 27, -5.0F, -16.0F, -1.0F, 1, 3, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 0, 30, 4.5F, -15.5F, -1.0F, 1, 2, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 24, 28, -5.5F, -15.5F, -1.0F, 1, 2, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 18, 28, 4.0F, -16.0F, -1.0F, 1, 3, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 12, 19, -2.0F, -18.0F, -1.0F, 4, 3, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 30, 22, 1.0F, -22.0F, -1.5F, 1, 3, 1, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 30, 10, -1.0F, -20.0F, -1.5F, 1, 1, 1, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 12, 16, -3.0F, -19.0F, -1.0F, 6, 1, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 28, 16, -3.0F, -20.0F, -1.0F, 1, 1, 2, 0.0F, false));
		handle.cubeList.add(new ModelBox(handle, 6, 30, 2.0F, -20.0F, -1.0F, 1, 1, 2, 0.0F, false));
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