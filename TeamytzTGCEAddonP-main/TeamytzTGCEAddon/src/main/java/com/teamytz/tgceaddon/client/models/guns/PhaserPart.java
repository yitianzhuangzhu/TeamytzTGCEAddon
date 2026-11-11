package com.teamytz.tgceaddon.client.models.guns;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/**
 * 逐面 UV 的盒体部件（0.42.0）—— 给科技枪 {@code ModelMultipart} 用的"方块"。
 *
 * <p>为什么不用原版 {@code ModelRenderer}/{@code ModelBox}：原版按"贴图偏移 + 自动 UV"算，
 * 而 Blockbench 的**逐面 UV**（box_uv=false）导出的是每个面各自的 UV 矩形，
 * 用原版方式会贴错图。这里直接按面画四边形。</p>
 *
 * <p>变换顺序与原版 {@code ModelRenderer.render} 一致：平移旋转点 → 绕 Z → 绕 Y → 绕 X，
 * 所以 Blockbench 里看到的旋转结果能 1:1 复现。</p>
 */
public class PhaserPart {

    /** 每个面 4 个顶点，每个顶点 3 个分量（6 面 × 4 顶点 × 3） */
    private final float[][] vertices = new float[6][12];
    /** 每个面 4 组 UV（6 面 × 4 顶点 × 2） */
    private final float[][] uvs = new float[6][8];

    private final float pivotX;
    private final float pivotY;
    private final float pivotZ;
    private final float rotX;
    private final float rotY;
    private final float rotZ;

    public boolean showModel = true;
    /** 本面是否跳过：零厚度的"平面"元素会有一对面完全共面，都画会 z-fighting 闪（0.43.1） */
    private final boolean[] skipFace = new boolean[6];
    /** 是否为"零厚度"平面元素：这类元素极易与相邻面共面打架，绘制时加 polygon offset（0.44.1） */
    private boolean flat;

    /**
     * @param ox,oy,oz 旋转原点（模型坐标）
     * @param rx,ry,rz 旋转角度（弧度）
     * @param faces    每面：{u1,v1,u2,v2}（贴图 16 格归一，取值 0..16）
     */
    public PhaserPart(float ox, float oy, float oz, float rx, float ry, float rz,
                      float x0, float y0, float z0, float x1, float y1, float z1,
                      float[][] faces) {
        this.pivotX = ox;
        this.pivotY = oy;
        this.pivotZ = oz;
        this.rotX = rx;
        this.rotY = ry;
        this.rotZ = rz;

        // 0=down 1=up 2=north 3=south 4=west 5=east（与原版 ModelBox 一致）
        setFace(0, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, faces[0]);
        setFace(1, x0, y1, z1, x0, y1, z0, x1, y1, z0, x1, y1, z1, faces[1]);
        setFace(2, x0, y1, z0, x0, y0, z0, x1, y0, z0, x1, y1, z0, faces[2]);
        setFace(3, x1, y1, z1, x1, y0, z1, x0, y0, z1, x0, y1, z1, faces[3]);
        setFace(4, x0, y1, z1, x0, y0, z1, x0, y0, z0, x0, y1, z0, faces[4]);
        setFace(5, x1, y1, z0, x1, y0, z0, x1, y0, z1, x1, y1, z1, faces[5]);

        // 零厚度（平面）元素：一对正反面完全重合，只保留一个，否则会闪烁/像叠了两层。
        // 另外沿保留面的法线**外移一点点**（0.02 模型格），让它离开背景平面 —— 
        // 三个档位指示灯在模型里是"完全重合的同一个盒子"，只外移才不会和机身面打架。
        if (Math.abs(z1 - z0) < 1.0E-4F) {
            this.skipFace[2] = true;    // 去掉 north，只画 south
            this.flat = true;
        }
        if (Math.abs(y1 - y0) < 1.0E-4F) {
            this.skipFace[1] = true;    // 去掉 up，只画 down
            this.flat = true;
        }
        if (Math.abs(x1 - x0) < 1.0E-4F) {
            this.skipFace[4] = true;    // 去掉 west，只画 east
            this.flat = true;
        }
        if (this.flat) {
            pushOutAlongNormal(0.02F);
        }
    }

