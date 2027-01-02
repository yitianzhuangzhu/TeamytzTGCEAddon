# TGCEAddon 开发文档 · 04 装备 / 饰品 / GUI / 网络 / 兼容

> Minecraft **1.12.2** · Forge 14.23.5.x · modid `tgceaddon`（`TGCEAddon.VERSION = 0.94.2`）
> 覆盖：`item/` 装备与饰品、`client/hud/` + `HmdClientState` + `RwrClientState`、`network/`（13 个文件）、
> `gui/` + `UniversalCopierTileEnt`、`config/ConfigHandler`、`compat/`、`HeatSourceManager` 热源接口、
> `util/AirborneTargetUtil`、`util/ModParticles`、`assets/tgceaddon/lang/*.lang`。
> 文中常量 / 坐标 / 默认值均从源码逐行读出。**改代码前先看这里。**

## 0. 模块地图

| 子系统 | 入口 | 触发时机 | 权威端 |
|---|---|---|---|
| 鞘翅喷气背包 | `item/ItemElytraJetpack`（396 行） | `PlayerTickEvent`(START/END)、`RenderPlayerEvent.Pre`、`ITGSpecialSlot.onPlayerTick` | 运动=客户端，燃料=服务端 |
| 头瞄控制 | `entities/HeadTrackerControl`（328 行） | `PlayerTickEvent.END`（server）+ 2 个按键包 | 服务端 |
| RWR 告警 | `entities/RadarWarningProvider`（257 行） | `TickEvent.WorldTickEvent` END，每 10 tick | 服务端 |
| HUD 总线 | `client/hud/HudManager` | `RenderGameOverlayEvent.Post(ALL)` | 客户端 |
| 世界→屏幕投影 | `client/hud/HudProjection` | `RenderWorldLastEvent` 抓矩阵 | 客户端 |
| 网络 | `network/PacketHandler` | `preInit` 注册 | 双向 |
| 通用复制机 | `UniversalCopierTileEnt` + `gui/UniversalCopierGui` | GUI 按钮 → **科技枪的** `PacketGuiButtonClick` | 服务端 |
| 配置 / 兼容 | `config/ConfigHandler` / `compat/ModCompat` | `preInit`（只读一次）/ `postInit` | 两端 |

## 1. 饰品与装备清单

### 1.1 两套背包并存 ⚠️

| 系统 | 槽位枚举 | 存放/判定 |
|---|---|---|
| 科技枪特殊槽 | `techguns.api.tginventory.TGSlotType`（`BACKSLOT`） | `TGExtendedPlayer.get(player).tg_inventory.inventory.get(TGPlayerInventory.SLOT_BACK)`；`Item implements ITGSpecialSlot` → `getSlot()` |
| Baubles 饰品栏 | `baubles.api.BaubleType`（`HEAD`/`CHARM`/…） | Baubles 自己的 `IItemHandler`；`IBauble`（或 Capability 挂载）→ `getBaubleType()` |

### 1.2 逐件清单

| 物品（类） | 注册名 | 槽位 | 效果 | 实现要点 | 客户端渲染 |
|---|---|---|---|---|---|
| 鞘翅喷气背包<br>`ItemElytraJetpack` | `elytra_jetpack` | **科技枪 BACKSLOT**（非 Baubles） | 自带鞘翅飞行（无需穿原版鞘翅）+ 空格烟花加速 + 加速产生红外热信号；**耐久即燃料** | `implements ITGSpecialSlot`→`BACKSLOT`；`onItemRightClick` 直接塞进背部槽；反射维护 `flag 7`；类挂 `@Mod.EventBusSubscriber` | ✅ 背部槽 3D：`AdditionalSlotRenderRegistry.register(... new RenderAdditionalSlotItem(new ModelElytraJetpack(0), "techguns", "textures/armors/jetpack", 4))`（**借科技枪贴图**） |
| 坠落护身符<br>`ItemFallShield` | `fall_shield` | Baubles **CHARM** | `LivingFallEvent` 伤害 ×0.1（减免 90%），含鞘翅撞地 | `implements IBauble`；`BaublesApi.isBaubleEquipped(player, INSTANCE) != -1` | ❌ 仅 JSON 物品模型 |
| 头瞄控制器<br>`ItemHeadTracker` | `head_tracker` | Baubles **HEAD** | 开/关头瞄火控，驱动 §3 整条链路 | `implements IBauble`；`onItemRightClick` 是键位之外的备选开关；`onUnequipped` → `HeadTrackerControl.clear()` | ❌ 仅 3D JSON 模型（`models/item/head_tracker.json`），饰品栏无渲染 |
| 纯洁印记<br>`ItemPureMandate` | `pure_mandate` | Baubles **CHARM**（Capability 挂载） | 35% 概率攻击不耗弹药；生命 ≤4 触发金苹果级效果（1200 tick 冷却，存 `NBT.lastRescue`） | **不** `implements IBauble`：`initCapabilities()` 在 `Loader.isModLoaded("baubles")` 时返回私有 `BaubleProvider`（`ICapabilitySerializable`），把 `baubles.*` 关进内部类做懒加载 | ❌ 仅 JSON 模型 |
| RWR 天线<br>`ItemRWR` | `rwr_antenna` | Baubles **CHARM** | 接收雷达告警（§4）；**必须同时戴头瞄控制器** | `implements IBauble`；`ItemRWR.NAME = "rwr_antenna"` 被 `ModItems` 复用 | ❌ 仅 3D JSON 模型 |
| 风暴盾牌<br>`ItemStormShield` | `storm_shield` | **副手物品（不是饰品）** | 科技枪 `GenericShield` 格挡行为 | `extends GenericShield(MODID, name, 2000, false, 1)`；`setCreativeTab(null)` → **不在创造栏** | ✅ `ItemRenderHack` + `RenderStormShield` + `ModelStormShield`（**举盾才画** `forcefield` 组） |
| 热诱弹<br>`ItemFlare` | `flare` | 消耗品 | 200 红外热值诱饵（`HeatSourceManager.FLARE_HEAT`） | 空 Item，逻辑在 `ItemFlareLauncher` / `EntityFlare` | ❌ 外观是原版岩浆粒子，**故意不注册实体渲染器** |
| 蓝图<br>`ItemBlueprint` | `blueprint` | 机器输入（§7） | NBT 携带目标物品列表，供复制机注册 | 三个 NBT 键：`TargetItems`(CompoundList) / `TargetNames`(StringList) / `PrimaryTarget`(int) | ❌ 统一模型（见下方 ⚠️） |

