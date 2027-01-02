package com.teamytz.tgceaddon.client.fx;

import com.teamytz.tgceaddon.TGCEAddon;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * 曳光尾迹与飞行光源的统一入口（0.94.0）。
 *
 * <h3>曳光的两档规格</h3>
 * <table border="1">
 *   <caption>FX 规格</caption>
 *   <tr><th>常量</th><th>用途</th><th>宽度</th></tr>
 *   <tr><td>{@link #FX_NORMAL}</td><td>科技枪普通/高级子弹</td><td>2.2~3.0 格</td></tr>
 *   <tr><td>{@link #FX_THICK}</td><td>爆弹、M1 机枪弹药、BMPT 机炮炮弹</td><td>4.5~6.0 格</td></tr>
 * </table>
 *
 * <h3>关键实现约定（踩过的坑，勿改）</h3>
 * <ol>
 *   <li><b>FX 名必须全小写</b>：科技枪的 FX 解析器把配置块名 {@code toLowerCase()} 后存入
 *       {@code TGFX.FXList}，用大写查表会拿到 null。</li>
 *   <li><b>必须用 {@code createFXOnEntity} 一次性附着</b>，不能每 tick {@code createFX}：
 *       ribbon 靠<b>同一粒子系统内</b>相邻粒子的 {@code prev/next} 链连接，
 *       每 tick 新建系统会让链永远断开、一个粒子都看不到。</li>
 *   <li><b>判断条件必须双端一致</b>：客户端实体由实体注册表走空构造反射创建，
 *       不会执行服务端的 shooter 构造，构造期设置的字段在客户端恒为默认值。</li>
 *   <li><b>粒子要跟着弹药飞</b>：我们的弹速 5~6 格/tick，粒子若留在原地会断成散点；
 *       附着到实体上后系统随实体移动，才能连成光带。</li>
 * </ol>
 */
public final class TracerHelper {

    /** 普通曳光（科技枪子弹） */
    public static final String FX_NORMAL = "tgce_tracer";
    /** 粗版曳光（爆弹 / M1 弹药 / BMPT 机炮弹） */
    public static final String FX_THICK = "tgce_tracer_thick";

    // ==================== 飞行光源参数 ====================
    //
    // 参考火箭弹（RolandMissileProjectile.explodeRocket）：
    //   createLightPulse(posX, posY, posZ, 5, 15, 10.0f, 1.0f, 1.0f, 0.9f, 0.5f)
    //   签名 = (x, y, z, lifetime, fade_in, rad_start, rad_end, r, g, b)
    //   → 火箭弹光照半径 rad_start = 10
    //
    // 用户要求：曳光光源与火箭弹同类，但**光照等级只有火箭弹的一半** → rad_start = 5。
    // 其余参数同比缩小，避免曳光光源盖过火箭弹。

    // ==================== 飞行光源参数（0.94.1 重做）====================
    //
    // 教训：**不能用 Techguns.proxy.createLightPulse** —— 它内部构造的是
    // elucent.albedo.lighting.Light，依赖 Albedo 这个独立 mod；本整合包没有 Albedo，
    // 调用后什么都不会发生。这正是"爆弹沿途照亮地面"一直无效的根因。
    //
    // 改用项目自己的 EntityMuzzleLight（走 OptiFine 动态光源，导弹尾焰已验证可用）。

    /** 统一闪烁时长（tick）：基准是爆弹枪的 spawnFlash(.., 4) */
    public static final int FLASH_TICKS = 4;

    /**
     * 光强档位（0~15）。火箭弹用 15（萤石满亮度），曳光按用户要求取**一半** → 7。
     * <p>EntityMuzzleLight 的档位映射：15=萤石、11~14=传送门/火把、7~10=红石火把。</p>
     */
    private static final int LIGHT_LEVEL = 7;

    /** 曳光挂载状态记录（避免同一实体重复挂载） */
    private static final java.util.Map<Integer, Boolean> ATTACHED = new java.util.HashMap<>();

    private TracerHelper() {
    }

    /**
     * 把曳光粒子系统附着到实体上（只会真正执行一次）。
     *
     * <p>只能在客户端调用。</p>
     *
     * @param entity 要跟随的实体（弹丸）
     * @param fxName {@link #FX_NORMAL} 或 {@link #FX_THICK}
     */
    public static void attach(Entity entity, String fxName) {
        if (entity == null || entity.world == null || !entity.world.isRemote) {
            return;
        }
        Integer key = entity.getEntityId();
        if (ATTACHED.containsKey(key)) {
            return;
        }
        ATTACHED.put(key, Boolean.TRUE);
        try {
            techguns.client.ClientProxy.get().createFXOnEntity(fxName, entity);
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[曳光] 附着失败 fx={}", fxName, t);
        }
        // 实体移除后清理记录，防止 Map 无限增长
        if (ATTACHED.size() > 512) {
            ATTACHED.clear();
        }
    }

    /**
     * 在弹丸当前位置生成一枚动态光源（客户端）。
     *
     * <p>走项目自己的 {@link com.teamytz.tgceaddon.entities.EntityMuzzleLight}（OptiFine 动态光源），
     * 光强档位 7 = 火箭弹（15）的一半。由调用方按 tick 间隔限频。</p>
     */
    public static void light(World world, double x, double y, double z) {
        if (world == null || !world.isRemote) {
            return;
        }
        if (!com.teamytz.tgceaddon.config.ConfigHandler.tracerLightEnabled) {
            return;
        }
        try {
            com.teamytz.tgceaddon.entities.EntityMuzzleLight
                    .spawnTracerLight(world, x, y, z, LIGHT_LEVEL);
        } catch (Throwable t) {
            TGCEAddon.getLogger().error("[曳光] 光源生成失败", t);
        }
    }

    /**
     * 给科技枪的火焰弹丸（{@code FlamethrowerProjectile}）挂发光效果（0.94.2）。
     *
     * <p>科技枪的火焰弹本身没有光源，飞出去在黑夜里完全看不见轨迹。
     * 这里在客户端给它挂一个短寿命的曳光系统 + 每 tick 一枚飞行光源。</p>
     *
     * <p>由于火焰弹不是我们的实体，无法覆写 onUpdate，改由
     * {@link com.teamytz.tgceaddon.client.fx.FlameLightHandler} 在每帧 tick 时调用。</p>
     */
    public static void flameLight(World world, double x, double y, double z) {
        light(world, x, y, z);
    }

}
