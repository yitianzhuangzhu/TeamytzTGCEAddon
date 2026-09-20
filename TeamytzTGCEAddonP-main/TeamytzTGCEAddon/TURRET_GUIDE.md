# 炮塔系统开发指南（TGCEAddon / MC 1.12.2 / Forge）

> 用途：新增炮塔（BMPT、罗兰之后的第三个、第四个…）时的唯一参照。
> 依据：`EntityBMPTTurret`(685 行)、`EntityRolandTurret`(764 行)、`TurretBaseTileEntMaster`(519 行)、
> `ModelBMPT`(176)、`ModelRoland`(270)、`RenderBMPTTurret`(140)、`RenderRolandTurret`(94)、
> `ItemTurretCard`、`ItemTurretUpgrade` 源码实测。
> 上游参考源码：`D:\download\Techguns2-CE-master (1)\Techguns2-CE-master`（mod_version 2.2.0.1，RFG 构建）。

---

## 0. 一句话架构

```
炮塔基座(共用)                     炮塔(=一种一个)
├ 方块多方块 3x1x3                 ├ 实体 EntityCreature + 2~4 个 AI
│  炮塔控制器(master) + 8 防护板    ├ 模型 ModelBase(Blockbench 导出的 Java 类)
├ TileEntity(能量/物品/红黑石/GUI)   ├ 渲染器 Render<T>(转向/俯仰/补间)
└ 卡片 NBT turretType ────────────►└ 贴图 textures/entities/<name>.png
```

**新炮塔 = 一套「实体 + 模型 + 渲染器 + 贴图」，接到共用的基座上**；基座基本不用改（除非要做新的弹药/升级门控）。

---

## 1. 基座侧（`TurretBaseTileEntMaster`）

- 继承上游 `techguns.tileentities.BasicPoweredTileEnt` → 白嫖 RF 能量存储（`MAX_POWER = 5000`）、红石控制、
  所有者/安全、`ItemStackHandlerPlus` 物品栏与 NBT 同步。
- 结构：master 在中心，周围 8 格同高度 slave（`SLAVE_OFFSETS`）。`checkAndForm()` 形成，
  `BlockTurretBase.FORMED` 方块属性标记；每 10 tick `validateMultiblock()` 自检，缺一格即 `onMultiBlockBreak()` 解散。
- **槽位布局（写新炮塔取弹药时必用）**：

| 槽位 | 常量 | 内容 |
|---|---|---|
| 0–8 | `SLOT_INPUT1` / `INPUTS_SIZE=9` | 弹药输入 |
| 9–17 | `SLOT_OUTPUT1` / `OUTPUTS_SIZE=9` | 弹药输出 |
| 18 | `SLOT_CARD` | 炮塔卡片（决定生成哪种炮塔） |
| 19 | `SLOT_UPGRADE` | 炮塔升级卡 |

- **炮塔实体生命周期**（`update()`，仅服务端）：
  `wantTurret = formed && !getCardType().isEmpty()` → 空则 `spawnTurretEntity()`；有则 `killTurretEntity()`。
  世界重载后按 `mountedTurretUUID` 在 `world.loadedEntityList` 里找回实体，避免重复生成。
- **弹药与能量接口**（炮塔实体调用）：
  - `hasCannonAmmo()/consumeCannonAmmo()` → `ModItems.cannonShell`
  - `hasRocketAmmo()/consumeRocketAmmo()` → `TGItems.ROCKET`
  - `hasNukeAmmo()/consumeNukeAmmo()` → `TGItems.ROCKET_NUKE`
  - `consumeTurretPower(int rf)`
  - ⚠ `InventoryUtil.canConsumeItem(...)` **返回 0 表示"弹药足够"**，所以判定写 `<= 0`（历史上写反过一次）。
- 索敌开关：`attackAnimals`（GUI 按钮）、`getPvpSetting()`（0=不打玩家 / 4=打其他玩家）、
  `isPlayerPlaced()`（false=自然结构/模组放置，视为敌对建筑打所有玩家）、`getOwner()`。
- 升级：`hasUpgrade(ItemTurretUpgrade.TYPE_LEAD_COMPUTING)`（运算卡片，门控提前量计算与核弹变体）。
- 基座渲染：`RenderTurretBase` + `models/block/turretbase_model.json` + `textures/blocks/turretbase_texture.png`
  —— 走 `BlockbenchJsonModel`（JSON 路线，与炮塔本体的 Java 模型路线不同）。

---

## 2. 两种炮塔参数对照（新炮塔照着填这张表）