- ⚠️ `ItemBlueprint` 构造里 `setHasSubtypes(true)`，但 `getUnlocalizedName(ItemStack)` 直接返回 `getUnlocalizedName()` —— 所有蓝图共用一个名字/模型。想分图标必须自己重写 `getUnlocalizedName(ItemStack)` 并注册多模型。
- ⚠️ `ItemPureMandate` 类注释写「25% 概率不耗弹药」，代码是 `nextFloat() < 0.35f` → **实际 35%**；「附魔金苹果效果」实际是 4 个固定 `PotionEffect`（生命恢复 II 100t / 吸收 IV 400t / 抗性 V 200t / 防火 200t）。以代码为准。`AMMO_SAVE_FLAG`（ThreadLocal）是遗留字段，无人读取。
- ⚠️ `setUnlocalizedName` 一律 `TGCEAddon.MODID + "." + name` → lang 键为 `item.tgceaddon.<name>.name`（§10）。`pure_mandate` 的 lang 是「纯洁印记」，代码注释叫「纯洁圣印」——游戏内以 lang 为准。

## 2. 鞘翅喷气背包 `ItemElytraJetpack`

### 2.1 状态机（两个 `WeakHashMap` 表达：`ACTIVE` 两端各一份，`BOOSTING` 仅服务端）

| 状态 | 进入条件（客户端判定） | 退出条件 | 客户端动作 | 服务端动作 |
|---|---|---|---|---|
| **S0 地面/待机** | `!isActive(player)` | 空中下落时按空格 | 空格 = 原版跳跃，不启动 | 无（有残留则 `setActive(false)`） |
| **S1 空中下落** | `!isActive && !onGround && motionY < -0.05f` | 按空格 / 落地 | 松空格不发包 | — |
| **S2 滑翔中（ACTIVE）** | 空格**边缘触发**：可选先解除创造飞行（`isFlying=false` + `sendPlayerAbilities()`）→ `setActive(true)` → 发 `ElytraStartMessage` | 落地 / 进水 / 骑乘 / 空中潜行 / 开启创造飞行 | 每 tick `keepElytraActive()` 保 `flag 7`；`fallDistance = 0`；`!isElytraFlying()` 时跑兜底滑翔物理 | 收 `ElytraStartMessage` → `setActive(true)` + 反射 `setFlag(7,true)`；每 tick `fallDistance = 0` |
| **S3 加速中（BOOSTING）** | S2 且 `keyBindJump.isKeyDown()` | 松开空格 | `props.setJumpkeyPressed(true)`；`applyBoostMotion()` 改本地 motion；发 `PacketTGKeybindPress(JETPACK_BOOST_START)` + `BoostStateMessage(true)` | `BOOSTING=true`；每 tick `damageItem(1)` + `HeatSourceManager.markHeatSource(player)` |

### 2.2 客户端按键 → 发包 → 服务端（一 tick 内的真实顺序）

```
[客户端] PlayerTickEvent
 ├ jump 按下沿: 若 !isActive && !onGround && motionY < -0.05 → setActive(true) + ElytraStartMessage
 │             然后总是 props.setJumpkeyPressed(true)
 │             + TGPackets.wrapper.sendToServer(PacketTGKeybindPress(JETPACK_BOOST_START))
 │             + PacketHandler.sendToServer(BoostStateMessage(true))
 └ jump 释放沿: props.setJumpkeyPressed(false) + PacketTGKeybindPress(JETPACK_BOOST_STOP) + BoostStateMessage(false)

[服务端] 三个 Handler 全部 addScheduledTask 回主线程
 ElytraStartMessage → if(!onGround && !isElytraFlying()) { setActive(true); setFlag(7,true); }
 ElytraStopMessage  → setActive(false)        // 内部顺手清 flag7
 BoostStateMessage  → setBoosting(player, boosting)
```

- ⚠️ **加速发两套包**：科技枪的 `PacketTGKeybindPress`（让科技枪喷气背包动画/状态跟上）**和**本模组的 `BoostStateMessage`（本模组逻辑**不依赖**科技枪按键同步）。少发一个就会出现「有火焰但不扣燃料」这类半死状态。
- ⚠️ 起飞判定用 **`motionY < -0.05f`** 而不是 `isElytraFlying()`：跳起上升中（`motionY > 0`）按空格不展开，与原版鞘翅手感一致。

### 2.3 与原版 `flag 7` 的交互（本装备核心难点）

原版 `EntityPlayer.updateElytra()` 每 tick 检查**胸甲槽是否有原版鞘翅**，没有就清 `Entity flag 7`（`isElytraFlying`）。本背包在科技枪背部槽，永远过不了这个检查，因此用**三处补写 + 一处罚底物理**硬顶：

| 位置 | 时机 | 作用 |
|---|---|---|
| `onPlayerTickStart`（`PlayerTickEvent.START`） | **早于**本 tick 的 `travel()` 鞘翅物理 | 保证本 tick `travel` 必定读到 `flag 7 == true` |
| `ITGSpecialSlot.onPlayerTick` → `keepElytraActive()` | 特殊槽 tick | 同上，并负责**状态清理**：`capabilities.isFlying` / `onGround` / `isInWater` / `isRiding` → `setActive(false)` |
| `onRenderPlayerPre`（`RenderPlayerEvent.Pre`） | 渲染前 | 防止服务端 `dataManager` 偶发同步 `false` 导致第三人称「站着飞」 |
| `applyElytraGlide()` | 任意 tick 且 `!player.isElytraFlying()` | 复制 1.12.2 `travel()` 鞘翅分支，补上被取消那 tick 的滑翔物理，消除顿挫 |

设置 flag 用**反射 + 运行时 SRG 名**（不用 AT）：

```java
SET_FLAG_METHOD = Entity.class.getDeclaredMethod("func_70052_a", int.class, boolean.class);
SET_FLAG_METHOD.setAccessible(true);
SET_FLAG_METHOD.invoke(player, 7, value);   // 7 = isElytraFlying
```

- ⚠️ 因为 `flag 7` 会被周期性清掉，**任何逻辑都不能拿 `isElytraFlying()` 当状态真值**。燃料结算、加速判定一律用 `isActive()` / `BOOSTING` / `props.isJumpkeyPressed()`。
- ⚠️ 唯一仍依赖 `isElytraFlying()` 的是 `ModelElytraJetpack.render()` 的火焰条件（`props.isJumpkeyPressed() && entityPlayer.isElytraFlying()`），所以飞行中火焰可能瞬断。
- ⚠️ `DEBUG` 是**硬编码 `public static final boolean DEBUG = true`**：每 20 tick 两端各打一行状态，`setFlag` 稳态也刷日志。上线前改 false。

### 2.4 燃料 / 热信号 / 掉落伤害

| 项 | 值 / 行为 |
|---|---|
| 燃料载体 | `setMaxDamage(FUEL_CAPACITY)`，`FUEL_CAPACITY = 5000`；耐久即油量 |
| 消耗 | S3 时**服务端**每 tick `item.damageItem(1, player)` → 满油约 250 秒连加 |
| 补充 | `tryReloadFuel()`：满耐久时 `InventoryUtil.consumeAmmoPlayer(player, TGItems.FUEL_TANK)` → `setItemDamage(0)`，`TGItems.FUEL_TANK_EMPTY` 塞回背包，塞不下就 `EntityItem` 掉脚下 |
| 热信号 | 每个加速 tick 调 `HeatSourceManager.markHeatSource(player)` → `MAX_HEAT = 1.0`；停加后 `DECAY_PER_TICK = 0.01` → **5 秒（100 tick）** 锁定窗口 |
| 掉落伤害 | S2/S3 期间两端每 tick `fallDistance = 0`，兜底物理里还额外置 `1.0F` → 鞘翅撞地不掉血 |

