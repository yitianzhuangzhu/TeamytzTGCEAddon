package com.teamytz.tgceaddon.proxy;

import com.teamytz.tgceaddon.TGCEAddon;
import com.teamytz.tgceaddon.client.models.armor.ModelStormShield;
import com.teamytz.tgceaddon.client.models.machines.ModelLaserTurret;
import com.teamytz.tgceaddon.client.models.machines.ModelLaserTurretMark1;
import com.teamytz.tgceaddon.client.models.machines.ModelLightningTurret;
import com.teamytz.tgceaddon.client.render.entities.RenderM1Turret;
import com.teamytz.tgceaddon.client.models.machines.ModelTurret;
import com.teamytz.tgceaddon.client.render.entities.RenderBMPTTurret;
import com.teamytz.tgceaddon.client.render.entities.RenderBaseTurret;
import com.teamytz.tgceaddon.client.render.entities.RenderMuzzleLight;
import com.teamytz.tgceaddon.client.render.entities.RenderRolandTurret;
import com.teamytz.tgceaddon.client.render.entities.projectiles.RenderBoltProjectile;
import com.teamytz.tgceaddon.client.render.entities.projectiles.RenderCannonShellProjectile;
import com.teamytz.tgceaddon.client.render.entities.projectiles.RenderHEShellProjectile;
import com.teamytz.tgceaddon.client.render.entities.projectiles.RenderAPFSDSShellProjectile;
import com.teamytz.tgceaddon.client.render.entities.projectiles.RenderRolandNukeMissile;
import com.teamytz.tgceaddon.client.render.item.RenderBolter;
import com.teamytz.tgceaddon.client.render.item.RenderChainsword;
import com.teamytz.tgceaddon.client.render.item.RenderThunderHammer;
import com.teamytz.tgceaddon.client.render.item.RenderPowerSword;
import com.teamytz.tgceaddon.client.render.item.RenderStormShield;
import com.teamytz.tgceaddon.entities.EntityBaseTurret;
import com.teamytz.tgceaddon.entities.EntityBMPTTurret;
import com.teamytz.tgceaddon.entities.EntityLaserTurret;
import com.teamytz.tgceaddon.entities.EntityLaserTurretMark1;
import com.teamytz.tgceaddon.entities.EntityLightningTurret;
import com.teamytz.tgceaddon.entities.EntityM1Turret;
import com.teamytz.tgceaddon.entities.EntityMuzzleLight;
import com.teamytz.tgceaddon.entities.EntityRolandTurret;
import com.teamytz.tgceaddon.entities.EntityTurret;
import com.teamytz.tgceaddon.entities.projectiles.BMPTGuidedMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.BoltProjectile;
import com.teamytz.tgceaddon.entities.projectiles.CannonShellProjectile;
import com.teamytz.tgceaddon.entities.projectiles.APFSDSShellProjectile;
import com.teamytz.tgceaddon.entities.projectiles.HEShellProjectile;
import com.teamytz.tgceaddon.entities.projectiles.OverloadGuidedMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.CommandLineMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.IRMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.AirToAirMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.RolandMissileProjectile;
import com.teamytz.tgceaddon.entities.projectiles.RolandMissileProjectileNuke;
import com.teamytz.tgceaddon.entities.projectiles.TurretLaserBeamProjectile;
import com.teamytz.tgceaddon.entities.projectiles.TurretOverloadLaserBeamProjectile;
import com.teamytz.tgceaddon.entities.projectiles.ModeBeamProjectile;
import com.teamytz.tgceaddon.entities.projectiles.CommandLineMissileProjectileNuke;
import com.teamytz.tgceaddon.init.ModItems;
import com.teamytz.tgceaddon.item.ItemStormShield;
import com.teamytz.tgceaddon.item.weapon.ItemChainsword;
import com.teamytz.tgceaddon.item.weapon.ItemThunderHammer;
import com.teamytz.tgceaddon.item.weapon.ItemPowerSword;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import com.teamytz.tgceaddon.item.weapon.ItemLockOnWeapon;
import techguns.client.render.ItemRenderHack;
import techguns.client.render.item.GunAnimation;
import techguns.client.render.item.RenderItemBase;
import techguns.client.render.item.RenderGunBase90;
import techguns.client.render.fx.ScreenEffect;
import techguns.client.render.entities.projectiles.RenderRocketProjectile;
import techguns.client.models.guns.ModelGuidedMissileLauncher;
import techguns.client.models.guns.ModelNDR;
import techguns.client.render.entities.projectiles.RenderNDRProjectile;
import techguns.client.render.AdditionalSlotRenderRegistry;
import techguns.client.render.RenderAdditionalSlotItem;
import com.teamytz.tgceaddon.client.models.armor.ModelElytraJetpack;