    /** 把保留的那一面沿自身法线外移，避免与背景共面（0.44.2） */
    private void pushOutAlongNormal(float amount) {
        for (int f = 0; f < 6; f++) {
            if (this.skipFace[f]) {
                continue;
            }
            float[] v = this.vertices[f];
            float[] n = NORMALS[f];
            for (int i = 0; i < 12; i += 3) {
                v[i] += n[0] * amount;
                v[i + 1] += n[1] * amount;
                v[i + 2] += n[2] * amount;
            }
        }
    }

    /**
     * 便捷构造（给代码生成器用）：UV 用**扁平数组**传入，长度 24 = 6 面 × [u1,v1,u2,v2]。
     * 面顺序固定为 down / up / north / south / west / east。
     */
    public PhaserPart(float ox, float oy, float oz, float rx, float ry, float rz,
                      float x0, float y0, float z0, float x1, float y1, float z1,
                      float[] flatUv) {
        this(ox, oy, oz, rx, ry, rz, x0, y0, z0, x1, y1, z1, toFaceArray(flatUv));
    }

    private static float[][] toFaceArray(float[] flat) {
        float[][] faces = new float[6][4];
        for (int f = 0; f < 6; f++) {
            int base = f * 4;
            faces[f][0] = flat[base];
            faces[f][1] = flat[base + 1];
            faces[f][2] = flat[base + 2];
            faces[f][3] = flat[base + 3];
        }
        return faces;
    }
    private void setFace(int face, float ax, float ay, float az, float bx, float by, float bz,
                         float cx, float cy, float cz, float dx, float dy, float dz, float[] uv) {
        // 0.45.0 关键：**UV 零面积的面直接跳过**。
        // Blockbench 会把「不使用贴图 / 关闭」的面上导出成 uv=[0,0,0,0] / [0,0,0,0.75] 这种零面积 UV，
        // 画出来等于整个面都采样同一个像素 —— 于是出现"建模里根本没有的颜色"，
        // 再和相邻面共面打架就变成闪动色块。原版把这些面当退化面处理，这里直接不画。
        float uvArea = Math.abs((uv[2] - uv[0]) * (uv[3] - uv[1]));
        if (uvArea < 1.0E-9F) {
            this.skipFace[face] = true;
            return;
        }
        float[] v = this.vertices[face];
        v[0] = ax; v[1] = ay; v[2] = az;
        v[3] = bx; v[4] = by; v[5] = bz;
        v[6] = cx; v[7] = cy; v[8] = cz;
        v[9] = dx; v[10] = dy; v[11] = dz;

        float[] t = this.uvs[face];
        // 0.47.0：传入的 uv 已经是**归一化(0..1)** —— 生成器直接按 Blockbench 像素 / resolution 算好，
        // 所以这里不再做 /16，避免又一层换算导致错位。
        t[0] = uv[0]; t[1] = uv[1];
        t[2] = uv[0]; t[3] = uv[3];
        t[4] = uv[2]; t[5] = uv[3];
        t[6] = uv[2]; t[7] = uv[1];

        // 绕序校正（0.43.2）：开启背面剔除后，四边形必须**从外面看是逆时针**，
        // 否则该面会被当成背面剔掉（或与相邻方块的内侧面共面闪烁）。
        // 用叉积算出当前绕序的法线，与期望的外法线比较，方向相反就反转顶点顺序（UV 同时对应重排）。
        float[] expected = NORMALS[face];
        float[] d1 = {v[3] - v[0], v[4] - v[1], v[5] - v[2]};
        float[] d2 = {v[6] - v[0], v[7] - v[1], v[8] - v[2]};
        float nx = d1[1] * d2[2] - d1[2] * d2[1];
        float ny = d1[2] * d2[0] - d1[0] * d2[2];
        float nz = d1[0] * d2[1] - d1[1] * d2[0];
        if (nx * expected[0] + ny * expected[1] + nz * expected[2] < 0.0F) {
            // 反转顶点顺序 p0,p1,p2,p3 -> p3,p2,p1,p0
            float[] nv = {v[9], v[10], v[11], v[6], v[7], v[8], v[3], v[4], v[5], v[0], v[1], v[2]};
            System.arraycopy(nv, 0, v, 0, 12);
            float[] nt = {t[6], t[7], t[4], t[5], t[2], t[3], t[0], t[1]};
            System.arraycopy(nt, 0, t, 0, 8);
        }
    }