- ⚠️ **运动权威在客户端**：服务端 else 分支只扣燃料 + 打热信号，**一行 motion 都不改**。加「服务端推力」会立刻和客户端打架。
- ⚠️ 创造飞行与鞘翅是**双向移交**：飞行中双击空格开创造飞行 → `keepElytraActive()` 检测到 `capabilities.isFlying` 就停鞘翅、清 `flag 7`、`motionX/Z` 清零并 `ElytraStopMessage`（否则「站姿 + 还在飘」）；反过来在创造飞行**下落**中按空格会先 `isFlying = false` + `sendPlayerAbilities()` 再展开鞘翅。

## 3. 头瞄控制系统（饰品 → 键位 → 状态包 → 炮塔 → HUD）

### 3.1 完整链路

| 环节 | 类 / 常量 | 说明 |
|---|---|---|
| ① 饰品 | `ItemHeadTracker`（Baubles **HEAD**） | `HeadTrackerControl.isWearingTracker()` = `BaublesApi.isBaubleEquipped(player, ModItems.headTracker) != -1` |
| ② 键位 | `ClientProxy.keyHmdToggle`（默认 **V**，`key.tgceaddon.hmd_toggle`）、`keyHmdFire`（默认 **R**，`key.tgceaddon.hmd_fire`） | 分类 `key.categories.tgceaddon`；`ClientProxy.preInit` 注册 |
| ③ 请求包 | `HMDToggleMessage`（C→S，按 V 一次）、`HMDFireMessage`（C→S，**按住每 2 tick 一次**，`FIRE_INTERVAL_TICKS = 2`，走 `ClientTickEvent.END`） | 客户端只发请求，不做判定 |
| ④ 服务端校验 | `HeadTrackerControl.toggle()` / `fire()` | 没戴饰品 → 状态栏 `tgceaddon.hmd.need_item`，返回 false |
| ⑤ 状态回包 | `HMDStateMessage`（S→C）→ `client/HmdClientState.set(boolean)` | 服务端是状态真值；客户端只有 `volatile boolean active` |
| ⑥ 炮塔接管 | `updateAim(EntityPlayerMP)`（`PlayerTickEvent.END`） | 每 tick `IManualAimTurret.setManualAimTo(aimPoint)` |
| ⑦ 落点标记 | `HmdImpactMarkerElement`（priority **60**） | `HmdClientState.isActive()` 为真才画，经 `HudProjection.project()` 投影 |

### 3.2 接管条件（四个全都要满足）

```java
master.isFormed() && master.hasModule(TurretModule.HMD) && master.isOwnedByPlayer(player)
    && master.getDistanceSq(player) <= LINK_RANGE * LINK_RANGE   // LINK_RANGE = 96.0
```

接管对象 = `IManualAimTurret` 实现：普通炮塔 / 激光 / 激光 Mk.1 / 闪电 / M1 / BMPT。
⚠️ **`EntityRolandTurret` 故意不实现 `IManualAimTurret`**，头瞄永远接管不到罗兰（写死在接口 javadoc 里）。

### 3.3 节流常量与开火

| 常量 | 值 | 用途 |
|---|---|---|
| `LINK_RANGE` | `96.0` 格 | 接管半径（按距离平方比较） |
| `AIM_POINT_MAX` | `64.0` 格 | 视线射线最远落点，无命中就取 64 格外一点 |
| `SCAN_INTERVAL` | `5` tick | 重扫炮塔列表间隔（遍历 `world.loadedTileEntityList` 不便宜），中间靠缓存的实体 id |
| `WARN_INTERVAL` | `60` tick | 状态栏提示限流 |

`fire(player)` **不找最近生物**（javadoc 是旧描述），只按视线落点打：`aimPoint = aimPointOf(player)` → 对每个受控炮塔 `manualFireAt(aimPoint)`，结果 `FIRED / COOLDOWN / BLOCKED`。全 `COOLDOWN` → 静默；`firedCount == 0 && blockedCount > 0` → `tgceaddon.hmd.fire_failed`；没有受控炮塔 → 拉杆音效 + `tgceaddon.hmd.no_turret`（`canWarn()` 限流，防按住连发刷屏）。
自动解除路径：`!isWearingTracker() || isDead`（每 tick）、`PlayerLoggedOutEvent`、饰品 `onUnequipped`。`clear()` 释放全部受控炮塔并 `syncState(false)`。

### 3.4 落点标记 HUD

`HmdImpactMarkerElement`：`REACH = 96.0` 客户端射线 → `HudProjection.project(point)` → 固定尺寸绿色荧光十字（`ARM=7 / GAP=3 / THICK=1`，`0xB400FF88`）。

- ⚠️ **客户端 REACH = 96 vs 服务端 `AIM_POINT_MAX` = 64**：超过 64 格时绿十字画在 96 格落点，炮塔却朝 64 格处打 —— 两者分离。要一致就把两个常量对齐。
- ⚠️ 落点标记只看 `HmdClientState`，**不看是否真的接管到炮塔**：开了模式但 96 格内没可用炮塔，绿十字照样显示。

## 4. RWR 雷达告警

### 4.1 前置条件 ⚠️

`hasReceiver()`（CHARM `rwr_antenna`）**且** `hasHeadTracker()`（HEAD `head_tracker`）。任一缺失 → 每轮**主动发空包** `RadarWarningMessage.empty()`，客户端立刻清空，不必等 40 tick 过期。

### 4.2 服务端扫描（`TickEvent.WorldTickEvent` END，server only）

| 常量 | 值 |
|---|---|
| `INTERVAL` | `10` tick（按 `world.getTotalWorldTime()`） |
| `MAX_RANGE` | `500.0` 格（与客户端 `RwrElement.MAX_RANGE` 同值） |
| `MAX_CONTACTS` | `16`（扫描侧截断） |

| 接触点 | 判定 | tracking 标志 |
|---|---|---|
| **RLD · 罗兰路径** | `master != null && getEnergyStorage().getEnergyStored() > 0 && isRedstoneAllowed() && roland.radar.hasContact(player, now)` | `roland.radar.isLocked(player, now) && roland.getAttackTarget() == player` |
| **RLD · 普通炮塔** | `activeSensors().contains(RADAR)` && 有电 && 红石允许 && `dist <= min(rangeOf(RADAR), MAX_RANGE)` && `canEntityBeSeen(player)` | `getAttackTarget() == player` |
| **MSL · 导弹** | 类名 `startsWith("RolandMissile")` 且不是 `IRMissile*`/含 `HeatSeek`，且 `vel·toPlayer > 0` | — |

