package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * 热成像全屏后处理着色器（1.00.1）。
 *
 * <h3>设计思路：参考原版光照贴图（lightmap）</h3>
 * <p>原版里同一张贴图在不同光照下亮度不同 —— 方块的<b>颜色</b>被光强系数调制，
 * 但材质本身不变。热成像按这个思路做：<b>用温度对应的辐射强度去调制画面亮度</b>，
 * 不往上贴任何东西。</p>
 *
 * <h3>为什么不直接替换 lightmap</h3>
 * <p>MC 的 lightmap 是一张按 {@code (blockLight, skyLight)} 索引的 16×16 查找表，
 * 它是<b>全局</b>的、与像素世界位置无关 —— 无法表达"这个方块温度高、那个低"。</p>
 *
 * <h3>实现：屏幕空间热辐射</h3>
 * <ol>
 *   <li>Java 端每帧收集附近热源（实体 / 方块），投影到屏幕坐标，打包成 uniform 数组</li>
 *   <li>片元着色器对每个像素遍历热源数组，按屏幕距离平方衰减累加辐射</li>
 *   <li>最终亮度 = 贴图亮度 × 环境系数 + 辐射贡献 → 再转灰度</li>
 * </ol>
 *
 * <p><b>⚠️ GLSL 源码里绝对不能出现非 ASCII 字符（包括中文注释和中文引号）。</b>
 * 1.00.0 就是因为片元着色器里写了中文注释，GLSL 编译器报
 * {@code syntax error, unexpected $end at token "<EOF>"}，
 * 整个后处理静默降级成压暗罩 —— 表现就是"退回旧版、没有灰度"。
 * 所有 GLSL 注释必须是纯英文。</p>
 */
@SideOnly(Side.CLIENT)
public final class HeatVisionShader {

    /** 着色器里最多支持的热源数（与 uniform 数组长度一致） */
    public static final int MAX_HEAT_SOURCES = 24;

    private static final String VERTEX_SHADER =
            "#version 120\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "    gl_TexCoord[0] = gl_MultiTexCoord0;\n"
            + "    vUv = gl_MultiTexCoord0.st;\n"
            + "}\n";

    /**
     * Fragment shader: grayscale + screen-space thermal radiation + bloom.
     *
     * <p>ASCII ONLY. Any non-ASCII byte here breaks compilation.</p>
     */
    private static final String FRAGMENT_SHADER =
            "#version 120\n"
            + "uniform sampler2D uScreen;\n"
            + "uniform vec2 uTexel;\n"
            + "uniform float uGain;\n"
            + "uniform float uBloom;\n"
            + "uniform float uThreshold;\n"
            + "uniform int uHeatCount;\n"
            + "uniform vec4 uHeat[24];\n"
            + "varying vec2 vUv;\n"
            + "float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }\n"
            + "void main() {\n"
            + "    vec2 uv = vUv;\n"
            + "    vec3 base = texture2D(uScreen, uv).rgb;\n"
            + "    float amb = luma(base) * uGain;\n"
            + "    float heat = 0.0;\n"
            + "    for (int i = 0; i < 24; i++) {\n"
            + "        if (i >= uHeatCount) { break; }\n"
            + "        vec4 h = uHeat[i];\n"
            + "        vec2 d = uv - h.xy;\n"
            + "        float dist = length(d);\n"
            + "        if (dist < h.z) {\n"
            + "            float f = 1.0 - dist / h.z;\n"
            + "            heat += h.w * f * f;\n"
            + "        }\n"
            + "    }\n"
            + "    float outv = amb * 0.55 + heat;\n"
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
            + "    outv = outv / (1.0 + max(0.0, outv - 1.0));\n"
            + "    outv = clamp(outv, 0.0, 1.0);\n"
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
     * @param heatData  每 4 个 float = (屏幕u, 屏幕v, 屏幕半径, 强度)，UV 空间
     * @param heatCount 有效热源数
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

            // 1) copy screen into texture
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, screenTex);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, displayWidth, displayHeight);

            // 2) upload heat source data
            int count = Math.min(heatCount, MAX_HEAT_SOURCES);
            if (heatData != null && count > 0) {
                System.arraycopy(heatData, 0, HEAT_DATA, 0, count * 4);
            }

            // 3) draw
            GL20.glUseProgram(program);
            GL20.glUniform1i(uScreenLoc, 0);
            GL20.glUniform2f(uTexelLoc, 1.0F / displayWidth, 1.0F / displayHeight);
            GL20.glUniform1f(uGainLoc, computeGain());
            GL20.glUniform1f(uBloomLoc,
                    com.teamytz.tgceaddon.config.ConfigHandler.thermalBloom ? BLOOM_STRENGTH : 0.0F);
            GL20.glUniform1f(uThresholdLoc, BLOOM_THRESHOLD);
            GL20.glUniform1i(uHeatCountLoc, count);
            if (count > 0) {
                if (HEAT_BUFFER == null) {
                    HEAT_BUFFER = org.lwjgl.BufferUtils.createFloatBuffer(MAX_HEAT_SOURCES * 4);
                }
                HEAT_BUFFER.clear();
                HEAT_BUFFER.put(HEAT_DATA, 0, count * 4);
                for (int i = count * 4; i < MAX_HEAT_SOURCES * 4; i++) {
                    HEAT_BUFFER.put(0.0F);
                }
                HEAT_BUFFER.flip();
                // LWJGL2: array version is glUniform4, not glUniform4fv
                GL20.glUniform4(uHeatLoc, HEAT_BUFFER);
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

            // V must be flipped: glCopyTexSubImage2D origin is bottom-left,
            // while glOrtho(0,w,h,0) puts vertex y=0 at screen top.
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
                throw new IllegalStateException("vertex shader failed: "
                        + GL20.glGetShaderInfoLog(vs, 2048).trim());
            }

            int fs = GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER);
            GL20.glShaderSource(fs, FRAGMENT_SHADER);
            GL20.glCompileShader(fs);
            if (GL20.glGetShaderi(fs, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
                throw new IllegalStateException("fragment shader failed: "
                        + GL20.glGetShaderInfoLog(fs, 2048).trim());
            }

            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                throw new IllegalStateException("shader link failed: "
                        + GL20.glGetProgramInfoLog(prog, 2048).trim());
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
