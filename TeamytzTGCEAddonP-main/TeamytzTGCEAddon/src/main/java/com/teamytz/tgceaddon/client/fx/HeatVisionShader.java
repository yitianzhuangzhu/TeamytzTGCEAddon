package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * 热成像全屏后处理着色器（1.00.0 重写）。
 *
 * <h3>设计思路：参考原版光照贴图（lightmap）</h3>
 * <p>原版里同一张贴图在不同光照下亮度不同 —— 方块的<b>颜色</b>被光强系数调制，
 * 但材质本身不变。热成像应该照这个思路做：<b>用温度对应的辐射强度去调制画面亮度</b>，
 * 而不是往上贴光斑或套盒子。</p>
 *
 * <h3>为什么不直接替换 lightmap</h3>
 * <p>MC 的 lightmap 是一张按 {@code (blockLight, skyLight)} 索引的 16×16 查找表，
 * 它是<b>全局</b>的、与像素世界位置无关 —— 无法表达"这个方块温度高、那个低"。
 * 所以必须在后处理里按<b>像素位置</b>计算。</p>
 *
 * <h3>实现：屏幕空间热辐射</h3>
 * <ol>
 *   <li>Java 端每帧收集附近热源（实体 / 方块），投影到屏幕坐标，打包成 uniform 数组</li>
 *   <li>片元着色器对每个像素，遍历热源数组：
 *       <pre>
 *   距离衰减 f = (1 - d/r)²
 *   辐射贡献 = 温度强度 × f
 *       </pre></li>
 *   <li>最终亮度 = 材质亮度 × 环境系数 + 辐射贡献 → 再转灰度</li>
 * </ol>
 *
 * <p>效果：岩浆/火把会<b>照亮周围的地面</b>（像原版点光源那样渐亮），
 * 热源自身最亮，远处迅速衰减 —— 这正是"参考原版亮度值"的观感，
 * 且完全不改任何贴图。</p>
 *
 * <h3>为什么用屏幕空间而不是深度重建世界坐标</h3>
 * <p>深度重建需要读深度纹理 + 逆投影矩阵，代码量大、且受 OptiFine 影响。
 * 屏幕空间方案按世界距离反算屏幕半径，视觉上足够准确，性能也好得多。</p>
 */
@SideOnly(Side.CLIENT)
public final class HeatVisionShader {

    /** 着色器里最多支持的热源数（与 uniform 数组长度一致） */
    public static final int MAX_HEAT_SOURCES = 24;

    private static final String VERTEX_SHADER =
            "#version 120\n"
            + "uniform vec2 uTexel;\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "    gl_TexCoord[0] = gl_MultiTexCoord0;\n"
            // 把 UV 传给片元（保留 0~1 范围）
            + "    vUv = gl_MultiTexCoord0.st;\n"
            + "}\n";

    /**
     * 片元着色器：灰度化 + 屏幕空间热辐射 + 泛光。
     */
    private static final String FRAGMENT_SHADER =
            "#version 120\n"
            + "uniform sampler2D uScreen;\n"
            + "uniform vec2 uTexel;\n"
            + "uniform float uGain;\n"          // 环境亮度系数
            + "uniform float uBloom;\n"         // 泛光强度
            + "uniform float uThreshold;\n"     // 泛光阈值
            + "uniform int uHeatCount;\n"       // 有效热源数量
            + "uniform vec4 uHeat[24];\n"       // (屏幕x, 屏幕y, 屏幕半径, 温度强度)
            + "varying vec2 vUv;\n"
            + "\n"
            + "float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }\n"
            + "\n"
            + "void main() {\n"
            + "    vec2 uv = vUv;\n"
            + "    vec3 base = texture2D(uScreen, uv).rgb;\n"
            // 环境亮度（贴图本身的明暗，充当"冷背景"）
            + "    float amb = luma(base) * uGain;\n"
            + "\n"
            + "    // ---- 屏幕空间热辐射：像点光源一样照亮周围 ----\n"
            + "    float heat = 0.0;\n"
            + "    for (int i = 0; i < 24; i++) {\n"
            + "        if (i >= uHeatCount) break;\n"
            + "        vec4 h = uHeat[i];\n"
            + "        vec2 d = uv - h.xy;\n"
            // uv 的 y 与屏幕 y 同向（后处理时已翻转，见 Java 注释）
            + "        d.x *= 1.0;\n"
            + "        float dist = length(d);\n"
            + "        if (dist < h.z) {\n"
            + "            float f = 1.0 - dist / h.z;\n"
            + "            heat += h.w * f * f;\n"   // 平方衰减，边缘自然消失
            + "        }\n"
            + "    }\n"
            + "\n"
            + "    // ---- 合成：环境 + 辐射 ----\n"
            + "    float outv = amb * 0.55 + heat;\n"
            + "\n"
            + "    // ---- 泛光：热辐射强的地方向外溢光 ----\n"
            + "    if (uBloom > 0.001) {\n"
            + "        float bloom = 0.0;\n"
            + "        for (int i = 0; i < 8; i++) {\n"
            + "            float a = float(i) * 0.7853982;\n"
            + "            vec2 off = vec2(cos(a), sin(a)) * uTexel * 3.0;\n"
            + "            float n = luma(texture2D(uScreen, uv + off).rgb) * uGain * 0.55;\n"
            + "            bloom += max(0.0, n - uThreshold);\n"
            + "        }\n"
            + "        outv += bloom / 8.0 * uBloom;\n"
            + "    }\n"
            + "\n"
            + "    // 软饱和：>1 压向 1，形成炽白而不硬切\n"
            + "    outv = outv / (1.0 + max(0.0, outv - 1.0));\n"
            + "    outv = clamp(outv, 0.0, 1.0);\n"
            + "\n"
            + "    vec3 outc = vec3(outv) * vec3(0.92, 0.97, 1.0);\n"
            + "    gl_FragColor = vec4(outc, 1.0);\n"
            + "}\n";