- ⚠️ 普通炮塔路径**故意不用** `TurretSensors.canDetect(RADAR, …)`：那是索敌规则（要求空中目标 + 接近率），站地上的玩家永远不满足，用了 RWR 就永远不响。这里只用「雷达在工作 + 在雷达距离内 + 视线可达」。
- ⚠️ MSL 只认**雷达制导**；红外热追踪导弹（`IRMissile*` / `HeatSeek`）不触发告警。且只在导弹**正在逼近**时报，掠过/远离不报。
- ⚠️ 去重键：炮塔按 `"T:" + 基座坐标`，导弹按 2 格网格 `"M:x,z"`，再拼 `"#" + type` —— 一座炮塔由多个实体组成时只报一个点。
- ⚠️ `lastScan` 初值 `Long.MIN_VALUE` 直接相减会**整数溢出**成负数 → 「扫描一次都不执行」（0.52.1 修复，改为先判 `!= Long.MIN_VALUE`）。任何 tick 门控都别用 `MIN_VALUE` 当哨兵。
- ⚠️ 两处上限不一致：扫描侧 `MAX_CONTACTS = 16`，`RadarWarningMessage.toBytes()` 又硬截 `Math.min(len, 24)`（实际发不超 16，24 只是保护）。

### 4.3 数据包与客户端告警盘

`RadarWarningMessage`（S→C）五个平行数组：`float[] bearing`（世界方位 `atan2(dx, dz)` 弧度）、`float[] distance`（格）、`byte[] type`（`TYPE_RADAR=0` / `TYPE_MISSILE=1`）、`boolean[] incoming`、`boolean[] tracking`。`toBytes` 先写 `byte` 数量再逐条写 5 字段，`fromBytes` 同序重建。

`RwrElement`（priority **90**）：`RADIUS = 40`、`CENTER_X = 66`（屏幕左侧中部，y = `getScaledHeight()/2`）、`MAX_RANGE = 500.0f`、`GREEN = 0xFF33FF66`（导弹也是绿色，0.51.1 取消红/橙闪烁）、`RwrClientState.STALE_TICKS = 40`（超时即 `count() = 0`，整盘隐藏）。

```java
double rel = worldBearing + Math.toRadians(mc.player.rotationYaw);  // 0 = 正前方
double r   = RADIUS * Math.min(dist / MAX_RANGE, 1.0D);
double mx  = cx - Math.sin(rel) * r;
double my  = cy - Math.cos(rel) * r;
```

- ⚠️ MC 的 `yaw`：`0` = 南(+Z)、`90` = 西(−X)；服务端 `bearing = atan2(dx, dz)`（从 +Z 朝 +X 量）。所以是 **`rel = bearing + yaw`**，屏幕 x 取 **`-sin`**（面朝南时玩家右手是 −X，正好落屏幕右侧）。符号错一个 → 告警方向整体镜像。
- ⚠️ 标记是**文字** `RLD` / `MSL`（居中于该点），0.53.1 起不再画十字/方框。上方提示框（`cy - RADIUS - 22`）：有 `TYPE_MISSILE` → `"敌导弹"` 且边框每 5 tick 闪；只有 `tracking` → `"敌跟踪"`。**这几句是硬编码中文，没走 lang 键**，做多语言必须改。
- ⚠️ 状态清理挂在 `WorldEvent.Unload`（client 侧）与 `FMLNetworkEvent.ClientDisconnectionFromServerEvent`（`@EventBusSubscriber(value = Side.CLIENT)` 的静态订阅），退出存档不残留上个存档的告警。

## 5. HUD 框架（加新元素看这节）

### 5.1 `HudElement` 接口

```java
String getId();                                               // 唯一标识，建议 = 小写类名
default int getPriority() { return 100; }                      // 小的先画（先画在下面）
default boolean isEnabled() { return true; }                   // 总开关（预留接配置）
boolean shouldRender(Minecraft mc, float partialTicks);        // 这一帧要不要画
void render(Minecraft mc, float partialTicks, ScaledResolution res);  // 坐标系 = GUI 缩放坐标，左上角原点
```

### 5.2 `HudManager` 总线

- 唯一绘制入口 `@SubscribeEvent onRenderOverlay(RenderGameOverlayEvent.Post)`，**只处理 `ElementType.ALL`**。
- 前置过滤：`!hudEnabled` → 跳过；`mc.player / mc.world == null` 或 `gameSettings.hideGUI` → 跳过。
- **懒初始化**：第一帧绘制时才 `registerDefaults()`（避免依赖加载顺序）。
- `register(element)` 按 `getId()` **去重**（同 id 覆盖，方便热调试），随后按 `getPriority()` 升序排序。
- 每个元素**单独 `try/catch(Throwable)`**，出错只打 `HUD 元素 xxx 绘制出错`，**绝不崩游戏**。
- 全局开关：`setHudEnabled(boolean)` / `isHudEnabled()`。

当前注册（`registerDefaults()`）：`LockOnReticleElement`(id `lockon_reticle`, prio **40**)、`HmdImpactMarkerElement`(`hmd_impact_marker`, **60**)、`RwrElement`(`rwr`, **90**)。

### 5.3 `HudProjection`：世界坐标 → 屏幕坐标

原理：HUD 阶段 GL 已切成正交 GUI 矩阵，**在那里读矩阵是错的**。所以在 `RenderWorldLastEvent`（3D 相机矩阵仍在）抓一份：

```java
GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, mv);
GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, pr);
multiply(PROJECTION, MODELVIEW, MVP);     // 列主序 P×M
```

用法：

```java
HudProjection.ScreenPos sp = HudProjection.project(new Vec3d(x, y, z));
// sp.x / sp.y 已是 GUI 缩放坐标；sp.visible=false 表示在相机背后或矩阵未就绪；sp.depth = 相机空间深度（正数=前方）
if (!sp.visible) return;
Gui.drawRect((int) sp.x - 1, (int) sp.y - 1, (int) sp.x + 1, (int) sp.y + 1, 0xFF00FF88);
```

内部：先减 `RenderManager.viewerPos{X,Y,Z}`，用 `MVP` 乘出裁剪坐标，`cw <= 1e-4` → `visible = false`；NDC 转屏幕除 `res.getScaleFactor()`；可见判定放宽到 `|ndc| <= 1.1`（边缘外一点仍算可见，避免闪烁）。

### 5.4 新增 HUD 元素清单

1. 在 `client/hud/elements/` 建类 `implements HudElement`。
2. `getId()` 用唯一小写下划线名；`getPriority()` 想清楚压在哪层（`<40` 在准星下，`>90` 在 RWR 上）。
3. `shouldRender` 只做**廉价**检查（客户端状态类、手持物品、游戏状态），别在这里射线/投影。
4. `render` 里画；需要世界坐标用 `HudProjection.project()`。
5. 在 `HudManager.registerDefaults()` **加一行** `register(new MyElement());`。
6. 需要服务端状态 → 建 `client/XxxClientState`（volatile 字段 + 一个 S→C 包，照 `HmdClientState` 抄）。

