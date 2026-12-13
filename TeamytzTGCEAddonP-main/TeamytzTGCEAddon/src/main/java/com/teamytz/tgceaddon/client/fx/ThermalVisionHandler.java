package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.ThermalClientState;
import com.teamytz.tgceaddon.util.TemperatureSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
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

    /** 热源光斑基础尺寸（格）与随亮度放大的上限 */
    /** 径向渐变光斑贴图（0.98.2 新增，由 tools 脚本生成的纯白→透明圆斑） */
    private static final net.minecraft.util.ResourceLocation GLOW_TEX =
            new net.minecraft.util.ResourceLocation(TGCEAddon.MODID, "textures/fx/glow.png");
    private static final float GLOW_BASE_SIZE = 0.8F;
    private static final float GLOW_MAX_SIZE = 2.0F;

    /** 实体探测半径（格）。0.98.1：32 -> 64 —— 直升机常在远处出现，32 格内看不到它的光斑 */
    private static final double MAX_RANGE = 64.0D;


    /** 方块热源采样半径（格）与步长（0.98.1 新增方块光斑） */
    private static final int BLOCK_SCAN_RADIUS = 20;
    private static final int BLOCK_SCAN_STEP = 2;
    /** 方块温差超过这个值才画光斑（否则普通方块全是点点） */
    private static final double BLOCK_MIN_DELTA = 100.0D;
    private ThermalVisionHandler() {
    }

    // ==================================================================
    // 每帧状态维护
    // ==================================================================

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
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
            // 1.00.0：把附近热源投影到屏幕空间，交给着色器做"按温度调制亮度"，
            // 效果等同原版光照：贴图不变，亮度按离热源的远近渐亮。
            float[] heatData = new float[HeatVisionShader.MAX_HEAT_SOURCES * 4];
            int heatCount = ThermalHeatCollector.collectAndProject(heatData, mc.getRenderPartialTicks());
            if (HeatVisionShader.renderPostProcess(dw, dh, heatData, heatCount)) {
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
    // 第 2 层：热源光斑
    // ==================================================================

    @SubscribeEvent
    public static void onRenderWorld(RenderWorldLastEvent event) {
        if (!ThermalClientState.isActive()) {
        // 1.00.0：世界层不再画任何东西 —— 热源改由后处理着色器按屏幕空间照亮画面。
        // 保留本方法体作为历史参考（drawHeatBox 等工具方法仍可用于调试）。
        if (true) {
            return;
        }
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null || mc.getRenderViewEntity() == null) {
            return;
        }

        float pt = event.getPartialTicks();
        Entity view = mc.getRenderViewEntity();
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;

        List<EntityLivingBase> targets = new ArrayList<>();
        for (Entity e : mc.world.getLoadedEntityList()) {
            if (!(e instanceof EntityLivingBase) || e == mc.player || e.isDead) {
                continue;
            }
            if (e.getDistanceSq(mc.player) > MAX_RANGE * MAX_RANGE) {
                continue;
            }
            targets.add((EntityLivingBase) e);
        }
        GlStateManager.pushMatrix();
        try {
            // 0.98.2：光斑用径向渐变纹理，必须启用纹理并绑定 glow.png
            GlStateManager.enableTexture2D();
            Minecraft.getMinecraft().getTextureManager().bindTexture(GLOW_TEX);
            GlStateManager.enableBlend();
            // ADDITIVE：叠加后自然发光
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            // 关键：**保留深度测试**（墙后热源不可见），只是不写深度
            GlStateManager.enableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

            float viewYaw = mc.getRenderManager().playerViewY;
            float viewPitch = mc.getRenderManager().playerViewX;

            for (EntityLivingBase target : targets) {
                double delta = TemperatureSystem.entityDelta(target);
                int bright = TemperatureSystem.toBrightness(delta);
                if (bright <= 0) {
                    continue;
                }
                float ratio = bright / 15.0F;

                // ===== 0.99.0：热源本体用**实心盒 + 线框**覆盖（而不是贴光斑）=====
                // 这是"改变渲染方式"：热源的立体体积本身变成温度色，
                // 转动视角能看出体积，与热成像里"目标是一坨热源"的观感一致。
                net.minecraft.util.math.AxisAlignedBB bb = target.getEntityBoundingBox();
                drawHeatBox(bb, camX, camY, camZ, ratio);

                // 外围辉光：缩小后只作为溢出光，不再承担主体
                float size = (GLOW_BASE_SIZE + (GLOW_MAX_SIZE - GLOW_BASE_SIZE) * ratio) * 0.6F;
                float alpha = 0.12F + 0.3F * ratio;

                double x = target.lastTickPosX + (target.posX - target.lastTickPosX) * pt - camX;
                double y = target.lastTickPosY + (target.posY - target.lastTickPosY) * pt - camY
                        + target.height * 0.5D;
                double z = target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * pt - camZ;

                GlStateManager.pushMatrix();
                GlStateManager.translate(x, y, z);
                GlStateManager.rotate(-viewYaw, 0.0F, 1.0F, 0.0F);
                GlStateManager.rotate(viewPitch, 1.0F, 0.0F, 0.0F);

                Tessellator tessellator = Tessellator.getInstance();
                BufferBuilder buf = tessellator.getBuffer();
                // 0.98.2：用**径向渐变纹理**画光斑（纯色 quad 会变成白方块）
                buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                float half = size * 0.5F;
                float c = 0.45F + 0.55F * ratio;
                buf.pos(-half, -half, 0).tex(0.0F, 1.0F).color(c, c, c, alpha).endVertex();
                buf.pos(half, -half, 0).tex(1.0F, 1.0F).color(c, c, c, alpha).endVertex();
                buf.pos(half, half, 0).tex(1.0F, 0.0F).color(c, c, c, alpha).endVertex();
                buf.pos(-half, half, 0).tex(0.0F, 0.0F).color(c, c, c, alpha).endVertex();
                tessellator.draw();
                GlStateManager.popMatrix();
            }

            // ===== 0.98.1：方块热源光斑（岩浆/火/荧石/火把等）=====
            // 实体光斑只能让生物发光，方块热源必须单独扫。为控制开销：
            // 半径 20、步长 2、只画温差 > 100°C 的强热源。
            net.minecraft.util.math.BlockPos playerPos =
                    new net.minecraft.util.math.BlockPos(mc.player.posX, mc.player.posY, mc.player.posZ);
            double blockAmbient = TemperatureSystem.ambientAt(mc.player);
            for (int dx = -BLOCK_SCAN_RADIUS; dx <= BLOCK_SCAN_RADIUS; dx += BLOCK_SCAN_STEP) {
                for (int dy = -BLOCK_SCAN_RADIUS / 2; dy <= BLOCK_SCAN_RADIUS / 2; dy += BLOCK_SCAN_STEP) {
                    for (int dz = -BLOCK_SCAN_RADIUS; dz <= BLOCK_SCAN_RADIUS; dz += BLOCK_SCAN_STEP) {
                        net.minecraft.util.math.BlockPos bp = playerPos.add(dx, dy, dz);
                        if (!mc.world.isBlockLoaded(bp)) {
                            continue;
                        }
                        double temp = TemperatureSystem.block(mc.world, bp);
                        double bdelta = temp - blockAmbient;
                        if (bdelta < BLOCK_MIN_DELTA) {
                            continue;
                        }
                        int bbright = TemperatureSystem.toBrightness(bdelta);
                        if (bbright <= 0) {
                            continue;
                        }
                        float bratio = bbright / 15.0F;
                        float bsize = GLOW_BASE_SIZE + (GLOW_MAX_SIZE - GLOW_BASE_SIZE) * bratio;
                        float balpha = 0.35F + 0.6F * bratio;

                        double wx = bp.getX() + 0.5D - camX;
                        double wy = bp.getY() + 0.5D - camY;
                        double wz = bp.getZ() + 0.5D - camZ;
                        if (wx * wx + wy * wy + wz * wz > 48.0D * 48.0D) {
                            continue;
                        }

                        // 0.99.0：方块热源同样用**实心盒 + 线框**覆盖（1x1x1），而不是贴光斑
                        net.minecraft.util.math.AxisAlignedBB blockBox = new net.minecraft.util.math.AxisAlignedBB(
                                bp.getX(), bp.getY(), bp.getZ(),
                                bp.getX() + 1.0D, bp.getY() + 1.0D, bp.getZ() + 1.0D);
                        drawHeatBox(blockBox, camX, camY, camZ, bratio);

                        // 外围辉光（缩小，仅作溢光）
                        GlStateManager.pushMatrix();
                        GlStateManager.translate(wx, wy, wz);
                        GlStateManager.rotate(-viewYaw, 0.0F, 1.0F, 0.0F);
                        GlStateManager.rotate(viewPitch, 1.0F, 0.0F, 0.0F);
                        Tessellator bts = Tessellator.getInstance();
                        BufferBuilder bbuf = bts.getBuffer();
                        bbuf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                        float bh = bsize * 0.45F;
                        float bc = 0.7F + 0.3F * bratio;
                        bbuf.pos(-bh, -bh, 0).tex(0.0F, 1.0F).color(bc, bc, bc, 0.2F + 0.35F * bratio).endVertex();
                        bbuf.pos(bh, -bh, 0).tex(1.0F, 1.0F).color(bc, bc, bc, 0.2F + 0.35F * bratio).endVertex();
                        bbuf.pos(bh, bh, 0).tex(1.0F, 0.0F).color(bc, bc, bc, 0.2F + 0.35F * bratio).endVertex();
                        bbuf.pos(-bh, bh, 0).tex(0.0F, 0.0F).color(bc, bc, bc, 0.2F + 0.35F * bratio).endVertex();
                        bts.draw();
                        GlStateManager.popMatrix();
                    }
                }
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[热成像] 世界层渲染失败", t);
        } finally {
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }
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

    // ==================================================================
    // 热源立体覆盖（0.99.0）
    // ==================================================================

    /**
     * 把一个 AABB 画成**实心发光盒 + 亮线框**（相机相对坐标）。
     *
     * <p>这是"改变渲染方式"的核心：热源的立体体积本身变成温度色，
     * 而不是在表面贴一张平面光斑。转动视角能看出体积，
     * 与热成像仪里"目标是一坨热源"的观感一致。</p>
     *
     * <p>亮度与不透明度都随温度档位提高；ADDITIVE 混合使叠加后接近纯白，
     * 再经后处理着色器的泛光就会向外溢光。</p>
     */
    private static void drawHeatBox(net.minecraft.util.math.AxisAlignedBB box,
                                    double camX, double camY, double camZ, float ratio) {
        double x0 = box.minX - camX;
        double y0 = box.minY - camY;
        double z0 = box.minZ - camZ;
        double x1 = box.maxX - camX;
        double y1 = box.maxY - camY;
        double z1 = box.maxZ - camZ;

        // 亮度：低档偏灰、高档接近纯白
        float c = 0.55F + 0.45F * ratio;
        // 不透明度：低档半透明、高档更实
        float aFace = 0.15F + 0.35F * ratio;
        float aLine = 0.45F + 0.55F * ratio;

        Tessellator t = Tessellator.getInstance();
        BufferBuilder buf = t.getBuffer();

        // ---- 6 个面（实心填充）----
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        // -X
        buf.pos(x0, y0, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y0, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y1, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y1, z1).color(c, c, c, aFace).endVertex();
        // +X
        buf.pos(x1, y0, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y0, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y1, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y1, z0).color(c, c, c, aFace).endVertex();
        // -Y
        buf.pos(x0, y0, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y0, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y0, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y0, z0).color(c, c, c, aFace).endVertex();
        // +Y
        buf.pos(x0, y1, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y1, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y1, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y1, z1).color(c, c, c, aFace).endVertex();
        // -Z
        buf.pos(x0, y0, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y0, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y1, z0).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y1, z0).color(c, c, c, aFace).endVertex();
        // +Z
        buf.pos(x1, y0, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y0, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x0, y1, z1).color(c, c, c, aFace).endVertex();
        buf.pos(x1, y1, z1).color(c, c, c, aFace).endVertex();
        t.draw();

        // ---- 12 条边（亮线框，给出清晰轮廓）----
        buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        // 底部 4 条
        line(buf, x0, y0, z0, x1, y0, z0, c, aLine);
        line(buf, x1, y0, z0, x1, y0, z1, c, aLine);
        line(buf, x1, y0, z1, x0, y0, z1, c, aLine);
        line(buf, x0, y0, z1, x0, y0, z0, c, aLine);
        // 顶部 4 条
        line(buf, x0, y1, z0, x1, y1, z0, c, aLine);
        line(buf, x1, y1, z0, x1, y1, z1, c, aLine);
        line(buf, x1, y1, z1, x0, y1, z1, c, aLine);
        line(buf, x0, y1, z1, x0, y1, z0, c, aLine);
        // 立柱 4 条
        line(buf, x0, y0, z0, x0, y1, z0, c, aLine);
        line(buf, x1, y0, z0, x1, y1, z0, c, aLine);
        line(buf, x1, y0, z1, x1, y1, z1, c, aLine);
        line(buf, x0, y0, z1, x0, y1, z1, c, aLine);
        t.draw();
    }

    /** 画一条线段 */
    private static void line(BufferBuilder buf,
                             double xa, double ya, double za,
                             double xb, double yb, double zb,
                             float c, float a) {
        buf.pos(xa, ya, za).color(c, c, c, a).endVertex();
        buf.pos(xb, yb, zb).color(c, c, c, a).endVertex();
    }}