    /** 与原版 ModelRenderer.render 相同的变换，然后画 6 个面 */
    public void render(ModelBase model, float scale) {
        if (!this.showModel) {
            return;
        }
        GlStateManager.pushMatrix();
        // 顶点是**绝对模型坐标**，所以绕旋转点转 = T(pivot) · R · T(-pivot)
        // （0.42.1 之前只做了 T(pivot) 就用绝对坐标画，等于把旋转点加了两遍，模型整个炸开）
        GlStateManager.translate(this.pivotX * scale, this.pivotY * scale, this.pivotZ * scale);
        if (this.rotZ != 0.0F) {
            GlStateManager.rotate(this.rotZ * 57.295776F, 0.0F, 0.0F, 1.0F);
        }
        if (this.rotY != 0.0F) {
            GlStateManager.rotate(this.rotY * 57.295776F, 0.0F, 1.0F, 0.0F);
        }
        if (this.rotX != 0.0F) {
            GlStateManager.rotate(this.rotX * 57.295776F, 1.0F, 0.0F, 0.0F);
        }
        GlStateManager.translate(-this.pivotX * scale, -this.pivotY * scale, -this.pivotZ * scale);
        if (this.flat) {
            // 零厚度平面常与相邻方块的某个面**完全共面** → 深度打架：闪烁 + 串出别的方块颜色。
            // polygon offset 把平面在深度上往观察者方向偏一点，是这类问题在 OpenGL 里的标准解法。
            GlStateManager.enablePolygonOffset();
            GlStateManager.doPolygonOffset(-1.0F, -8.0F);
            drawQuads(scale);
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
        } else {
            drawQuads(scale);
        }
        GlStateManager.popMatrix();
    }

    /** 6 个面的法线：0=down 1=up 2=north 3=south 4=west 5=east（与原版 ModelBox 一致） */
    private static final float[][] NORMALS = {
            {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    /**
     * 相对旋转原点画盒子。
     *
     * <p><b>必须带法线</b>（{@code OLDMODEL_POSITION_TEX_NORMAL}，和原版 {@code ModelBox} 一致）：
     * 只画 POSITION_TEX 的话，fixed-function 光照会沿用**上一次**的法线 ——
     * 既让枪本身发暗，又把这个错误法线泄漏到后续渲染（拿着这把枪时整个画面偏暗，0.42.6 修的就是这个）。</p>
     */
    private void drawQuads(float scale) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
        for (int f = 0; f < 6; f++) {
            if (this.skipFace[f]) {
                continue;
            }
            float[] v = this.vertices[f];
            float[] t = this.uvs[f];
            float nx = NORMALS[f][0], ny = NORMALS[f][1], nz = NORMALS[f][2];
            buf.pos(v[0] * scale, v[1] * scale, v[2] * scale).tex(t[0], t[1]).normal(nx, ny, nz).endVertex();
            buf.pos(v[3] * scale, v[4] * scale, v[5] * scale).tex(t[2], t[3]).normal(nx, ny, nz).endVertex();
            buf.pos(v[6] * scale, v[7] * scale, v[8] * scale).tex(t[4], t[5]).normal(nx, ny, nz).endVertex();
            buf.pos(v[9] * scale, v[10] * scale, v[11] * scale).tex(t[6], t[7]).normal(nx, ny, nz).endVertex();
        }
        tess.draw();
    }
}