@Mod.EventBusSubscriber(modid = TGCEAddon.MODID)
public class ClientProxy extends CommonProxy
{
    @Override
    public void preInit(FMLPreInitializationEvent event)
    {
        super.preInit(event);
        // 0.91.0：加载**本 mod 自己的**粒子 FX 配置（曳光尾迹）。
        // Techguns 的 TGFX.loadFXList() 只硬编码扫描 /assets/techguns/particles/，
        // 但 loadFXListFile(String) 是 public，内部用 TGFX.class.getResourceAsStream(绝对路径)，
        // 走的是游戏 classloader → 能读到我们 jar 里的资源。
        try {
            int fxBefore = techguns.client.particle.TGFX.FXList.size();
            techguns.client.particle.TGFX.loadFXListFile("/assets/tgceaddon/particles/tracer.txt");
            // 1.14.9：热诱弹白烟粒子配置也必须显式加载（Techguns 只自动加载 techguns 自己目录）
            techguns.client.particle.TGFX.loadFXListFile("/assets/tgceaddon/particles/flare_smoke.txt");
            // 1.19.0：核弹冲击波翻滚云团（docs/18；tgce_shockcloud / tgce_shockdust）
            techguns.client.particle.TGFX.loadFXListFile("/assets/tgceaddon/particles/nuke_shockcloud.txt");
            int fxAfter = techguns.client.particle.TGFX.FXList.size();
            StringBuilder mine = new StringBuilder();
            for (String k : techguns.client.particle.TGFX.FXList.keySet()) {
                if (k.toLowerCase().startsWith("tgce")) {
                    mine.append(k).append(' ');
                }
            }
            com.teamytz.tgceaddon.TGCEAddon.getLogger().info(
                    "[曳光] FX 解析：前 {} 条 / 后 {} 条（新增 {}）；本mod=[{}]；可用={}",
                    fxBefore, fxAfter, (fxAfter - fxBefore), mine.toString().trim(),
                    techguns.client.particle.TGFX.FXList.containsKey("tgce_tracer")
                            + "，flare=" + techguns.client.particle.TGFX.FXList.containsKey("tgce_flare_smoke"));
        } catch (Throwable t) {
            com.teamytz.tgceaddon.TGCEAddon.getLogger().error("[曳光] FX 配置加载失败", t);
        }
        // 1.24.4：动态光源 Actinium 适配（无 OptiFine 时的替代动态光源）
        // 本模组全部动态光源走 EntityMuzzleLight；Actinium 存在时注册其专属 DynamicLightHandler。
        // 未安装 Actinium 时不加载 compat 类，OptiFine 路线保持原样。
        if (net.minecraftforge.fml.common.Loader.isModLoaded("actinium")) {
            try {
                com.teamytz.tgceaddon.client.ActiniumDynamicLightsCompat.register();
            } catch (Throwable t) {
                com.teamytz.tgceaddon.TGCEAddon.getLogger().error("[动态光源] Actinium 适配注册失败（不影响 OptiFine 路线）", t);
            }
        } else {
            com.teamytz.tgceaddon.TGCEAddon.getLogger().info("[动态光源] 未检测到 Actinium：动态光源仅由 OptiFine（若安装）提供");
        }
        // 注册炮塔基座 TESR（master 形成后渲染炮塔底座大模型）
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(
                com.teamytz.tgceaddon.tileentities.TurretBaseTileEntMaster.class,
                new com.teamytz.tgceaddon.client.render.tileentities.RenderTurretBase());
        // 头瞄控制器键位（0.33.0）：玩家可在「控制 → 按键绑定」里改成自己习惯的键
        keyHmdToggle = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.hmd_toggle", org.lwjgl.input.Keyboard.KEY_V, "key.categories.tgceaddon");
        keyHmdFire = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.hmd_fire", org.lwjgl.input.Keyboard.KEY_R, "key.categories.tgceaddon");
        // 热成像视角开关（0.96.0）：默认 B，头瞄已占 V
        keyThermalToggle = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.thermal_toggle", org.lwjgl.input.Keyboard.KEY_B, "key.categories.tgceaddon");
        // 1.13.0：火控升级锁定/切换目标（默认 X）
        keyFireControlLock = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.fire_control_lock", org.lwjgl.input.Keyboard.KEY_X, "key.categories.tgceaddon");
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyHmdToggle);
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyHmdFire);
        // registerEntityRenderers() 在父类中被调用
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyThermalToggle);
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyFireControlLock);

        // ===== 全新飞行机制（docs/13 v5 Phase 1）键位 =====
        // F：同一个键空中进入/退出 CUSTOM；C：按住自由观察；Shift：油门增加；Z：油门减小
        keyFlightToggle = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.flight_toggle", org.lwjgl.input.Keyboard.KEY_F, "key.categories.tgceaddon");
        keyFlightFreeLook = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.flight_freelook", org.lwjgl.input.Keyboard.KEY_C, "key.categories.tgceaddon");
        keyFlightThrottleUp = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.flight_throttle_up", org.lwjgl.input.Keyboard.KEY_LSHIFT, "key.categories.tgceaddon");
        keyFlightThrottleDown = new net.minecraft.client.settings.KeyBinding(
                "key.tgceaddon.flight_throttle_down", org.lwjgl.input.Keyboard.KEY_Z, "key.categories.tgceaddon");
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyFlightToggle);
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyFlightFreeLook);
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyFlightThrottleUp);
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(keyFlightThrottleDown);
        // 飞行客户端主循环（客户端专用事件处理器）
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(
                new com.teamytz.tgceaddon.flight.client.ClientFlightHandler());
    }

    // ===== 头瞄控制器键位（0.33.0）=====
    public static net.minecraft.client.settings.KeyBinding keyHmdToggle;
    /** 热成像视角开关（0.96.0） */
    public static net.minecraft.client.settings.KeyBinding keyThermalToggle;
    /** 火控升级锁定/切换目标（默认 X） */
    public static net.minecraft.client.settings.KeyBinding keyFireControlLock;
    public static net.minecraft.client.settings.KeyBinding keyHmdFire;
    /** 飞行激活/退出（默认 F） */
    public static net.minecraft.client.settings.KeyBinding keyFlightToggle;
    /** 自由观察（默认 C） */
    public static net.minecraft.client.settings.KeyBinding keyFlightFreeLook;
    /** 油门增加（默认 Shift）；CUSTOM 中同时屏蔽原版潜行 */
    public static net.minecraft.client.settings.KeyBinding keyFlightThrottleUp;
    /** 油门减小（默认 Z） */
    public static net.minecraft.client.settings.KeyBinding keyFlightThrottleDown;

    /**
     * 键位输入：开关头瞄控制 / 手动开火。
     * 只发请求包，实际校验与执行都在服务端（{@code HeadTrackerControl}）。
     */
    @SubscribeEvent
    public static void onKeyInput(net.minecraftforge.fml.common.gameevent.InputEvent.KeyInputEvent event) {
        if (keyHmdToggle != null && keyHmdToggle.isPressed()) {
            com.teamytz.tgceaddon.network.PacketHandler.sendToServer(
                    new com.teamytz.tgceaddon.network.HMDToggleMessage());
        }
        // 热成像视角开关（0.96.0）：纯客户端，不发包
        if (keyThermalToggle != null && keyThermalToggle.isPressed()) {
            com.teamytz.tgceaddon.client.ThermalClientState.toggle();
        }
        // 1.13.0：火控升级锁定/切换目标（服务端校验饰品并选择雷达目标）
        if (keyFireControlLock != null && keyFireControlLock.isPressed()) {
            com.teamytz.tgceaddon.network.PacketHandler.sendToServer(
                    new com.teamytz.tgceaddon.network.FireControlLockMessage());
        }
        // 全新飞行机制：F 键空中切换 CUSTOM/OFF
        if (keyFlightToggle != null && keyFlightToggle.isPressed()) {
            com.teamytz.tgceaddon.flight.client.ClientFlightHandler.onActivationKey();
        }
        // 开火是"按住连射"，见 onClientTick；这里不处理
    }

    /** 按住开火键时每 {@link #FIRE_INTERVAL_TICKS} tick 发一次请求（实际射速由各炮塔冷却决定） */
    private static final int FIRE_INTERVAL_TICKS = 2;
    private static int holdFireTicks = 0;

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.fml.common.gameevent.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) {
            return;
        }
        if (keyHmdFire == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        boolean holding = mc.currentScreen == null && keyHmdFire.isKeyDown();
        if (holding) {
            if (++holdFireTicks >= FIRE_INTERVAL_TICKS) {
                holdFireTicks = 0;
                com.teamytz.tgceaddon.network.PacketHandler.sendToServer(
                        new com.teamytz.tgceaddon.network.HMDFireMessage());
            }
        } else {
            holdFireTicks = 0;
        }
    }
    
    @Override
    protected void registerEntityRenderers() {
        TGCEAddon.getLogger().info("注册实体渲染器...");
        // 注册爆弹投射物渲染器
        RenderingRegistry.registerEntityRenderingHandler(BoltProjectile.class, RenderBoltProjectile::new);
        // M1 机枪专用弹药：与科技枪普通子弹同款 billboard 渲染（0.94.0）
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.projectiles.M1BulletProjectile.class,
                techguns.client.render.entities.projectiles.RenderGenericProjectile::new);
        // 注册机炮炮弹投射物渲染器
        RenderingRegistry.registerEntityRenderingHandler(CannonShellProjectile.class, RenderCannonShellProjectile::new);
        // 注册 BMPT 炮塔实体渲染器
        RenderingRegistry.registerEntityRenderingHandler(EntityBMPTTurret.class, RenderBMPTTurret::new);
        // 注册过载制导导弹渲染器(复用科技枪火箭渲染)
        RenderingRegistry.registerEntityRenderingHandler(OverloadGuidedMissileProjectile.class, RenderRocketProjectile::new);
        // 注册指令线制导导弹渲染器(复用科技枪火箭渲染)
        RenderingRegistry.registerEntityRenderingHandler(CommandLineMissileProjectile.class, RenderRocketProjectile::new);
        // 注册红外热追踪导弹渲染器(复用科技枪火箭渲染)
        RenderingRegistry.registerEntityRenderingHandler(IRMissileProjectile.class, RenderRocketProjectile::new);
        RenderingRegistry.registerEntityRenderingHandler(AirToAirMissileProjectile.class, RenderRocketProjectile::new);
        // 注册罗兰防空炮塔实体渲染器
        RenderingRegistry.registerEntityRenderingHandler(EntityRolandTurret.class, RenderRolandTurret::new);
        // 注册罗兰指令线导弹渲染器(复用科技枪火箭渲染)
        RenderingRegistry.registerEntityRenderingHandler(RolandMissileProjectile.class, RenderRocketProjectile::new);
        // 1.14.0：FB 空对空雷达弹
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.projectiles.A2ARadarMissileProjectile.class,
                RenderRocketProjectile::new);
        // 1.14.4：FB 机炮子弹
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.projectiles.FBCannonBulletProjectile.class,
                techguns.client.render.entities.projectiles.RenderAdvancedBulletProjectile::new);
        // 注册罗兰核导弹渲染器(科技枪核火箭贴图)
        RenderingRegistry.registerEntityRenderingHandler(RolandMissileProjectileNuke.class, RenderRolandNukeMissile::new);
        // 注册玩家指令线核导弹渲染器(科技枪核火箭贴图)
        RenderingRegistry.registerEntityRenderingHandler(CommandLineMissileProjectileNuke.class, RenderRolandNukeMissile::new);
        // 注册 BMPT 制导导弹渲染器(复用科技枪火箭渲染)
        RenderingRegistry.registerEntityRenderingHandler(BMPTGuidedMissileProjectile.class, RenderRocketProjectile::new);
        // 注册动态光源实体渲染器(不渲染任何东西,只作为 OptiFine 动态光源载体)
        RenderingRegistry.registerEntityRenderingHandler(EntityMuzzleLight.class, RenderMuzzleLight::new);
        // 1.14.9：热诱弹实体本体不渲染（只显示 TGCE_FLARE_SMOKE 白烟粒子系统）。
        // 注册空渲染器，避免部分环境对无渲染器实体画白色方块。
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.EntityFlare.class,
                com.teamytz.tgceaddon.client.render.entities.RenderFlareInvisible::new);

        // ===== 0.21.0 新炮塔渲染器 =====
        // 通用渲染器 RenderBaseTurret:传入模型 + 贴图 + 模型上移像素数。
        // 上移像素取 EntityBaseTurret.RENDER_TRANSLATE_PX(=25)，与实体的炮口坐标换算共用同一常量，
        // 避免两处各写一个数字而失配（配合实体锚点 +17/16，模型底部落在 master 上方 1.125 格）。
        RenderingRegistry.registerEntityRenderingHandler(EntityTurret.class,
                rm -> new RenderBaseTurret<>(rm, new ModelTurret(), tex("turret"), EntityBaseTurret.RENDER_TRANSLATE_PX));
        RenderingRegistry.registerEntityRenderingHandler(EntityLaserTurret.class,
                rm -> new RenderBaseTurret<>(rm, new ModelLaserTurret(), tex("laser_turret"), EntityBaseTurret.RENDER_TRANSLATE_PX));
        RenderingRegistry.registerEntityRenderingHandler(EntityLaserTurretMark1.class,
                rm -> new RenderBaseTurret<>(rm, new ModelLaserTurretMark1(), tex("laser_turret_mark1"), EntityBaseTurret.RENDER_TRANSLATE_PX));
        RenderingRegistry.registerEntityRenderingHandler(EntityLightningTurret.class,
                rm -> new RenderBaseTurret<>(rm, new ModelLightningTurret(), tex("lightning_turret"), EntityBaseTurret.RENDER_TRANSLATE_PX));
        // M1 主战坦克炮塔（0.30.0）：专用渲染器（主炮俯仰 + 机枪方向机/高低 + 主炮后坐力 四通道）
        RenderingRegistry.registerEntityRenderingHandler(EntityM1Turret.class, RenderM1Turret::new);

        // 激光炮塔 Mk.1 的光束弹丸：复用科技枪的激光光束渲染器（子类是 LaserProjectile，渲染器泛型兼容）
        RenderingRegistry.registerEntityRenderingHandler(TurretLaserBeamProjectile.class,
                techguns.client.render.entities.projectiles.RenderLaserProjectile::new);
        RenderingRegistry.registerEntityRenderingHandler(TurretOverloadLaserBeamProjectile.class,
                techguns.client.render.entities.projectiles.RenderLaserProjectile::new);

        // 普通炮塔的两种炮弹（0.27.0）：用实体模型画弹丸本身（科技枪画火箭弹的那套做法）
        RenderingRegistry.registerEntityRenderingHandler(HEShellProjectile.class, RenderHEShellProjectile::new);
        RenderingRegistry.registerEntityRenderingHandler(APFSDSShellProjectile.class, RenderAPFSDSShellProjectile::new);
        // 会穿过树叶的普通子弹（0.36.0，M1 机枪用）。0.71.4：**按源类型分派**，外观保持原样。
        //   普通子弹（黄色）→ PenetratingBulletProjectile + RenderGenericProjectile
        //   高级子弹（蓝色）→ PenetratingAdvancedBulletProjectile + RenderAdvancedBulletProjectile
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.projectiles.PenetratingBulletProjectile.class,
                techguns.client.render.entities.projectiles.RenderGenericProjectile::new);
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.projectiles.PenetratingAdvancedBulletProjectile.class,
                techguns.client.render.entities.projectiles.RenderAdvancedBulletProjectile::new);
        // 机炮弹：复用爆弹模型渲染器（0.79.0）
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.projectiles.GatlingBoltProjectile.class,
                RenderBoltProjectile::new);
        // 相位光束弹丸（0.48.0）：改用自定义渲染器 —— **只画中间射线**，
        // 去掉科技枪 RenderNDRProjectile 自带的一圈圈螺旋缠绕带
        RenderingRegistry.registerEntityRenderingHandler(ModeBeamProjectile.class,
                com.teamytz.tgceaddon.client.render.entities.RenderModeBeam::new);

        // 无畏机甲伙伴（v2 重建 M1）：GeckoLib 动画渲染器
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.partner.EntityDreadnoughtPartner.class,
                com.teamytz.tgceaddon.client.render.entity.DreadnoughtRenderer::new);
        // 1.13.2：FB 战斗机 Boss（GeckoLib 模型，Phase A 靶机）
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.EntityFB.class,
                com.teamytz.tgceaddon.client.render.entity.FB1Renderer::new);
        // 1.29.0：FB 无人僚机（GeckoLib 同款模型，三种材质）
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.EntityWingman.class,
                com.teamytz.tgceaddon.client.render.entity.WingmanRenderer::new);
        // 1.30.0：僚机机背激光（复用科技枪激光光柱渲染器，laserWidth 放大 4 倍）
        RenderingRegistry.registerEntityRenderingHandler(
                com.teamytz.tgceaddon.entities.projectiles.WingmanLaserProjectile.class,
                com.teamytz.tgceaddon.client.render.entities.RenderWingmanLaser::new);

        TGCEAddon.getLogger().info("实体渲染器注册完成");
    }

    /** 炮塔实体贴图路径:textures/entities/&lt;name&gt;.png */
    private static net.minecraft.util.ResourceLocation tex(String name) {
        return new net.minecraft.util.ResourceLocation(TGCEAddon.MODID, "textures/entities/" + name + ".png");
    }
    
    @Override
    public void init(FMLInitializationEvent event)
    {
        super.init(event);  // 调用父类的 init，它会调用 registerItemRenderers()
    }
    
    /**
     * 在 ModelRegistryEvent 期间注册所有物品模型
     * ModelLoader.setCustomModelResourceLocation 必须在此事件期间调用
     */
    @SubscribeEvent
    public static void registerModels(ModelRegistryEvent event) {
        ModItems.registerModels();
    }
    
    @Override
    protected void registerItemRenderers() {
        ItemRenderHack.registerItemRenderer(ItemChainsword.INSTANCE,
                new RenderChainsword().setBaseTranslation(0.0f, 0.1f, RenderItemBase.SCALE - 0.09f)
                        .setBaseScale(0.95f).setGUIScale(0.45f).setTransformTranslations(new float[][]{
                                {0.2f, 0.1f, 0.05f}, //第三人称的参数
                                {0.1f, 0.1f, 0.04f},
                                {0.03f, 0.01f, 0f},
                                {0f, 0f, 0f},
                                {-0.07f, -0.03f, -0.11f}
                        }));
        
        ItemRenderHack.registerItemRenderer(ModItems.bolter,
                new RenderBolter().setBaseTranslation(RenderItemBase.SCALE * 0.5f, -0.1f, 0)
                        .setBaseScale(1.0f).setGUIScale(0.45f).setTransformTranslations(new float[][]{
                                {0f, -0.08f, 0f}, //第一人称的参数
                                {0f, 0f, 0.04f},
                                {0.03f, 0.01f, 0f},
                                {0f, 0f, 0f},
                                {-0.07f, -0.03f, -0.11f}
                        })
                        .setScope(ScreenEffect.sniperScope)
                        .setScopeRecoilAnim(GunAnimation.scopeRecoil, 0.10f, 1.5f));
        
        // 注册雷霆锤渲染器
        ItemRenderHack.registerItemRenderer(ItemThunderHammer.INSTANCE,
                new RenderThunderHammer().setBaseTranslation(0.0f, 0.1f, RenderItemBase.SCALE - 0.09f)
                        .setBaseScale(0.95f).setGUIScale(0.45f).setTransformTranslations(new float[][]{
                                {0.2f, 0.1f, 0.05f}, //第三人称的参数
                                {0.1f, 0.1f, 0.04f},
                                {0.03f, 0.01f, 0f},
                                {0f, 0f, 0f},
                                {-0.07f, -0.03f, -0.11f}
                        }));
        
        // 注册动力剑渲染器（单手武器，第一人称位置上移）
        ItemRenderHack.registerItemRenderer(ItemPowerSword.INSTANCE,
                new RenderPowerSword().setBaseTranslation(0.0f, 0.1f, RenderItemBase.SCALE - 0.09f)
                        .setBaseScale(0.95f).setGUIScale(0.45f).setTransformTranslations(new float[][]{
                                {0.1f, 0.4f, 0.04f}, //第一人称参数（index 0），Y值增大使模型往上移
                                {0.05f, 0.1f, 0.05f}, //第三人称参数（index 1），0.2f和-0.1f的中间值
                                {0.03f, 0.01f, 0f},
                                {0f, 0f, 0f},
                                {-0.07f, -0.03f, -0.11f}
                        }));

        // 注册风暴盾牌渲染器（使用 IItemRenderer 接口，支持举盾时显示 forcefield）
        ItemRenderHack.registerItemRenderer(ItemStormShield.INSTANCE,
            new RenderStormShield(new ModelStormShield(),
                new ResourceLocation(TGCEAddon.MODID, "textures/armors/storm_shield.png")));

        // 注册过载制导导弹发射器渲染器（复用科技枪导弹发射器模型与配置）
        ItemRenderHack.registerItemRenderer(ModItems.overloadMissileLauncher,
                new RenderGunBase90(new ModelGuidedMissileLauncher(), 1)
                        .setBaseTranslation(-0.4f, -0.2f, RenderItemBase.SCALE * 0.5f)
                        .setGUIScale(0.35f).setChargeTranslationAmount(0)
                        .setMuzzleFx(ScreenEffect.muzzleFlash_gun, 0, 0.39f, -0.6f, 0.87f, 0)
                        .setTransformTranslations(new float[][]{
                                {-0.13f, 0.3f, 0.62f}, //第一人称的参数
                                {0f, 0.09f, 0.28f},
                                {0.0f, 0.03f, 0.0f},
                                {0.0f, 0.0f, 0f},
                                {0f, 0f, -0.04f}
                        })
                        .setMuzzleFXPos3P(0.09f, -0.26f));

        // 注册指令线制导导弹发射器渲染器(复用科技枪导弹发射器模型与配置)
        ItemRenderHack.registerItemRenderer(ModItems.commandLineMissileLauncher,
                new RenderGunBase90(new ModelGuidedMissileLauncher(), 1)
                        .setBaseTranslation(-0.4f, -0.2f, RenderItemBase.SCALE * 0.5f)
                        .setGUIScale(0.35f).setChargeTranslationAmount(0)
                        .setMuzzleFx(ScreenEffect.muzzleFlash_gun, 0, 0.39f, -0.6f, 0.87f, 0)
                        .setTransformTranslations(new float[][]{
                                {-0.13f, 0.3f, 0.62f}, //第一人称的参数
                                {0f, 0.09f, 0.28f},
                                {0.0f, 0.03f, 0.0f},
                                {0.0f, 0.0f, 0f},
                                {0f, 0f, -0.04f}
                        })
                        .setMuzzleFXPos3P(0.09f, -0.26f));

        // 注册红外热追踪导弹发射器渲染器(复用科技枪导弹发射器模型与配置)
        ItemRenderHack.registerItemRenderer(ModItems.irMissileLauncher,
                new RenderGunBase90(new ModelGuidedMissileLauncher(), 1)
                        .setBaseTranslation(-0.4f, -0.2f, RenderItemBase.SCALE * 0.5f)
                        .setGUIScale(0.35f).setChargeTranslationAmount(0)
                        .setMuzzleFx(ScreenEffect.muzzleFlash_gun, 0, 0.39f, -0.6f, 0.87f, 0)
                        .setTransformTranslations(new float[][]{
                                {-0.13f, 0.3f, 0.62f}, //第一人称的参数
                                {0f, 0.09f, 0.28f},
                                {0.0f, 0.03f, 0.0f},
                                {0.0f, 0.0f, 0f},
                                {0f, 0f, -0.04f}
                        })
                        .setMuzzleFXPos3P(0.09f, -0.26f));

        // 注册测试光束枪渲染器(0.29.0):直接套科技枪 Nuclear Death Ray 的模型与手持参数,
        // 贴图也在 ItemTestBeamer 里指向 techguns:textures/guns/ndr.png
        ItemRenderHack.registerItemRenderer(ModItems.testBeamer,
                new RenderGunBase90(new ModelNDR(), 1)
                        .setBaseTranslation(1f, -0.2f, RenderItemBase.SCALE * 1.5f - 0.09f)
                        .setBaseScale(1.2f).setGUIScale(0.32f)
                        .setMuzzleFx(ScreenEffect.muzzleFlashNukeBeam, 0f, 0.19f, -1.4f, 0.65f, 0f)
                        .setTransformTranslations(new float[][]{
                                {0.1f, 0.02f, -0.05f},   //First Person
                                {-0.01f, 0.04f, 0.25f},  //Third Person
                                {0.11f, -0.08f, 0.1f},   //GUI
                                {0f, 0f, 0.15f},         //Ground
                                {-0.23f, -0.08f, -0.05f} //frame
                        }).setMuzzleFXPos3P(0.15f, -0.77f).setRecoilAnim(GunAnimation.swayRecoil, 0.025f, 0.75f));

        // 相位步枪（0.47.0）：模型由 .bbmodel **直接生成**（ModelPhaserRifle，逐面 UV 与 Blockbench 一致）；
        // 贴图会在首帧替换为"边缘扩散"版本（PhaserTexture.install），UV 压到空白区时也不会出现黑斑/破洞。
        ItemRenderHack.registerItemRenderer(ModItems.phaserRifle,
                new com.teamytz.tgceaddon.client.render.item.RenderPhaserRifle(
                        new com.teamytz.tgceaddon.client.models.guns.ModelPhaserRifle(), 1)
                        // 手持参数照抄爆弹枪（同为步枪尺度，已验证居中）；握持点由模型里的
                        // ModelPhaserRifle.GRIP_X/Y/Z 负责，这里只管整体偏移与缩放（0.42.4）
                        .setBaseTranslation(RenderItemBase.SCALE * 0.5f, -0.1f, 0f)
                        // 0.42.5：整体放大一点；第一人称往上、往前挪
                        // 0.45.2：缩回 1.3 并把握持点往前推 —— 2.1 倍时第一人称摄像机钻进了枪内部
                        .setBaseScale(1.3f).setGUIScale(0.55f)
                        // 0.48.0：**去掉枪口圆形特效**（不调用 setMuzzleFx），只保留光束本体
                        .setTransformTranslations(new float[][]{
                                {0f, 0.0f, -0.20f},      //First Person：往前推离摄像机，避免镜头穿模
                                {0f, 0f, 0.04f},         //Third Person
                                {0.03f, 0.01f, 0f},      //GUI
                                {0f, 0f, 0f},            //Ground
                                {-0.07f, -0.03f, -0.11f} //frame
                        }).setMuzzleFXPos3P(0.15f, -0.77f).setRecoilAnim(GunAnimation.swayRecoil, 0.025f, 0.75f));
        // 相位手枪（0.49.0）：同一套 RenderGunBase90，单手尺度
        ItemRenderHack.registerItemRenderer(ModItems.phaserPistol,
                new com.teamytz.tgceaddon.client.render.item.RenderPhaserPistol(
                        new com.teamytz.tgceaddon.client.models.guns.ModelPhaserPistol(), 1)
                        .setBaseTranslation(RenderItemBase.SCALE * 0.5f, -0.05f, 0f)
                        .setBaseScale(1.15f).setGUIScale(0.5f)
                        .setTransformTranslations(new float[][]{
                                {0f, 0.0f, -0.14f},      //First Person
                                {0f, 0f, 0.02f},         //Third Person
                                {0.02f, 0.01f, 0f},      //GUI
                                {0f, 0f, 0f},            //Ground
                                {-0.05f, -0.02f, -0.08f} //frame
                        }).setMuzzleFXPos3P(0.1f, -0.5f).setRecoilAnim(GunAnimation.swayRecoil, 0.02f, 0.6f));
        // 首帧把相位步枪贴图替换成"边缘扩散"版本（替换同一 ResourceLocation，物品侧不用改）
        com.teamytz.tgceaddon.client.texture.PhaserTexture.install(
                new net.minecraft.util.ResourceLocation(com.teamytz.tgceaddon.TGCEAddon.MODID,
                        "textures/items/phaser_rifle"));
        com.teamytz.tgceaddon.client.texture.PhaserTexture.install(
                new net.minecraft.util.ResourceLocation(com.teamytz.tgceaddon.TGCEAddon.MODID,
                        "textures/items/phaser_pistol"));
        // 注册鞘翅喷气背包背部槽渲染(自定义模型,粒子喷口位置针对鞘翅飞行姿态修正)
        AdditionalSlotRenderRegistry.register(ModItems.elytraJetpack,
                new RenderAdditionalSlotItem(new ModelElytraJetpack(0), "techguns", "textures/armors/jetpack", 4));
        // 1.12.0：T1/T2 喷气背包共用同一背部模型（物品图标按等级着色区分）
        AdditionalSlotRenderRegistry.register(ModItems.elytraJetpackT1,
                new RenderAdditionalSlotItem(new ModelElytraJetpack(0), "techguns", "textures/armors/jetpack", 4));
        AdditionalSlotRenderRegistry.register(ModItems.elytraJetpackT2,
                new RenderAdditionalSlotItem(new ModelElytraJetpack(0), "techguns", "textures/armors/jetpack", 4));
    }

    @Override
    public void postInit(FMLPostInitializationEvent event)
    {
        super.postInit(event);
    }

    /**
     * 锁定武器瞄准框已迁移到 HUD 框架（0.35.0）：
     * 见 {@code client/hud/elements/LockOnReticleElement}，外观与原来完全一致。
     * 这里不再直接 hook 渲染事件，避免与其它 HUD 内容抢图层。
     */
}
