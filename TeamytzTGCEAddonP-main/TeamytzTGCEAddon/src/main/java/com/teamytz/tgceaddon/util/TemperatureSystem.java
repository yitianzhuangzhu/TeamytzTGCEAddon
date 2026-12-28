package com.teamytz.tgceaddon.util;

import com.teamytz.tgceaddon.TGCEAddon;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;

/**
 * 拟真温度系统（0.95.0）—— **单位：摄氏度 °C**。
 *
 * <h3>为什么改成摄氏度</h3>
 * <p>旧的红外系统用的是抽象"热值"（玩家 100 / 导弹 70 / 诱饵 200，0~200 无量纲），
 * 既无法和现实对照，也没法用于热成像仪这种需要"显示具体温度"的界面。
 * 这里统一改成摄氏度，所有数值可直接对照现实文献。</p>
 *
 * <h3>红外制导为什么要看"相对环境的温差"而不是绝对温度</h3>
 * <p>现实红外导引头测的是目标与背景的<b>辐射对比度</b>。人体 37°C 在 20°C 环境里
 * 温差 17°C 就能被锁定；同样的 37°C 放在 45°C 的沙漠里则几乎隐身。
 * 所以判定必须用 {@link #deltaAboveAmbient}，不能直接比绝对温度。</p>
 *
 * <h3>与光照亮度的类比</h3>
 * <p>温度与光照都是"0~15 强度档位"可以表达的量。{@link #toBrightness} 把温差
 * 映射成 0~15，与 {@code EntityMuzzleLight} 的光强档位是同一套语义，
 * 热成像仪可直接复用光照的明暗映射。</p>
 *
 * <h3>数据来源</h3>
 * <ul>
 *   <li>岩浆 700~1200°C（硅酸盐熔体）→ 取 1100</li>
 *   <li>木材火焰 600~900°C → 火方块取 800，火把取 750（火焰小）</li>
 *   <li>人体核心 37°C、皮肤表面 33~35°C → 取 37</li>
 *   <li>镁燃烧（热诱弹）2200°C，但受燃烧速率限制取 1500</li>
 *   <li>火箭发动机尾焰 1200~1700°C → 取 1200</li>
 *   <li>积雪 -10°C、冰 -5°C、水 20°C</li>
 *   <li>对流层温度递减率 6.5°C/km → 折算到 MC 高度</li>
 * </ul>
 */
public final class TemperatureSystem {

    // ==================================================================
    // 环境温度（按生物群系基准值）
    // ==================================================================

    /** 雪原 / 冰刺 */
    public static final double AMBIENT_SNOW = -10.0D;
    /** 针叶林 / 冷带 */
    public static final double AMBIENT_TAIGA = 5.0D;
    /** 森林 / 丘陵 */
    public static final double AMBIENT_FOREST = 18.0D;
    /** 平原 / 河流（基准） */
    public static final double AMBIENT_PLAINS = 20.0D;
    /** 丛林 / 沼泽 */
    public static final double AMBIENT_JUNGLE = 30.0D;
    /** 沙漠 / 恶地 */
    public static final double AMBIENT_DESERT = 45.0D;
    /** 下界 */
    public static final double AMBIENT_NETHER = 60.0D;
    /** 末地 */
    /** 末地（0.95.1：用户指定 20°C，不再按"虚空极寒"处理） */
    public static final double AMBIENT_END = 20.0D;
    /** 夜间降温幅度（无日照） */
    public static final double NIGHT_DROP = 5.0D;
    /** 每上升多少格降温 1°C（现实对流层递减 6.5°C/km，MC 一格按 1 米折算放大约 100 倍以可感知） */
    public static final double ALTITUDE_CELLS_PER_DEGREE = 100.0D;

    // ==================================================================
    // 方块温度
    // ==================================================================