    // ==================== 可调参数 ====================

    /** 环境亮度系数（贴图明暗 → 冷背景）。0.85 = 压暗，让热辐射突出 */
    private static final float HEAT_GAIN = 0.85F;
    private static final float BLOOM_THRESHOLD = 0.45F;
    private static final float BLOOM_STRENGTH = 1.3F;

    private static int program = -1;
    private static int uScreenLoc = -1;
    private static int uTexelLoc = -1;
    private static int uGainLoc = -1;
    private static int uBloomLoc = -1;
    private static int uThresholdLoc = -1;
    private static int uHeatCountLoc = -1;
    private static int uHeatLoc = -1;

    private static int screenTex = -1;
    private static int texWidth = -1;
    private static int texHeight = -1;

    private static boolean available = false;
    private static boolean initialized = false;
    private static boolean failed = false;

    /** 上一帧估算亮度（闪烁抑制用） */
    private static float lastAvgLuma = 0.5F;

    /** 热源数据缓冲（复用，避免每帧分配） */
    private static final float[] HEAT_DATA = new float[MAX_HEAT_SOURCES * 4];
    /** uniform 数组上传缓冲（LWJGL2 只接受 FloatBuffer） */
    private static java.nio.FloatBuffer HEAT_BUFFER = null;

    private HeatVisionShader() {
    }

    /**
     * 执行全屏后处理。
     *
     * @param heatData 已打包的热源数组：每 4 个 float = (屏幕x, 屏幕y, 屏幕半径, 强度)，
     *                 坐标与半径都是 0~1 的 UV 空间；x、y 的原点为画面左上
     * @param heatCount 有效热源数（会被裁剪到 {@link #MAX_HEAT_SOURCES}）
     * @return true = 已替换画面；false = 不可用（调用方降级）
     */
    public static boolean renderPostProcess(int displayWidth, int displayHeight,
                                            float[] heatData, int heatCount) {
        if (failed) {
            return false;
        }
        if (!initialized) {
            init();
            if (!available) {
                return false;
            }
        }
        if (displayWidth <= 0 || displayHeight <= 0) {
            return false;
        }
        try {
            ensureTexture(displayWidth, displayHeight);

            // 1) 拷屏
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, screenTex);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, displayWidth, displayHeight);

            // 2) 上传热源数据
            int count = Math.min(heatCount, MAX_HEAT_SOURCES);
            if (heatData != null && count > 0) {
                System.arraycopy(heatData, 0, HEAT_DATA, 0, count * 4);
            }

