package com.teamytz.tgceaddon.init;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.item.ItemBlueprint;
import com.teamytz.tgceaddon.item.ItemCannonShell;
import com.teamytz.tgceaddon.item.ItemAirToAirMissile;
import com.teamytz.tgceaddon.flight.FlightProfile;
import com.teamytz.tgceaddon.item.ItemRadarUpgrade;
import com.teamytz.tgceaddon.item.ItemFireControlUpgrade;
import com.teamytz.tgceaddon.item.ItemElytraJetpack;
import com.teamytz.tgceaddon.item.ItemFallShield;
import com.teamytz.tgceaddon.item.ItemFlare;
import com.teamytz.tgceaddon.item.ItemPureMandate;
import com.teamytz.tgceaddon.item.ItemStormShield;
import com.teamytz.tgceaddon.item.ItemTurretCard;
import com.teamytz.tgceaddon.item.ItemTurretUpgrade;
import com.teamytz.tgceaddon.item.ItemTurretModule;
import com.teamytz.tgceaddon.item.ItemTurretShell;
import com.teamytz.tgceaddon.item.weapon.ItemTestPistol;
import com.teamytz.tgceaddon.item.weapon.ItemTestBeamer;
import com.teamytz.tgceaddon.item.weapon.ItemChainsword;
import com.teamytz.tgceaddon.item.weapon.ItemBolter;
import com.teamytz.tgceaddon.item.weapon.ItemThunderHammer;
import com.teamytz.tgceaddon.item.weapon.ItemPowerSword;
import com.teamytz.tgceaddon.item.weapon.ItemOverloadMissileLauncher;
import com.teamytz.tgceaddon.item.weapon.ItemIRLauncher;
import com.teamytz.tgceaddon.item.weapon.ItemCommandLineMissileLauncher;
import com.teamytz.tgceaddon.item.weapon.ItemFlareLauncher;
import com.teamytz.tgceaddon.entities.projectiles.IRMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.AirToAirMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.OverloadGuidedMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.CommandLineMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.CommandLineMissileProjectileNuke;
import techguns.items.guns.ChargedProjectileSelector;
import techguns.items.guns.ProjectileSelector;
import techguns.TGItems;
import techguns.items.guns.ammo.AmmoType;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.registries.IForgeRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * 物品注册类
 */
