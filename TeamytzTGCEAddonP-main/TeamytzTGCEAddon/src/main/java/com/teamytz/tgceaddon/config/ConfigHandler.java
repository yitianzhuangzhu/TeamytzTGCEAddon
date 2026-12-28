package com.teamytz.tgceaddon.config;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

import java.io.File;

/**
 * tgceaddon 配置文件(config/tgceaddon.cfg)
 *
 * 目前用于:
 * - 罗兰防空炮塔的"空中目标"判定名单:
 *   - airborneEntityIds:强制视为空中目标的实体 ID(即使通用判定没认出也锁定)
 *   - groundEntityIds:  强制视为地面目标的实体 ID(即使通用判定认为在空中也排除)
 *   - genericAirborneCheck:是否启用通用空中判定(EntityFlying 子类 / 离地高度检测)
 * - 光效设置(枪口闪烁 / 导弹持续光效,走 OptiFine 动态光源;可分别开关)
 * - 红外设置(实体红外热信号数值,红外导弹可锁定的目标)
 */
public class ConfigHandler {

    private static final String CATEGORY_LIGHT = "光效";
    private static final String CATEGORY_GUN_ALERT = "枪声警觉";
    private static final String CATEGORY_PROJECTILE = "弹丸穿透";
    private static final String CATEGORY_FLIGHT = "飞行";
    private static final String CATEGORY_NUKE = "核弹";
    private static final String CATEGORY_BLAST = "爆炸";

    private static Configuration config;

    /** 强制视为空中目标的实体 ID 列表(格式 modid:entityname) */
    public static String[] airborneEntityIds = new String[0];
    /** 强制视为地面目标的实体 ID 列表 */
    public static String[] groundEntityIds = new String[0];
    /** 是否启用通用空中判定 */
    public static boolean genericAirborneCheck = true;
    /** 枪口闪烁光效(爆弹枪/BMPT 机炮/导弹炮口闪光);默认开启(与配置文件默认值 true 一致;实际值在 load() 中读取) */
    public static boolean muzzleFlashEnabled = true;
    /** 导弹持续光效(动力段尾焰光) */
    public static boolean missileLightEnabled = true;
    /** 曳光弹/火焰的飞行光源（0.94.1）。与导弹光效同源，默认开启。 */
    public static boolean tracerLightEnabled = true;
    /** 热成像仪：泛光强度开关（0.98.0）。关闭后热源只是比周围亮的灰块，不向外溢光 */
    public static boolean thermalBloom = true;
    /** 热成像仪：闪烁抑制（0.98.0）。开枪时枪口闪光会造成整屏亮度突变，开启后做曝光平滑 */
    public static boolean thermalFlickerSmooth = true;
    /** 热成像仪：是否使用灰度后处理着色器（0.98.0）。关闭则退回"压暗罩+热源光斑"的旧实现 */
    public static boolean thermalShader = true;
    /** 热成像调试模式：0=正常，1=恒全黑(0x0000)，2=恒全亮(0xF0F0) */
    public static int thermalDebugMode = 0;
    /** 开枪惊动敌对生物的默认警示半径(格) */
    public static float gunshotAlertRadius = 32.0f;
    /** 按枪械单独配置警示半径(格式 modid:item:半径) */
    public static String[] gunshotAlertRadii = new String[0];
    /** 可以被子弹/炮弹直接穿过去的方块（注册名，见 config "弹丸穿透" 分类） */
    public static String[] penetrableBlocks = new String[0];
    /** 连续射击时同一玩家两次惊动的最小间隔(tick) */
    public static int gunshotRateLimit = 20;
    /** 开枪惊动生物时施加的威胁量 */
    public static float gunshotAlertThreat = 50.0f;

