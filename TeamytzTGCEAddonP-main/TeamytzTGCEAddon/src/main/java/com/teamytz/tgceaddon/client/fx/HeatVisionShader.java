package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * 热成像全屏后处理着色器（0.97.0）。
 *
 * <h3>做什么</h3>
 * <p>把屏幕上已经渲染好的画面整幅读进一张纹理，用片元着色器<b>按亮度重新着色成灰度</b>，
 * 再画回屏幕。这样玩家看到的所有方块都是灰度色阶 —— 看不出是石头还是草地，
 * 这才是真正的热成像视觉，而不是"压暗 + 光斑"那种滤镜。</p>
 *
 * <h3>为什么不用 Forge 的 ShaderGroup</h3>
 * <p>MC 1.12.2 的 {@code ShaderGroup} 只能从 minecraft 资源路径加载 json+fsh，
 * addon 无法注入自己的后处理链。所以这里自己管 GLSL program。</p>
 *
 * <h3>为什么用固定管线变量</h3>
 * <p>MC 默认请求 <b>OpenGL 2.1 兼容 profile</b>，{@code gl_Vertex} / {@code gl_MultiTexCoord0}
 * 这类内置变量在自定义 program 下依然可用，可以省掉手写 VBO + attribute 绑定。
 * 若玩家用 OptiFine 切到 core profile 导致失效，{@link #renderPostProcess(int, int)}
 * 会返回 false，调用方降级到压暗罩实现。</p>
 *
 * <h3>性能</h3>
 * <p>一次全屏 {@code glCopyTexSubImage2D}（1080p 约 1~2ms）+ 一个全屏 quad。
 * 只在热成像开启时执行。</p>
 */
@SideOnly(Side.CLIENT)
public final class HeatVisionShader {

    private static final String VERTEX_SHADER =
            "#version 120\n"
            + "void main() {\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "    gl_TexCoord[0] = gl_MultiTexCoord0;\n"
            + "}\n";

    private static final String FRAGMENT_SHADER =
            "#version 120\n"
            + "uniform sampler2D uScreen;\n"
            + "uniform float uHeatGain;\n"
            + "void main() {\n"
            + "    vec3 c = texture2D(uScreen, gl_TexCoord[0].st).rgb;\n"
            + "    // Rec.601 感知亮度\n"
            + "    float lum = dot(c, vec3(0.299, 0.587, 0.114));\n"
            + "    // 暗部提亮（gamma 0.75），让地形层次更像热成像而不是黑白照片\n"
            + "    float heat = pow(clamp(lum * uHeatGain, 0.0, 1.0), 0.75);\n"
            + "    // 极轻的冷色偏移，避免纯灰显得死板\n"
            + "    vec3 outc = vec3(heat) * vec3(0.92, 0.97, 1.0);\n"
            + "    gl_FragColor = vec4(outc, 1.0);\n"
            + "}\n";

    /** 亮度增益（略提亮，让暗处地形也能看出形状） */
    private static final float HEAT_GAIN = 1.35F;

    private static int program = -1;
    private static int uScreenLoc = -1;
    private static int uHeatGainLoc = -1;

    /** 屏幕拷贝纹理 */
    private static int screenTex = -1;
    private static int texWidth = -1;
    private static int texHeight = -1;

    /** 着色器是否可用（编译/链接失败后置 false，不再重试） */
    private static boolean available = false;
    private static boolean initialized = false;
    private static boolean failed = false;

    private HeatVisionShader() {
    }

    /**
     * 执行全屏灰度后处理。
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
            GL20.glUniform1f(uHeatGainLoc, HEAT_GAIN);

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

            // 固定管线 immediate mode：顶点喂给 gl_Vertex / gl_MultiTexCoord0
            //
            // ⚠️ V 轴必须翻转：glCopyTexSubImage2D 拷来的纹理原点在**左下角**
            // （OpenGL 窗口坐标原点），而 glOrtho(0,w,h,0) 让顶点 y=0 落在**屏幕上方**。
            // 直接把屏幕左上角映射到纹理 v=0 会得到上下颠倒的画面（0.97.0 的 bug）。
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0.0F, 1.0F);
            GL11.glVertex2f(0.0F, 0.0F);            // 屏幕左上 ← 纹理顶部
            GL11.glTexCoord2f(0.0F, 0.0F);
            GL11.glVertex2f(0.0F, displayHeight);   // 屏幕左下 ← 纹理底部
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
            uHeatGainLoc = GL20.glGetUniformLocation(prog, "uHeatGain");
            available = true;
            TGCEAddon.getLogger().info("[热成像] 灰度后处理着色器编译成功（uScreen={}, uHeatGain={}）",
                    uScreenLoc, uHeatGainLoc);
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