| 项 | BMPT (`EntityBMPTTurret`) | 罗兰 (`EntityRolandTurret`) |
|---|---|---|
| 索敌/射程 | `ATTACK_RANGE = 64` | `ATTACK_RANGE = 300`（远程防空） |
| 转向速度 | yaw `6.0F`/tick (=120°/s)、pitch `8.0F`/tick (=160°/s) | `YAW_TURN_SPEED = 6.0F`、`PITCH_TURN_SPEED = 8.0F`（同值，只是提成了常量） |
| 俯仰限制 | 上 `PITCH_MAX_UP=60` / 下 `PITCH_MAX_DOWN=10` | 上 90 / 下 20 |
| 对准容差 | yaw 4° / pitch 3° | yaw 10° / pitch 6° |
| 火力 | 左机炮 20 发(`CANNON_DELAY=2`)→左巢 2 火箭(`ROCKET_DELAY=15`)→右机炮→右巢，循环换侧 | 单发导弹，`MISSILE_COOLDOWN=30`，最多 1 发在飞 |
| 弹药/消耗 | 炮弹 10 RF/发、火箭 200 RF/发 | `MISSILE_POWER=300` RF/发 + 1 火箭（升级卡+有核弹→核变体） |
| 发射物(实体 id) | `CannonShellProjectile`(3003)、`BMPTGuidedMissileProjectile`(3012) | `RolandMissileProjectile`(3008)、`RolandMissileProjectileNuke`(3009) |
| 实体锚点 | `master.y + 1.0625` | `master.y + 0.5625` |
| 渲染上移 | `translate(0, 25/16, 0)` | `translate(0, 33/16, 0)` |
| 模型俯仰组 | `gun` + `pitchL(rol)` + `pitchR(ror)` | `tr`（发射架） |
| 模型专属动画 | 无 | `radar` 匀速旋转（`RADAR_ANGLE` 同步，有电才转） |
| 注册实体 id | **3002** | **3007** |
| 血量/移动 | 100 血、移动速度 0 | 同左 |

> **锚点与渲染上移必须成对标定**：实体 y 与渲染 `translate` 是解耦的两个数，模型根节点 y 不同就得重新对。
> 对齐目标：模型底部正好坐在基座顶面。

---

## 3. 实体侧约定（每个新炮塔都要遵守）

1. `extends EntityCreature`，构造 `(World)` 与 `(World, BlockPos masterPos, EnumFacing facing)` 两个。
2. `applyEntityAttributes()`：`MAX_HEALTH`、`MOVEMENT_SPEED = 0`、`FOLLOW_RANGE = 射程`。
3. 同步用 `DataParameter`（`EntityInit` 里 `register`）：
   `FACING`(Integer, 结构朝向)、`TURRET_PITCH`(Float)、罗兰另加 `RADAR_ANGLE`(Float)。
4. `onUpdate()` 服务端分支：取 `getMasterTile()`，为 null 或未成形 → `setDead()`；
   否则每 tick `setPosition(master 中心 + 锚点高度)`、`rotationYaw = yawForFacing(dir)`、写回 `FACING`。
5. **转向自己累积**（`turretYaw`/`turretPitch` 字段），每 tick `approachAngle` 限速逼近，
   再写回 `rotationYawHead`/`rotationPitch`。**不要依赖 `lookHelper`**：它每 tick 把这两个值清零。
6. 索敌：
   - 近程：上游 `TurretEntityAINearestAttackableTarget` + 覆写 `getTargetDistance()` 返回射程
     （基类默认 16，1.12.2 没有 setter；不覆写会出现"射程外目标被锁定、炮塔空转抖动"）。
   - 远程/高速目标：自研扫描 AI（罗兰 `AIRolandTargetSearch` 每 5 tick 一扫，避免高速目标穿过防区漏检）。
   - 过滤条件链：红石允许 → 距离内 → `IMob` / 玩家(PVP 设置+所有者) / 动物(`attackAnimals`) → 俯仰角够得着。
7. 开火 AI：`extends EntityAIBase`，**`setMutexBits(0)`**（否则被其他 mod 注入的常驻任务互斥拦截，永远不开火）。
   `shouldExecute()` 检查"有目标 + 能量 > 0 + 红石允许"；开火前先做**炮口对准检查**（容差内才开火，否则扫射）。
8. 停火但不断头：能量/弹药不足时只重置开火计数，**转向逻辑放在 `onUpdate` 而不是 AI 里**
   （AI 的 `shouldExecute` 返回 false 会让整个 AI 不跑，转向放里面炮塔就僵住）。
9. 其他：`canDespawn()=false`、`isEntityInvulnerable()=true`、`setPositionAndRotationDirect()` 只同步位置与
   yaw/pitch（客户端不要用它改 `rotationYawHead`）、`readEntityFromNBT/writeEntityToNBT` 存 `turretType`。