    // ===== 核弹重做（docs/18，阶段 1+2） =====
    /** 总开关：false = 回落科技枪旧核弹逻辑（TGExplosion） */
    public static boolean nukeEnabled = true;
    /** 第一轮原版 Explosion 的 size；爆心伤害半径 R_core = 2*size */
    public static float nukeCoreExplosionSize = 24.0f;
    /** 第一轮爆心破坏方块的掉落概率（0=不掉落；1/size=原版风格） */
    public static float nukeCoreDropChance = 0.0f;
    /** 点燃带外边界（必须 > R_core）；1.24.0：60→90（燃烧范围 1.5 倍） */
    public static float nukeIgniteRadius = 90.0f;
    /** 冲击波最大半径（8..128 夹取）；1.24.0：80→96（须大于点燃半径，保持冲击波在最外层） */
    public static float nukeShockRadius = 96.0f;
    /** 冲击波前沿速度（格/tick） */
    public static float nukeShockSpeed = 2.0f;
    /** 冲击波每 tick 破坏预算（阶段 3 起用） */
    public static int nukeShockMaxBlocksPerTick = 2048;
    /** 冲击波强制可破坏白名单（注册名 modid:name 或 modid:name:meta） */
    public static String[] nukeShockWhitelist = new String[0];
    /** 冲击波永不破坏黑名单 */
    public static String[] nukeShockBlacklist = new String[0];
    /** 是否允许冲击波加载未加载区块 */
    public static boolean nukeShockAffectUnloadedChunks = false;
    /** 可燃方块点燃概率 */
    public static float nukeIgniteChance = 0.35f;
    /** 每 tick 最多放火数 */
    public static int nukeIgniteMaxPerTick = 256;
    /** 不点燃的方块黑名单 */
    public static String[] nukeIgniteBlacklist = new String[0];
    /** 点燃带伤害 */
    public static float nukeDamageIgniteZone = 60.0f;
    /** 冲击带伤害 */
    public static float nukeDamageShockZone = 20.0f;
    /** 点燃带着火 tick（0=不着火） */
    public static int nukeBurnTicksIgniteZone = 100;
    /** 点燃带击退倍数 */
    public static float nukeKnockbackIgniteZone = 1.0f;
    /** 冲击带击退倍数 */
    public static float nukeKnockbackShockZone = 2.5f;
    /** 是否伤害发射者（只影响点燃带/冲击带；爆心区被原版 Explosion 排除 exploder） */
    public static boolean nukeDamageOwner = false;
    /** 点燃带/冲击带是否用 getBlockDensity 做遮挡衰减 */
    public static boolean nukeLosAttenuation = true;
    /** 完全遮挡时伤害保留系数 */
    public static float nukeLosMinFactor = 0.25f;
    /** 天空/雾橙黄 */
    public static boolean nukeSkyTintEnabled = true;
    /** 橙黄色 RGB（"r,g,b"） */
    public static String nukeSkyTintColor = "255,110,45";
    /** 天空橙黄淡出时长（tick）；1.25.0：200→6000（约 5 分钟） */
    public static int nukeSkyTintFadeTicks = 6000;
    /** 天空橙黄距离衰减范围（格） */
    public static float nukeSkyTintMaxDistance = 512.0f;
    /** 白闪 */
    public static boolean nukeFlashEnabled = true;
    public static float nukeFlashStrength = 0.9f;
    public static float nukeFlashMaxDistance = 256.0f;
    /** 相机震动 */
    public static boolean nukeShakeEnabled = true;
    public static float nukeShakeStrength = 0.6f;
    /** 贴地冲击波粒子 */
    public static boolean nukeShockParticleEnabled = true;
    public static int nukeShockParticleCount = 96;
    /** 冲击波前沿贴地扬尘：每 tick 沿地面环生成的尘团数（0=关闭） */
    public static int nukeShockTrailCount = 24;
    public static int nukeShockParticleEveryNTicks = 1;
    /** 破坏方块时碎屑粒子概率 */
    public static float nukeShockDustChance = 0.1f;
    /** 同维度并发事件上限 */
    public static int nukeMaxConcurrentEvents = 4;
    /** 是否生成科技枪 EntityRadiation */
    public static boolean nukeRadiationEnabled = true;
    /** 调试日志（事件/半径/块数/耗时） */
    public static boolean nukeDebug = false;
    // ===== 核爆后烧焦方块地表替换（1.28.0）=====
    /** 是否启用冲击波结束后的地表烧焦替换（爆心全盖、向外变稀、无对应种类→灰烬块） */
    public static boolean nukeCharredReplacementEnabled = true;
    /** 每列地表向下最多替换的方块数（1.28.1：默认 3） */
    public static int nukeCharredReplacementDepth = 3;
    /** 烧焦替换范围相对燃烧半径(rIgnite)的比例（1.28.1 新增：默认 0.5，即半径减半、面积约 1/4） */
    public static float nukeCharredReplacementRadiusFactor = 0.5F;
    /** 烧焦替换每 tick 预算（方块数，默认 1024） */
    public static int nukeCharredBlocksPerTick = 1024;
    /** 1.30.0：核爆瞬间蒸发燃烧半径（rIgnite）内的水（水面/水下方块一并移除为空气） */
    public static boolean nukeEvaporateWaterEnabled = true;
    // ===== 核爆余波天气（1.25.0）=====
    /** 橙黄天空结束后进入自建「干雷暴」（雷暴但不下雨）；false 关闭 */
    public static boolean nukeThunderEnabled = true;
    /** 核爆后多久进入干雷暴（tick）；1.26.0：400=20 秒 */
    public static int nukeThunderStartDelayTicks = 400;
    /** 干雷暴持续 tick（1.26.0：4800=4 分钟） */
    public static int nukeThunderDurationTicks = 4800;
    /** 雷暴结束后下雨的持续 tick（1.26.0 新增：600=30 秒；下雨开始时清除该区域辐射） */
    public static int nukeRainDurationTicks = 600;
    /** 干雷暴期间是否生成闪电（含雷声）；false 只有雷暴暗天/氛围 */
    public static boolean nukeThunderLightningEnabled = true;
    /** 两次闪电的最小间隔（tick） */
    public static int nukeThunderLightningMinTicks = 300;
    /** 两次闪电的最大间隔（tick） */
    public static int nukeThunderLightningMaxTicks = 300;
    /** 闪电落点围绕随机玩家的水平半径（格） */
    public static int nukeThunderLightningRadius = 48;
    /** 第一轮爆心方块破坏：true=自研射线爆炸（球面射线+方块成本预算）；false=回退原版 Explosion 方块计算 */
    public static boolean nukeRayExplosionEnabled = true;
    /** 射线爆炸：每条射线的能量预算（如 20） */
    public static float nukeRayEnergy = 20.0f;
    /** 射线爆炸：单条射线最大射程（格） */
    public static float nukeRayRadius = 20.0f;
    /** 射线爆炸：射线密度（条/格²球面），射线数 = 密度 × 4πR² */
    public static float nukeRayDensity = 1.0f;