- ⚠️ `registerDefaults()` 是 `private` 且只在首帧跑一次；外部整合包只能在**首帧之前**调公开的 `HudManager.register(...)`（它不清空列表，能共存）。
- ⚠️ `PartnerHintHud` **不走** `HudManager`：独立 `@Mod.EventBusSubscriber(Side.CLIENT)`，自己 hook `RenderGameOverlayEvent.Post(ALL)` + 毫秒级 `hideAt` 计时（`BOTTOM_OFFSET = 70`，居中 `drawStringWithShadow`，文本走 `I18n.format`）。要统一风格可以改成 `HudElement`。

## 6. 网络层

### 6.1 注册模式（`network/PacketHandler`）

```java
network = new SimpleNetworkWrapper(TGCEAddon.MODID);            // preInit → PacketHandler.init()
network.registerMessage(X.Handler.class, X.class, discriminator++, Side.SERVER /* 或 Side.CLIENT */);
```

每个包的固定形态：`implements IMessage`（手写 `fromBytes`/`toBytes`）+ **public static 内部类 `Handler implements IMessageHandler<X, IMessage>`**，`onMessage` 返回 `null`（不回包）。`Side.XXX` 指**处理方**的物理端。

### 6.2 全包表（13 个文件 = `PacketHandler` + 12 个包）

| # | 包 | 方向 | 载荷 | 何时发 |
|---|---|---|---|---|
| 0 | `MissileDeathMessage` | S→C | `int entityId` | 服务端导弹爆炸 → 客户端 `entity.setDead()`（绕过 1.12.2 不可靠的 destroy 同步） |
| 1 | `ElytraStartMessage` | C→S | 空 | 客户端空格边缘触发、成功展开鞘翅（§2.2） |
| 2 | `ElytraStopMessage` | C→S | 空 | 空中潜行停飞 / 落地 / 进水 / 骑乘 / 移交创造飞行 |
| 3 | `BoostStateMessage` | C→S | `boolean boosting` | 空格按下沿 true / 释放沿 false（与 `PacketTGKeybindPress` 同时发） |
| 4 | `LockOnStartMessage` | C→S | 空 | 锁定武器首次左键 → 服务端 `ItemLockOnWeapon.startSearch()` |
| 5 | `LockStateMessage` | S→C | `searching, locked, lockedSun, entityId, lockedPos, x, y, z` | 锁定状态变化 → 客户端写 `LockState` 供瞄准框渲染 |
| 6 | `IRFireMessage` | C→S | 空 | 锁定后再左键 → 服务端 `weapon.fireRequested()` |
| 7 | `HMDToggleMessage` | C→S | 空 | 按「头瞄控制开关」(V) → `HeadTrackerControl.toggle()` + 状态栏提示 |
| 8 | `HMDFireMessage` | C→S | 空 | 按住「头瞄开火」(R) 每 2 tick → `HeadTrackerControl.fire()` |
| 9 | `HMDStateMessage` | S→C | `boolean active` | 切换 / 自动关闭 → `HmdClientState.set()` |
| 10 | `RadarWarningMessage` | S→C | 5 个平行数组（§4.3） | 每 10 tick 一轮；条件不满足发 `empty()` 主动清空 |
| 11 | `PartnerHintMessage` | S→C | `String translateKey` + `int durationMs` | 伙伴切换跟随/留守后 → `PartnerHintHud.show()` |

- ⚠️ **`discriminator` 是自增位置编号，就是协议号**。插入/删除一行会让两端对不上（1.12.2 不校验，表现为错包或反序列化异常）。**只能追加在末尾。**
- ⚠️ 每包必须有**无参构造器**（`SimpleNetworkWrapper` 反射反序列化用）；`fromBytes` 与 `toBytes` 的写入顺序必须逐字段一致（`RadarWarningMessage` 就靠这个对齐）。
- ⚠️ **线程模型**：`IMessageHandler.onMessage` 跑在 Netty 线程。现有 Handler 都对：服务端 `player.getServerWorld().addScheduledTask(...)`，客户端 `Minecraft.getMinecraft().addScheduledTask(...)`。新包照抄，别在 Netty 线程直接读 `world`。
- ⚠️ 不是所有交互都走自家通道：鞘翅加速按键与复制机 GUI 按钮都用科技枪的 `TGPackets.wrapper`（`PacketTGKeybindPress` / `PacketGuiButtonClick`）。

## 7. 通用复制机 GUI

### 7.1 打开路径

`BlockUniversalCopier.onBlockActivated`(server) → `player.openGui(TGCEAddon.instance, 0, world, x, y, z)` → `ModGuiHandler.getServerGuiElement` → `UniversalCopierContainer` / `getClientGuiElement` → `UniversalCopierGui`。`ModGuiHandler.init()` 在 `preInit` 里 `NetworkRegistry.INSTANCE.registerGuiHandler(MODID, new ModGuiHandler())`。

⚠️ `BlockUniversalCopier` 传的 GUI **ID 是 `0`**，而 `ModGuiHandler.GUI_UNIVERSAL_COPIER = 1`。能打开的原因是 `getServerGuiElement` / `getClientGuiElement` **完全不看 `ID`**，只按 `world.getTileEntity(pos)` 的 `instanceof` 分派（`UniversalCopierTileEnt` → 复制机，`TurretBaseTileEntMaster` → 炮塔基座）。新增 GUI 别指望 ID 起区分作用。

### 7.2 布局坐标（`xSize = 176`、`ySize = 198`，相对 `guiLeft/guiTop`）

| 元素 | 坐标 | 尺寸 | 常量 |
|---|---|---|---|
| 产物预览框（`itemRender` 画物品） | `48, 37` | 16×16 | `PREVIEW_X/Y` |
| 产物名称文字 | `PREVIEW_X+8 - w/2, PREVIEW_Y+20` | — | 前景层 |
| `◀ prev` | `31, 68` | 20×13 | `BUTTON_PREV_*` |
| `next ▶` | `61, 68` | 16×13 | `BUTTON_NEXT_*` |
| 选中计数 `i / n` | `46, 82` 居中 | — | `COUNT_DISPLAY_*` |
| 「生产中 xx%」/「就绪: 12000 FE」 | `46, 84` 居中 | — | 前景层 |
| 蓝图输入槽 | `120, 15` | 16×16 | **Gui 与 Container 各有一份同名常量** |
| `LOAD` 按钮 | `139, 17` | 29×9 | `BUTTON_REGISTER_*` |
| 垂直进度条 | `126, 36` | 宽 4，高 `0..15` 动态 | `PROGRESS_ARROW_*`（UV 取 `power_texture (176,0)`） |
| 输出槽 | `120, 60` | 16×16 | `SLOT_OUTPUT_*`（同上，两处同名常量） |
| RF 能量条 | `8, 17` | 4×59 | `drawEnergyBar(guiLeft, guiTop, 8, 17, 251, 1, 4, 59)` |
| 红石 / 安全按钮 | `k-27, l+5` / `k-27, l+35` | 27×30 | 父类 `PoweredTileEntGui` |
| 玩家背包 | `8, 116` | 9×3 + 快捷栏 | `playerInv(player, 8, 116)` |