10. 炮口位置：模型像素坐标 → 世界坐标，必须**复刻渲染器的变换**（俯仰绕发射架中心 → 水平旋转取负 →
    垂直 `(RENDER_TRANSLATE - y3)/16`），见 `EntityRolandTurret.getMuzzlePos()`。

---

## 4. 渲染侧约定

固定顺序（照抄，顺序错就翻车）：

```java
GlStateManager.pushMatrix();
GlStateManager.disableCull();
GlStateManager.translate(x, y, z);
GlStateManager.translate(0.0F, N / 16.0F, 0.0F);   // ① 必须在 scale 之前，否则位移被负缩放翻成向下
GlStateManager.scale(-1.0F, -1.0F, 1.0F);          // ② 行列式 +1 的纯旋转：修 Blockbench 的上下颠倒+左右镜像
GlStateManager.rotate(yawHead - 180.0F, 0, 1, 0);  // ③ 模型零向朝 -Z，镜像后 180-yaw 正好指向目标
this.bindEntityTexture(entity);
this.model.renderTurret(entity, ..., turretPitch /*, radarAngle*/);
```

- **客户端帧级补间**：实体上放 `public float renderYawHead = Float.NaN; public float renderPitch = Float.NaN;`，
  渲染器每帧按 `RENDER_TURN_SPEED`(180°/s) 逼近服务端同步值；差值 > 90° 直接瞬移。
  状态存**实体**上而不是渲染器上（渲染器实例按实体类共享，多座炮塔会串味）。
- 俯仰客户端读 `entity.getTurretPitch()`（dataManager 每 tick 无量化同步），
  **不要读 `rotationPitch`**（被 HeadLook/Look 包交替同步，严重滞后）。
- `getAttackTarget()` 在客户端永远是 null（1.12.2 不同步）→ 渲染判断不要用它。

---

## 5. 模型与贴图约定

- **模型路线 A（炮塔本体用这个）**：Blockbench 5.x → 导出 `Minecraft 1.7-1.12` 的 Java 模型 →
  落到 `com.teamytz.tgceaddon.client.models.machines.ModelXxx extends ModelBase`，
  `textureWidth = textureHeight = 256`。分组就是动画单元。
  水平转向由渲染器整体旋转，**只有俯仰组**在 `renderTurret(...)` 里设 `rotateAngleX`，渲完立刻复位（否则污染下一帧）。
- **模型路线 B（基座方块用）**：`BlockbenchJsonModel` 直接读 `assets/tgceaddon/models/**/*.json`
  （支持 element from/to、rotation、逐面 UV）。要"改贴图不用重编译"可以走这条。
- 贴图：`assets/tgceaddon/textures/entities/<name>.png`，当前 `bmpt.png` / `roland.png` 均为 **256×256**，一个炮塔一张。
- 工作区根 `models\` 里是你的 Blockbench 源文件（含 `.bbmodel` 与导出 `.java`/`.json`），导入 `src` 前注意
  贴图必须放到上面的资源路径、模型类必须放进 `client.models.machines` 包。

---

## 6. 新增一个炮塔的改动清单

> **实体 id 占用表（`ModEntities`，新增顺延到 3014+）**：
> 3001 BoltProjectile · 3002 BMPT 炮塔 · 3003 CannonShellProjectile · 3004 OverloadGuidedMissileProjectile ·
> 3005 CommandLineMissileProjectile · 3006 IRMissileProjectile · 3007 罗兰炮塔 · 3008 RolandMissileProjectile ·
> 3009 RolandMissileProjectileNuke · 3010 CommandLineMissileProjectileNuke · 3011 EntityMuzzleLight ·
> 3012 BMPTGuidedMissileProjectile · 3013 EntityFlare

| # | 文件 | 改什么 |
|---|---|---|
| 1 | `entities/EntityXxxTurret.java` | 新建（可复制罗兰或 BMPT 改参数） |
| 2 | `client/models/machines/ModelXxx.java` | Blockbench 导出 |
| 3 | `client/render/entities/RenderXxxTurret.java` | 新建（贴图路径 + 锚点标定） |
| 4 | `assets/.../textures/entities/xxx.png` | 贴图 |
| 5 | `init/ModEntities.java` | `registerModEntity`，id 顺延（≥3001，勿用小数） |
| 6 | `proxy/ClientProxy.java` | `registerEntityRenderingHandler` |
| 7 | `tileentities/TurretBaseTileEntMaster.java` | **① `spawnTurretEntity()` 加分支 ② `update()` 的 UUID 找回 instanceof** |
| 8 | `init/ModCreativeTabs.java` | 创造栏加入带 `turretType` NBT 的卡片 |
| 9 | `lang/en_us.lang` + `zh_cn.lang` | `item.tgceaddon.turret_card.<type>` |
| 10 | `init/ModRecipes.java` / 蓝图 | 若需要合成 |

**⚠ 第 7 项是目前最大的结构性问题**：炮塔类型→实体是**硬编码 if/else**，加炮塔要同时改两处，
且 UUID 找回那行是 `ent instanceof EntityBMPTTurret || ent instanceof EntityRolandTurret` ——
**漏改会导致新炮塔在世界重载后重复生成或被丢弃**。

### 建议先做的重构（加第三个炮塔之前）

```java
// 1) 统一接口：让基座不必知道具体类
public interface ITurretEntity {
    TurretBaseTileEntMaster getMasterTile();
    boolean isRedstoneAllowed();
}

