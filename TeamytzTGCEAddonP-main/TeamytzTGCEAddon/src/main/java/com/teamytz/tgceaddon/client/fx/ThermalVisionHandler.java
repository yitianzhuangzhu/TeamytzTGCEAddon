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


    /** 方块热源采样半径（格）与步长（0.98.1 新增方块光斑） */
    private static final int BLOCK_SCAN_RADIUS = 20;
    private static final int BLOCK_SCAN_STEP = 2;
    /** 方块温差超过这个值才画光斑（否则普通方块全是点点） */
    private static final double BLOCK_MIN_DELTA = 100.0D;
    /**
     * 热源几何的 alpha 标记值。
     *
     * <p>地形 alpha = 1.0，热源 alpha = 0.5。后处理靠这个区分两条映射路径：
     * 地形压平对比度（看不出材质），热源保留温度灰。</p>
     *
     * <p>为什么不用亮度区分：雪地 / 石英也很亮，会被误判为热源。</p>
     */
    private static final float HEAT_ALPHA = 0.5F;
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
    // 第 2 层：热源光斑
    // ==================================================================

    @SubscribeEvent
    public static void onRenderWorld(RenderWorldLastEvent event) {
        if (!ThermalClientState.isActive()) {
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

        GlStateManager.pushMatrix();
        try {
            // ===== 第 1 层：热源几何重绘（1.01.0 重写）=====
            //
            // 目标：热源的**颜色由温度决定**，且必须是可见的亮色几何。
            //
            // 关键修复（1.00.3/1.00.4 全黑的根因）：
            //   disableLighting() 并不会让光照贴图变白 —— MC 的顶点亮度来自
            //   lightmap 纹理，重绘时不显式设为满亮就会采到 0 → 所有几何变成黑色，
            //   表现为"直升机不亮"、"岩浆是一堆黑方块"。
            //   必须把 lightmap 坐标设为 (240,240) = 天空15+方块15 的纯白。
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.disableBlend();
            GlStateManager.disableAlpha();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);          // 写深度：互相正确遮挡
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            // ★ 满亮光照贴图：不加这行所有重绘几何都是黑的
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            // ★ alpha 通道必须可写：热源几何用 alpha=0.5 作为标记，
            //   后处理靠它区分“地形（要压平）”和“热源（保留温度灰）”。
            GlStateManager.colorMask(true, true, true, true);

            double ambient = TemperatureSystem.ambientAt(mc.player);

            // ---------- 实体热源 ----------
            for (Entity e : mc.world.getLoadedEntityList()) {
                if (!(e instanceof EntityLivingBase) || e == mc.player || e.isDead) {
                    continue;
                }
                if (e.getDistanceSq(mc.player) > MAX_RANGE * MAX_RANGE) {
                    continue;
                }
                double delta = TemperatureSystem.entity(e) - ambient;
                if (TemperatureSystem.toBrightness(delta) <= 0) {
                    continue;
                }
                // 亮度按温度分级（不是一律纯白）：37°C 的人是中灰，500°C 直升机接近白
                float gray = temperatureGray(delta);
                // 优先用实体自己的模型渲染（白色直升机 / 白色村民），
                // 拿不到模型（GeckoLib 等自定义渲染器）才退回包围盒。
                if (!renderModelSilhouette(e, camX, camY, camZ, pt, gray)) {
                    drawSolidBox(e.getEntityBoundingBox(), camX, camY, camZ, gray);
                }
            }

            // ---------- 方块热源 ----------
            BlockPos pp = new BlockPos(mc.player.posX, mc.player.posY, mc.player.posZ);
            for (int dx = -BLOCK_SCAN_RADIUS; dx <= BLOCK_SCAN_RADIUS; dx += BLOCK_SCAN_STEP) {
                for (int dy = -BLOCK_SCAN_RADIUS / 2; dy <= BLOCK_SCAN_RADIUS / 2; dy += BLOCK_SCAN_STEP) {
                    for (int dz = -BLOCK_SCAN_RADIUS; dz <= BLOCK_SCAN_RADIUS; dz += BLOCK_SCAN_STEP) {
                        BlockPos bp = pp.add(dx, dy, dz);
                        if (!mc.world.isBlockLoaded(bp)) {
                            continue;
                        }
                        double temp = TemperatureSystem.block(mc.world, bp);
                        double bdelta = temp - ambient;
                        if (bdelta < BLOCK_MIN_DELTA) {
                            continue;
                        }
                        // 单位立方体（岩浆源 / 火焰 / 荧石等），亮度同样按温度分级
                        drawSolidBox(new net.minecraft.util.math.AxisAlignedBB(
                                bp.getX(), bp.getY(), bp.getZ(),
                                bp.getX() + 1.0D, bp.getY() + 1.0D, bp.getZ() + 1.0D),
                                camX, camY, camZ, temperatureGray(bdelta));
                    }
                }
            }
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[热成像] 世界层渲染失败", t);
        } finally {
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.enableAlpha();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }

    /**
     * 用实体**自己的模型**渲染成纯白剪影（1.00.4）。
     *
     * <h3>为什么不用包围盒</h3>
     * <p>包围盒只能画出一个长方体，直升机也变成白盒子。参考图里村民的白色形状
     * 和村民本身轮廓一致 —— 所以必须走实体的 {@link ModelBase}。</p>
     *
     * <h3>做法</h3>
     * <p>照抄 {@code RenderLivingBase#doRender} 的核心变换，但不绑定纹理：
     * 关闭纹理后 {@code ModelRenderer} 只用顶点色，配合
     * {@code GlStateManager.color(1,1,1,1)} 就是纯白剪影。</p>
     *
     * @return true = 已用模型渲染；false = 拿不到模型，调用方应退回包围盒
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean renderModelSilhouette(Entity entity, double camX, double camY, double camZ,
                                                 float pt, float gray) {
        if (!(entity instanceof EntityLivingBase)) {
            return false;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            net.minecraft.client.renderer.entity.Render render =
                    mc.getRenderManager().getEntityRenderObject(entity);
            if (!(render instanceof net.minecraft.client.renderer.entity.RenderLivingBase)) {
                return false;   // GeckoLib / 自定义渲染器 → 交给包围盒兜底
            }
            net.minecraft.client.model.ModelBase model =
                    ((net.minecraft.client.renderer.entity.RenderLivingBase) render).getMainModel();
            if (model == null) {
                return false;
            }

            EntityLivingBase living = (EntityLivingBase) entity;
            double x = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * pt - camX;
            double y = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * pt - camY;
            double z = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * pt - camZ;

            // 与 RenderLivingBase.doRender 相同的插值方式
            float bodyYaw = living.prevRenderYawOffset
                    + (living.renderYawOffset - living.prevRenderYawOffset) * pt;
            float headYaw = living.prevRotationYawHead
                    + (living.rotationYawHead - living.prevRotationYawHead) * pt;
            float headPitch = living.prevRotationPitch
                    + (living.rotationPitch - living.prevRotationPitch) * pt;
            float limbAmount = living.prevLimbSwingAmount
                    + (living.limbSwingAmount - living.prevLimbSwingAmount) * pt;
            float age = living.ticksExisted + pt;
            float limbSwing = living.limbSwing - living.limbSwingAmount * (1.0F - pt);

            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.rotate(180.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
            // 模型坐标 Y 轴朝下、Z 轴朝后 → 翻转
            GlStateManager.scale(-1.0F, -1.0F, 1.0F);
            GlStateManager.color(gray, gray, gray, HEAT_ALPHA);

            // 0.0625F = 1/16，模型单位换算成格
            model.render(living, limbSwing, limbAmount, age, headYaw - bodyYaw, headPitch, 0.0625F);

            GlStateManager.popMatrix();
            return true;
        } catch (Throwable t) {
            // 单个实体的模型出问题不能影响其它热源
            return false;
        }
    }

    /**
     * 温差 → 显示灰度（0.30 ~ 1.00）。
     *
     * <p>这是"颜色只和温度有关"的落地点：热源几何的亮度完全由温度决定，
     * 与环境温度、方块材质、光照都无关。</p>
     *
     * <table summary="温度与灰度对应">
     *   <tr><th>目标</th><th>ΔT</th><th>灰度</th></tr>
     *   <tr><td>环境基准</td><td>0</td><td>0.30</td></tr>
     *   <tr><td>人体</td><td>17 °C</td><td>约 0.45</td></tr>
     *   <tr><td>无畏机甲</td><td>160 °C</td><td>约 0.75</td></tr>
     *   <tr><td>直升机</td><td>440 °C</td><td>约 0.92</td></tr>
     *   <tr><td>岩浆</td><td>1080 °C</td><td>1.00</td></tr>
     * </table>
     *
     * <p>用 {@link TemperatureSystem#toBrightness(double)}（log1p 压缩）归一化后
     * 映射到 0.30~1.00 —— 保留最低一档也可见，最高档炽白。</p>
     */
    private static float temperatureGray(double deltaCelsius) {
        int bright = TemperatureSystem.toBrightness(deltaCelsius);
        float ratio = bright / 15.0F;
        return 0.30F + 0.70F * ratio;
    }

    /**
     * 画一个**纯白不透明**的实心盒（相机相对坐标）。
     *
     * <p>6 个面全部填充；开启深度写入，所以多个热源之间、热源与地形之间
     * 都会正确遮挡，边界保持锐利 —— 这是"热成像仪里的白色剪影"观感。</p>
     */
    private static void drawSolidBox(net.minecraft.util.math.AxisAlignedBB box,
                                     double camX, double camY, double camZ, float gray) {
        double x0 = box.minX - camX;
        double y0 = box.minY - camY;
        double z0 = box.minZ - camZ;
        double x1 = box.maxX - camX;
        double y1 = box.maxY - camY;
        double z1 = box.maxZ - camZ;

        Tessellator t = Tessellator.getInstance();
        BufferBuilder buf = t.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);

        // -X
        buf.pos(x0, y0, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y0, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y1, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y1, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        // +X
        buf.pos(x1, y0, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y0, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y1, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y1, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        // -Y
        buf.pos(x0, y0, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y0, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y0, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y0, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        // +Y
        buf.pos(x0, y1, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y1, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y1, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y1, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        // -Z
        buf.pos(x0, y0, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y0, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y1, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y1, z0).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        // +Z
        buf.pos(x1, y0, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y0, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x0, y1, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();
        buf.pos(x1, y1, z1).color(gray, gray, gray, HEAT_ALPHA).endVertex();

        t.draw();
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