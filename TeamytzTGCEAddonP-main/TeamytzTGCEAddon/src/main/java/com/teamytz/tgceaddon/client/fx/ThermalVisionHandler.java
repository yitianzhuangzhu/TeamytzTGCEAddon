package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalClientState;
import com.teamytz.tgceaddon.client.ThermalRenderScope;
import com.teamytz.tgceaddon.util.TemperatureSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * 热成像视角渲染（0.96.0 Phase 1）。
 *
 * <h3>为什么不用后处理</h3>
 * <p>MC 画面里一个像素的颜色由材质决定、与温度无关，所以"把画面转灰度调色"只能得到假热成像。
 * 本实现按 {@code 05-热成像方案.md} 的 B 路线：用 {@link TemperatureSystem} 的真实温度数据
 * <b>重新画一遍热源</b>，背景压暗成冷色。</p>
 *
 * <h3>三层</h3>
 * <ol>
 *   <li><b>压暗罩</b>：{@code RenderGameOverlayEvent.Pre(ALL)} 画全屏深蓝半透明 quad，
 *       留 18% 透明让玩家还能看出地形轮廓。画在 HUD 之前 → 不会盖住 HUD。</li>
 *   <li><b>热源光斑</b>：{@code RenderWorldLastEvent} 里遍历附近生物，按
 *       {@code toBrightness(温差)} 画 ADDITIVE 的朝相机 quad（billboard）。
 *       <b>开深度测试</b> → 被墙挡住的热源不显示（不做透视）。</li>
 *   <li><b>HUD 读数</b>：见 {@code ThermalHudElement}。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class ThermalVisionHandler {

    /** 压暗罩颜色（深蓝黑）与不透明度：留 18% 透明让地形轮廓仍可见 */
    private static final float OVERLAY_R = 0.02F;
    private static final float OVERLAY_G = 0.05F;
    private static final float OVERLAY_B = 0.10F;
    private static final float OVERLAY_A = 0.82F;

    // 1.00.3：不再使用 billboard 光斑（近处透视放大会互相重叠糊成一片），
    // 改为画纯白不透明实体盒，见 drawSolidBox()。glow.png 保留不用，以后若需要光晕可恢复。

    /** 实体探测半径（格）。0.98.1：32 -> 64 —— 直升机常在远处出现，32 格内看不到它的光斑 */
    private static final double MAX_RANGE = 64.0D;


    private ThermalVisionHandler() {
    }

    // ==================================================================
    // 每帧状态维护
    // ==================================================================

    /** 诊断日志节流计数 */
    private static int diagTick = 0;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            // 同步界面状态到 volatile（离开主线程也能读到）
            ThermalRenderScope.updateScreenState(net.minecraft.client.Minecraft.getMinecraft().currentScreen != null);
            if (++diagTick >= 20) {
                diagTick = 0;
                ThermalRenderScope.logDiagnostics();
            }
            ThermalClientState.tick();
        }
    }

    // ==================================================================
    // 第 1 层：压暗罩
    // ==================================================================

    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        if (!ThermalClientState.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.gameSettings.hideGUI) {
            return;
        }

        // 0.97.0：**优先走全屏灰度后处理着色器** —— 把整个画面按亮度重绘成灰度色阶，
        // 玩家看不出材质颜色（石头/草/水都只是不同明暗的灰），这才是真正的热成像视觉。
        // 着色器不可用时（OptiFine core profile / 编译失败）自动降级为下面的压暗罩。
        // 0.98.0：thermalShader 配置开关（关闭则直接走压暗罩旧实现）
        if (com.teamytz.tgceaddon.config.ConfigHandler.thermalShader) {
            int dw = mc.displayWidth;
            int dh = mc.displayHeight;
            if (HeatVisionShader.renderPostProcess(dw, dh)) {
                return;
            }
        }

        // ===== 降级路径：冷色压暗罩 =====
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableAlpha();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buf = tessellator.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        int w = event.getResolution().getScaledWidth();
        int h = event.getResolution().getScaledHeight();
        buf.pos(0, h, 0).color(OVERLAY_R, OVERLAY_G, OVERLAY_B, OVERLAY_A).endVertex();
        buf.pos(w, h, 0).color(OVERLAY_R, OVERLAY_G, OVERLAY_B, OVERLAY_A).endVertex();
        buf.pos(w, 0, 0).color(OVERLAY_R, OVERLAY_G, OVERLAY_B, OVERLAY_A).endVertex();
        buf.pos(0, 0, 0).color(OVERLAY_R, OVERLAY_G, OVERLAY_B, OVERLAY_A).endVertex();
        tessellator.draw();

        // 恢复
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
    }

    // ==================================================================
    // 热量传递作用域（GUI 期间不接管光照）
    // ==================================================================

    /**
     * GUI 渲染开始 → 关闭温度接管作用域。
     *
     * <p>物品栏、手持物品、GUI 预览都会调用 {@code getCombinedLight} /
     * {@code getBrightnessForRender}，若作用域不关掉，界面上的一切也会按温度变亮。</p>
     */
    @SubscribeEvent
    public static void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.ALL) {
            ThermalRenderScope.beginGuiPhase();
        }
    }

    /**
     * GUI 渲染结束 → 打开温度接管作用域，让下一次世界渲染生效。
     *
     * <p>时序：Pre(ALL 关) → 画 GUI → Post(ALL 开) → 下一帧 renderWorld。
     * Forge 1.12.2 没有「世界渲染开始」事件，所以用 GUI 结束点作为帧间切换点。</p>
     */
    @SubscribeEvent
    public static void onOverlayPost(RenderGameOverlayEvent.Post event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.ALL) {
            ThermalRenderScope.endGuiPhase();
        }
    }

    // ==================================================================
    // 第 2 层：热源光斑
    // ==================================================================

    @SubscribeEvent
    public static void onRenderWorld(RenderWorldLastEvent event) {
        // 1.02.0：世界层不再绘制任何几何。
        // 热源亮度改由 MixinWorld/MixinEntity 接管 lightmap 实现（见 docs/11）。
        // 这里保留空实现只是为了将来可能需要 3D 标记。
    }

    /**
     * 供 HUD 用：取准星指向的实体（32 格射线）。
     *
     * @return 命中的生物，没有则 null
     */
    public static EntityLivingBase pickTarget() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            return null;
        }
        net.minecraft.util.math.Vec3d eye = mc.player.getPositionEyes(1.0F);
        net.minecraft.util.math.Vec3d look = mc.player.getLook(1.0F);
        net.minecraft.util.math.Vec3d end = eye.add(look.scale(MAX_RANGE));

        EntityLivingBase best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : mc.world.getLoadedEntityList()) {
            if (!(e instanceof EntityLivingBase) || e == mc.player || e.isDead) {
                continue;
            }
            // ⚠️ getEntityBoundingBox() 已经是世界坐标，**不要再做任何 offset**。
            // 0.98.0 把它 offset(-posX,-posY,-posZ) 移到了原点，射线永远打不中 ——
            // 这就是"准星无目标"的根因。
            net.minecraft.util.math.AxisAlignedBB box = e.getEntityBoundingBox().grow(0.25D);
            net.minecraft.util.math.RayTraceResult hit = box.calculateIntercept(eye, end);
            if (hit != null) {
                double d = eye.distanceTo(hit.hitVec);
                if (d < bestDist) {
                    bestDist = d;
                    best = (EntityLivingBase) e;
                }
            }
        }
        return best;
    }

    /** 该实体是否应该被热成像看到（供 HUD 判断） */
    public static boolean isPlayerEntity(Entity e) {
        return e instanceof EntityPlayer;
    }
}