package com.teamytz.tgceaddon.client.texture;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;

/**
 * 相位步枪贴图的「边缘扩散」处理（0.47.0）。
 *
 * <p>模型里有不少面的 UV 框会压到贴图空白区域（在 Blockbench 里朝内或没画），
 * 空白像素是「RGB 全黑 + alpha=0」：渲染时会表现为黑斑，开了 alpha test 又会变成破洞。
 * 这里在**进入游戏后的第一帧**把该贴图替换成做过 edge padding 的版本 ——
 * 空白像素被邻近颜色填满，UV 稍微压边只会采到相近的颜色。</p>
 *
 * <p>做法是替换**同一个 ResourceLocation** 的贴图内容，所以物品/渲染器侧完全不用改。</p>
 */
@SideOnly(Side.CLIENT)
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = TGCEAddon.MODID, value = Side.CLIENT)
public final class PhaserTexture {

    /** 需要处理的贴图（可多个：步枪 / 手枪 …） */
    private static final java.util.List<ResourceLocation> TARGETS = new java.util.ArrayList<>();
    /** 是否已经处理过 */
    private static boolean done;

    private PhaserTexture() {
    }

    /** 在客户端初始化时调用：登记要处理的贴图，第一帧再实际执行 */
    public static void install(ResourceLocation location) {
        if (!TARGETS.contains(location)) {
            TARGETS.add(location);
        }
        done = false;
    }

    /** 每帧检查一次，处理完成后立刻停止 */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || done || TARGETS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getTextureManager() == null || mc.getResourceManager() == null) {
            return;
        }
        done = true;
        for (ResourceLocation target : new java.util.ArrayList<>(TARGETS)) {
        try {
            ResourceLocation png = new ResourceLocation(target.getResourceDomain(),
                    target.getResourcePath() + ".png");
            InputStream in = mc.getResourceManager().getResource(png).getInputStream();
            BufferedImage src = ImageIO.read(in);
            in.close();
            if (src == null) {
                continue;
            }
            BufferedImage padded = pad(src, 6);
            DynamicTexture tex = new DynamicTexture(padded);
            // 覆盖同一位置：物品/渲染器读到的就是扩散后的内容
            mc.getTextureManager().loadTexture(target, tex);
            TGCEAddon.getLogger().info("[相位] 贴图边缘扩散完成 {} {}x{}（6 轮）",
                    target, src.getWidth(), src.getHeight());
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[相位] 贴图边缘扩散失败：{}（不影响其它功能）", target, t);
        }
        }
    }

    /** 把透明像素逐轮替换为邻居不透明像素的平均色 */
    private static BufferedImage pad(BufferedImage src, int rounds) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] argb = new int[w * h];
        src.getRGB(0, 0, w, h, argb, 0, w);

        for (int round = 0; round < rounds; round++) {
            int[] copy = argb.clone();
            boolean changed = false;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int idx = y * w + x;
                    if ((copy[idx] >>> 24) != 0) {
                        continue;
                    }
                    int r = 0, g = 0, b = 0, count = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int nx = x + dx, ny = y + dy;
                            if (nx < 0 || ny < 0 || nx >= w || ny >= h) {
                                continue;
                            }
                            int c = copy[ny * w + nx];
                            if ((c >>> 24) == 0) {
                                continue;
                            }
                            r += (c >> 16) & 0xFF;
                            g += (c >> 8) & 0xFF;
                            b += c & 0xFF;
                            count++;
                        }
                    }
                    if (count > 0) {
                        argb[idx] = 0xFF000000 | ((r / count) << 16) | ((g / count) << 8) | (b / count);
                        changed = true;
                    }
                }
            }
            if (!changed) {
                break;
            }
        }

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, argb, 0, w);
        return out;
    }
}
