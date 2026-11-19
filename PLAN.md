# 无畏机甲（Dreadnought Partner）重建方案 v2

> 状态：设计稿（未开工）。基于 0.57.0~0.86.0 的 30 个迭代版本的全部经验教训。
> 代码库当前在 0.56.2（已回档，无任何伙伴代码）。模型素材与 GeckoLib jar 保留在磁盘。

---

## 0. 上一轮失败的根因清单（本方案要逐一消灭）

| # | 根因 | 症状 | 本方案的对应设计 |
|---|---|---|---|
| 1 | 瞄准参考点不统一（机体中心 vs 枪口） | 偏差随距离/角度变化 | 统一为**枪口基准**，固定点迭代 2 次（§5.1） |
| 2 | 渲染枢轴与弹道枢轴硬编码两处、且改了一处没改另一处 | 抬枪后弹道错位（0.78） | 单一事实源 `DreadnoughtRig`（§3），两处引用同一常量 |
| 3 | 常量修改没生效（TorsoLimit 替换命中别处） | 躯干卡在 ±75°，误差 97°（0.85） | 常量集中 + 编译期引用（无字符串替换）+ 每里程碑核对 |
| 4 | 骨骼叠加的符号/单位/累加问题（TORSO_SIGN、ESC 疯狂旋转） | 朝向反、暂停时旋转 | **放弃叠加**：动画不再驱动 aim 骨骼，模型直接覆盖赋值（§5.2） |
| 5 | 动画状态机与瞄准逻辑同塞在一个 1000 行的实体里，反复拼接出错（重复行、括号失衡） | 大量回归 | 拆组件（§2），实体只做装配 |
| 6 | 动画"起始→循环→结束"三段式调用错乱 | walk/turn 不触发、抽帧 | 显式状态机 + 状态表（§6） |
| 7 | 仰角限位/符号混乱（对空下压） | 打直升机枪口朝下 | 约定集中在 Rig：pitch 正=抬，模型/弹道同号（§3） |
| 8 | 科技枪 NPC 对消失目标 NPE 崩服 | 收回伙伴崩服 | 保留 `TgNpcTargetGuard` + 收回/死亡前清目标 |
| 9 | 弹丸出生碰撞箱未更新、自伤 | 贴脸爆炸 | 保留 setPosition + 按弹丸 ID 自伤免疫 |
| 10 | GeckoLib 未初始化 | 召唤即崩 | 保留 preInit `GeckoLib.initialize()` |

---

## 1. 总体架构：上下半身 = 两个独立身体（用户 0.84 确认的方向）

```
                     ┌─────────────────────────────┐
  下半身 LowerBody    │ rotationYaw（只与前进方向相关）  │
                     │ · 交战时不转（锁定）            │
                     │ · 移动/跟随时朝前进方向限速转    │
                     └──────────────┬──────────────┘
                                    │ 完全解耦
                     ┌──────────────▼──────────────┐
  上半身 UpperBody    │ aimYaw（绝对世界方位，±179 无死区）│
                     │ · 有目标：每 tick 直接 = 枪口→目标的方位 │
                     │ · 无目标：平滑回到与下半身同向（aimYaw→rotationYaw）│
                     │ · aimPitch（±89，正=抬，无机械限位）│
                     └─────────────────────────────┘
```

核心不变量：**上半身朝向每 tick 直接赋值（无平滑、无限速、无死区、无滞回）**，
因此下半身怎么转，下一 tick 上半身必然重新对准 —— 从结构上消灭"身体转动把上半身扭走"。

---

## 2. 模块拆分（每模块一个类，实体只做装配）

| 模块 | 类 | 职责 | 依赖 |
|---|---|---|---|
| 骨架/数据 | `EntityDreadnoughtPartner` | 实体生命周期、DataParameter 同步、交互（Shift+右键切换/收回） | 全部 |
| 常量事实源 | `DreadnoughtRig` | 枢轴、枪口模型坐标、符号约定、射界、转速 —— **唯一来源** | 无 |
| 移动/下半身 | `PartnerLowerBody` | rotationYaw 管理：移动时朝前进方向限速转、交战时锁定 | Rig |
| 瞄准/上半身 | `PartnerAim` | aimYaw/aimPitch 计算（枪口基准迭代）、与下半身同向的归零 | Rig |
| 武器控制 | `PartnerWeapons` | 武器选择（火焰≤10 / 机炮恒 / 火箭≥30 单发）、开火门控 | Rig, Aim |
| 动画状态机 | `PartnerAnimator` | move/combat 双通道三段式状态机 → 写入 DataParameter | 实体数据 |
| 渲染模型 | `DreadnoughtModel` | 加载 geo/animation；`setLivingAnimations` 只做 aim 骨骼**覆盖赋值** | Rig |
| 渲染器 | `DreadnoughtRenderer` | GeoEntityRenderer 薄封装 | Model |
| 物品 | `ItemDreadnoughtPartner` | 召唤/收回/工具提示 | 实体 |
| HUD 提示 | `PartnerHintHud` + `PartnerHintMessage` | 切换模式后 2.5s 居中提示（沿用 ViewPoint 写法） | 网络 |
| 兼容层 | `TgNpcTargetGuard` | 科技枪 NPC 失效目标清理 | 无 |

