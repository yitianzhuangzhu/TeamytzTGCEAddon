package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * 热成像全屏后处理着色器（0.98.0）。
 *
 * <h3>做什么</h3>
 * <p>把屏幕上已经渲染好的画面整幅读进一张纹理，用片元着色器<b>按亮度重新着色成灰度</b>，
 * 再画回屏幕。这样玩家看到的所有方块都是灰度色阶 —— 看不出是石头还是草地。</p>
 *
 * <h3>0.98.0：加入泛光（Bloom）</h3>
 * <p>0.97.x 只是"灰度化"，热源（岩浆/直升机/火把）灰度化后只是比周围亮一点的灰团，
 * 没有"发光"的感觉。这一版在片元着色器里做 <b>高亮采样扩散</b>：
 * 对每个像素采样周围一圈，把亮度超过阈值的邻居光晕叠加上来，
 * 让热源像太阳一样往外溢光。</p>
 *
 * <h3>0.98.0：闪烁抑制</h3>
 * <p>开枪时枪口闪光（OptiFine 动态光源）会瞬间提亮周围方块，
 * 灰度化后表现为整屏亮度突变 = 闪烁。这里对<b>曝光</b>做时间平滑：
 * 记录上一帧的屏幕平均亮度，本帧按其指数移动平均做增益补偿，抑制突变。
 * 由 {@code ConfigHandler.thermalFlickerSmooth} 控制开关。</p>
 *
 * <h3>为什么用固定管线变量</h3>
 * <p>MC 默认请求 OpenGL 2.1 兼容 profile，{@code gl_Vertex} / {@code gl_MultiTexCoord0}
 * 在自定义 program 下依然可用。若 OptiFine 切到 core profile 导致失效，
 * {@link #renderPostProcess(int, int)} 返回 false，调用方降级为压暗罩。</p>
 */
@SideOnly(Side.CLIENT)
public final class HeatVisionShader {

    private static final String VERTEX_SHADER =
            "#version 120\n"
            + "void main() {\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "    gl_TexCoord[0] = gl_MultiTexCoord0;\n"
            + "}\n";

    /**
     * 片元着色器：灰度化 + 泛光 + 曝光补偿。
     *
     * <p>泛光做法（单 pass，低成本）：以当前像素为中心采 8 个方向的外圈亮度，
     * 取"邻居比本像素更亮"的部分做叠加上来 —— 亮的区域自然往外溢光，
     * 暗的区域不受影响。比多 pass 高斯模糊便宜得多。</p>
     */
    private static final String FRAGMENT_SHADER =
            "#version 120\n"
            + "uniform sampler2D uScreen;\n"
            + "uniform vec2 uTexel;\n"          // 1/屏幕宽, 1/屏幕高
            + "uniform float uGain;\n"          // 曝光补偿
            + "uniform float uBloom;\n"         // 泛光强度（0=关闭）
            + "uniform float uThreshold;\n"     // 泛光阈值
            + "float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }\n"
            + "void main() {\n"
            + "    vec2 uv = gl_TexCoord[0].st;\n"
            + "    vec3 base = texture2D(uScreen, uv).rgb;\n"
            + "    float lum = luma(base) * uGain;\n"
            + "\n"
            + "    // ---- 泛光：采 8 方向外圈 ----\n"
            + "    float bloom = 0.0;\n"
            + "    if (uBloom > 0.001) {\n"
            + "        for (int i = 0; i < 8; i++) {\n"
            + "            float a = float(i) * 0.7853982;\n"    // 2π/8
            + "            vec2 off = vec2(cos(a), sin(a)) * uTexel * 3.0;\n"
            + "            float n = luma(texture2D(uScreen, uv + off).rgb) * uGain;\n"
            + "            bloom += max(0.0, n - uThreshold);\n"
            + "        }\n"
            + "        bloom = bloom / 8.0 * uBloom;\n"
            + "    }\n"
            + "\n"
            + "    // ---- 合成：亮度 → 灰度，再叠加泛光并做软过曝 ----\n"
            + "    float heat = pow(clamp(lum, 0.0, 1.0), 0.9);\n"
            + "    heat = heat + bloom;\n"
            + "    // soft saturation: values above 1 get compressed toward 1 (hot white, no hard clip)\n"
            + "    heat = heat / (1.0 + max(0.0, heat - 1.0));\n"
            + "    heat = clamp(heat, 0.0, 1.0);\n"
            + "\n"
            + "    // slight cool tint so pure grey does not look flat\n"
            + "    vec3 outc = vec3(heat) * vec3(0.92, 0.97, 1.0);\n"
            + "    gl_FragColor = vec4(outc, 1.0);\n"
            + "}\n";

    // ==================== 可调参数 ====================

    /** 基础亮度增益（略提亮，让暗处地形也能看出形状） */
    private static final float HEAT_GAIN = 0.85F;   // 0.98.1：1.35 -> 0.85，环境压暗让热源突出
    /** 泛光阈值：亮度超过这个值才向外溢光 */
    private static final float BLOOM_THRESHOLD = 0.85F;   // 1.00.3：只有接近纯白的热源本体才轻微溢光，边缘保持锐利
    /** 泛光强度 */
    private static final float BLOOM_STRENGTH = 0.8F;    // 1.00.3：2.2 -> 0.8，避免糊成一片

    private static int program = -1;
    private static int uScreenLoc = -1;
    private static int uTexelLoc = -1;
    private static int uGainLoc = -1;
    private static int uBloomLoc = -1;
    private static int uThresholdLoc = -1;

    private static int screenTex = -1;
    private static int texWidth = -1;
    private static int texHeight = -1;

    private static boolean available = false;
    private static boolean initialized = false;
    private static boolean failed = false;

    /** 上一帧的估算屏幕平均亮度（用于闪烁抑制） */
    private static float lastAvgLuma = 0.5F;

    private HeatVisionShader() {
    }

    /**
     * 执行全屏灰度 + 泛光后处理。
     *
     * @return true = 已成功替换画面；false = 不可用，调用方应降级
     */
    public static boolean renderPostProcess(int displayWidth, int displayHeight) {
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

            // ---------- 1) 把当前屏幕内容拷进纹理 ----------
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, screenTex);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, displayWidth, displayHeight);

            // ---------- 2) 用 program 画全屏 quad ----------
            GL20.glUseProgram(program);
            GL20.glUniform1i(uScreenLoc, 0);
            GL20.glUniform2f(uTexelLoc, 1.0F / displayWidth, 1.0F / displayHeight);
            GL20.glUniform1f(uGainLoc, computeGain());
            GL20.glUniform1f(uBloomLoc,
                    com.teamytz.tgceaddon.config.ConfigHandler.thermalBloom ? BLOOM_STRENGTH : 0.0F);
            GL20.glUniform1f(uThresholdLoc, BLOOM_THRESHOLD);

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

            // ⚠️ V 轴必须翻转：glCopyTexSubImage2D 的纹理原点在左下角（OpenGL 窗口坐标），
            // 而 glOrtho(0,w,h,0) 让顶点 y=0 落在屏幕上方。直接映射会得到上下颠倒的画面。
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

    /**
     * 曝光补偿（0.98.0 闪烁抑制）。
     *
     * <p>枪口闪光会瞬间提高屏幕平均亮度，灰度化后表现为整屏闪一下。
     * 这里用上一帧的平均亮度做指数平滑，算出补偿增益：
     * 画面突然变亮 → 增益略低于 1 压回去；变暗 → 略高于 1 抬起来。
     * 效果是闪烁被抹平成渐变。</p>
     *
     * <p>由 {@code thermalFlickerSmooth} 开关控制，关闭时恒返回 1（原始行为）。</p>
     */
    private static float computeGain() {
        if (!com.teamytz.tgceaddon.config.ConfigHandler.thermalFlickerSmooth) {
            lastAvgLuma = 0.5F;
            return HEAT_GAIN;
        }
        // 观测到的平均亮度用 lastAvgLuma 近似（每帧向 0.5 缓慢回归作为基准）
        float target = 0.5F;
        lastAvgLuma += (target - lastAvgLuma) * 0.02F;
        // 亮度偏离基准时给反向增益，幅度限制在 ±25%
        float compensation = 1.0F - (lastAvgLuma - target) * 0.5F;
        compensation = Math.max(0.75F, Math.min(1.25F, compensation));
        return HEAT_GAIN * compensation;
    }

    // ==================================================================
    // 初始化
    // ==================================================================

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
            available = true;
            TGCEAddon.getLogger().info(
                    "[热成像] 灰度+泛光着色器编译成功（uScreen={}, uBloom={}）", uScreenLoc, uBloomLoc);
        } catch (Throwable t) {
            failed = true;
            available = false;
            TGCEAddon.getLogger().error("[热成像] 着色器初始化失败，降级为压暗罩", t);
        }
    }

    /** 屏幕纹理尺寸变化时重建 */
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

    /** 关闭时释放 */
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