    // ===== 自研爆炸体系（docs/19） =====
    /** 方块成本 = max(1, ceil(sqrt(爆炸抗性) × costScale))；默认 1.2 与原版 size=24 爆炸威力拟合 */
    public static float blastCostScale = 1.2f;
    /** true=液体按成本阻挡/可被破坏；false=射线穿过液体（不扣能量不破坏） */
    public static boolean blastLiquidsBlockRays = false;
    /** 方块成本覆盖：modid:name=cost 或 modid:name:meta=cost（cost=0 表示不可破坏） */
    public static String[] blastCostOverrides = new String[0];
    /** 射线爆炸永不破坏的方块黑名单 */
    public static String[] blastBlacklist = new String[]{"minecraft:bedrock", "minecraft:end_portal_frame"};
    /** 是否允许射线爆炸进入/加载未加载区块 */
    public static boolean blastAffectUnloadedChunks = false;

    /** 按枪械警示半径表(懒加载;小写,支持省略命名空间) */
    private static java.util.Map<String, Float> gunRadiusMap = null;

    public static void init(FMLPreInitializationEvent event) {
        File file = new File(event.getModConfigurationDirectory(), "tgceaddon.cfg");
        config = new Configuration(file);
        config.load();

        airborneEntityIds = config.getStringList("airborneEntityIds", Configuration.CATEGORY_GENERAL,
                new String[]{"minecraft:ender_dragon", "minecraft:wither"},
                "强制视为空中目标的实体 ID 列表(modid:entityname)");
        groundEntityIds = config.getStringList("groundEntityIds", Configuration.CATEGORY_GENERAL,
                new String[0],
                "强制视为地面目标的实体 ID 列表(modid:entityname)");
        genericAirborneCheck = config.getBoolean("genericAirborneCheck", Configuration.CATEGORY_GENERAL,
                true,
                "启用通用空中目标判定");

        // ===== 光效设置 =====
        // 动态光源走 OptiFine 动态光源(需在 OptiFine 视频设置中开启"动态光源");
        // 未装 OptiFine 或关闭对应开关时无光效,不影响其他功能。
        muzzleFlashEnabled = config.getBoolean("muzzleFlash", CATEGORY_LIGHT,
                true,   // 0.94.1：默认改为开启 —— 之前 false 导致 spawnFlash 从未执行
                "开启火药武器的枪口闪光");
        missileLightEnabled = config.getBoolean("missileLight", CATEGORY_LIGHT,
                true,
                "开启导弹的持续光效");
        tracerLightEnabled = config.getBoolean("tracerLight", CATEGORY_LIGHT,
                true,
                "开启曳光弹与火焰喷射器的飞行光源");
        // ===== 热成像仪（0.98.0）=====
        thermalDebugMode = config.getInt("thermalDebugMode", CATEGORY_LIGHT,
                0, 0, 2,
                "调试：0=正常温度映射，1=所有方块恒全黑(0x0000)，2=所有方块恒全亮(0xF0F0)。用于验证 lightmap 通路");

        thermalShader = config.getBoolean("thermalShader", CATEGORY_LIGHT,
                true,
                "热成像仪使用灰度后处理着色器(关闭则退回压暗罩旧实现)");
        thermalBloom = config.getBoolean("thermalBloom", CATEGORY_LIGHT,
                true,
                "热成像仪泛光：热源向外溢光，更像太阳一样发光");
        thermalFlickerSmooth = config.getBoolean("thermalFlickerSmooth", CATEGORY_LIGHT,
                true,
                "热成像仪闪烁抑制：平滑开枪时枪口闪光造成的整屏亮度突变");


        // ===== 枪声警觉设置(DynamicStealth 适配) =====
        gunshotAlertRadius = config.getFloat("alertRadius", CATEGORY_GUN_ALERT,
                32.0f, 0.0f, 500.0f,
                "开枪惊动敌对生物的默认警示半径(格)");
        gunshotAlertRadii = config.getStringList("alertRadiusPerGun", CATEGORY_GUN_ALERT,
                new String[]{"techguns:m4_infiltrator:4"},
                "按枪械单独配置警示半径(格式 注册名:半径,如 techguns:m4_infiltrator:4;0=不惊动)");
        gunshotRateLimit = config.getInt("rateLimit", CATEGORY_GUN_ALERT,
                20, 1, 200,
                "连续射击时同一玩家两次惊动的最小间隔(tick)");
        gunshotAlertThreat = config.getFloat("alertThreat", CATEGORY_GUN_ALERT,
                50.0f, 0.0f, 200.0f,
                "开枪惊动生物时施加的威胁量");

        // ===== 弹丸穿透方块（0.36.0）=====
        penetrableBlocks = config.getStringList("penetrableBlocks", CATEGORY_PROJECTILE,
                new String[]{"minecraft:leaves", "minecraft:leaves2", "minecraft:vine",
                        "minecraft:web", "minecraft:tallgrass", "minecraft:double_plant"},
                "子弹/炮弹可以直接穿过去的方块（注册名）。默认各种树叶/藤蔓/蜘蛛网/草。\n"
                        + "玻璃类方块不在此表也照样会被子弹击碎（单独机制）。\n"
                        + "黑名单（永远不穿透）：高爆弹（HE/M1 HE）、烧穿方块的光束（激光/NDR 光束）");

        // ===== 全新飞行机制（docs/13 v5）=====
        com.teamytz.tgceaddon.flight.FlightConfig.customFlightEnabled = config.getBoolean(
                "customFlightEnabled", CATEGORY_FLIGHT, true,
                "启用全新飞行机制（物理+鼠标飞控+G力）；false 时退回旧喷射背包/原版鞘翅验证逻辑");

        // ===== 核弹重做（docs/18）=====
        nukeEnabled = config.getBoolean("nukeEnabled", CATEGORY_NUKE, true,
                "核弹重做总开关；false = 回落科技枪旧核弹(TGExplosion)逻辑");
        nukeCoreExplosionSize = config.getFloat("coreExplosionSize", CATEGORY_NUKE, 24.0f, 1.0f, 64.0f,
                "第一轮爆心：原版 Explosion 的 size（爆心伤害半径 = 2*size）");
        nukeCoreDropChance = config.getFloat("coreDropChance", CATEGORY_NUKE, 0.0f, 0.0f, 1.0f,
                "第一轮爆心破坏方块的掉落概率（0=不掉落）");
        nukeIgniteRadius = config.getFloat("igniteRadius", CATEGORY_NUKE, 90.0f, 4.0f, 256.0f,
                "点燃带外边界（须 > 爆心半径 2*size）；默认 90 = 原 60 的 1.5 倍");
        nukeShockRadius = config.getFloat("shockRadius", CATEGORY_NUKE, 96.0f, 8.0f, 128.0f,
                "冲击波最大半径（8..128）");
        nukeShockSpeed = config.getFloat("shockSpeed", CATEGORY_NUKE, 2.0f, 0.05f, 16.0f,
                "冲击波前沿速度（格/tick）");
        nukeShockMaxBlocksPerTick = config.getInt("shockMaxBlocksPerTick", CATEGORY_NUKE, 2048, 16, 100000,
                "冲击波每 tick 破坏预算（超出排队补做）");
        nukeShockWhitelist = config.getStringList("shockWhitelist", CATEGORY_NUKE, new String[0],
                "冲击波强制可破坏白名单（注册名 modid:name 或 modid:name:meta）");
        nukeShockBlacklist = config.getStringList("shockBlacklist", CATEGORY_NUKE,
                new String[]{"minecraft:bedrock", "minecraft:obsidian", "minecraft:end_portal_frame"},
                "冲击波永不破坏黑名单（黑名单优先）");
        nukeShockAffectUnloadedChunks = config.getBoolean("shockAffectUnloadedChunks", CATEGORY_NUKE, false,
                "是否允许冲击波加载/破坏未加载区块");
        nukeIgniteChance = config.getFloat("igniteChance", CATEGORY_NUKE, 0.35f, 0.0f, 1.0f,
                "可燃方块点燃概率");
        nukeIgniteMaxPerTick = config.getInt("igniteMaxPerTick", CATEGORY_NUKE, 256, 0, 100000,
                "每 tick 最多放火数");
        nukeIgniteBlacklist = config.getStringList("igniteBlacklist", CATEGORY_NUKE,
                new String[]{"minecraft:tnt"}, "不点燃的方块黑名单");
        nukeDamageIgniteZone = config.getFloat("damageIgniteZone", CATEGORY_NUKE, 60.0f, 0.0f, 10000.0f,
                "点燃带伤害（波前到达时结算）");
        nukeDamageShockZone = config.getFloat("damageShockZone", CATEGORY_NUKE, 20.0f, 0.0f, 10000.0f,
                "冲击带伤害（波前到达时结算）");
        nukeBurnTicksIgniteZone = config.getInt("burnTicksIgniteZone", CATEGORY_NUKE, 100, 0, 10000,
                "点燃带实体着火 tick（0=不着火）");
        nukeKnockbackIgniteZone = config.getFloat("knockbackIgniteZone", CATEGORY_NUKE, 1.0f, 0.0f, 20.0f,
                "点燃带击退倍数");
        nukeKnockbackShockZone = config.getFloat("knockbackShockZone", CATEGORY_NUKE, 2.5f, 0.0f, 20.0f,
                "冲击带击退倍数");
        nukeDamageOwner = config.getBoolean("damageOwner", CATEGORY_NUKE, false,
                "是否伤害发射者（爆心区原版已排除 exploder；此项只控制点燃带/冲击带）");
        nukeLosAttenuation = config.getBoolean("losAttenuation", CATEGORY_NUKE, true,
                "点燃带/冲击带是否用 getBlockDensity 做遮挡衰减");
        nukeLosMinFactor = config.getFloat("losMinFactor", CATEGORY_NUKE, 0.25f, 0.0f, 1.0f,
                "完全遮挡时伤害保留系数");
        nukeSkyTintEnabled = config.getBoolean("skyTintEnabled", CATEGORY_NUKE, true,
                "核爆后天空/雾变橙黄（客户端）");
        nukeSkyTintColor = config.getString("skyTintColor", CATEGORY_NUKE, "255,110,45",
                "橙黄色天空 RGB（r,g,b）；1.25.2 起默认更偏红 255,110,45");
        nukeSkyTintFadeTicks = config.getInt("skyTintFadeTicks", CATEGORY_NUKE, 6000, 0, 30000,
                "天空橙黄淡出时长（tick）；6000=约 5 分钟");
        nukeSkyTintMaxDistance = config.getFloat("skyTintMaxDistance", CATEGORY_NUKE, 512.0f, 0.0f, 4096.0f,
                "天空橙黄距离衰减范围（格）");
        nukeFlashEnabled = config.getBoolean("flashEnabled", CATEGORY_NUKE, true, "核爆白闪");
        nukeFlashStrength = config.getFloat("flashStrength", CATEGORY_NUKE, 0.9f, 0.0f, 1.0f, "白闪强度 0..1");
        nukeFlashMaxDistance = config.getFloat("flashMaxDistance", CATEGORY_NUKE, 256.0f, 0.0f, 2048.0f,
                "白闪距离衰减（格）");
        nukeShakeEnabled = config.getBoolean("shakeEnabled", CATEGORY_NUKE, true, "核爆相机震动");
        nukeShakeStrength = config.getFloat("shakeStrength", CATEGORY_NUKE, 0.6f, 0.0f, 5.0f,
                "相机震动幅度（度）");
        nukeShockParticleEnabled = config.getBoolean("shockParticleEnabled", CATEGORY_NUKE, true,
                "贴地冲击波粒子环（客户端）");
        nukeShockParticleCount = config.getInt("shockParticleCount", CATEGORY_NUKE, 96, 4, 160,
                "核爆瞬间在爆心一次性生成的云团系统数（越多环越密；粒子自己向外扩散）");
        nukeShockTrailCount = config.getInt("shockTrailCount", CATEGORY_NUKE, 24, 0, 128,
                "冲击波前沿贴地扬尘：每 tick 沿地面环生成的尘团数（0=关闭）");
        nukeShockParticleEveryNTicks = config.getInt("shockParticleEveryNTicks", CATEGORY_NUKE, 1, 1, 20,
                "冲击波粒子发射间隔（tick）");
        nukeShockDustChance = config.getFloat("shockDustChance", CATEGORY_NUKE, 0.1f, 0.0f, 1.0f,
                "冲击波破坏方块时碎屑粒子概率");
        nukeMaxConcurrentEvents = config.getInt("maxConcurrentNukes", CATEGORY_NUKE, 4, 1, 32,
                "同维度并发核爆事件上限（超出强制结束最早事件）");
        nukeRadiationEnabled = config.getBoolean("radiationEnabled", CATEGORY_NUKE, true,
                "是否生成科技枪 EntityRadiation（1200 tick，内 R_core 强度 9、外 R_shock 强度 2）");
        nukeDebug = config.getBoolean("nukeDebug", CATEGORY_NUKE, false,
                "核弹调试日志（事件/半径/块数/耗时）");
        nukeCharredReplacementEnabled = config.getBoolean("charredReplacementEnabled", CATEGORY_NUKE, true,
                "核爆后地表烧焦替换：冲击波结束后按燃烧半径把地表方块替换成对应烧焦方块（爆心全盖、向外递减稀疏、无对应种类用灰烬块）");
        nukeCharredReplacementDepth = config.getInt("charredReplacementDepth", CATEGORY_NUKE, 3, 1, 32,
                "每列地表向下最多替换的方块数");
        nukeCharredReplacementRadiusFactor = config.getFloat("charredReplacementRadiusFactor", CATEGORY_NUKE, 0.5F, 0.05F, 1.0F,
                "烧焦替换范围相对燃烧半径(rIgnite)的比例；默认 0.5（外半径变为 45 格，爆心覆盖半径 24 格）");
        nukeCharredBlocksPerTick = config.getInt("charredBlocksPerTick", CATEGORY_NUKE, 1024, 16, 20000,
                "烧焦替换每 tick 预算（方块数）");
        nukeEvaporateWaterEnabled = config.getBoolean("evaporateWaterEnabled", CATEGORY_NUKE, true,
                "核爆瞬间蒸发燃烧半径（igniteRadius）内的水（水/流动水方块移除为空气，且不触发邻水流动更新）");
        nukeThunderEnabled = config.getBoolean("thunderEnabled", CATEGORY_NUKE, true,
                "核爆后进入自建余波天气：干雷暴→下雨，并在下雨开始时清除该区域辐射；false 关闭整套余波天气");
        nukeThunderStartDelayTicks = config.getInt("thunderStartDelayTicks", CATEGORY_NUKE, 400, 0, 72000,
                "核爆后延迟多久进入干雷暴（tick）；400=20 秒");
        nukeThunderDurationTicks = config.getInt("thunderDurationTicks", CATEGORY_NUKE, 4800, 200, 72000,
                "干雷暴持续时长（tick）；4800=4 分钟");
        nukeRainDurationTicks = config.getInt("rainDurationTicks", CATEGORY_NUKE, 600, 20, 72000,
                "雷暴结束后下雨的持续时长（tick）；600=30 秒；下雨开始时清除该区域辐射");
        nukeThunderLightningEnabled = config.getBoolean("thunderLightningEnabled", CATEGORY_NUKE, true,
                "干雷暴期间是否生成闪电（附带雷声）");
        nukeThunderLightningMinTicks = config.getInt("thunderLightningMinTicks", CATEGORY_NUKE, 300, 5, 6000,
                "干雷暴期间两次闪电的最小间隔（tick）；300=15 秒");
        nukeThunderLightningMaxTicks = config.getInt("thunderLightningMaxTicks", CATEGORY_NUKE, 300, 5, 6000,
                "干雷暴期间两次闪电的最大间隔（tick）；300=15 秒（与最小相同=固定间隔）");
        nukeThunderLightningRadius = config.getInt("thunderLightningRadius", CATEGORY_NUKE, 48, 4, 256,
                "闪电落点围绕随机玩家的水平半径（格）");
        nukeRayExplosionEnabled = config.getBoolean("rayExplosionEnabled", CATEGORY_NUKE, true,
                "第一轮爆心方块破坏：true=自研射线爆炸（球面射线+方块成本预算）；false=原版 Explosion 方块计算（回退开关）");
        nukeRayEnergy = config.getFloat("rayEnergy", CATEGORY_NUKE, 20.0f, 1.0f, 200.0f,
                "射线爆炸：每条射线的能量预算（如 20）");
        nukeRayRadius = config.getFloat("rayRadius", CATEGORY_NUKE, 20.0f, 4.0f, 64.0f,
                "射线爆炸：单条射线最大射程（格）");
        nukeRayDensity = config.getFloat("rayDensity", CATEGORY_NUKE, 1.0f, 0.1f, 4.0f,
                "射线爆炸：射线密度（条/格²球面），射线数 = 密度 × 4πR²");

        // ===== 自研爆炸体系（docs/19）=====
        blastCostScale = config.getFloat("costScale", CATEGORY_BLAST, 1.2f, 0.1f, 10.0f,
                "方块成本 = max(1, ceil(sqrt(爆炸抗性) × costScale))；默认 1.2 与原版 size=24 爆炸威力拟合");
        blastLiquidsBlockRays = config.getBoolean("liquidsBlockRays", CATEGORY_BLAST, false,
                "true=液体按成本阻挡/可被破坏；false=射线穿过液体（不扣能量不破坏）");
        blastCostOverrides = config.getStringList("costOverrides", CATEGORY_BLAST, new String[0],
                "方块成本覆盖：modid:name=cost 或 modid:name:meta=cost（cost=0 表示不可破坏）");
        blastBlacklist = config.getStringList("blacklist", CATEGORY_BLAST,
                new String[]{"minecraft:bedrock", "minecraft:end_portal_frame"},
                "射线爆炸永不破坏的方块黑名单（注册名 modid:name 或 modid:name:meta）");
        blastAffectUnloadedChunks = config.getBoolean("affectUnloadedChunks", CATEGORY_BLAST, false,
                "是否允许射线爆炸进入/加载未加载区块（默认 false：射线停在未加载区块前）");

        config.save();

        gunRadiusMap = null;
    }