    /** 岩浆（源 / 流动） */
    public static final double BLOCK_LAVA = 1100.0D;
    /** 火方块 */
    public static final double BLOCK_FIRE = 800.0D;
    /** 荧石 */
    public static final double BLOCK_GLOWSTONE = 850.0D;
    /** 火把（火焰小，比火方块低） */
    public static final double BLOCK_TORCH = 750.0D;
    /** 末地烛 */
    public static final double BLOCK_END_ROD = 400.0D;
    /** 红石火把（发光但热辐射低） */
    /** 红石火把（0.95.1：用户指定 200°C —— 比火把低得多，等效弱热源） */
    public static final double BLOCK_REDSTONE_TORCH = 200.0D;
    public static final double BLOCK_MAGMA = 400.0D;
    /** 熔炉（工作时） */
    public static final double BLOCK_FURNACE_LIT = 600.0D;
    /** 冰 */
    public static final double BLOCK_ICE = -5.0D;
    /** 浮冰 / 蓝冰 */
    public static final double BLOCK_PACKED_ICE = -15.0D;
    /** 雪块 / 雪层 */
    public static final double BLOCK_SNOW = -10.0D;
    /** 水 */
    public static final double BLOCK_WATER = 20.0D;
    /** 普通固体方块（石头/土/木等）—— 与地表同温 */
    public static final double BLOCK_ORDINARY = 20.0D;

    // ==================================================================
    // 实体温度
    // ==================================================================

    /** 玩家（核心体温） */
    public static final double ENTITY_PLAYER = 37.0D;
    /** 普通生物（僵尸/骷髅/动物） */
    public static final double ENTITY_MUNDANE = 36.0D;
    /** 烈焰人 */
    public static final double ENTITY_BLAZE = 500.0D;
    /** 岩浆怪 */
    public static final double ENTITY_MAGMA_CUBE = 300.0D;
    /** 恶魂（体内高温） */
    public static final double ENTITY_GHAST = 200.0D;
    /** 末地水晶（能量体，游戏内无现实对应） */
    /** 火箭 / 导弹发动机尾焰 */
    public static final double ENTITY_MISSILE_EXHAUST = 1200.0D;
    /** 热诱弹（镁燃烧） */
    public static final double ENTITY_FLARE = 1500.0D;
    /** 末影水晶：原热值 120，现在直接用摄氏度 */
    public static final double ENTITY_END_CRYSTAL = 600.0D;
    /** 火焰弹丸 */
    public static final double ENTITY_FIRE_PROJECTILE = 900.0D;
    // ===== 机械单位 / 装备（0.95.1 新增）=====

    /** 炮塔（电子设备 + 连续射击的枪管与伺服；1.03.12 用户要求参考武装直升机，取 500°C） */
    public static final double ENTITY_TURRET = 500.0D;
    /** 无畏机甲（大型动力炉 + 液压系统） */
    public static final double ENTITY_DREADNOUGHT = 180.0D;
    /** 科技枪武装直升机（涡轴发动机排气段） */
    public static final double ENTITY_HELICOPTER = 500.0D;
    /** FB 战斗机 Boss（1.13.3 用户指定：整机 800°C，红外导弹可追踪） */
    public static final double ENTITY_FB = 800.0D;
    /** 玩家佩戴喷气背包滑翔中（无动力，仅背包外壳散热）：37 + 5 */
    public static final double PLAYER_JETPACK_GLIDE_BONUS = 5.0D;
    /** 玩家动力加速中（尾焰包裹，整机被高温气流包住）：37 + 763 ≈ 800 */
    public static final double PLAYER_JETPACK_BOOST_BONUS = 763.0D;
    /** 着火中的加成 */
    public static final double BURNING_BONUS = 300.0D;

    // ==================================================================
    // 热成像映射（与光照亮度同构：0~15）
    // ==================================================================

    /** 映射到亮度档位时的温差上限（达到即满档 15） */
    public static final double BRIGHTNESS_FULL_DELTA = 400.0D;

    private TemperatureSystem() {
    }

    /** 科技枪武装直升机的类名（用字符串匹配，避免对 techguns NPC 包硬依赖） */
    private static final String HELICOPTER_CLASS = "techguns.entities.npcs.AttackHelicopter";