每模块独立可测；实体文件目标 < 300 行。

---

## 3. 单一事实源：`DreadnoughtRig`（核心防回归措施）

所有"魔数"只在这一处定义，模型与实体**引用同一常量**，禁止任何字符串替换式的修改：

```java
// —— 模型几何（来自 geo 实测，改模型必须同步这里并重新核对）——
MUZZLE_GUN    = {-31, 32, -41}      // 转管机枪枪口（模型单位，y 上抬过 2）
MUZZLE_FLAME  = { 31, 24,   4}      // 火焰喷射器枪口
MUZZLE_ROCKET = {  0, 72,  14}      // 火箭发射器出口
PIVOT_BODY    = {  0, 46,   0}      // 躯干旋转中心
PIVOT_MINIGUN = {-17, 53.5, 11}     // 机枪俯仰枢轴（与 arm_minigun 骨骼一致）
PIVOT_ARM_L   = { 30, 47,   1}      // 左臂俯仰枢轴（与 arm_l 骨骼一致）

// —— 符号与单位约定（渲染与弹道必须同号同单位）——
TORSO_SIGN   = +1      // 模型 body.rotY = toRadians(TORSO_SIGN * (aimYaw - rotationYaw))
PITCH_SIGN   = -1      // 模型 rotX  = toRadians(PITCH_SIGN * aimPitch)；正 pitch = 抬
MODEL_YAW_FWD = -1     // 模型正面 = -Z（Blockbench 实体模型约定）

// —— 射界 / 转速 ——
TORSO_LIMIT = 179      // 上半身基本无限
PITCH_LIMIT = 89       // 无机械限位
BODY_TURN_SPEED = 1.0  // 下半身仅移动时使用（°/tick）
AIM_YAW_TOL   = 6      // 开火方位容差
AIM_PITCH_TOL = 8      // 开火仰角容差

// —— 武器参数（0.77 定稿）——
GATLING_INTERVAL = 2, GATLING_DAMAGE = 15
FLAME_RANGE = 10,  ROCKET_MIN_RANGE = 30, ROCKET_DAMAGE = 40
```

**里程碑 M2 的验收必须包含：日志中的 `枪口朝向` 与客户端上报的渲染枪口位置吻合。**

---

## 4. 同步协议（全部走 DataParameter，客户端零逻辑）

| Key | 类型 | 内容 |
|---|---|---|
| `DATA_AIM_YAW` | float | 上半身绝对世界方位（度） |
| `DATA_AIM_PITCH` | float | 仰角（正=抬） |
| `DATA_MOVE_ANIM` | int | 移动通道动画状态 |
| `DATA_COMBAT_ANIM` | int | 战斗通道动画状态 |
| `DATA_FLAME_ACTIVE` | bool | 火焰喷射中（左臂抬起） |
| `DATA_MODE` | int | 跟随/留守 |

客户端渲染公式（唯一的一处）：

```java
body.setRotationY(Math.toRadians(Rig.TORSO_SIGN * wrapDegrees(aimYaw - entity.rotationYaw)));
arm_minigun.setRotationX(Math.toRadians(Rig.PITCH_SIGN * aimPitch));
arm_l.setRotationX(Math.toRadians(Rig.PITCH_SIGN * aimPitch) + flameRaise);
```

弹道（服务端，同一套约定）：

```java
muzzleWorld = muzzlePos(MUZZLE_GUN, PIVOT_MINIGUN)
    // = 相对枢轴 → 绕X按 PITCH_SIGN*aimPitch 转 → 加回枢轴
    //   → 绕Y按 (rotationYaw + 躯干偏角) 转 → 平移实体位置
```

---

## 5. 瞄准算法（吸取 0.81/0.84/0.86 教训）

### 5.1 枪口基准 + 固定点迭代

```java
// 每 tick（服务端）：
for (i in 0..1) {
    muzzle = muzzlePos(MUZZLE_GUN, PIVOT_MINIGUN)     // 用上一 tick 的 aimYaw/aimPitch
    aimYaw  = atan2(target.z - muzzle.z, target.x - muzzle.x)*180/π - 90
    aimPitch = -degrees(atan2(target.y+eye - muzzle.y, horiz))   // 负=抬，与模型配套
}
// 直接赋值，无平滑 —— 迭代两轮即收敛（0.81 日志实证误差=0）
```

### 5.2 渲染：覆盖赋值，不叠加（消灭 0.61 起的叠加类 bug）