@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class ModItems
{
    public static final List<Item> ITEMS = new ArrayList<>();

    // 测试手枪 - 完全复制科技枪的配置
    public static Item testPistol;
    // 链锯剑 - 套皮电锯
    public static Item chainsword;
    // 爆弹枪
    public static Item bolter;
    // 纯洁圣印 - 用于升级爆弹枪
    public static Item pureMandate;
    // 雷霆锤
    public static Item thunderhammer;
    // 动力剑
    public static Item powersword;
    // 风暴盾牌
    public static Item stormshield;
    // 蓝图物品 - 用于通用复制机
    public static Item blueprint;
    // 炮塔卡片 - 放入炮塔控制器生成炮塔实体
    public static Item turretCard;
    // 机炮炮弹 - BMPT 炮塔机炮弹药，在弹药输入槽被消耗
    public static Item cannonShell;
    // HE 高爆弹 - 普通炮塔弹药之一(命中爆炸,实体杀伤半径大,有下坠)
    public static Item heShell;
    // APFSDS 尾翼稳定脱壳穿甲弹 - 普通炮塔弹药之一(穿透生物与普通方块,高单体伤害,不爆炸)
    public static Item apfsdsShell;
    // 过载制导导弹发射器 - 发射受过载限制、可被躲避的制导导弹
    public static Item overloadMissileLauncher;
    // 鞘翅喷气背包 - 科技枪背部槽,提供鞘翅飞行+加速+热信号
    public static Item elytraJetpack;
    // 1.12.0：T1/T2 喷气背包（T3 为现有 elytraJetpack）
    public static Item elytraJetpackT1;
    public static Item elytraJetpackT2;
    // 坠落护身符 - Baubles 饰品,减免掉落/撞击伤害
    public static Item fallShield;
    // 指令线制导导弹发射器 - 直接发射,导弹跟随鼠标准星指向飞行
    public static Item commandLineMissileLauncher;
    // 炮塔升级卡 - 放入大型炮塔升级槽(原防护板槽位),提供炮塔升级能力
    public static Item turretUpgrade;
    // 红外热追踪导弹发射器 - 两段式:左键索敌锁定热源,再左键发射
    public static Item irMissileLauncher;
    // 热诱弹 - 消耗品,热诱弹发射器使用,诱骗红外热追踪导弹
    public static Item flare;
    // 热诱弹发射器 - 右键生成热诱弹(200 红外热值),消耗热诱弹
    public static Item flareLauncher;
    // 空对空导弹弹药(1.11.0): IR 发射器的 aam 变种
    public static Item airToAirMissile;
    // 测试光束枪 - 右键换挡(击晕/击杀/挖掘),套 NDR 模型;模式基类 GenericGunModeBase 的首个实例
    public static Item testBeamer;
    // 相位步枪（0.41.0）：取代测试光束枪，伤害类型为独立的「相位」
    public static Item phaserRifle;
    // 相位手枪（0.49.0）：与步枪同机制的单手版本
    public static Item phaserPistol;
    // 炮塔传感器模块(0.32.0):放入炮塔基座的升级槽,GUI 图标从黑白切彩色(索敌机制下一步实现)
    public static Item turretModuleRadar;
    public static Item turretModuleInfrared;
    public static Item turretModuleHmd;
    // 头显模块(1.05.0,取代原头瞄控制器):Baubles 头部槽基础模块,所有升级与 RWR 的前置
    public static Item headDisplay;
    // RWR 天线（0.51.0）：雷达告警接收机，依赖头瞄模块
    public static Item rwrAntenna;
    // 头显升级模块（1.05.0）：任意饰品栏（TRINKET），需头显模块
    public static Item thermalUpgrade;
    public static Item turretControlUpgrade;
    public static Item flightAssistUpgrade;
    // 1.13.0：空对空雷达升级 / 火控升级（均为头显模块 TRINKET 升级，互不相同）
    public static Item radarUpgrade;
    public static Item fireControlUpgrade;
    // 无畏机甲召唤器（v2 重建）
    public static Item dreadnoughtPartner;

    public static void init()
    {
        // 注册测试手枪 - 使用addToGunList=true的构造函数，自动添加到科技枪全局列表
        testPistol = registerItem(new ItemTestPistol("test_pistol"));
        // 注册链锯剑
        chainsword = registerItem(new ItemChainsword("chainsword"));
        // 注册爆弹枪
        bolter = registerItem(new ItemBolter("bolter"));
        // 注册纯洁圣印
        pureMandate = registerItem(new ItemPureMandate("pure_mandate"));
        ItemPureMandate.INSTANCE = (ItemPureMandate) pureMandate;
        // 注册雷霆锤
        thunderhammer = registerItem(new ItemThunderHammer("thunderhammer"));
        // 注册动力剑
        powersword = registerItem(new ItemPowerSword("powersword"));
        // 注册风暴盾牌
        stormshield = registerItem(new ItemStormShield("storm_shield"));
        // 注册蓝图物品
        blueprint = registerItem(new ItemBlueprint("blueprint"));
        // 注册炮塔卡片
        turretCard = registerItem(new ItemTurretCard("turret_card"));
        // 注册机炮炮弹
        cannonShell = registerItem(new ItemCannonShell("cannon_shell"));
        // 注册普通炮塔的两种炮弹（HE 高爆弹 / APFSDS 穿甲弹）
        heShell = registerItem(new ItemTurretShell("he_shell"));
        apfsdsShell = registerItem(new ItemTurretShell("apfsds_shell"));
        // 注册过载制导导弹发射器(锁定发射过载限制导弹)
        ChargedProjectileSelector<OverloadGuidedMissileProjectile> overloadSelector =
                new ChargedProjectileSelector<>(ModAmmoTypes.ROCKET_OVERLOAD,
                        new OverloadGuidedMissileProjectile.Factory());
        overloadMissileLauncher = registerItem(
                new ItemOverloadMissileLauncher("overload_missile_launcher", overloadSelector));
        // 注册鞘翅喷气背包(科技枪背部槽)
        elytraJetpack = registerItem(new ItemElytraJetpack("elytra_jetpack", FlightProfile.PLAYER_JETPACK_T3));
        // 1.12.0：T1/T2 飞行背包（T1 max25/min15，T2 max40/min20；T3 原背包 max80/min20）
        elytraJetpackT1 = registerItem(new ItemElytraJetpack("elytra_jetpack_t1", FlightProfile.PLAYER_JETPACK_T1));
        elytraJetpackT2 = registerItem(new ItemElytraJetpack("elytra_jetpack_t2", FlightProfile.PLAYER_JETPACK_T2));
        // 注册坠落护身符(Baubles 饰品)
        fallShield = registerItem(new ItemFallShield("fall_shield"));
        // 注册指令线制导导弹发射器(直接发射,跟随准星;支持核弹变体——装上核火箭即发射核导弹)
        @SuppressWarnings({"unchecked", "rawtypes"})
        ProjectileSelector cmdSelector = new ProjectileSelector(ModAmmoTypes.ROCKETS_WITH_NUKE,
                new CommandLineMissileProjectile.Factory(),
                new CommandLineMissileProjectileNuke.Factory());
        commandLineMissileLauncher = registerItem(
                new ItemCommandLineMissileLauncher("command_line_missile_launcher", cmdSelector));
        // 注册炮塔升级卡(单一通用卡片:装入升级槽即解锁当前炮塔的专属强化)
        turretUpgrade = registerItem(new ItemTurretUpgrade("turret_upgrade"));
        // 注册空对空导弹弹药(1.11.0): IR 发射器独立弹药类型 default=火箭弹 / aam=空对空导弹
        airToAirMissile = registerItem(new ItemAirToAirMissile("air_to_air_missile"));
        ModAmmoTypes.IR_MISSILES = new AmmoType(TGItems.ROCKET);
        ModAmmoTypes.IR_MISSILES.addVariant("aam", new ItemStack(airToAirMissile));
        // 注册红外热追踪导弹发射器(两段式锁定发射)
        @SuppressWarnings({"unchecked", "rawtypes"})
        ProjectileSelector irSelector = new ProjectileSelector(ModAmmoTypes.IR_MISSILES,
                new IRMissileProjectile.Factory(),
                new AirToAirMissileProjectile.Factory());
        irMissileLauncher = registerItem(
                new ItemIRLauncher("ir_missile_launcher", irSelector));
        // 注册热诱弹(消耗品,诱骗红外导弹)
        flare = registerItem(new ItemFlare("flare"));
        // 注册热诱弹发射器(右键生成热诱弹,消耗热诱弹)
        flareLauncher = registerItem(new ItemFlareLauncher("flare_launcher"));
        // 注册测试光束枪(0.29.0):右键换挡 击晕/击杀/挖掘,套科技枪 Nuclear Death Ray 的模型与贴图
        testBeamer = registerItem(new ItemTestBeamer("test_beamer"));
        // 相位步枪：同机制，独立「相位」伤害类型 + 新模型/贴图（按档位切换 geardisplay）
        phaserRifle = registerItem(new com.teamytz.tgceaddon.item.weapon.ItemPhaserRifle("phaser_rifle"));
        // 测试光束枪退居幕后：不再出现在创造栏（相位步枪取代它）
        testBeamer.setCreativeTab(null);
        phaserPistol = registerItem(new com.teamytz.tgceaddon.item.weapon.ItemPhaserPistol("phaser_pistol"));
        // 注册炮塔传感器模块(0.32.0):雷达 / 红外 / 头瞄 —— 放进炮塔基座升级槽后 GUI 图标切彩色
        turretModuleRadar = registerItem(new ItemTurretModule("turret_module_radar",
                com.teamytz.tgceaddon.entities.TurretModule.RADAR));
        turretModuleInfrared = registerItem(new ItemTurretModule("turret_module_infrared",
                com.teamytz.tgceaddon.entities.TurretModule.INFRARED));
        turretModuleHmd = registerItem(new ItemTurretModule("turret_module_hmd",
                com.teamytz.tgceaddon.entities.TurretModule.HMD));
        // 注册头显模块(1.05.0，注册名沿用 head_tracker 兼容旧存档/贴图):Baubles 头部槽
        headDisplay = registerItem(new com.teamytz.tgceaddon.item.ItemHeadDisplay("head_tracker"));
        rwrAntenna = registerItem(new com.teamytz.tgceaddon.item.ItemRWR(com.teamytz.tgceaddon.item.ItemRWR.NAME));
        dreadnoughtPartner = registerItem(new com.teamytz.tgceaddon.item.ItemDreadnoughtPartner());
        // 头显升级模块（注册名沿用 thermal_imager 兼容旧存档）
        thermalUpgrade = registerItem(new com.teamytz.tgceaddon.item.ItemThermalUpgrade("thermal_imager"));
        turretControlUpgrade = registerItem(new com.teamytz.tgceaddon.item.ItemTurretControlUpgrade("turret_control_upgrade"));
        flightAssistUpgrade = registerItem(new com.teamytz.tgceaddon.item.ItemFlightAssistUpgrade("flight_assist_upgrade"));
        radarUpgrade = registerItem(new ItemRadarUpgrade("radar_upgrade"));
        fireControlUpgrade = registerItem(new ItemFireControlUpgrade("fire_control_upgrade"));
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event)
    {
        IForgeRegistry<Item> registry = event.getRegistry();
        for (Item item : ITEMS)
        {
            registry.register(item);
        }
    }

    @SideOnly(Side.CLIENT)
    public static void registerModels()
    {
        for (Item item : ITEMS)
        {
            if (item instanceof ItemTestPistol)
            {
                ((ItemTestPistol) item).registerModel();
            }
            else if (item instanceof ItemChainsword)
            {
                ((ItemChainsword) item).registerModel();
            }
            else if (item instanceof ItemBolter)
            {
                ((ItemBolter) item).registerModel();
            }
            else if (item instanceof ItemPureMandate)
            {
                ((ItemPureMandate) item).registerModel();
            }
            else if (item instanceof ItemThunderHammer)
            {
                ((ItemThunderHammer) item).registerModel();
            }
            else if (item instanceof ItemPowerSword)
            {
                ((ItemPowerSword) item).registerModel();
            }
            else if (item instanceof ItemStormShield)
            {
                // 盾牌需要调用 initModel() 来设置原版盾牌的 inventory 模型
                // 实际渲染由 ItemRenderHack 注册的 IItemRenderer 处理
                ((ItemStormShield) item).initModel();
            }
            else if (item instanceof ItemBlueprint)
            {
                // 所有蓝图物品使用同一个模型
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":blueprint", "inventory"));
            }
            else if (item instanceof ItemTurretCard)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":turret_card", "inventory"));
            }
            else if (item instanceof ItemCannonShell)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":cannon_shell", "inventory"));
            }
            else if (item instanceof ItemTurretShell)
            {
                // 普通炮塔弹药：模型名与注册名同名（he_shell / apfsds_shell）
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":" + item.getRegistryName().getResourcePath(), "inventory"));
            }
            else if (item instanceof ItemOverloadMissileLauncher)
            {
                ((ItemOverloadMissileLauncher) item).registerModel();
            }
            else if (item instanceof ItemElytraJetpack)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":" + item.getRegistryName().getResourcePath(), "inventory"));
            }
            else if (item instanceof ItemFallShield)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":fall_shield", "inventory"));
            }
            else if (item instanceof ItemCommandLineMissileLauncher)
            {
                ((ItemCommandLineMissileLauncher) item).registerModel();
            }
            else if (item instanceof ItemTurretUpgrade)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":turret_upgrade", "inventory"));
            }
            else if (item instanceof ItemTurretModule)
            {
                // 传感器模块：各自用 items/turret_module_radar|infrared|hmd 的图标
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(item.getRegistryName(), "inventory"));
            }
            else if (item instanceof com.teamytz.tgceaddon.item.ItemThermalUpgrade)
            {
                // 热成像升级（1.05.0）：沿用 thermal_imager 模型/占位贴图
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":thermal_imager", "inventory"));
            }
            else if (item instanceof com.teamytz.tgceaddon.item.ItemHeadDisplay)
            {
                // 头显模块：沿用 head_tracker 3D 模型
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":head_tracker", "inventory"));
            }
            else if (item instanceof com.teamytz.tgceaddon.item.ItemTurretControlUpgrade)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":turret_control_upgrade", "inventory"));
            }
            else if (item instanceof com.teamytz.tgceaddon.item.ItemFlightAssistUpgrade)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":flight_assist_upgrade", "inventory"));
            }
            else if (item instanceof ItemRadarUpgrade)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":radar_upgrade", "inventory"));
            }
            else if (item instanceof ItemFireControlUpgrade)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":fire_control_upgrade", "inventory"));
            }
            else if (item instanceof ItemIRLauncher)
            {
                ((ItemIRLauncher) item).registerModel();
            }
            else if (item instanceof ItemAirToAirMissile)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":air_to_air_missile", "inventory"));
            }
            else if (item instanceof com.teamytz.tgceaddon.item.ItemDreadnoughtPartner)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":dreadnought_partner", "inventory"));
            }
            else if (item instanceof com.teamytz.tgceaddon.item.ItemRWR)
            {
                // RWR 天线（0.51.0）：3D 模型（models/item/rwr_antenna.json）
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":rwr_antenna", "inventory"));
            }
            else if (item instanceof ItemFlare)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":flare", "inventory"));
            }
            else if (item instanceof ItemFlareLauncher)
            {
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":flare_launcher", "inventory"));
            }
            else if (item instanceof ItemTestBeamer)
            {
                // 与链锯剑同款：inventory 图标走 JSON 模型，实际持握/GUI 外观由
                // ClientProxy.registerItemRenderers 里注册的 RenderGunBase90 + ModelNDR（NDR 模型）渲染
                ModelLoader.setCustomModelResourceLocation(item, 0,
                    new ModelResourceLocation(TGCEAddon.MODID + ":test_beamer", "inventory"));
            }
        }
    }

    private static <T extends Item> T registerItem(T item)
    {
        ITEMS.add(item);
        return item;
    }
}