- ⚠️ 槽位坐标在 `UniversalCopierGui` 和 `UniversalCopierContainer` 里**各定义一份**（蓝图 120/15、输出 120/60）。改位置必须**同时改两处**，否则槽位与贴图错位。
- ⚠️ 进度条与按钮框的贴图是**科技枪的** `techguns.gui.PoweredTileEntGui.power_texture`，不是自己的 `universal_copier_gui.png`；绘制前后要反复 `bindTexture` 切回。

### 7.3 蓝图槽规则（索引：`SLOT_BLUEPRINT = 0`、`SLOT_OUTPUT = 1`；仓库 `ItemStackHandlerPlus(2)`，能量 `50000 RF`）

| 规则 | 实现 |
|---|---|
| 只允许蓝图进槽 | `SlotBlueprintInput.isItemValid()` → `stack.getItem() instanceof ItemBlueprint` |
| 用户能取回 | `canTakeStack` / `decrStackSize` 走 `extractWithoutCheck()`，**绕过** `allowExtractFromSlot` |
| 管道/漏斗抽不走 | `allowExtractFromSlot()` 只在 `slot == SLOT_OUTPUT` 时返回 true |
| 机器入槽校验 | `allowItemInSlot()` → `slot == SLOT_BLUEPRINT && instanceof ItemBlueprint` |
| Shift 点击 | `transferStackInSlot`：机器槽（`id <= SLOT_OUTPUT`）→ 玩家背包；玩家槽 → **只往蓝图槽**塞 |

### 7.4 RF 消耗与产出

| 产物 | 每 tick | tick 数 | 单次总耗 | 产出 |
|---|---|---|---|---|
| 爆弹（`ModAmmoTypes.BOLT_ITEM`） | `BOLT_POWER_PER_TICK = 100` | `CRAFT_TIME = 100` | 10 000 | 10 |
| 机炮炮弹 `cannon_shell` | `120` | `40` | 4 800 | 16 |
| 热诱弹 `flare` | `100` | `10` | 1 000 | 16 |
| HE 高爆弹 `he_shell` | `120` | `40` | 4 800 | 16 |
| APFSDS `apfsds_shell` | `150` | `60` | 9 000 | 8 |
| **其它任意物品（默认）** | `POWER_PER_TICK = 120` | `100` | 12 000 | 1 |

- ⚠️ `getNeededPower()` 返回**每 tick** 能耗，`update()` 里还要乘 `currentOperation.getStackMultiplier()`。
- ⚠️ GUI「就绪: N FE」是**硬编码** `POWER_PER_TICK * CRAFT_TIME` = **12000**，对所有已注册蓝图都显示 12000，而弹药类实际是 1000~9000。想看真实值改 `UniversalCopierGui` 前景层那段。
- ⚠️ `checkAndStartOperation()` 用 `canOutput()` 卡输出槽：产物不同或会超堆叠上限就**不启动**（不顶掉已有产物）。

### 7.5 模式切换 / 注册 / 同步

| 按钮 | ID | 行为 |
|---|---|---|
| `REGISTER` | `ButtonConstants.BUTTON_ID_REDSTONE + 3` | 把蓝图里**全部**目标 `add` 进 `registeredTargets/registeredNames`，随后**消耗蓝图**；状态栏「已注册 N 个物品蓝图」 |
| `NEXT` | `+1` | `selectedIndex = (i + 1) % count` |
| `PREV` | `+2` | `selectedIndex = (i - 1 + count) % count` |
| 其余（`id < BUTTON_ID_NEXT`） | — | 交给父类处理红石模式 / 安全等级 |

选中索引走**原版窗口属性**（不是自定义网络包）：`FIELD_SYNC_ID_SELECTED_INDEX = FIELD_SYNC_ID_POWER_STORED + 1`；`Container.detectAndSendChanges` → `listener.sendWindowProperty(...)` → `updateProgressBar` → `tile.selectedIndex = data`。
已注册列表走科技枪**客户端 NBT 同步**：`writeClientDataToNBT` / `readClientDataFromNBT`（键 `RegisteredTargets` / `RegisteredNames` / `SelectedIndex`）+ `needUpdate()`。

- ⚠️ 蓝图注册**不去重**：同一张蓝图点两次 LOAD，列表里就有两份。
- ⚠️ `selectedIndex` 同步是「客户端**直接写自己的 TileEntity 实例字段**」，所以 `UniversalCopierTileEnt` 在客户端也被实例化（`update()` 靠 `world.isRemote` 分流）。
- ⚠️ 按钮点击**不发本模组的包**，发科技枪的 `PacketGuiButtonClick(tileent, id)` → 服务端 `tileent.buttonClicked()`。

## 8. 配置项全表（`config/tgceaddon.cfg`，13 项）

加载：`ConfigHandler.init(FMLPreInitializationEvent)`，`new File(event.getModConfigurationDirectory(), "tgceaddon.cfg")`。分类名是**中文**：`general`（`Configuration.CATEGORY_GENERAL`）/ `光效` / `红外` / `枪声警觉` / `弹丸穿透`。

| # | 分类 | 键 | 类型 | 默认值 | 范围 | 作用 |
|---|---|---|---|---|---|---|
| 1 | general | `airborneEntityIds` | String[] | `minecraft:ender_dragon`, `minecraft:wither` | — | 强制视为**空中目标**的实体 ID（`modid:entityname`），罗兰防空索敌用 |
| 2 | general | `groundEntityIds` | String[] | 空 | — | 强制视为**地面目标**（即使通用判定认为在空中也排除） |
| 3 | general | `genericAirborneCheck` | boolean | `true` | — | 是否启用通用空中判定（§9.5） |
| 4 | 光效 | `muzzleFlash` | boolean | **`true`** | — | 火药武器枪口闪光（走 OptiFine 动态光源）；0.94.1 由 false 改为 true |
| 5 | 光效 | `missileLight` | boolean | `true` | — | 导弹动力段持续光效 |
| 6 | 光效 | `tracerLight` | boolean | `true` | — | 曳光弹 / 火焰喷射器的飞行光源（0.94.1） |
| 7 | 红外 | `entityHeatValues` | String[] | `minecraft:ender_dragon:150`, `minecraft:wither:120`, `techguns:AttackHelicopter:80` | — | 实体红外热值表（`modid:entityname:热值`） |
| 8 | 红外 | `defaultEntityHeat` | float | `0.0` | `0.0 ~ 1000.0` | 未列表实体的默认热值；**0 = 无红外信号** |
| 9 | 枪声警觉 | `alertRadius` | float | `32.0` | `0.0 ~ 500.0` | 开枪惊动敌对生物的默认警示半径（格） |
| 10 | 枪声警觉 | `alertRadiusPerGun` | String[] | `techguns:m4_infiltrator:4` | — | 按枪械单独配置半径（`注册名:半径`，`0` = 不惊动） |
| 11 | 枪声警觉 | `rateLimit` | int | `20` | `1 ~ 200` | 同一玩家两次惊动的最小间隔（tick） |
| 12 | 枪声警觉 | `alertThreat` | float | `50.0` | `0.0 ~ 200.0` | 惊动时施加给 DynamicStealth 的威胁量 |
| 13 | 弹丸穿透 | `penetrableBlocks` | String[] | `minecraft:leaves`, `minecraft:leaves2`, `minecraft:vine`, `minecraft:web`, `minecraft:tallgrass`, `minecraft:double_plant` | — | 子弹/炮弹可直接穿过的方块注册名（玻璃另有击碎机制；HE/激光黑名单永远不穿透） |