    /** 某枪械(item 注册名)的开枪警示半径:先查单独配置,否则用默认 */
    public static float getGunAlertRadius(String itemRegistryName) {
        if (gunRadiusMap == null) {
            gunRadiusMap = new java.util.HashMap<>();
            for (String entry : gunshotAlertRadii) {
                if (entry == null) {
                    continue;
                }
                String entryStr = entry.trim();
                // 条目格式 "item注册名:半径",例如 "techguns:m4_infiltrator:4"。
                // 注意枪械注册名本身带冒号(modid:item),因此"半径"取最后一个冒号之后、
                // 冒号之前(整段,含 modid)才是注册名。
                int lastColon = entryStr.lastIndexOf(':');
                if (lastColon > 0 && lastColon < entryStr.length() - 1) {
                    try {
                        String gunKey = entryStr.substring(0, lastColon).trim().toLowerCase();
                        float radiusVal = Float.parseFloat(entryStr.substring(lastColon + 1).trim());
                        gunRadiusMap.put(gunKey, radiusVal);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (itemRegistryName == null) {
            return gunshotAlertRadius;
        }
        String lower = itemRegistryName.toLowerCase();
        Float v = gunRadiusMap.get(lower);
        if (v != null) {
            return v;
        }
        int idx = lower.indexOf(':');
        if (idx >= 0) {
            v = gunRadiusMap.get(lower.substring(idx + 1));
            if (v != null) {
                return v;
            }
        }
        return gunshotAlertRadius;
    }

    /** 实体 ID 是否在"强制空中"名单中 */
    public static boolean isForceAirborne(String entityId) {
        return contains(airborneEntityIds, entityId);
    }

    /** 实体 ID 是否在"强制地面"名单中 */
    public static boolean isForceGround(String entityId) {
        return contains(groundEntityIds, entityId);
    }

    /** 匹配实体 ID(允许省略命名空间:ender_dragon 可匹配 minecraft:ender_dragon) */
    private static boolean contains(String[] list, String id) {
        for (String s : list) {
            if (s == null || s.isEmpty()) {
                continue;
            }
            String entry = s.trim();
            if (entry.equalsIgnoreCase(id)) {
                return true;
            }
            int idx = id.indexOf(':');
            if (idx >= 0 && entry.equalsIgnoreCase(id.substring(idx + 1))) {
                return true;
            }
        }
        return false;
    }
}
