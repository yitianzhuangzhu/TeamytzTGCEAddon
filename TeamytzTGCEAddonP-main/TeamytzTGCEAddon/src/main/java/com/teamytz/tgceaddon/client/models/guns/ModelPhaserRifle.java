package com.teamytz.tgceaddon.client.models.guns;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import techguns.client.models.ModelMultipart;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 相位步枪枪体模型（0.42.0）—— 科技枪 {@link ModelMultipart} 结构，可用科技枪的枪械渲染器
 * （后坐力动画 / 枪口火光 / 换弹动作）。
 *
 * <p>模型数据**运行时从 Blockbench 导出的 json 读取**（{@code models/item/phaser_rifle.json}），
 * 所以美术改模型不用重新生成 Java 代码。每个 element 用一个 {@link PhaserPart}（逐面 UV）。</p>
 *
 * <p>{@code geardisplay} 组里的 {@code kill / knock / mining} 三个 element 是档位指示灯，
 * 由静态字段 {@link #currentMode} 决定画哪一个（渲染器在画之前根据物品 NBT 档位设置）。</p>
 */
public class ModelPhaserRifle extends ModelMultipart {

    /** 握把在模型(json)坐标里的位置：把这三点平移到原点，枪才落在手心。调这三个数即可左右/上下/前后挪枪。 */
    public static final float GRIP_X = 7.5F;
    public static final float GRIP_Y = 8.5F;
    public static final float GRIP_Z = 14.0F;
    /** 渲染器每次绘制前设置：0=击晕(knock) 1=击杀(kill) 2=挖掘(mining) */
    public static int currentMode = 0;

    private static final String[] MODE_PART_NAMES = {"knock", "kill", "mining"};

    private final List<PhaserPart> baseParts = new ArrayList<>();
    private final List<PhaserPart>[] modeParts = new List[3];

    public ModelPhaserRifle() {
        this.textureWidth = 64;
        this.textureHeight = 64;
        for (int i = 0; i < modeParts.length; i++) {
            modeParts[i] = new ArrayList<>();
        }
        load();
    }

    private void load() {
        try {
            // 注意：必须读**完整**模型（含 geardisplay 的 kill/knock/mining）；
            // models/item/phaser_rifle.json 是剔除了指示元素的 item 变体，读它会没有档位灯
            ResourceLocation loc = new ResourceLocation(TGCEAddon.MODID, "models/gun/phaser_rifle.json");
            InputStreamReader reader = new InputStreamReader(
                    Minecraft.getMinecraft().getResourceManager().getResource(loc).getInputStream(),
                    StandardCharsets.UTF_8);
            JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
            reader.close();

            JsonArray elements = root.getAsJsonArray("elements");
            for (JsonElement el : elements) {
                JsonObject e = el.getAsJsonObject();
                String name = e.has("name") ? e.get("name").getAsString() : "";
                PhaserPart part = buildPart(e);
                int modeIndex = modeIndexOf(name);
                if (modeIndex >= 0) {
                    modeParts[modeIndex].add(part);
                } else {
                    baseParts.add(part);
                }
            }
            TGCEAddon.getLogger().info("[相位步枪] 模型加载完成：基础 {} 件，档位指示 {} / {} / {}",
                    baseParts.size(), modeParts[0].size(), modeParts[1].size(), modeParts[2].size());
            logDegenerateGeometry(elements);
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[相位步枪] 模型加载失败", t);
        }
    }

    private static int modeIndexOf(String elementName) {
        for (int i = 0; i < MODE_PART_NAMES.length; i++) {
            if (MODE_PART_NAMES[i].equals(elementName)) {
                return i;
            }
        }
        return -1;
    }

    private PhaserPart buildPart(JsonObject e) {
        JsonArray from = e.getAsJsonArray("from");
        JsonArray to = e.getAsJsonArray("to");
        float x0 = from.get(0).getAsFloat(), y0 = from.get(1).getAsFloat(), z0 = from.get(2).getAsFloat();
        float x1 = to.get(0).getAsFloat(), y1 = to.get(1).getAsFloat(), z1 = to.get(2).getAsFloat();

        float ox = (x0 + x1) / 2.0F, oy = (y0 + y1) / 2.0F, oz = (z0 + z1) / 2.0F;
        float rx = 0.0F, ry = 0.0F, rz = 0.0F;
        if (e.has("rotation")) {
            JsonObject r = e.getAsJsonObject("rotation");
            float angle = r.get("angle").getAsFloat();
            String axis = r.get("axis").getAsString();
            if (r.has("origin")) {
                JsonArray o = r.getAsJsonArray("origin");
                ox = o.get(0).getAsFloat();
                oy = o.get(1).getAsFloat();
                oz = o.get(2).getAsFloat();
            }
            if ("x".equalsIgnoreCase(axis)) {
                rx = (float) Math.toRadians(angle);
            } else if ("y".equalsIgnoreCase(axis)) {
                ry = (float) Math.toRadians(angle);
            } else if ("z".equalsIgnoreCase(axis)) {
                rz = (float) Math.toRadians(angle);
            }
        }

        float[][] faces = new float[6][4];
        JsonObject faceObj = e.getAsJsonObject("faces");
        faces[0] = readUv(faceObj, "down");
        faces[1] = readUv(faceObj, "up");
        faces[2] = readUv(faceObj, "north");
        faces[3] = readUv(faceObj, "south");
        faces[4] = readUv(faceObj, "west");
        faces[5] = readUv(faceObj, "east");

        return new PhaserPart(ox, oy, oz, rx, ry, rz, x0, y0, z0, x1, y1, z1, faces);
    }

    /** 缺面（不画）= UV 全 0，退化成不可见 */
    private static float[] readUv(JsonObject faceObj, String face) {
        if (faceObj == null || !faceObj.has(face)) {
            return new float[]{0.0F, 0.0F, 0.0F, 0.0F};
        }
        JsonArray uv = faceObj.getAsJsonObject(face).getAsJsonArray("uv");
        return new float[]{
                uv.get(0).getAsFloat(), uv.get(1).getAsFloat(),
                uv.get(2).getAsFloat(), uv.get(3).getAsFloat()
        };
    }

    @Override
    public void render(Entity entityIn, float limbSwing, float limbSwingAmount, float ageInTicks,
                       float netHeadYaw, float headPitch, float scale, int ammoLeft,
                       float reloadProgress, TransformType transformType, int part,
                       float fireProgress, float chargeProgress) {
        // ===== 坐标系对齐（0.42.1）=====
        // Blockbench 导出的模型：Y 轴向上、枪管沿 -Z，长度 41 格在 Z 轴上；
        // 科技枪的枪模型：Y 轴向下、枪管沿 -X。两者差一个「绕 Y 转 90° + Y 轴取反」。
        // 镜像会让三角形绕序反过来，所以这里临时关掉背面剔除。
        // 朝向约定照抄我们自己的 ModelBolter：
        //   rotationPoint (0, 9, 0)  → translate
        //   rotateAngleY = -90°       → 把「长轴 Z」的模型转成科技枪的「长轴 X」
        //   再 Y 取反                 → Blockbench 的 Y 向上 → 科技枪模型的 Y 向下
        GlStateManager.pushMatrix();
        // 0.43.2：**不再关背面剔除**。
        // 之前为了配合镜像把剔除关掉，结果相邻方块的"内侧面"也都被画出来：
        // 共面 + 不同 UV → 深度打架，表现为闪烁、还会显出别的方块的颜色。
        // 现在 PhaserPart 里按外法线自动校正了绕序，剔除是安全的（与原版模型一致）。
        GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
        // 用「绕 Z 转 180°」而不是 scale(1,-1,1)：两者都能把 Y 翻成向下，
        // 但 scale 是**镜像**（会左右镜像模型），rotate 是**旋转**（只翻上下，不镜像）。
        GlStateManager.rotate(180.0F, 0.0F, 0.0F, 1.0F);
        // 科技枪的枪模型以**原点为握持点**；我们的模型握把在 json 坐标 (7.5, 8.5, 14) 附近，
        // 所以把这一点平移到原点，枪才会落在手心（0.42.4）。
        GlStateManager.translate(-GRIP_X * scale, -GRIP_Y * scale, -GRIP_Z * scale);

        // 基础机身 + 当前档位指示灯
        // 0.44.3：**逐部件深度偏移**。这个模型里有 21 对元素体积互相穿插、33 处共面
        // （Blockbench 常见做法），共面的两个面深度相同 → 谁也赢不了 → 闪烁 + 串色。
        // 给每个部件一个递增的 polygon offset，任何共面的两个面就**总有固定胜负**：
        // 后面画的赢（深度更靠近观察者），画面稳定，不会再左右互换。
        // 0.45.1：开启 alpha test。这张贴图 72% 的像素是 RGB(0,0,0) 且 alpha=0，
        // 不开 alpha test 的话那些透明像素会被当作**纯黑**画出来 —— 就是"模型里没有的颜色"。
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(org.lwjgl.opengl.GL11.GL_GREATER, 0.1F);
        GlStateManager.enablePolygonOffset();
        int drawn = 0;
        for (PhaserPart p : baseParts) {
            GlStateManager.doPolygonOffset(-1.0F, -2.0F * (++drawn));
            p.render(this, scale);
        }
        int mode = Math.max(0, Math.min(modeParts.length - 1, currentMode));
        for (PhaserPart p : modeParts[mode]) {
            GlStateManager.doPolygonOffset(-1.0F, -2.0F * (++drawn));
            p.render(this, scale);
        }
        GlStateManager.doPolygonOffset(0.0F, 0.0F);
        GlStateManager.disablePolygonOffset();
        GlStateManager.alphaFunc(org.lwjgl.opengl.GL11.GL_GREATER, 0.1F);   // 恢复原版默认值

        GlStateManager.popMatrix();
    }

    /**
     * 诊断：把**完全重合**的元素（同一 from/to）打出来。
     * 这类元素会互相 z-fighting（闪烁 + 显示出对方颜色），是"建模里没有的颜色"的典型来源。
     */
    private void logDegenerateGeometry(JsonArray elements) {
        java.util.Map<String, String> seen = new java.util.HashMap<>();
        for (JsonElement el : elements) {
            JsonObject e = el.getAsJsonObject();
            String name = e.has("name") ? e.get("name").getAsString() : "(未命名)";
            String key = e.get("from").toString() + "->" + e.get("to").toString();
            String prev = seen.get(key);
            if (prev != null) {
                TGCEAddon.getLogger().warn("[相位步枪] 元素完全重合（会闪烁）：{} 与 {}", prev, name);
            } else {
                seen.put(key, name);
            }
        }
    }
}