// 2) 类型 → 工厂 注册表
public final class TurretRegistry {
    public interface Factory { Entity create(World w, BlockPos masterPos, EnumFacing facing); }
    private static final Map<String, Factory> FACTORIES = new LinkedHashMap<>();
    public static void register(String type, Factory f) { FACTORIES.put(type, f); }
    public static boolean isKnown(String type) { return FACTORIES.containsKey(type); }
    public static Entity create(String type, World w, BlockPos p, EnumFacing f) {
        Factory fac = FACTORIES.get(type);
        return fac == null ? null : fac.create(w, p, f);
    }
}
```
配合把两个炮塔实体 `implements ITurretEntity`，则 `spawnTurretEntity()` 变成 `TurretRegistry.create(...)`，
UUID 找回变成 `ent instanceof ITurretEntity` —— 之后加炮塔只动第 5/6/8/9 项 + 新建 3 个文件。

---

## 7. 已知坑（源码注释里踩出来的，必须沿用）

1. `lookHelper` 每 tick 清零 `rotationYawHead`/`rotationPitch` → 转向必须自建累积字段。
2. `getAttackTarget()` 不同步到客户端（永远 null）。
3. 服务端 20tps 转向有台阶感 → 渲染器帧级补间（状态放实体上）。
4. `translate` 必须在 `scale(-1,-1,1)` **之前**。
5. `InventoryUtil.canConsumeItem` 返回 0 = 足够（判定 `<= 0`）。
6. **先查能量与弹药再消耗**：旧罗兰先扣 300 RF 再查弹药，没弹药时每 tick 白耗能量，
   能量归零后 AI 的 `energy > 0` 不成立 → 炮塔永久卡死。
7. `registerModEntity` 的 id 必须 3001+（techguns 用低 id，撞了会反查到错实体）。
8. 方块被破坏时不要再发 TE 更新包（`invalid update packet for null tile entity`）。
9. `setMutexBits(0)`，否则其他 mod（如 DynamicStealth）注入的常驻任务会互斥掉开火 AI。
10. 索敌 AI 必须覆写 `getTargetDistance()`，否则索敌半径恒为 16 格。

---

## 8. 上游 techguns 可复用件（2.2.0.1 源码）

| 类 | 行数 | 用途 |
|---|---|---|
| `techguns.tileentities.TurretTileEnt` | 511 | 上游炮塔基座 TE（本模组另起了一套，未继承；可对照能量/弹药逻辑） |
| `techguns.entities.npcs.NPCTurret` | 384 | 上游炮塔实体（本模组 BMPT 的索敌范式来源） |
| `techguns.client.models.machines.ModelTurretBase` | 168 | 上游基座模型（Java 路线） |
| `techguns.client.models.npcs.ModelTurret` | 62 | 上游炮塔模型（简单版） |
| `techguns.client.render.tileentities.RenderTurret` | 107 | 上游基座渲染 |
| `techguns.gui.containers.TurretContainer` + `TurretGui` | 165 | 上游炮塔 GUI（含 `SlotTurretGun`/`SlotTurretArmor`） |
| `techguns.entities.ai.TurretEntityAINearestAttackableTarget` | 27 | 本模组索敌直接复用 |
| `techguns.TGItems` | — | `ROCKET` / `ROCKET_NUKE` 弹药引用 |
| `techguns.gui.ButtonConstants` | — | GUI 按钮 ID 基准（`BUTTON_ID_REDSTONE` 等） |

---

## 9. 待办与线索

- `lang` 里已有 `tile.tgceaddon.wall_turret.name`（墙面炮塔 / Wall Turret），**代码中不存在** → 预留的炮塔位。
- `ItemTurretUpgrade` 目前只有 `lead_computing`（运算卡片）一种；新炮塔若要专属升级卡，在此扩展 `TYPE_*` 常量 + `hasUpgrade` 分支。
- 弹药目前写死三种（炮弹/火箭/核火箭）；若新炮塔要用自己的弹药，建议在 `TurretBaseTileEntMaster` 里加
  「按 ItemStack 模板匹配」的通用方法，而不是每种弹药再加一对 `has/consume`。