**前提（对美术的要求，写进协作规范）**：所有动画片段（idle/walk/turn/spin_*）**不得驱动 `body`、`arm_l`、`arm_r` 这三根瞄准骨骼的 rotation**；走路摇摆放腿和 `main` 上。
这样模型可以安全地直接覆盖：

```java
// 覆盖而非叠加 → 不可能累加、不存在"动画重置与否"的判断
body.setRotationY(aimRad);
```

若美术无法避免动画驱动 body，则退回 0.65 的"重置感知"幂等方案，但默认不用。

### 5.3 无目标时

```java
aimYaw   = approachAngle(aimYaw, rotationYaw, 8°/tick);   // 回正，与下半身同向
aimPitch  = approachAngle(aimPitch, 0, 8°/tick);
```

---

## 6. 动画状态机（三段式，双通道）

沿用 0.71/0.73 定稿的结构，但状态表明确成文：

**移动通道**（优先级从上到下）：
| 条件 | 状态 | 播放 |
|---|---|---|
| walkStopTicks > 0 | WALK_STOP | `walk_stop` playOnce(1.0x) |
| moving（8tick 滞回） | WALK / WALK_START | `walk` loop(倍速=实际速度/基准) / `walk_start` playOnce |
| 原地转身中 | TURN_START(36t) → TURN | `turn` playOnce → `turn_step` loop(倍速=角速度/每循环角度) |
| 其它 | IDLE | `idle` loop |

**战斗通道**：SPIN_UP(20t) → FIRE(loop) → SPIN_DOWN(20t) → IDLE，与移动通道并行。

开火门控：`阶段=FIRE` 且 `|枪口朝向误差| ≤ 6°` 且 `|仰角误差| ≤ 8°`。

---

## 7. 武器控制（0.77 定稿参数，本方案不变）

| 武器 | 触发 | 弹体 | 参数 |
|---|---|---|---|
| 转管机枪 | 恒（门控通过后） | `BoltProjectile` | 2 tick/发，伤害 15，spread 0.02，速度 3 |
| 火焰喷射器 | 距离 ≤ 10 | `techguns FlamethrowerProjectile` | 原版参数（dmg8/speed0.5/TTL16/drop4-16/min4/g0.01），每 2tick×2 发 |
| 四连火箭 | 距离 ≥ 30 | `RolandMissileProjectile` | 单发轮转，伤害 40，先垂直上升再制导 |

弹丸安全：`setPosition` 出生（更新碰撞箱）+ 弹丸 ID 自伤免疫 + `clearHunters()`（收回/死亡前）。

---

## 8. 实施里程碑（每步都构建、部署、与用户确认后才进入下一步）

| 里程碑 | 内容 | 验收标准 |
|---|---|---|
| **M1 骨架** | GeckoLib 接入 + 实体/物品/渲染器 + 资源安装 + idle/walk 动画 | 召唤、显示、走路/待机动画正常，ESC 不旋转 |
| **M2 瞄准（核心）** | Rig + PartnerAim + 模型覆盖赋值 + 日志自检 | **目标在任何方位（含身后/高空），枪管指向与弹道吻合，误差恒≈0**；这一关不过不往下做 |
| M3 移动/下半身 | PartnerLowerBody + 跟随/留守 + HUD 提示 | 移动时转、交战时锁定；上半身不受下半身影响 |
| M4 机炮 | PartnerWeapons 单武器 | 从枪口出、射速/伤害正确、不破坏地形、不伤自己 |
| M5 火焰 + 火箭 | 双武器 + 左臂抬起 + 距离触发 | 特效/参数正确 |
| M6 动画全量 | 三段式状态机 + 倍速匹配 | 起步/走路/停止/转身/开火三段式衔接 |
| M7 打磨 | 弹药槽 + 炮塔式 GUI（后续可做）、平衡性 | — |

**M2 的日志自检**（写进代码，常开或 DEBUG_IR 开关）：

```
[机甲][瞄准] 目标方位=.. aimYaw=.. aimPitch=.. 枪口世界=.. 目标=.. 误差=..
[机甲][渲染] 客户端上报 body.rotY=.. 期望=..（经包回传或本地对照）
```

---

## 9. 协作规范（给美术/后续开发的固定约定）

1. 模型/动画一律由 Blockbench Geckolib 插件导出，**不手写 geo/animation**
2. 动画名保留导出原样（`animation.idle` 等），代码用全名引用，**不再做前缀剥离**
3. 枢轴改动必须同步 `DreadnoughtRig` 并重新跑 M2 验收
4. aim 骨骼（body/arm_l/arm_r）的动画驱动必须为零（§5.2）
5. 所有常量修改走 Rig，禁止字符串替换

---

## 10. 版本/交付约定

- 版本从 0.57.0 重新起跳（历史已回档，不与旧系列混淆），每里程碑 bump
- 提交信息中文 + `0.x.y` 前缀；只提交自己的文件
- 构建 `mc_gradle --offline --max-workers=2`；部署前删旧 jar（游戏运行时问用户）