            // 3) 绘制
            GL20.glUseProgram(program);
            GL20.glUniform1i(uScreenLoc, 0);
            GL20.glUniform2f(uTexelLoc, 1.0F / displayWidth, 1.0F / displayHeight);
            GL20.glUniform1f(uGainLoc, computeGain());
            GL20.glUniform1f(uBloomLoc,
                    com.teamytz.tgceaddon.config.ConfigHandler.thermalBloom ? BLOOM_STRENGTH : 0.0F);
            GL20.glUniform1f(uThresholdLoc, BLOOM_THRESHOLD);
            GL20.glUniform1i(uHeatCountLoc, count);
            if (count > 0) {
                // uniform 数组整体上传。LWJGL 2 的 glUniform4fv 只接受 FloatBuffer。
                if (HEAT_BUFFER == null) {
                    HEAT_BUFFER = org.lwjgl.BufferUtils.createFloatBuffer(MAX_HEAT_SOURCES * 4);
                }
                HEAT_BUFFER.clear();
                HEAT_BUFFER.put(HEAT_DATA, 0, count * 4);
                // 未用到的槽位填 0（半径 0 不会影响任何像素）
                for (int i = count * 4; i < MAX_HEAT_SOURCES * 4; i++) {
                    HEAT_BUFFER.put(0.0F);
                }
                HEAT_BUFFER.flip();
                GL20.glUniform4(uHeatLoc, HEAT_BUFFER);   // LWJGL2 的数组版本是 glUniform4，不是 glUniform4fv
            }

            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPushMatrix();
            GL11.glLoadIdentity();
            GL11.glOrtho(0.0D, displayWidth, displayHeight, 0.0D, -1.0D, 1.0D);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPushMatrix();
            GL11.glLoadIdentity();

            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            // ⚠️ V 轴翻转：glCopyTexSubImage2D 的纹理原点在左下角，
            // 而 glOrtho(0,w,h,0) 让顶点 y=0 在屏幕上方。
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0.0F, 1.0F);
            GL11.glVertex2f(0.0F, 0.0F);
            GL11.glTexCoord2f(0.0F, 0.0F);
            GL11.glVertex2f(0.0F, displayHeight);
            GL11.glTexCoord2f(1.0F, 0.0F);
            GL11.glVertex2f(displayWidth, displayHeight);
            GL11.glTexCoord2f(1.0F, 1.0F);
            GL11.glVertex2f(displayWidth, 0.0F);
            GL11.glEnd();

            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();

            GL20.glUseProgram(0);

            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            return true;
        } catch (Throwable t) {
            failed = true;
            available = false;
            TGCEAddon.getLogger().error("[热成像] 后处理着色器执行失败，已降级为压暗罩", t);
            try {
                GL20.glUseProgram(0);
            } catch (Throwable ignored) {
            }
            return false;
        }
    }

    /** 曝光补偿（闪烁抑制） */
    private static float computeGain() {
        if (!com.teamytz.tgceaddon.config.ConfigHandler.thermalFlickerSmooth) {
            lastAvgLuma = 0.5F;
            return HEAT_GAIN;
        }
        float target = 0.5F;
        lastAvgLuma += (target - lastAvgLuma) * 0.02F;
        float compensation = 1.0F - (lastAvgLuma - target) * 0.5F;
        compensation = Math.max(0.75F, Math.min(1.25F, compensation));
        return HEAT_GAIN * compensation;
    }

    private static void init() {
        initialized = true;
        try {
            int vs = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
            GL20.glShaderSource(vs, VERTEX_SHADER);
            GL20.glCompileShader(vs);
            if (GL20.glGetShaderi(vs, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
                throw new IllegalStateException("顶点着色器编译失败: "
                        + GL20.glGetShaderInfoLog(vs, 1024).trim());
            }

            int fs = GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER);
            GL20.glShaderSource(fs, FRAGMENT_SHADER);
            GL20.glCompileShader(fs);
            if (GL20.glGetShaderi(fs, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
                throw new IllegalStateException("片元着色器编译失败: "
                        + GL20.glGetShaderInfoLog(fs, 1024).trim());
            }

            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                throw new IllegalStateException("着色器链接失败: "
                        + GL20.glGetProgramInfoLog(prog, 1024).trim());
            }
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);

            program = prog;
            uScreenLoc = GL20.glGetUniformLocation(prog, "uScreen");
            uTexelLoc = GL20.glGetUniformLocation(prog, "uTexel");
            uGainLoc = GL20.glGetUniformLocation(prog, "uGain");
            uBloomLoc = GL20.glGetUniformLocation(prog, "uBloom");
            uThresholdLoc = GL20.glGetUniformLocation(prog, "uThreshold");
            uHeatCountLoc = GL20.glGetUniformLocation(prog, "uHeatCount");
            uHeatLoc = GL20.glGetUniformLocation(prog, "uHeat");
            available = true;
            TGCEAddon.getLogger().info(
                    "[热成像] 屏幕空间热辐射着色器编译成功（uHeat={}, uHeatCount={}）",
                    uHeatLoc, uHeatCountLoc);
        } catch (Throwable t) {
            failed = true;
            available = false;
            TGCEAddon.getLogger().error("[热成像] 着色器初始化失败，降级为压暗罩", t);
        }
    }

    private static void ensureTexture(int width, int height) {
        if (screenTex != -1 && texWidth == width && texHeight == height) {
            return;
        }
        if (screenTex != -1) {
            GL11.glDeleteTextures(screenTex);
        }
        screenTex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, screenTex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        texWidth = width;
        texHeight = height;
    }

    public static void cleanup() {
        if (screenTex != -1) {
            try {
                GL11.glDeleteTextures(screenTex);
            } catch (Throwable ignored) {
            }
            screenTex = -1;
            texWidth = -1;
            texHeight = -1;
        }
    }
}