- ⚠️ `muzzleFlashEnabled` 的**字段注释**写「默认关闭」，实际 `getBoolean(..., true, ...)` → **默认开启**（0.94.1 改的，注释没跟着改）。以代码为准。
- ⚠️ **装备 / HUD / 网络模块一个可配置项都没有**：鞘翅燃料 `5000`、`LINK_RANGE 96`、RWR `500 格 / 10 tick`、HUD 各元素坐标与颜色全是 `static final`。要开放就新开分类（如 `装备`），别塞进现有中文分类。
- ⚠️ 配置**只在启动读一次**：`init()` 末尾调 `HeatSourceManager.loadConfigEntityHeat()`；改 cfg 必须重启，无热重载。
- ⚠️ 两个列表键解析规则不同，写错静默失效：`alertRadiusPerGun` 按**最后一个冒号**切分（`getGunAlertRadius`，还可以省略命名空间）；`entityHeatValues` 用 `split(":")`，**3 段**才算带命名空间（`id = parts[0]+":"+parts[1]`, `heat = parts[2]`），**2 段**当作「无命名空间 id : 热值」。两处匹配都允许省略命名空间（会拿 `id.substring(idx+1)` 再比一次）。

## 9. 兼容层

### 9.1 依赖声明与它的谎 ⚠️

```java
dependencies = "required-after:techguns@[2.1.3,);" + "after:ic2;" + "after:thermalexpansion;"
             + "after:thermalfoundation;" + "after:baubles"
```

⚠️ **Baubles 声明为 `after`（软），实际是硬依赖**：`ItemFallShield` / `ItemHeadTracker` / `ItemRWR` 都直接 `implements baubles.api.IBauble`，`ItemFallShield` 还挂 `@Mod.EventBusSubscriber`。没有 Baubles 时这些类进链接阶段就 `NoClassDefFoundError`，**模组直接起不来**。真做成软依赖必须照 `ItemPureMandate` 的写法（Capability + 私有内部类懒加载），不能直接 `implements`。

### 9.2 `ModCompat`：派发（`postInit`）

`Loader.isModLoaded("ic2" / "thermalexpansion" / "techguns")` → 分别调 `IC2Compat.init()` / `ThermalCompat.init()` / `TechgunsCompat.init()`；`techgunsLoaded` 恒 true（硬依赖）。

| 适配器 | 实际做了什么 | 结论 |
|---|---|---|
| `IC2Compat.init()` | 打一行日志 → `registerRecipes()` | ⚠️ **空壳**，方法体只有 `TODO`：没有配方、没有 EU↔RF 互通、没有物品转换 |
| `ThermalCompat.init()` | 打一行日志 → `registerRecipes()` | ⚠️ **空壳**，同上 |
| `TechgunsCompat.init()` | 打一行日志 → `registerRecipes()` | ⚠️ **空壳**，但科技枪集成本来就不在这里（见下） |

⚠️ 别被类名骗了：**真正的科技枪集成散落在各处** —— `ITGSpecialSlot`、`TGExtendedPlayer.tg_inventory`、`TGPackets`、`GenericShield`、`GenericGun`、`PoweredTileEntGui`、`AdditionalSlotRenderRegistry`、`InventoryUtil`、`GenericProjectile`。`TechgunsCompat` 是历史残留空文件。

### 9.3 DynamicStealth 适配（`compat/GunshotAlertHandler`，唯一有真实逻辑的第三方适配）

问题背景：DynamicStealth 的听觉（`Hearing.canHear`）只做距离/听力属性检查，不响应任意播放的枪声；怪物警觉靠威胁事件驱动 → 玩家开枪本不会惊动任何怪。本模组自己造威胁事件：

| 环节 | 行为 |
|---|---|
| 触发点 | `EntityJoinWorldEvent`，server only，`entity instanceof techguns GenericProjectile`，且 `entity.ticksExisted <= 1`（排除区块重载时旧弹丸入世） |
| 找射手 | 弹丸 4 格（`SHOOTER_RANGE_SQ = 4×4`）内最近、且主/副手握着 `GenericGun` 的玩家 |
| 限频 | 每玩家 `ConfigHandler.gunshotRateLimit`（默认 20 tick） |
| 半径 | `ConfigHandler.getGunAlertRadius(枪械注册名)`；`<= 0` 视为消音 → 直接 return |
| 惊动 | 遍历半径内 `EntityLiving`：跳过 `EntityThreatData.bypassesThreat()` / `isPassive()` / `HelperSystem.isAlly()`；`Threat.apply(mob, shooter, alertThreat, GEN_WARNED, sees)`；看不见的再 `ai.lastKnownPosition = shotPos; ai.restart(shotPos)` 循声走来 |
| 健壮性 | 单只生物异常被 `catch (Throwable)` 吞掉，不中断整次扫描 |

软依赖检测：`@SubscribeEvent` 方法**第一行** `if (!Loader.isModLoaded("dynamicstealth")) return;`。
⚠️ 该守卫能生效的前提是 DynamicStealth 类型（`EntityThreatData` / `Threat` / `AIDynamicStealth` / `Sight` / `HelperSystem`）**只出现在方法体内**（惰性解析）。一旦写进**字段类型或方法签名**，链接阶段就会在无 DS 的环境炸掉 —— 这是 1.12.2 软依赖的铁律。同时守卫必须放最前面，因为该 Handler 是 `@Mod.EventBusSubscriber`，事件每 tick 都可能触发。

### 9.4 热源接口（`HeatSourceManager`，仅服务端维护）