    /** 是否为科技枪的武装直升机（0.95.1） */
    private static boolean isTechgunsHelicopter(Entity entity) {
        return entity != null && HELICOPTER_CLASS.equals(entity.getClass().getName());
    }
    // ==================================================================
    // 查询 API
    // ==================================================================

    /**
     * 环境温度（°C）：生物群系基准 + 高度修正 + 昼夜修正。
     *
     * @param world 世界（下界/末地直接返回固定值）
     * @param pos   位置
     * @return 摄氏度
     */
    public static double ambient(World world, BlockPos pos) {
        if (world == null || pos == null) {
            return AMBIENT_PLAINS;
        }
        if (world.provider.getDimension() == -1) {
            return AMBIENT_NETHER;
        }
        if (world.provider.getDimension() == 1) {
            return AMBIENT_END;
        }

        double base;
        Biome biome = world.getBiome(pos);
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.SNOWY)) {
            base = AMBIENT_SNOW;
        } else if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.COLD)) {
            base = AMBIENT_TAIGA;
        } else if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.HOT)
                || BiomeDictionary.hasType(biome, BiomeDictionary.Type.SANDY)) {
            base = AMBIENT_DESERT;
        } else if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.JUNGLE)
                || BiomeDictionary.hasType(biome, BiomeDictionary.Type.SWAMP)) {
            base = AMBIENT_JUNGLE;
        } else if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.FOREST)) {
            base = AMBIENT_FOREST;
        } else {
            base = AMBIENT_PLAINS;
        }

        // 高度：每 ALTITUDE_CELLS_PER_DEGREE 格降 1°C（海平面 63 为基准）
        base -= (pos.getY() - 63) / ALTITUDE_CELLS_PER_DEGREE;

        // 昼夜：白天有日照，夜间降温
        if (!world.isDaytime()) {
            base -= NIGHT_DROP;
        }
        return base;
    }

    /** 环境温度（按实体所在位置） */
    public static double ambientAt(Entity entity) {
        if (entity == null) {
            return AMBIENT_PLAINS;
        }
        return ambient(entity.world, new BlockPos(entity.posX, entity.posY, entity.posZ));
    }

    /**
     * 固定温度方块（岩浆/火/光源/水/冰/雪）的温度（°C）；普通方块返回 {@link Double#NaN}。
     *
     * <p>1.03.11 抽出：大范围热源扫描只需要判断方块类型，不能对每个采样点都调
     * {@link #block(IBlockAccess, BlockPos)}（那会再查一次方块状态，还要算生态群系/高度/昼夜环境温度，
     * 代价极大）。同时补上此前遗漏的水（{@link #BLOCK_WATER} 常量定义了却一直没被用过）。</p>
     */
    public static double specialBlockTemperature(net.minecraft.block.Block b) {
        if (b == null) {
            return Double.NaN;
        }
        if (b == Blocks.LAVA || b == Blocks.FLOWING_LAVA) {
            return BLOCK_LAVA;
        }
        if (b == Blocks.FIRE) {
            return BLOCK_FIRE;
        }
        if (b == Blocks.GLOWSTONE) {
            return BLOCK_GLOWSTONE;
        }
        if (b == Blocks.TORCH) {
            return BLOCK_TORCH;
        }
        if (b == Blocks.END_ROD) {
            return BLOCK_END_ROD;
        }
        if (b == Blocks.REDSTONE_TORCH) {   // 1.12.2 红石火把是单方块 + LIT 属性，无独立 lit 方块
            return BLOCK_REDSTONE_TORCH;
        }
        if (b == Blocks.MAGMA) {
            return BLOCK_MAGMA;
        }
        if (b == Blocks.LIT_FURNACE) {
            return BLOCK_FURNACE_LIT;
        }
        if (b == Blocks.WATER || b == Blocks.FLOWING_WATER) {
            return BLOCK_WATER;
        }
        if (b == Blocks.ICE) {
            return BLOCK_ICE;
        }
        if (b == Blocks.PACKED_ICE) {
            return BLOCK_PACKED_ICE;
        }
        if (b == Blocks.SNOW || b == Blocks.SNOW_LAYER) {
            return BLOCK_SNOW;
        }
        if (b instanceof com.teamytz.tgceaddon.init.BlockHeatSource) {
            // 1.03.11：热源测试方块对导弹是恒定 1100°C（HeatSourceManager.BLOCK_HEAT），
            // 但温度系统之前不认识它 -> 热成像里显示成普通冷方块，前后不一致。
            return BLOCK_LAVA;
        }
        return Double.NaN;
    }

    /**
     * 方块温度（°C）。未特殊标记的方块取"与地表同温"，即该位置的 {@link #ambient}。
     */
    public static double block(net.minecraft.world.IBlockAccess world, BlockPos pos) {
        if (world == null || pos == null) {
            return BLOCK_ORDINARY;
        }
        IBlockState state = world.getBlockState(pos);
        if (state == null) {
            return BLOCK_ORDINARY;
        }
        double special = specialBlockTemperature(state.getBlock());
        if (!Double.isNaN(special)) {
            return special;
        }

        // 普通方块：与地表同温
        if (world instanceof World) {
            return ambient((World) world, pos);
        }
        // IBlockAccess 实例（如 ChunkCache）无法取维度/biome，用普通方块温度兜底
        return BLOCK_ORDINARY;
    }

    /**
     * 实体温度（°C）：按实体类型给基准值，再叠加状态修正。
     *
     * <p>状态修正：着火 +{@link #BURNING_BONUS}；加速飞行的玩家额外升温（体力产热）。</p>
     */
    public static double entity(Entity entity) {
        if (entity == null) {
            return ENTITY_MUNDANE;
        }
        double base;
        if (entity instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) entity;
            // 1.04.0 全新飞行机制（docs/13 v5）：
            // CUSTOM 温度 = 200 + 300·油门（滑翔=200，满油门=500）；
            // 普通喷气上升 = 400；非 CUSTOM 潜行滑翔 = 200；走路 = 37。
            double flightTemp = com.teamytz.tgceaddon.flight.FlightManager.getPlayerFlightTemperature(p);
            if (!Double.isNaN(flightTemp)) {
                base = flightTemp;
            } else {
                base = ENTITY_PLAYER;
                // 剧烈运动产热：冲刺 / 飞行加速时核心体温上浮
                if (p.isSprinting()) {
                    base += 1.5D;
                }
                if (p.isElytraFlying()) {
                    base += 3.0D;
                }
                // 旧验证版喷气背包（自定义飞行关闭时的兼容路径）
                if (com.teamytz.tgceaddon.item.ItemElytraJetpack.isActive(p)) {
                    if (com.teamytz.tgceaddon.item.ItemElytraJetpack.isBoosting(p)) {
                        base += PLAYER_JETPACK_BOOST_BONUS;
                    } else {
                        base += PLAYER_JETPACK_GLIDE_BONUS;
                    }
                }
            }
        } else if (entity instanceof com.teamytz.tgceaddon.entities.ITurretEntity) {
            // 0.95.1 / 1.03.11：炮塔是机械单位（电子设备 + 伺服 + 枪管），不是生物 36°C。
            // ⚠️ 用 ITurretEntity 而不是 EntityBaseTurret：BMPT 炮塔与罗兰炮塔直接继承 EntityCreature
            // 并实现 ITurretEntity，不是 EntityBaseTurret 的子类 —— 旧判定漏了这两类炮塔，它们一直按普通生物 36°C 处理。
            base = ENTITY_TURRET;
        } else if (entity instanceof com.teamytz.tgceaddon.entities.partner.EntityDreadnoughtPartner) {
            // 0.95.1：无畏机甲（动力炉 + 液压）
            base = ENTITY_DREADNOUGHT;
        } else if (isTechgunsHelicopter(entity)) {
            // 0.95.1：科技枪武装直升机（涡轴发动机排气）
            base = ENTITY_HELICOPTER;
        } else if (entity instanceof com.teamytz.tgceaddon.entities.EntityFB
                || entity instanceof com.teamytz.tgceaddon.entities.EntityWingman) {
            // 1.13.3：FB 战斗机（用户指定 800°C）；1.30.0：无人僚机温度与 FB 本体一致（同为 800°C，整机热源）
            base = ENTITY_FB;
        } else if (entity instanceof EntityBlaze) {
            base = ENTITY_BLAZE;
        } else if (entity instanceof EntityMagmaCube) {
            base = ENTITY_MAGMA_CUBE;
        } else if (entity instanceof net.minecraft.entity.monster.EntityGhast) {
            base = ENTITY_GHAST;
        } else if (entity instanceof EntityLivingBase) {
            base = ENTITY_MUNDANE;
        } else if (entity instanceof net.minecraft.entity.item.EntityEnderCrystal) {
            base = ENTITY_END_CRYSTAL;
        } else if (entity instanceof com.teamytz.tgceaddon.entities.EntityFlare) {
            // 1.03.1：热诱弹 —— 燃烧剂装药装在子弹里，热量比导弹尾焰还高
            base = ENTITY_FLARE;
        } else if (isMissileEntity(entity)) {
            // 1.03.1：各类导弹 / 热诱弹（卫星、Roland、IR、BMPT等）——
            // 尾部喷发反推团产生的高温气流，这是热成像里它们特别亮的岛体原因
            base = ENTITY_MISSILE_EXHAUST;
        } else {
            // 非生物实体默认按环境温度（它们本身不产热）
            base = ambientAt(entity);
        }

        if (entity.isBurning()) {
            base += BURNING_BONUS;
        }
        return base;
    }

    /**
     * 是否是各类导弹 / 热诱弹实体（1.03.1）。
     *
     * <p>用类名匹配而：本项目自己的导弹有多个（IRMissileProjectile、
     * RolandMissileProjectile、BMPTGuidedMissileProjectile 等），而技术枪自带的导弹族也同理。
     * 它们拟态的共同特征是类名里带 Missile。</p>
     */
    private static boolean isMissileEntity(Entity entity) {
        String n = entity.getClass().getSimpleName();
        return n.contains("Missile") || n.contains("Rocket");
    }

    /**
     * **相对环境的温差**（°C）—— 红外制导/热成像的判定量。
     *
     * <p>裸温差不代表可探测性：37°C 的人在 20°C 环境里温差 17°C 很显眼，
     * 在 45°C 沙漠里则几乎淹没在背景中。</p>
     */
    public static double deltaAboveAmbient(double temperature, double ambient) {
        return temperature - ambient;
    }

    /** 实体相对其所在环境的温差 */
    public static double entityDelta(Entity entity) {
        if (entity == null) {
            return 0.0D;
        }
        return entity(entity) - ambientAt(entity);
    }

    /**
     * 温差 → 热成像亮度档位（0~15，与光照等级同构）。
     *
     * <h3>0.98.1：从线性改为对数压缩</h3>
     * <p>线性映射（{@code delta/400}）在低温差段几乎无分辨率：人体 16°C 温差只有 0.6 档，
     * 炮塔 65°C 才 2.4 档 —— 热成像里一堆东西糊成同一片暗灰。</p>
     *
     * <p>纯物理的斯特藩-玻尔兹曼（辐射 ∝ T⁴）更极端：人体只剩 0.1 档（完全不可见），
     * 只有上千度的岩浆才亮 —— 虽然物理正确，但可玩性差。</p>
     *
     * <p>实测三条曲线后采用 <b>log1p 压缩</b>，兼顾可读性与层次：</p>
     * <pre>
     *   目标        ΔT       线性     T⁴      对数(本实现)
     *   僵尸/玩家   16°C     0.6档    0.1档    3.9档
     *   炮塔        65°C     2.4档    0.6档    8.1档
     *   无畏机甲    160°C    6.0档    2.3档   11.4档
     *   直升机      480°C   15.0档   15.0档   15.0档
     *   岩浆       1080°C   15.0档   15.0档   15.0档
     * </pre>
     *
     * <p>{@link #BRIGHTNESS_FULL_DELTA}（400°C）仍为满档参考点；
     * 温差 ≤ 0（比环境冷，如冰块）恒为 0。</p>
     */
    public static int toBrightness(double delta) {
        if (delta <= 0.0D) {
            return 0;
        }
        // log1p(x/10)：10°C 以下近似线性，以上逐步压缩，避免热源把动态范围吃满
        double ratio = Math.log1p(delta / 10.0D) / Math.log1p(BRIGHTNESS_FULL_DELTA / 10.0D);
        // 允许略微超过 1（超高温都封到满档），再 clamp 到 0~15
        return MathHelper.clamp((int) Math.round(Math.min(ratio, 1.15D) * 15.0D), 0, 15);
    }

    /**
     * 绝对温度 → lightmap 档位（0~15）。
     *
     * <h3>1.02.4：为什么不用「环境基准 + 温差」</h3>
     * <p>旧做法：{@code bright = 4 + toBrightness(温度 - 环境)}。下界环境 60°C时，
     * 所有生物（36°C）温差为负 → 档位恒为 4 → <b>和环境完全一样</b>，
     * 看不出任何形状；而岩浆/直升机/火把全挤在 15 档，也没层次。</p>
     *
     * <p>现在改为直接用<b>绝对温度</b>做 log 映射（从 -20°C 到 1200°C），
     * 这才是真实热成像的行为：温度决定亮度，与环境无关。</p>
     *
     * <pre>
     *   目标        温度      档位
     *   雪          -10°C    1
     *   冰           -5°C    2
     *   水/主世界环境  15~20°C  3
     *   生物体温      37°C    4
     *   下界环境      60°C    5
     *   无畏机甲      180°C   8
     *   火把        200°C   9
     *   直升机       500°C  12
     *   火          800°C  13
     *   岩浆        1100°C  15
     * </pre>
     */
    public static int toLightLevel(double celsius) {
        double t = Math.max(0.0D, celsius + 20.0D);
        double ratio = Math.log1p(t / 30.0D) / Math.log1p(1220.0D / 30.0D);
        // 1.02.8: 拉开低温段。小汤度 log 在 0~100C 投射得很密（下界环境 60C 与
        // 生物 36C 只差 1 档，而下界 lightmap 0 档底光就是 0.10）。
        // 幂函数把低温压向 0 档、高温保持满档，拉开对比。
        // 1.03.0: pow(1.35) 拉得太开，普通生物只有 3 档。恢复纯 log 曲线，
        // 生物回到 4 档（主世界环境 3 档）。
        // ratio = Math.pow(ratio, 1.35D);   // disabled in 1.03.0
        return MathHelper.clamp((int) Math.round(ratio * 15.0D), 0, 15);
    }

    /** 温度格式化（热成像仪 / 调试 HUD 用） */
    public static String format(double celsius) {
        return String.format("%.1f°C", celsius);
    }

    /** 温差格式化（带符号，便于看出比环境热还是冷） */
    public static String formatDelta(double delta) {
        return String.format("%+.1f°C", delta);
    }

    /**
     * 旧的抽象热值（0~200 无量纲）→ 摄氏度的粗映射，供迁移期兼容使用。
     *
     * <p>映射锚点：旧 100（玩家满热）= 37°C；旧 200（诱饵）= 1500°C；
     * 旧 0 = 环境温度。分段线性，仅用于把已有配置值平滑迁到新单位。</p>
     */
    public static double fromLegacyHeat(float legacyHeat) {
        if (legacyHeat <= 0.0F) {
            return AMBIENT_PLAINS;
        }
        float h = Math.min(legacyHeat, 200.0F);
        if (h <= 100.0F) {
            // 0~100 → 20~37°C
            return AMBIENT_PLAINS + (h / 100.0D) * (ENTITY_PLAYER - AMBIENT_PLAINS);
        }
        // 100~200 → 37~1500°C
        double t = (h - 100.0D) / 100.0D;
        return ENTITY_PLAYER + t * (ENTITY_FLARE - ENTITY_PLAYER);
    }
}