| 接口 | 语义 |
|---|---|
| `markHeatSource` / `clearHeatSource` | 标记/清除玩家热源（鞘翅加速每 tick 调用） |
| `isHeatSource(Entity)` / `getHeatLevel(EntityPlayer)` | 是否热源 / 剩余信号 `0~1`（`MAX_HEAT = 1.0`，衰减 `0.01`/tick） |
| `getHeatLevel(player, obsX, obsY, obsZ)` | 观察者眼中热值 = `(100 − 距离 × 0.5) × 剩余强度` |
| `getEntityBaseHeat` / `getEntityHeat` / `findHottestInCone` | 基础热值（配置表 > 热诱弹 `200` > 末影水晶 `120` > 科技枪火箭 `70` > `defaultEntityHeat`）、再减 `HEAT_DROP_PER_BLOCK = 0.5`/格、锥体内最热目标（导弹实际用它） |
| `registerHeatBlock` / `unregisterHeatBlock` / `getHeatBlocks` / `getHeatSources` | 方块热源（`BLOCK_HEAT = 100`，`BLOCK_HEAT_TIMEOUT = 100` tick 过期）、世界内热源玩家 |

关键常量：`MIN_LOCK_HEAT = 25.0` → 玩家满热时最大锁定距离 `(100−25)/0.5 = 150` 格。

### 9.5 `AirborneTargetUtil` 与 `ModParticles`

`isAirborne()` 判定顺序（罗兰防空索敌用）：① `ConfigHandler.isForceAirborne(id)` → true；② `isForceGround(id)` → false；③ `genericAirborneCheck` 开启时 `instanceof EntityFlying` / `EntityDragon` / `EntityWither` / `EntityGhast` → true；④ 通用离地检测：`!onGround && !isInWater && !isRiding` 且 `heightAboveGround() >= AIRBORNE_HEIGHT(5.0 格)`（向下最多探 `GROUND_SEARCH_DEPTH = 48` 格，探不到按 48 算）。
⚠️ 类注释说还会检查 `isFlying` 标志（flag 16），**代码里没有这一步** —— 注释是旧的。第三方飞行生物只能靠「`EntityFlying` 子类」或「离地 ≥5 格」被识别。

`ModParticles.burst()`：服务端走 `WorldServer.spawnParticle(..., longDistance = true, ...)`。
⚠️ 该重载比 `World` 版多一个 `boolean longDistance`：默认只发 **32 格**内玩家，`true` 才扩到 **512 格**。炮塔射程 64 格，用 32 格版本玩家根本看不见爆炸 —— 所以这里**永远传 true**。客户端调用则退化为 `world.spawnParticle` 本地循环。

## 10. 语言键规范

### 10.1 前缀表（资源目录固定 `assets/tgceaddon/lang/{en_us,zh_cn}.lang`，**两个都要写**）

| 用途 | 键模式 | 真实例子 | 消费点 |
|---|---|---|---|
| 物品名 | `item.tgceaddon.<name>.name` | `item.tgceaddon.head_tracker.name=头瞄控制器` | `setUnlocalizedName("tgceaddon."+name)` + 原版 `.name` 后缀 |
| 方块名 | `tile.tgceaddon.<name>.name` | `tile.tgceaddon.universal_copier.name=通用复制机` | `Block.setUnlocalizedName` |
| 容器标题 | `container.tgceaddon.<name>` | `container.tgceaddon.universal_copier=通用复制机` | `UniversalCopierTileEnt.getDisplayName()` 用 `TextComponentTranslation` |
| 物品提示 | `item.tgceaddon.<name>.tip` / `.tip2`…`.tip7` | `item.tgceaddon.head_tracker.tip5=…` | `addInformation` 里 `I18n.format` / `TextUtil.trans` |
| 功能消息 | `tgceaddon.<feature>.<key>`（**无 `item.` 前缀**） | `tgceaddon.hmd.no_turret=没有可控制的炮塔…` | `TextComponentTranslation` |
| 实体名 | `entity.tgceaddon.<name>.name` | `entity.tgceaddon.flare.name=热诱弹` | `EntityRegistry` 自动查 |
| 键位 | `key.tgceaddon.<key>` + `key.categories.tgceaddon` | `key.tgceaddon.hmd_toggle=头瞄控制开关` | `KeyBinding` 构造参数 |
| 死亡消息 | `death.attack.tgceaddon.<type>` / `.player` | `death.attack.tgceaddon.phaser=%1$s 被相位光束给分解了` | `DamageSource` |

⚠️ `ItemHeadTracker.addInformation` 用 `for (i = 1..5) I18n.format("item.tgceaddon.head_tracker.tip" + (i == 1 ? "" : i))`，并**把结果与键本身比较**：键缺失时 `I18n.format` 返回键名 → 判定「没有」而不输出。所以新增提示不会刷出脏文字，但漏写键也**完全静默**（不报错）。

### 10.2 覆盖科技枪的键（真实例子）

本模组在**自己的** lang 里重新定义科技枪的键，从而改掉科技枪界面的文案。仓库真实例子（两个文件都在最后一行）：

```properties
# assets/tgceaddon/lang/zh_cn.lang:149
techguns.turret.targetMobs=攻击敌对生物
# assets/tgceaddon/lang/en_us.lang:149
techguns.turret.targetMobs=Target Hostile Mobs
```

消费点 `gui/TurretBaseGui.java:202`：

```java
this.drawHoveringText(TextUtil.trans("techguns.turret.targetMobs") + ": "
        + (this.tileent.attackMobs ? GREEN + TextUtil.trans("techguns.yes")
                                   : RED   + TextUtil.trans("techguns.no")), mx, my);
```

**为什么生效**：语言切换时游戏把所有 mod 的 `*.lang` 合并进同一张 `Map<String,String>`，同键**后加载覆盖先加载**。本模组 `required-after:techguns` → 加载在科技枪之后 → 本模组的键胜出，科技枪原文被顶掉。同手法第二例（`zh_cn.lang:9-11`，覆盖科技枪弹药名）：`item.techguns.bolts.name=爆弹` / `item.techguns.boltermagazine.name=爆弹弹夹` / `item.techguns.boltermagazineempty.name=空爆弹弹夹`。

- ⚠️ 资源目录必须是 `assets/tgceaddon/lang/`，但**键的命名空间可以指向别人的 mod**（`techguns.`）。这是覆盖的唯一途径。
- ⚠️ **两个语言文件都要写**。只写 `zh_cn` 的话，英文环境会回落成科技枪原文（或直接显示键名），形成不一致。
- ⚠️ 覆盖只能改**文字**，不能改布局/图标/行为；且是**静默**的：科技枪哪天改了键名这边不会报错，只悄悄变回默认。**每次升级 Techguns 后 grep 一遍** `techguns\.` 键。
- ⚠️ 本模组自己的 `techguns.*` 键只有上述 4 个；`techguns.yes` / `techguns.no` 只是**引用**（未覆盖，沿用科技枪原文）。

---
*基线：TGCEAddon 0.94.2 源码逐文件核对（`ItemElytraJetpack` 396 行、`ConfigHandler` 191 行、`PacketHandler` + 12 个包、HUD 三件套）。*
