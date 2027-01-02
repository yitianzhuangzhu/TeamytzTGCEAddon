# FB 战斗机 Boss 与飞行 AI 设计（草案 v1）

> 状态：**设计稿，未改代码**。Phase A 先实现「模型接入 + 可被击中的飞行靶机 + 基础飞行 AI」；武器与完整狗斗行为后续按本文档逐步补齐。
> 相关文档：`docs/13-飞行机制设计-物理与鼠标飞控.md`（飞行物理/FBW）、`docs/15-空对空雷达与火控机制设计.md`。

---

## 1. 目标与边界

### 1.1 目标

- 把 `S:\mc\mod\TGCEAddon\models\entity\boss\fb1` 的模型接入游戏，实体名暂定 **FB**。
- FB 是战斗机 Boss，使用本项目现有的 `FlightController` / `FlightPhysics` 飞行物理（FBW、四元数姿态、真实速度矢量、G 计算），**不是**原版 `EntityLiving` 的走路/飞行。
- 行为：
  1. 平时高空盘旋（巡逻）；
  2. 有空中单位时进入空战：通过机动尝试占据目标**后半球/尾追位置**；
  3. 目标在自身**前方 45° 锥形**内、满足锁定/距离条件时发射空空导弹；
  4. 无空中目标而有地面目标时切换到对地模式：高空盘旋、向下投放/发射对地导弹；
  5. 抗过载能力强，可做 **12G** 机动。
- 空战阶段使用**空对空雷达 + 火控**（详细方案见 `docs/15`）。
- 先做靶机和飞行 AI 验证，随后补充具体行为模式。

### 1.2 暂不做 / 后续补充

- FB 的对地导弹弹种、伤害、投放细节（用户后续补充）；
- 玩家空对空雷达 HUD 的具体视觉样式（用户提供后实现）；
- 复杂多机协同、编队、音效/爆炸特效细节；
- 真实失速/结构损伤（沿用飞行系统的街机化边界）。

---

## 2. 模型与资源接入

### 2.1 现有资源

`models/entity/boss/fb1/`：

| 文件 | 内容 |
|---|---|
| `final_boss.bbmodel` | Blockbench 5.0 free 格式，432 个元素，56 个组/骨骼，贴图 1024×1024 |
| `model.animation.json` | Bedrock 1.8 动画：`animation.fx_flame`、`animation.wing_forward_to_backward`、`animation.wing_backward_to_forward` |
| `texturefinalboss.png` | 1024×1024 贴图 |

模型包围盒（模型单位）：X -104.5~104.5、Y 26~91.2、Z -152~99；即约 **209 × 65 × 251** 单位。按 16 单位=1 格约为 13.1 × 4.1 × 15.7 格。

关键骨骼/组名：
- 机身：`mainbody`、`mid`、`main`、`main2`、`main3`、`cockpit`、`engine`
- 机翼/尾翼：`wing`、`wl`、`wr`、`wlnl`、`wlnr`、`canardl`、`canardr`
- 挂点/武器：`weapon`、`fight`、`fight2`、`agm*`、`et*`
- 特效：`fx`、`group`、`group2`、`group3`、`group4`

### 2.2 转换与接入

`.bbmodel` 不能直接被 GeckoLib 3.0.31 加载，需要先转换：

1. 用 Blockbench 打开 `final_boss.bbmodel`，导出 **Bedrock Geometry**：
   - `assets/tgceaddon/geo/fb1.geo.json`
   - 转换后必须核对骨骼名 `wl` / `wr` / `fx` / `group*` 保留（动画依赖）。
2. 复制动画到 `assets/tgceaddon/animations/fb1.animation.json`。
3. 复制贴图到 `assets/tgceaddon/textures/entity/fb1/texturefinalboss.png`。
4. 新增 `client/models/FB1Model extends AnimatedGeoModel<EntityFB>`：
   - `getModelLocation` → `geo/fb1.geo.json`
   - `getTextureLocation` → `textures/entity/fb1/texturefinalboss.png`
   - `getAnimationFileLocation` → `animations/fb1.animation.json`
5. 新增 `client/render/entity/FB1Renderer extends GeoEntityRenderer<EntityFB>`，在 `ClientProxy` 注册。
6. 实体注册：`ModEntities` 下一个空闲 ID **3029**，注册名 `tgceaddon:fb`；实体类 `EntityFB`。
7. 渲染尺度：模型原尺寸偏大，初始使用 `renderScale = 0.75`（约 9.8 × 3.1 × 11.8 格）；碰撞箱初始 `width=9.0, height=3.2`，实机确认后微调。
8. Phase A 用 `/summon tgceaddon:fb` 生成用于验证（后续可加刷怪蛋/调试命令）。

### 2.3 动画使用

| 动画 | 触发 |
|---|---|
| `animation.wing_forward_to_backward` | 速度/油门升高或进入高速攻击时，机翼后掠 |
| `animation.wing_backward_to_forward` | 减速/盘旋/回收时，机翼前展 |
| `animation.fx_flame` | 发动机尾焰组 `fx/group*`，油门 > 0.1 或高 G 机动时循环；可叠加缩放强度 |

机翼动画是 1 秒过渡动画，不循环；只在跨越速度阈值（例如前掠 <45 m/s、后掠 >65 m/s，带滞回）时切换，避免来回抖动。

---

## 3. 实体与代码架构

### 3.1 实体

`EntityFB extends EntityLivingBase`（暂定）：

- 服务端权威：**飞行物理只在服务端运行**，客户端只接收位置/速度/朝向与视觉状态，不跑第二套物理。
- `onLivingUpdate` / 自定义 tick：
  1. 调用 `AIFlightPilot.tick(...)` 产出 `aimDir`、`throttle`、可选的 `manualPitch/Roll`；
  2. 调用 `FlightController.update(state, profile, input, dt)`；
  3. 调用 `FlightPhysics.step(...)`；
  4. 把结果写回实体位置/朝向/motion（`setPosition`、`rotationYaw/Pitch`、`motionX/Y/Z`）；
  5. 更新 AI/雷达/武器状态。
- 不调用原版 `EntityLivingBase.travel()` 的走路/重力逻辑（覆写 `travel` 为空或忽略）；`noClip`/碰撞按需处理；保留 `attackEntityFrom` 可被玩家攻击。
- 重要：`EntityLivingBase` 默认有重力/摩擦/碰撞；FB 的自定义 `travel` 必须屏蔽它们，位置完全由 `FlightPhysics` 写回，避免“双重物理”。客户端渲染用实体同步位置插值。

### 3.2 飞行 Host 适配层

现有 `FlightController.update(state, profile, input, dt)` / `FlightPhysics.step(...)` 是纯 Java，可直接复用于 AI。建议新增最小适配层：

- `FlightHost`（可选接口）：`getState()`, `getProfile()`, `getWorld()`, `getShooterVelocity()` 等；`PlayerFlightHost` 保持现有逻辑，`AIFlightHost` 包装 `EntityFB`。
- `AIFlightPilot`：根据 AI 模式输出 `FlightInput`（`aimDir`、`throttle`、`manualPitch/Roll`、`gLimit`）。
- 目前 `ClientFlightHandler` 是玩家专属；FB 使用**服务端独立的飞行 tick**，不复用客户端 handler。
- `FlightState` 服务端完整实例挂在 `EntityFB` 上；随实体保存 NBT 的持久字段（或重生时重置）。

### 3.3 G 限制（12G）

- 现 `FlightController` 允许超过 8G，玩家会黑视/红视但不会限制飞机 G。
- 给 `FlightInput`（或 `FlightProfile`）增加 AI 专用 `gLimit`：
  - 玩家保持 0（不限制，保留黑视/红视）；
  - FB 设置为 **12.0**；
  - 控制器把法向加速度需求限制到 `gLimit × g0`，从而 AI 不会拉出超过 12G 的机动。
- FB 的 `FlightProfile` 需保证在战术速度（约 70 m/s 以上）能实际达到 12G：
  - 初始建议：mass 180 kg、wingArea 3.2 m²、clMax 2.2（70 m/s 时最大升力约 12G；90 m/s 以上可超过 12G，再由 `gLimit` 夹住）。
- 12G 不受黑视/红视影响（FB 是 Boss，不走玩家 G 生理）。

---

## 4. 行为状态机（服务器 AI）

### 4.1 状态

| 状态 | 说明 |
|---|---|
| `PATROL` | 无目标：围绕出生点/战区中心高空盘旋 |
| `INTERCEPT` | 有空中目标：接敌，朝目标/前置点飞行 |
| `TAIL_CHASE` | 尝试到达目标后半球（尾追位置）；持续调整航向/速度 |
| `ATTACK` | 目标进入自身前方 45° 锥体且锁定/距离满足：选择弹药并发射 |
| `EXTEND_REACQUIRE` | 过冲、距离过近或能量不足：先拉开/脱离，再掉头重新接敌 |
| `GROUND_ORBIT` | 无空中目标且有地面目标：高空盘旋 |
| `GROUND_ATTACK` | 对地攻击窗口：向下投放/发射对地武器（弹种待定） |
| `RETURN` | 目标丢失/阶段结束：返回巡逻空域 |

状态切换优先级：**空中目标存在 → 空战状态**；否则有地面目标 → 对地状态；否则 `PATROL`。

### 4.2 巡逻 / 盘旋

Phase A 的靶机行为：

- 生成时记录锚点 `(anchorX, anchorY, anchorZ)`（默认出生位置，可配置）；
- 以锚点为中心水平盘旋：半径约 140 格、高度 `anchorY` 以上约 120 格（夹在安全高度 120~220，且不超过世界建筑上限）；
- 目标速度约 70% 油门（约 70~80 m/s，按 FB profile 调）；
- 盘旋时 `aimDir` = 圆周切线方向 + 高度修正；FBW 自动压坡度转弯；
- 每 20~40 tick 更新一次航点；盘旋轴心/半径/高度参数化，便于后续改成竞技场。
- 地形安全：若 `posY` 接近地面/海面/低于安全高度，优先抬头并增加油门；若前方视距内撞山，提前拉起。

### 4.3 空战识别与目标选择

- “空中目标”判定：`AirborneTargetUtil.isAirborne` 或玩家处于 CUSTOM 飞行/持续离地（高度 > 地面 5 格）；目标必须是敌对/可攻击单位（玩家优先）。
- 目标选择：
  - 雷达/红外探测到的空中单位中，优先当前目标（滞回，避免频繁切换）；
  - 否则按“最近 + 威胁/朝向”选择；
  - 目标丢失（死亡/消失/脱锁）→ 保持最后位置 `lastKnownPos` 一段时间（约 10 秒）用于重新搜索，超时回巡逻。
- 当前目标在玩家身上时，RWR/雷达告警交互见 `docs/15`。

### 4.4 狗斗：尾追与发射条件

FB 的目标是进入目标**后半球**（尾追位置）：

- 定义目标前方方向 `targetDir`：目标速度单位向量（速度很小则目标视线/朝向）；
- “后半球”判定：`dot(targetDir, normalize(bossPos - targetPos)) < -0.2`，即 FB 位于目标尾部后方约 78.5° 锥体内；
- 尾追目标点：`tailPoint = targetPos - targetDir * TRAIL_DISTANCE`（初值 60 格）；
- 不在后半球时：
  - 远距离：朝目标前置拦截点飞行（`targetPos + targetVel * t_lead`）；
  - 中近距离：朝 `tailPoint` 或其延长线飞行，优先“切内圈”占据尾部；避免从目标正前方直冲；
- 进入后半球/合适距离后：
  - 持续让目标保持在自身前方（发射锥内）；
  - 根据距离、接近率、过载能力调整油门/减速（避免过冲）。

**发射门限（全部满足）**：

1. 目标在 FB 自身前方 **45° 锥形**内（`dot(bossForward, normalize(targetPos - bossPos)) >= cos45° = 0.7071`）；
2. 所选导弹的锁定/制导条件成立（雷达弹需空对空雷达锁定；红外弹需导引头热源锁定）；
3. 距离在所选导弹的 `[minRange, maxRange]` 内；
4. 火控冷却结束（同一目标/弹种冷却，初值 4 秒）；
5. 目标可见/LOS 满足（雷达弹需雷达 LOS；红外弹需热源在导引头视场内）。

不满足时进入 `EXTEND_REACQUIRE`（继续咬尾/重新占位），不强行从正前方发射。

**双弹种选择（初值）**：

| 距离/条件 | 优先弹种 |
|---|---|
| 距离 > 130 格且有雷达锁定 | 雷达弹（远距离倾向） |
| 距离 <= 130 格且红外导引头可锁定 | 红外弹 |
| 无雷达锁定/雷达被 39 规避 | 红外弹（若红外锁定） |
| 进入最小发射距离（约 15 格） | 不发射，继续/脱离 |

- 红外弹：复用玩家空对空红外弹 `AirToAirMissileProjectile` 的参数（5 秒 +100 m/s 动力段、热追踪、可被热诱弹/39 以外的红外对抗影响按现有热源系统）；**RWR 不产生 MSL**。
- 雷达弹：新 `A2ARadarMissileProjectile`（详见 docs/15），半主动雷达制导，**RWR 显示 MSL**；目标做 39 规避会脱锁，导弹进入惯性段可被躲开。
- Boss 发射的导弹需继承 FB 当前速度矢量（不只是玩家）；`ProjectileUtil` 需扩展支持非玩家 `EntityFB` 射手（或把 boss 速度注入弹体初速）。

### 4.5 对地模式（结构先搭，弹种待定）

- 触发：无空中目标，且存在地面目标（玩家或其他地面单位；或指定坐标目标）；
- 行为：高空盘旋，半径/高度可配置（初值：距离目标 120~180 格、高度 180 格以上）；盘旋期间保持目标在侧/前下方视场内；
- 当目标进入允许投放窗口（距离/LOS/冷却）→ `GROUND_ATTACK`：
  - 向下投放/发射对地导弹（弹种、速度、伤害、引信等待后续补充）；
  - 投放后脱离、重新爬升/盘旋，不俯冲进近；
- 地面目标丢失或玩家起飞 → 立即评估切换到空战。
- Phase A 不做对地攻击，只保留状态槽位。

### 4.6 受击、死亡与测试

- FB 可被玩家枪械/导弹伤害；`attackEntityFrom` 正常结算；死亡爆炸/掉落待后续补充；
- Phase A：作为“靶机”，不做任何攻击，也不启用雷达/导弹；血量暂定较高（如 300）便于测试，可由代码/配置调整；
- 受击时可暂时不做 AI 反应（后续可加规避/反击）。

---

## 5. 飞行参数（初值，待实机调参）

FB 的 `FlightProfile`（建议新增 `fb_fighter`）：

| 参数 | 初值 | 说明 |
|---|---|---|
| mass | 180 kg | 比玩家背包 120 kg 重 |
| wingArea | 3.2 m² | 70 m/s 时可拉约 12G |
| span / chord | 4.2 / 0.8 | |
| thrustMax | 8000 N | 高速战斗机推力 |
| cl0 / clAlpha / clMax | 0.08 / 4.5 / 2.2 | 沿用街机气动 |
| cd0 / kInduced / cyBeta | 0.05 / 0.045 / 3.0 | |
| inertia roll/pitch/yaw | 25 / 35 / 45 | |
| 力矩系数 | 沿用玩家配置（clDeltaA .06、clP -1.2、cmAlpha -1.2、cmDeltaE .5、cmQ -20、cnBeta .8、cnDeltaR .08、cnR -4） | |
| 控制增益 | 沿用玩家配置（kPath 1.5、kRoll 3.0、kRollDamp .2、kAlpha 1.2、kPitchRateDamp .2、kBeta .2、kYawRateDamp .8） | |
| max roll rate / actuator | 300°/s / 0.10 s | |
| vMaxTarget | 95 m/s | 满油门平飞渐近速度（可调） |
| vMinSpeed | 30 m/s | 低于后 AI 必须加油门/脱离 |
| gLimit | 12.0 | AI 控制上限（新字段） |

- 12G 实际可达性校验：70 m/s 时 q̄≈3001 Pa，CLmax 2.2、S 3.2 → 最大升力≈21.1 kN，180 kg × g ≈1.76 kN → 约 12G；速度更高时可超过 12G，由 `gLimit` 夹住。
- AI 油门策略：远距接敌/爬升用高油门；盘旋用约 70%；攻击/尾追按能量与接近率调整，保持速度 ≥ vMinSpeed；过冲前收油门/做减速机动。
- 若 Phase A 实测 12G 不够或过载过大，调整 mass/wingArea/thrust/CLmax 后再固化；G 限制器始终生效。

---

## 6. 与雷达/火控的接口（详见 docs/15）

- FB 拥有自己的 `AirRadarSystem`（服务器）；空战时雷达搜索/锁定目标；
- 雷达接触状态同时用于：
  1. 选择目标/进入空战；
  2. 火控发射门限；
  3. 雷达弹制导（脱离锁定→惯性）；
  4. 玩家 RWR 告警（被雷达照射/锁定）；
  5. 玩家雷达 HUD（如果玩家雷达模块/显示后续启用，也能看到 FB）；
- 39 规避：目标垂直于雷达视线飞行使雷达脱锁 → 雷达弹失导；RWR 的 RLD/MSL 随之消失（详见 docs/15）。
- 红外弹不依赖雷达锁定，只依赖热源与导引头（与玩家 A2A 红外弹一致），所以 39 不会让红外弹脱锁（热诱弹按现有热源机制处理）。

---

## 7. 渲染/同步

- 服务端：`EntityFB` 保存 `FlightState`、AI 状态机、目标、雷达、武器冷却；每 tick 更新位置/朝向。
- 客户端：不运行 FB 物理；通过普通实体同步获得位置/速度/朝向；GeckoLib 只负责模型/动画。
- 视觉状态同步：
  - 用 `EntityDataManager` 同步 `wingState`（前掠/后掠）与 `thrustVisual`（0~1，供尾焰）；
  - 或由客户端读取实体速度/姿态推断；优先数据同步，避免客户端与服务器判断不一致；
  - 机翼动画切换需带滞回，尾焰动画仅在油门 > 阈值播放。
- 目标/雷达状态不必发给客户端除非需要 Boss 血条/调试 HUD；Phase A 可只同步位置与视觉状态。

---

## 8. 分阶段实现

### Phase A（本轮优先）
1. 模型转换/资源放入、GeckoLib 模型与渲染器、`EntityFB` 注册（ID 3029）、基础碰撞箱与渲染尺度；
2. FB 飞行进程：`AIFlightPilot` + 服务端 `FlightController/FlightPhysics` 驱动；
3. `PATROL`：高空圆周盘旋/航点 + 高度/地形安全；
4. 靶机模式：可被玩家攻击、无武器/无雷达攻击；提供 `/summon tgceaddon:fb` 验证；
5. 日志：AI 状态、速度、G、目标/高度、12G 限制验证；GeckoLib 机翼/尾焰动画初版。

### Phase B
- 空对空雷达核心（docs/15）：搜索/跟踪/锁定/39 脱锁；玩家雷达 HUD 等待样式资源；
- RWR 集成：FB 雷达照射/锁定 RWR（RLD/敌跟踪），不发射武器；
- 雷达目标选择/尾追状态机骨架（可先无武器）。

### Phase C
- 空战 AI 完整化：尾追占位、发射门限（前方 45° 锥）、弹药选择、冷却、过冲/脱离/重新接敌；
- 红外弹（复用玩家 AAM IR）与雷达弹（新弹种）+ RWR MSL + 39 规避；
- 12G 限制与机动测试。

### Phase D
- 对地模式：高空盘旋、向下投弹/发射（弹种与参数由用户补充）；
- Boss 血条/死亡/掉落/音效/平衡。

---

## 9. 待用户确认 / 后续补充

1. 雷达 HUD 的具体样式和显示位置（用户提供图/资源后实现）；
2. 玩家雷达的启用条件：头显模块？单独雷达升级？默认常显？（`docs/15` 有建议）；
3. 玩家火控是否需要按键锁定/切换目标（还是自动选最近/最热）；玩家何时获得雷达制导 A2A 弹；
4. FB 对地武器类型、伤害、射程、投放方式；
5. FB 生成方式（`/summon`、刷怪蛋、Boss 召唤物）、血量、死亡掉落、Boss 血条；
6. 巡逻锚点/半径/高度、FB 的 V_MAX（初始 95 m/s）与导弹参数初值是否需要按战斗体验调整；
7. 后续是否要加入其他空战动作（加速/俯冲攻击/规避导弹等）。


---

## 10 1.13.0 补充：FB 雷达与红外对抗规格（FB 本体尚未实装）

> 用户 1.13.0 口头补充，先记录规格；FB 的飞行/血量/武器等具体参数按要求**暂不改动**，待后续完整方案实装。

- **FB 雷达**：探测范围 **120°**（与玩家相同的锥体口径：半角 60°），最大探测距离 **500 格**；
  FB 用该雷达搜索/锁定空中目标。
- **红外对抗**：玩家发射红外弹时，FB 会**自动抛射热诱弹**（红外诱饵）进行对抗；
  热诱弹要与 FB 当前速度矢量一致（惯性），不能留在原地或只继承部分速度。
- **热诱弹速度机制已具备**：1.13.0 已在 `EntityFlare.deployFrom(world, shooter, upOffset, sideOffset)`
  实现完整速度矢量继承（玩家用 `PlayerVelocityTracker`，其它实体用 motion），FB 接入时直接调用；
  具体触发距离、双发数量、冷却、是否仅对锁定它的红外弹生效待完整方案确定。
- 玩家 1.13.0 已实装独立的雷达/火控升级与 39 规避记录；详见 `docs/15` §9。


---

## 11 1.13.2 Phase A 实装记录（当前已落地）

> 本次只做 Phase A：模型接入 + 服务端飞行 AI 靶机；**仍未做武器、雷达锁定、自动热诱弹、对地攻击**。

### 11.1 模型/资源
- 源文件保留在 `models/entity/boss/fb1/`（未提交原始 bbmodel）；转换产物：
  - `assets/tgceaddon/geo/fb1.geo.json`（56 骨骼 / 432 立方体；`mainbody` 为根；`wl`/`wr`/`fx`/`group*` 等骨骼名保留）
  - `assets/tgceaddon/animations/fb1.animation.json`
  - `assets/tgceaddon/textures/entity/fb1/texturefinalboss.png`
- 转换时已把 **0.75 渲染缩放** 烘进 geo 坐标（GeckoLib 3.0.31 的 `GeoEntityRenderer` 没有可用 preRenderCallback），并把模型底面贴到实体脚底、前后居中；`visible_bounds_*` 同步。
- `client/models/FB1Model.java`：`AnimatedGeoModel<EntityFB>`；Phase A 不注册动画控制器，在 `setLivingAnimations` 里：
  - `wl`/`wr` 按速度 45~65 m/s 在机翼前掠 52.5° / 后掠 -22.5° 间插值；
  - `group`/`group2`/`group3`/`group4` 按油门 + 2 tick 相位闪烁（尾焰）。
  - `fb1.animation.json` 的 `animation.fx_flame` / `wing_*` 仍随模型加载，后续可改用 GeckoLib 控制器播放。
- `client/render/entity/FB1Renderer.java`：
  - `GeoEntityRenderer<EntityFB>`，shadowSize 1.5；
  - 重写 `applyRotations`：在父类 yaw 之后叠加 `-rotationPitch` 与 `-bank`（GeoEntityRenderer 默认不会把实体俯仰/滚转应用到模型，否则飞机永远平飞）。
- 实体注册：`ModEntities` 注册 `tgceaddon:fb`，实体 ID **3029**，tracking 256 / update 1 / 速度同步 true；客户端 `ClientProxy` 注册 FB1Renderer；语言 `entity.tgceaddon.fb.name`。
- 实体尺寸：`setSize(9.0F, 3.2F)`；血量 300（靶机）。

### 11.2 飞行 AI / 实体（`EntityFB` + `flight/ai/FBAIPilot`）
- `EntityFB extends EntityLivingBase implements IAnimatable`：
  - 服务端权威；`onLivingUpdate` 里跑 `FBAIPilot.tick` → `FlightController.update` → `FlightPhysics.step(dt=0.05, substeps=4)`；
  - 覆写 `travel` 为空（禁用原版走路/重力/摩擦），位置由物理结果 `setPosition` 写回；
  - `rotationYaw/rotationPitch` 由 `FlightMath.yawPitchRoll(flightState)` 写回；motion = 速度/20；
  - 地形保护：`world.getTopSolidOrLiquidBlock + 6` 作为最低高度；低空由 AI 强制抬头；
  - 挂机/存档：NBT 保存 `FlightState` 速度/机体基/油门 + pilot 锚点/目标高度/盘旋角；
  - 数据同步：`DATA_VISUAL_SPEED`、`DATA_VISUAL_THROTTLE`、`DATA_VISUAL_BANK` 供客户端模型/渲染器；
  - 无重力、无 AI 攻击、可被 `attackEntityFrom` 伤害（靶机）。
- `flight/ai/FBAIPilot`（Phase A 只有 `Mode.PATROL`）：
  - 以出生位置为锚点，盘旋半径 140；目标高度 = `clamp(出生高度 + 120, 120, 220)`；
  - 径向+高度保持：切向 + 径向修正 `clamp((140-r)/140*2.5, ±0.9)` + 高度修正 `clamp((targetAlt-y)/80, ±0.8)`（`orbitDir=+1`）；
  - 油门 70%（低于目标高度 40 格时 85%；低于 75 格时 100%）；起飞初速 60 m/s；
  - `FlightInput.gLimit = 12.0`（`FlightInput` 新增 gLimit；`FlightController` 对自动法向加速度需求按 `gLimit*G0` 夹取；玩家默认 0，行为不变）。
- 飞行参数：`FlightProfile.PLAYER_FB1`（docs §5 初值：mass180/wingArea3.2/clMax2.2/thrust8000/V_MAX95/V_MIN30）。
- 单机 headless 纯物理验证（FBAIPilot 同款径向+高度控制律）：
  - 从 y=64/100/180/240 出生，3000 tick 后高度分别约 172.6/208.6/208.6/208.6（目标 184/220/220/220）；
  - 盘旋实际半径约 183 格（目标 140，控制器存在稳态外偏）；速度约 61~83 m/s；maxG 约 9.1（12G 限制未触发）。
  - 以上为纯物理仿真，**未在客户端实机确认模型朝向/大小/动画**；实机如模型前后/朝向不对，优先检查 FB1Renderer 的 `applyRotations` 与 geo 朝向。

### 11.3 生成与验证
- `/summon tgceaddon:fb`（建议在空中/summon 后自动起飞）；刚生成时会在当前位置以 60 m/s 前进并爬向盘旋高度。
- 日志（`TGCEAddon.DEBUG_IR` 开启时每 100 tick 一条）：
  `[FB] state=PATROL speed=... m/s throttle=... alt=... targetAlt=... G=... pos=(...)`
- 待实机验证：模型是否正常渲染/朝向、机翼后掠与尾焰、盘旋是否稳定、能不能被枪/导弹伤害、是否进入其他系统（雷达/罗兰）的空中目标判定。


### 11.4 1.13.3 调整
- **取消机翼前后掠**：FB1Model 不再按速度插值 wl/wr 旋转，机翼保持 geo 默认姿态（用户要求当前不做前后掠）。
- **喷气粒子**：FB1Renderer 在机体尾部左右喷口每游戏 tick 生成一对 `FlamethrowerTrailFlames`（与玩家喷气背包同一 FX / 参数），位置取模型局部 x=±0.8、y≈1.05、z≈+5.6 格并跟随 yaw/pitch；不再按渲染帧无限制生成。
- **温度**：`TemperatureSystem` 新增 `ENTITY_FB = 800.0D`，`entity instanceof EntityFB` 时返回 800°C（固定值；可被红外热源系统识别）。
- **性能**：EntityFB 地形保护从每 tick `getTopSolidOrLiquidBlock` 改为每 20 tick 检查一次且只查询已加载区块，避免高速飞行时同步加载区块造成卡顿。
- 说明：11.1 中“机翼按速度插值”的描述已被本节取消。


### 11.5 1.13.4 强制渲染与崩溃兜底
- **FB 强制渲染**：`EntityFB.ignoreFrustumCheck = true`，覆写 `isInRangeToRenderDist/isInRangeToRender3d` 返回 true；
  `FB1Renderer.isVisible` 返回 true；`ModEntities` 中 FB tracking range 256 → 512。
  目的：不因实体视锥剔除、渲染距离剔除或优化 mod 的可见性判断把 FB 隐藏。
- **Techguns 僵尸矿工崩溃兜底**：`MixinEntityAIAttackTGMeleeGuard` 在
  `techguns.entities.ai.EntityAIAttackTGMelee.func_75246_d` 入口检测 attackTarget 为 null 时取消本次 AI tick，
  修复 `crash-2026-12-17_19.43.55-server.txt` 中 ZombieMiner 的 Ticking entity NPE（Techguns 自身 AI 缺陷）。


### 11.6 1.13.5 FB 最大速度调整为 60
- `FlightProfile.PLAYER_FB1` 的 `vMaxTarget`：95 → **60 m/s**（用户要求，便于玩家攻击；V_MIN 仍 30）。
- 满油门平飞最大 60 m/s；AI 70% 油门盘旋约 46~60 m/s（纯物理仿真 3000 tick：盘旋实际半径约 171，最大 G 约 6.9，gLimit 12 仍作为上限）。
- 注意：若在 60 m/s 平飞，机翼在 clMax 2.2 下最大升力约 8.8G，达不到 12G；12G 上限保留，实际可用过载取决于当时速度（俯冲/加速时更高）。


### 11.7 1.13.7 FB 模型转换修正（贴图/部件错位）
- 之前的 geo 直接照搬 Blockbench free 坐标，没有做 Blockbench→Bedrock 的坐标转换：
  - Bedrock 需要 X 镜像：cube.origin.x = -(from.x + size.x)，bone/cube pivot.x 取反；
  - cube/bone 旋转：rotation.x/y 取反，z 不变；
  - `inflate` 需要保留（之前漏掉 9 个 cube 的 inflate）；
  - 1 个缺少 `uv_offset` 的 cube 使用 [0,0]（与 faces 推导一致）。
- 1.13.7 已按 Blockbench 官方 `compileCube/compileGroup` 的转换规则重新生成
  `geo/fb1.geo.json`（仍烘入 0.75 缩放、底面贴脚底、水平居中），并保留 56 骨骼 / 432 cube。
  这应同时修复贴图错位与部分部件错位（此前是 X 未镜像 + 旋转轴未取反导致的）。


### 11.8 1.13.8 FB 贴图错位的真正原因与修正
- 1.13.7 之前把 **0.75 渲染缩放烘进了 geo 的 cube `size`**。Bedrock/GeckoLib 的 box UV 会用
  cube 的 `size` 推导每个面的 UV 矩形（见 GeckoLib `GeoCube.createFromPojoCube`），cube 尺寸被缩小
  后每个面的 UV 区域随之缩小 → 贴图整体错位；同时部件位置虽有缩放但仍可能与预期不符。
- 1.13.8 改为：
  - `geo/fb1.geo.json` 直接使用 **Blockbench 5.2.4 导出的原始 Bedrock 几何**（与官方 `Codecs.bedrock.compile()`
    输出逐字段一致；仅把 identifier 改为 `geometry.fb1`），**不修改任何 cube size / UV / 旋转 / pivot**；
  - `FB1Renderer.applyRotations` 在姿态旋转后追加 `scale(0.75)` + `translate(0,-1.625,+1.65625)`，
    完成缩放、底面贴脚底、水平居中；
  - 机翼仍保持模型默认静态姿态，尾焰组仍由 FB1Model 控制显示。
- 校验方式：用本地 Blockbench 5.2.4 打开 `final_boss.bbmodel`，调用 `Codecs.bedrock.compile()` 导出，
  与我们的 geo（1.13.7 版本）逐骨骼/立方体比对，几何/旋转/UV/inflate 差异为 0；差异只在烘焙缩放。


### 11.9 1.14.0 FB 空对空雷达与空战（Phase B/C 初版）
- **FB 雷达**：120° 锥体（半角 60°）/ 500 格；只探测空中玩家（`AirborneTargetUtil` 或 CUSTOM 飞行），
  带地形/液体遮挡（`rayTraceBlocks`）；每 tick 更新目标/锁定。
  - 连续可见 20 tick 完成锁定；目标持续 39/notch（速度 >0.75 格/tick，径向比 < sin15°）20 tick 脱锁；
  - 目标离开雷达 80 tick 后放弃；
  - 暴露 `canRadarSee(Entity)` / `isRadarLockedOn(Entity)`，RWR 扫描器据此显示 RLD 与“敌跟踪”。
- **空战 AI**（FBAIPilot）：
  - 不在目标后半球 → 瞄准目标后方 60 格的尾追点；
  - 已在后半球 → 瞄准目标前置点，保持目标在机头前方；
  - 距离 <35 格 → 先直线脱离 40 tick；
  - 12G 限制、70%->85% 油门、低空保护。
- **武器**：
  - 前方 **45° 发射锥** + 距离/冷却；远距（>130 格）优先雷达弹，中近距红外弹；
  - IR：`AirToAirMissileProjectile`（玩家同款 AAM，初始速度=FB 速度，5s +150m/s，比例制导/6°/tick）；
  - 雷达弹：新增 `A2ARadarMissileProjectile`（继承 Roland：半主动、近炸、RWR MSL、39 失导）；
    `ModEntities` 注册 ID 3030；渲染用 `RenderRocketProjectile`；
  - 发射冷却 80 tick；距离 <25 不发射；无雷达锁时远距等待，不拿 IR 远射。
- **热诱弹**：`ItemIRLauncher.fireProjectile` 发射红外弹后调用 `EntityFB.onPlayerInfraredLaunch`，
  500 格内 FB 每 20 tick 最多抛一对 `EntityFlare.deployFrom`（继承 FB 速度）。
- **RWR**：`RadarWarningProvider` 新增 FB 雷达 RLD/tracking、识别 A2A 雷达弹 MSL；39 脱锁后失导的雷达弹不再报 MSL。
- 未做：对地模式（GROUND_ORBIT/GROUND_ATTACK）、Boss 血条/掉落/音效、FB 专用雷达弹进一步调参；Boss 完整参数方案仍待用户提供。


### 11.10 1.14.1 前半球可攻击 + RWR 显示“？”
- **前半球攻击**：FB 发射锥由 45° 半角改为**前半球（±90°）**：`LAUNCH_CONE_COS = 0`；
  目标在 45° 以内用 IR（需 IR 导引头视场内），45°~前半球用雷达弹（需雷达锁）。
  AI 在目标处于前半球时直接压向目标前置点（不再只在后半球攻击）；雷达探测保持 120°/500 不变。
- **RWR 信号显示**：`RwrElement` 接触点文字由 `RLD`/`MSL` 统一改为 `？`；
  上方“敌跟踪/敌导弹”提示框保持不变。


### 11.11 1.14.2 RWR 分类显示修正 + 对头/指向攻击逻辑
- **RWR 显示**：新增 `RadarWarningMessage.TYPE_FB_RADAR = 2`；RWR 接触点：
  - FB 机载雷达 → `？`
  - 雷达制导导弹 → `MSL`
  - 其它雷达（炮塔/罗兰等）→ `RLD`
  顶部“敌跟踪/敌导弹”状态框保持。
- **FB 攻击逻辑**：不再刻意切尾追、不再把机头转离玩家去飞尾追点；
  只要目标在雷达/可见范围内，`FBAIPilot` 始终朝目标前置点追逐，**尽可能保持机头指向玩家**；
  对头对冲（head-on）时同样会直接指向并发射（前半球发射锥、雷达/IR 条件满足即可）。
- 移除了过近时转向脱离的提前改平分支（原 `extendTicks`）；低空保护保留。


### 11.12 1.14.3 RWR 细分显示 + FB 视觉/玩家锁定索敌 + 热诱弹白烟
- **RWR 标签**：
  - 罗兰炮塔雷达 → `RLD`（`TYPE_RADAR`）
  - 其它炮塔的雷达模块 → `AI`（新增 `TYPE_AI_RADAR = 3`）
  - FB 机载雷达 → `？`（`TYPE_FB_RADAR = 2`）
  - 雷达制导导弹 → `MSL`
- **FB 视觉索敌**：`VISUAL_RANGE = 120` 格，任意方向、无方块遮挡的玩家（不要求空中）都可成为目标；视觉本身不触发 RWR。
- **玩家雷达锁定反制**：`PlayerRadarProvider.isLockedOn(player, fb)` 公开查询；玩家火控锁定 FB 时，FB
  立即获知该玩家位置并设为目标（即使不在 FB 雷达/视觉范围内）；失去锁定后按常规丢失 80 tick 逻辑处理。
- **热诱弹强制渲染**：`EntityFlare` 设置 ignoreFrustumCheck + 渲染距离恒 true，`ForceRenderHandler` 每 tick 强制标 true；
  实体 tracking range 128 → 512，保证远处也收到实体以渲染附着粒子。
- **热诱弹特效重做**：去掉原版岩浆粒子/普通灰烟；新增 `TGCE_FLARE_SMOKE`（`particles/flare_smoke.txt` +
  `textures/fx/flare_smoke.png`，3x3 白色烟雾帧），客户端用 `TracerHelper.attach` 一次性附着到热诱弹实体，
  形成白色烟迹；每 2 tick 生成一颗 FIREWORKS_SPARK 作为烟迹前端白色亮星。


### 11.13 1.14.4 FB Boss 血条 + 三阶段行为 + 机炮 + 四联导弹
- **Boss 血条**：新增 HUD `FBBossBarElement`（顶部中央，最近一只 FB 的名称与血条）；
  血量 >2/3 绿、1/3~2/3 黄、≤1/3 红。
- **行为阶段**（`EntityFB.getCombatPhase()`，MAX_HEALTH=300）：
  - **phase 1（>200）**：保持现有空战 AI（雷达 120°/500 + 视觉 120 格内发现玩家 → 指向攻击；无目标则盘旋）；
  - **phase 2（100<health≤200）**：进入近距离格斗，始终朝玩家前置点纯追踪；启用机炮；
  - **phase 3（≤100）**：同样近距离格斗 + 机炮；导弹改为**一次四枚**，方向相对机头分别偏上/下/左/右 15°。
- **机炮**：新增 `FBCannonBulletProjectile`（继承 Techguns `AdvancedBulletProjectile`，实体 ID 3031，
  渲染 `RenderAdvancedBulletProjectile`，客户端挂粗曳光）；phase2/3 在 180 格、机头前方 12° 内按 4 tick 间隔
  发射（带目标速度提前量，伤害 2.0/发）。
- **四联导弹**：phase3 每次发射 4 枚（雷达弹或红外弹按原选择逻辑），初始方向 = 机头旋转上/下/左/右 ±15°；
  cooldown 仍 80 tick。
- **全局逻辑**：得知玩家存在（雷达/视觉/玩家雷达锁定）后持续纯追踪攻击；目标丢失 80 tick 后清空目标，
  FBAIPilot 回到 PATROL 高空盘旋（锚点不变）。
- **热诱弹粒子微调**：移除 FIREWORKS_SPARK 烟花亮星；TGCE_FLARE_SMOKE 白烟数量 ParticleCount 1→3~4，
  尺寸 0.45~0.75，继续使用 3x3 白色烟雾贴图与强制渲染/跟踪 512。


### 11.14 1.14.5 三个喷气背包换燃料罐 + FB 热诱弹库存设计
- **喷气背包燃料罐（T1/T2/T3 共用 ItemElytraJetpack + ServerFlightHandler）**：
  - 采用 TG 原版喷气背包设计：燃料耗尽时自动消耗背包中的满 `FUEL_TANK`，把当前背包耐久清零，并返还 `FUEL_TANK_EMPTY`；
  - 1.14.5 起不再限制必须在 CUSTOM_GLIDE 才能换罐：地面/停机（OFF）、CUSTOM_POWERED、CUSTOM_GLIDE、
    JETPACK_ASCENT 任意阶段耗尽都会立即换罐；有足够燃料罐时飞行中不会因耗尽而断油；
  - 燃料罐不足时仍走原逻辑（客户端检测到耗尽后进入滑翔/停飞）。
- **FB 热诱弹设计**：
  - 库存 `FLARE_STOCK_MAX = 20`，每次玩家发射红外弹被 FB 探测到时（500 格内）启动一轮反制：
    - 立即从机体左右两侧各弹 1 发；
    - 10 tick（0.5 秒）后左右各再弹 1 发；两次弹射都在 1 秒内完成；
    - 每次攻击共 4 发（每侧 2 发），5 次红外攻击 = 20 发耗尽；
    - 多次快速攻击可叠加 pending 第二轮爆发；
  - 弹射位置侧偏距离 ±2.5 格；沿用继承 FB 速度的 `EntityFlare` 白烟；
  - 库存写入 NBT `FBFlareStock`。


### 11.15 1.14.6 高空/机动渲染修复 + 无目标原地盘旋 + 第三阶段四联红外弹
- **高空/大机动渲染**：
  - 根因：`RenderGlobal.renderEntities` 先按视锥遍历区块段，再遍历段内实体；玩家/FB 所在区块段在相机滚转、
    高空（y≥256 实体被 Chunk 归入顶层段 y=240~255）等情况下可能被未滚转/未扩展的视锥剔除，
    此时实体自身的 `ignoreFrustumCheck` 不会生效。
  - 修复：`ForceRenderHandler` 记录所有强制渲染实体（玩家/FB/导弹/热诱弹）；新增客户端 Mixin
    `MixinFrustumForceNearby` 注入 `Frustum.isBoundingBoxInFrustum` / `isBoxInFrustum`，
    对靠近这些实体的渲染盒直接返回 true（实体 y 夹到 255 再做相交，覆盖 y≥256 的顶层区块段）。
    不对飞行高度设硬上限。
- **FB 无目标时原地盘旋**：`FBAIPilot` 从 COMBAT 回到 PATROL 时，把盘旋锚点重置为当前坐标与当前高度，
  保持原地盘旋而不是飞回出生点；初始 PATROL 仍用出生点。
- **第三阶段导弹**：phase3（≤1/3 血）四联导弹**全部为红外弹**（不再使用雷达弹，无需雷达锁定）；
  方向相对机头偏上/下/左/右 **25°**（由 15° 提高）；仍要求目标在 45° 导引头视场内且 IR 发射距离内。


### 11.16 1.14.7 FB 地形规避 + 200 格后方再交战
- **地形规避**（`EntityFB.updateTerrainAvoidance`）：
  - 每 5 tick 在当前点及水平前进方向 18/38/65/90 格采样地形顶部（只查已加载区块，避免同步区块加载）；
  - 安全高度 = max(前方最高地形 + 24, 最低安全高度 90 格)；海平面 63，最低 90 可防止入海；
  - 当前/预测高度低于安全高度时，机头额外拉起并把油门加到 100%；
  - 位置更新时若仍低于安全高度，每 tick 最多抬升 4 格并给垂直速度下限 12 m/s，防止撞山；
  - 安全高度上限 world.getHeight()-8。
- **被追击再交战（200 格）**：
  - 修改前：没有“脱离再反击”距离阈值；FB 靠雷达 120°/500 前锥 + 视觉 120 格（任意方向、LOS）+
    玩家雷达锁定感知。玩家在 FB 后方且超过 120 格（且不锁定 FB/不在雷达锥内）时 FB 根本不知道玩家存在，
    因此可能被无限追击；目标丢失 80 tick 后清空并 PATROL。
  - 1.14.7 新增：`REENGAGE_RANGE = 200` 格；玩家在 FB 后方水平半球、LOS 可达且距离 ≤200 时，
    即使不在雷达/120 格视觉范围内也会被 FB 感知为“被追击”，随即设为攻击目标并回头（纯追踪）反击。


### 11.17 1.14.8 火控锁定搜索 + 警戒盘旋索敌 + 二阶段双弹
- **撤销 200 格后方自动再交战感知**：不再有“后方 200 格自动发现玩家”的判定。
- **被火控锁定**：
  - `PlayerRadarProvider.isLockedOn` 仍让 FB 知道有玩家在锁定它；
  - FB 不把锁定者直接当攻击目标，而是设置 `searchPlayer`，优先朝锁定者方向转向；
  - 只有 FB 自己的雷达（120°/500 前锥）或视觉（警戒时 180 格）真正探测到该玩家后，才转为正式 `radarTarget` 并开火。
  - 火控锁定丢失时清除 `searchPlayer`，若仍未探测到则进入警戒索敌。
- **警戒状态（`alertMode`）**：
  - 一旦 FB 发现过玩家/被火控锁定且没有确认击杀玩家（`radarTarget.isDead`），保持警戒；
  - 警戒时视觉范围 120 → **180 格**（任意方向、LOS）；
  - 无目标时 `FBAIPilot.Mode.ALERT`：锚定当前位置，降到 **100 格高度盘旋索敌**（不朝一个方向飞）；
  - 目标死亡时退出警戒；目标丢失仍存活时保持警戒。
  - 警戒状态写入 NBT `FBAlert`；搜索玩家不直接获得攻击权限。
- **二阶段（100<health≤200）导弹**：一次发射 **2 枚**（左右各偏 15°），弹种仍按原雷达/红外选择逻辑；
  一阶段单发；三阶段 4 枚红外弹 ±25° 不变。


### 11.18 1.14.9 火控锁定立即转向 + 热诱弹白烟配置修复
- **火控锁定立即转向**：此前火控锁定依赖 FBAIPilot 纯追踪前置点，实际会出现继续直飞后才转向的问题。
  1.14.9 新增 `EntityFB.fireControlLocker`：每 tick 在 updateRadar 记录当前锁定者；
  `applyFireControlSteer()` 在飞行员 tick 后直接把 `flightState.aimDir` 指向锁定者位置并把油门拉到 100%，
  锁定当 tick 即开始转向（朝后方玩家则立刻回头）；开火仍要求自身雷达/视觉重新探测到目标。
- **热诱弹白烟未显示修复**：Techguns 的 `TGFX.loadFXList()` 只会加载 `assets/techguns/particles/`，
  本模组此前只在 ClientProxy.preInit 里加载了 `tracer.txt`，**没有加载 `flare_smoke.txt`**，
  因此 `tgce_flare_smoke` 根本不在 FXList 中（createFXOnEntity 找不到系统），所以看不到白色烟粒子。
  1.14.9 在 preInit 中补上 `TGFX.loadFXListFile("/assets/tgceaddon/particles/flare_smoke.txt")`，
  启动日志会显示 `tgce_flare_smoke` 已注册（本模组 FX 数量增加）。
- 另注册 `RenderFlareInvisible` 空实体渲染器（热诱弹本体不可见），避免无渲染器实体在部分环境下显示为白色方块。


### 11.19 1.14.10 FB 锁定后立即转向（loopPull 卡死修复）
- 进一步查日志与复现：FB 被火控锁定后确实收到了转向指令（`searchPlayer`/`fireControlLocker` 已设置），
  但 `FlightController` 的 loopPull 正 G 过顶模式在目标位于“后方偏下/偏侧”时，升力矢量滚转对准会卡在
  0.95 左右（`pullScale=0`），G 接近 0、机头不转，于是表现为继续直飞直到玩家离开范围。
- 修复：`FlightController.update` 中对 AI（`in.gLimit > 0`，FB=12G）禁用 `loopPull`；
  AI 改用普通 FBW（坡度转弯 + 倒飞正 G + 负 G 推杆）稳定转向所有后半球目标。
  - 玩家 `in.gLimit=0`，仍保留原有 loopPull 行为，不受影响。
- 配合 1.14.9 的 `applyFireControlSteer`（直接朝锁定者压机头）与 1.14.8 的警戒/搜索逻辑，
  FB 在火控锁定当 tick 即可回头转向；攻击仍需自身雷达/视觉确认。


### 11.20 1.14.11 FB AI 细化调试输出
- 每 10 tick 输出一行 `[FB-AI]` 日志（原来每 100 tick 一行简版），用于定向研究 AI：
  - 状态：`mode`（PATROL/COMBAT/ALERT）、`phase`（血量阶段）、`alert`、`hp/max`、`t`；
  - 感知：`fireCtlLocker`、`searchPlayer`、`pilotTarget`、`radarTarget`、`dist`、`boresightDot`、
    `radarLocked`、`lockTicks`、`notchTicks`、`lostTicks`、`canRadarSee`、`canVisual`、`visualRange`、
    `searchOwnSenses`；
  - 攻击条件：`launchConeOk`、`irFovOk`、`irRangeOk`、`attackCooldown`、
    `cannonRangeOk`、`cannonConeOk`、`cannonCooldown`；
  - 资源/飞行：`flareStock`、`pendingFlare`、`speed`、`throttle`、`G`、`alt`、`safeY`、
    `pos/vel/fwd/aim/aimErrDeg`、`targetAlt`。
- `tryFireCannon` 成功开火时新增 `[FB] 机炮开火` 日志；导弹发射日志保持。
- 现有日志观察（13:25 测试）：FB 长期 `COMBAT` 且 `target=jwtge`，但 `locked=false`，仅 13:25:09 发射过 1 枚红外弹；
  13:25:16 后多次 `被火控锁定→转向搜索`，热诱弹库存 20→2；没有后续导弹/机炮日志。需要新 `[FB-AI]` 数据确认
  未开火原因（距离/机头偏角/雷达锁/阶段/冷却）后再调整攻击逻辑。


### 11.21 1.15.0 FB 三态与多传感器（索敌 / 警戒 / 攻击）
- **状态机**（`FBState`）：
  - **SEARCH 索敌**（不知道敌人在哪）：高空盘旋（FBAIPilot PATROL）；全向 500 格搜索雷达（只发现接触，不提供攻击锁定，触发玩家 RWR 告警）。
  - **ALERT 警戒**（已发现敌人但无精确目标位置）：100 格高度盘旋（FBAIPilot ALERT）；视觉 180 格；前半球 180°（半角 90°）/500 格雷达，只提供位置不锁定；后半球无雷达；搜索雷达停用。
  - **ATTACK 攻击**（知道玩家位置）：空战攻击；使用攻击雷达（现有前 120°/500 格）进行雷达锁定；视觉 180 格/火控被动锁定也可维持目标。
- **多传感器独立扫描**（新增 `FBSensors`，仿照 `TurretSensors` 的分路扫描）：
  - `fireControl`：玩家火控锁定 FB（被动，直接提供玩家位置，任何状态有效）；
  - `visual`：按状态 120/180 格、任意方向、LOS；
  - `radar`：SEARCH 全向 500（另存为 searchContacts，仅触发 ALERT）/ ALERT 前 180°/ ATTACK 前 120°；
  - 各路名单独立保存，互不清除；目标维持使用任一路可见并保留当前目标，FC 锁者可提供位置；搜索/警戒永不做雷达锁定。
- **状态转换**：
  - SEARCH：视觉/火控被动提供位置 → ALERT→ATTACK；只有全向搜索雷达接触 → ALERT（无攻击目标）；
  - ALERT：任一路提供位置（视觉/警戒雷达/火控被动）→ ATTACK；
  - ATTACK：任一路持续提供位置则保持；全部丢失 80 tick → ALERT；目标死亡 → SEARCH；
  - 不再有旧 `alertMode/searchPlayer` 字段；旧存档 `FBAlert` 兼容为 ALERT。
- **RWR**：`canRadarSee` 改为按状态覆盖：SEARCH 全向 500、ALERT 前 180°、ATTACK 前 120°；
  搜索/警戒不锁定（RWR 仍显示 `？` 告警但无 tracking）；ATTACK 才可锁定。
- **AI 机动**：修复“明明可以转却不转”：`FlightController` 对 AI（gLimit>0）保持正 G，
  目标偏低时滚成倒飞正 G，不再使用负 G 推杆；避免目标上/下穿越时 G 符号翻转和机头偏离。


### 11.22 1.16.0 单环僵持脱离 / 加力回头对头
- **僵持判定**：ATTACK 状态、目标 20~350 格、机头误差 ≥35° 连续 200 tick（10 秒）且期间无导弹/机炮开火
  → 触发 `DISENGAGE`。开火会重置 `stalemateTicks`。
- **EXTEND（加力脱离）**：
  - 机头优先当前飞行方向（若其仍背离目标），否则直接朝远离目标方向；油门 1.0；
  - `FlightState.afterburner=true`，在 `FlightPhysics` 中把加力推力设为“目标速度平飞阻力 × 1.35”
    （目标速度保持，达到后自然平衡；关闭后回到普通推力）；
  - 目标速度按玩家背包与当前速度计算：
    `max(65, 玩家背包vMax + 30, 玩家当前速度 + 20)`，钳制到 180 m/s；
    额定参考：T1≈65、T2≈70、T3≈110 m/s（T3 基础 80，保证加力高于玩家）。
  - 直到与目标距离 ≥350 格，或 EXTEND 最多 180 tick（9 秒）超时。
- **REACQUIRE（关闭加力回头）**：
  - 关闭加力；朝当前目标位置（丢失则用最后已知位置）转向；
  - 目标可见且机头误差 ≤30° 时结束；否则最多 140 tick（7 秒）超时；
  - 结束后交回正常 ATTACK/ALERT/SEARCH；**不会依赖持续看见玩家才能结束**。
- **防卡死/防循环**：
  - 目标死亡或状态机回 SEARCH 时立即中止脱离；
  - 脱离期间不开火，`applyFireControlSteer` 不覆盖脱离方向；
  - 结束后的冷却 200 tick，防止刚回头又因僵持立即脱离；
  - 丢失目标时使用 lastKnownTargetPos 完成回头，超时后由现有 ALERT/SEARCH 接管。
- 调试 `[FB-AI]` 增加 `disengaging/disengagePhase/disengageTicks/stalemateTicks/afterburner/afterburnerSpeed`。


### 11.23 1.23.1 FB 死亡爆炸（复刻科技枪原版直升机）
- 复刻 `techguns.entities.npcs.AttackHelicopter.onDeathUpdate()`（`MAX_DEATH_TIME = 100`）：
  - 死亡第 1 tick：播放科技枪 `TGSounds.HELICOPTER_DEATH`（SoundCategory.HOSTILE，音量 6，音高 1）；
  - 100 tick（5 秒）后：按原版条件掉落经验（经 ForgeEventFactory.getExperienceDrop）、`setDead()`、
    播放 `TGSounds.HELICOPTER_EXPLODE`（音量 6，音高 1），并调用
    `Techguns.proxy.createFX("HelicopterDeathExplosion", world, posX, posY - 8, posZ, 0, 0, 0)`
    生成科技枪自带爆炸特效（冲击波、烟团、火球、爆炸环、碎片；服务端为 CommonProxy 空实现，客户端 ClientProxy 创建粒子）。
  - 若 FB 已坠地（`posY - 8` 低于地表），爆炸粒子原点取 `world.getHeight(x,z)`，避免效果被地形埋没；空中仍与科技枪一致为 `posY - 8`。
- 死亡坠落阶段：`onLivingUpdate` 不再执行 AI/传感器/武器/热诱弹（`getHealth() <= 0` 即停止，避免 5 秒死亡期间继续开火）；
  `travel()` 在死亡时模拟科技枪直升机的自由落体：保留死亡瞬间的水平惯性、重力下坠、空气/水面阻力与地形碰撞（客户端由服务端位置同步）。
- 死亡开始时把 `DATA_VISUAL_THROTTLE/DATA_VISUAL_SPEED` 清零，停止喷气尾焰粒子。
- 触发入口：FB 被击杀进入原版 `onDeathUpdate` 生命周期即可（无额外命令）。


### 11.24 1.24.1 FB 死亡滑翔（保留姿态/起火尾焰）+ 尾焰位置精确对齐
- **死亡滑翔**（取代 1.23.1 的重力坠落）：
  - 移除 `travel()` 的死亡自由落体；新增 `EntityFB.updateDeathGlide()`：死亡后保持死亡瞬间的机体姿态
    （rotationYaw/Pitch/滚转/速度矢量都不再变化），沿最后的速度矢量匀速直线滑翔；只有撞到地形/建筑时被 `move` 碰撞挡停；
  - 5 秒（100 tick）后仍按 1.23.1 的方式播放 HELICOPTER_EXPLODE 并生成 HelicopterDeathExplosion 爆炸粒子；
  - 死亡期间不再执行 AI/传感器/武器/热诱弹；`DATA_VISUAL_THROTTLE/SPEED` 清零使模型自带尾焰骨骼熄灭。
- **死亡起火尾焰**：`FB1Renderer.doRender` 在 `getHealth() <= 0 && !isDead` 时，于 8 个起火点每 tick 各生成一份
  `FlamethrowerTrailFlames`（左右发动机喷口、左右发动机舱顶部、左右翼根、机身背部、机身后段），
  表现“机体烧起来”的多条尾焰；正常飞行仍只在左右发动机喷口各生成一份。
- **尾焰与发动机对齐**（修复偏移/机动时左右漂移）：
  - 旧实现用 `entity.rotationYaw` / `entity.getLook(partialTicks)`（rotationYawHead）和水平 right 向量计算喷口位置，
    且没有应用滚转；而 GeckoLib 模型实际使用 `lerp(prevRenderYawOffset, renderYawOffset)` 的 yaw、
    `lerp(prevRotationPitch, rotationPitch)` 的 pitch 与 `getVisualBankDeg()` 的滚转（Rz(-bank)）；
  - 新实现 `FB1Renderer.modelPointToWorld(gx,gy,gz,partialTicks)` 严格复刻渲染管线
    `Ry(180-yaw)·Rx(-pitch)·Rz(-bank)·S(0.75)·(p_geo/16 + (0,-1.625,1.65625))`，
    喷口取模型尾焰骨骼 group* 的喷口截面中心 geo (±17, 49, 98)；位置随俯仰/滚转一起旋转，不再漂移；
  - 覆写 `getDeathMaxRotation` 返回 0，关闭 GeoEntityRenderer 在 deathTime>0 时的死亡倒地旋转，保持最后飞行姿态。


### 11.25 1.24.3 FB 按需强制加载 + 辐射/火焰免疫
- **按需强制加载**（新增 `entities/FBChunkLoader`，`TGCEAddon.preInit` 中 `FBChunkLoader.register()` 注册）：
  - 规则：FB 存活（含 5 秒死亡滑翔阶段）且任意玩家距它 ≤ **512 格**时，用 ForgeChunkManager ticket
    强制加载 FB 所在区块及 3×3 邻域（ticket 区块深度 ≥9 时 3×3；不足则只加载自身区块；配额不足时记录告警并跳过）；
    每 tick 检查：跨区块时先 `unforceChunk` 旧邻域再 `forceChunk` 新邻域，并把强制中心写入 ticket modData（`fbCx/fbCz/fbUuid`）。
  - 无玩家在 512 格内：释放 ticket，FB 所在区块恢复普通卸载，FB 随区块保存并休眠；玩家再靠近、区块自然加载后
    从 NBT 恢复（飞行状态/AI 状态/热诱弹库存已持久化）继续。
  - 死亡爆炸（onDeathUpdate 100 tick 时）在服务端立即释放 ticket。
  - 世界重载：Forge 的 `ticketsLoaded` 回调按 modData 重新强制加载保存的中心邻域并放入 PENDING；
    FB 实体加载后在其 tick 中按 UUID 接管 ticket；每 100 tick 检查 PENDING，恢复后 200 tick 仍无 FB 接管则释放（防残留）。
    world unload 时清理 PENDING 内存条目（ticket 本身由 Forge 随世界存档保存）。
  - 调试点：`[FB-Chunk]` 前缀日志（申请/释放/存档恢复/接管/超时清理/无 ticket 告警）。
- **辐射免疫**：
  - `EntityFB.isPotionApplicable` 拒绝 `TGRadiationSystem.radiation_effect`（科技枪辐射药水不入体）；
  - `MixinTGRadiationSystem` 的辐射场循环跳过 `EntityFB`（不再对其 addPotionEffect）；
  - `EntityFB.attackEntityFrom` 免疫 `TGDamageSource` 中 `DamageType.RADIATION` 的伤害（如其它路径施加的辐射药水伤害）。
- **火焰免疫 / 不会燃烧**：
  - 构造函数 `isImmuneToFire = true`：不会被 `setFire` 点燃（包括核弹冲击波 ShockwaveEvent 的 setFire、走在火/岩浆中），
    同时免疫原版火焰类伤害；
  - `EntityFB.attackEntityFrom` 免疫 `isFireDamage()` 以及 `IN_FIRE/ON_FIRE/LAVA/HOT_FLOOR` 与
    `TGDamageSource` 的 `DamageType.FIRE`（科技枪火焰喷射器等，TGDamageSource 不覆写 isFireDamage，因此单独按类型判断）。
  - 子弹/导弹/爆炸（Explosion）/物理等其它伤害仍正常生效。

### 11.26 1.29.0 FB 三架无人僚机 + 机背三道散射激光

#### 概述
- FB 首次服务端 tick 在身旁生成 **3 架无人僚机** `EntityWingman`（`tgceaddon:wingman`，实体 ID 3032），
  `ownerUUID` 记录母机，`wingmenSpawned` 写入 FB NBT（区块重载不重复生成）。
  - 出生相对位置（FB 机头系）：左僚机 (前 8, 右 -12, 上 2.5)、右僚机 (前 8, 右 +12, 上 2.5)、后僚机 (前 -14, 右 0, 上 4)。
- **有僚机存活时 FB 只在高空盘旋**：`EntityFB.updateWingmenStatus()` 每 tick 统计世界中属于本 FB 且存活的僚机；
  存在任意存活僚机 → `escortOnly`：退出脱离/清空雷达目标、AI 状态固定 SEARCH、不执行雷达/导弹/机炮/火控直瞄，
  只让 `FBAIPilot` 以 PATROL 模式在 ≥160 格高空盘旋（原 PATROL 逻辑，锚点=当前位置，半径 140）。
- **全部僚机死亡** → `wingmenAlive=false` → 恢复原有 1v1 流程（雷达重新索敌→ALERT/ATTACK→既有导弹/机炮/脱离机制）。
- 母机被击毁（含滑翔阶段 health≤0）→ 僚机检测到 owner 已毁后自毁，不留下永久敌对单位。
- 僚机数据：血量 80，碰撞箱 8.0×3.0，`ignoreFrustumCheck`；NBT 保存 variant/owner/pilot/飞行状态。

#### 僚机模型与材质
- 由 `models/entity/boss/fb1/wingman/wingman.bbmodel` 转换生成 `assets/tgceaddon/geo/wingman.geo.json`
  （232 cubes / 25 bones；转换规则与 fb1.geo.json 相同：骨骼 pivot/方块 origin 镜像 X，元素 box UV 取 east 面推导，
  uv_width/height=1024）。`wingman` 骨骼含 `laser`（机背激光，geo 坐标 x±8, y56..82, z-11..50，炮口取 (0,76,-11)）。
- 三套贴图复制到 `assets/tgceaddon/textures/entity/wingman/wingman1.png / wingman2.png / wingman3.png`；
  `WingmanModel` 按 `EntityWingman.getVariant()` 1..3 选择；动画沿用 `animations/fb1.animation.json`，
  尾焰骨骼 group/group2/group3/group4 按油门闪烁（与 FB1Model 相同）。
- `WingmanRenderer` 与 FB1Renderer 完全相同的姿态变换：`Ry(180-yaw)·Rx(-pitch)·Rz(-bank)·S(0.75)·T(0,-1.625,1.65625)`，
  死亡不倒地旋转（getDeathMaxRotation=0）。

#### 僚机飞行与格斗 AI
- `FlightProfile.WINGMAN`：mass 120 / wingArea 2.6 / clMax 2.4 / thrust 5500 / vMax 55 / inertia 18,26,36（比 FB 更轻更灵活）。
- `WingmanPilot`：
  - 有目标（500 格内最近的非旁观玩家）→ DOGFIGHT：对目标前置点做提前量追逐（leadTicks 0~10），油门 0.92~1.0，gLimit 10G；
    **无脱离/无单环僵持判定**（三架协同缠斗）；
  - 无目标 → PATROL：以当前位置为锚点、高度 120~220 的半径 70 盘旋。
- 地形规避：沿用 FB 1.14.7 前方多距离采样 + 最低 90 格安全高度；位置写回/姿态同步与 FB 相同。
- 调试：`TGCEAddon.DEBUG_IR` 开启时每 20 tick 输出 `[WINGMAN] id/variant/mode/hp/target/dist/speed/alt/G/cd/pos`。

#### 机背激光（三道大散布）
- 每次开火从机背炮口 `modelPointToWorld(geo 0,76,-11)` 朝玩家身体中心瞄准，一次生成 **3 道科技枪 `LaserProjectile`**
  （即时光束，构造即 raycast 结算，沿用科技枪激光贴图/命中特效/能量伤害类型）：
  - 三道在过瞄准方向的一个随机平面内扇形散开：外侧两束相对瞄准方向 ±**15°**（总散布约 30°），中束 0°；
  - 每束再叠加 ±**2.5°** 随机抖动；扇面朝向每发随机翻滚（横/竖/斜）。
- 激光参数：单束伤害 8、射程/弹速 110 格、光束显示 TTL 8 tick、伤害衰减 110~160 格至 4、穿透 0、不破坏方块；冷却 26 tick；
  开火条件：目标 6~110 格且机头指向误差 ≤24°。生成时临时把僚机摆到炮口并对准该束方向（与激光炮塔相同做法），三束生成后立即复位；播放 `TGSounds.LASERGUN_FIRE`。
- 注册：`EntityWingman`（ID 3032，tracking 256，updateFreq 1，velocity true）；`ClientProxy` 注册 `WingmanRenderer`；
  lang 增加 `entity.tgceaddon.wingman.name`。

### 11.27 1.30.1 护航保护/盘旋跟随玩家/僚机温度/激光放大与音效/全流程加固

#### 护航保护（先打僚机再打本体）
- **FB 无敌**：`EntityFB.attackEntityFrom` 开头 `if (isEscortProtected()) return false;` —— 只要存在属于本 FB 的存活僚机，任何伤害（子弹/导弹/爆炸/辐射/火焰/近战…）全部无效；僚机全部被击毁后才恢复可受伤害。
- **无限热诱弹**：`triggerFlareResponse / spawnFlarePair / updateFlareResponse` 在护航保护下不检查、不消耗 `flareStock`（每 tick 保持 20），第二轮弹射同样可无限叠加；护航结束后恢复原有 20 发、每轮 4 发有限库存。
- `isEscortProtected() = wingmenAlive || hasLivingWingmenNow()`（实时扫描 loadedEntityList 中 owned 存活的 EntityWingman）。

#### 盘旋时保持玩家在探测雷达内
- 护航盘旋阶段不再清空/停用雷达：`updateRadar()` 继续运行（SEARCH 全向 500 → ALERT → ATTACK/雷达锁定持续跟踪玩家），但**不执行**脱离、火控直瞄、导弹、机炮；
- `FBAIPilot.setEscortAnchor(x, z, altitude)`：每 tick 护航盘旋锚点设为最近存活玩家的 X/Z（高度 = clamp(max(180, 玩家Y+100), 180, 220)），FB 始终围绕玩家区域高空盘旋，不会越绕越远把玩家跟丢；僚机全灭后立刻已有/迅速恢复目标进入 1v1。

#### 僚机温度与 FB 一致
- `TemperatureSystem.entity`：`EntityWingman` 与 `EntityFB` 同一分支 → 同为 `ENTITY_FB = 800°C`（热成像亮度一致、可被红外导引头追踪）。

#### 激光视觉放大 & 音效
- 新增 `WingmanLaserProjectile extends LaserProjectile`（伤害/射线/命中特效/贴图沿用科技枪），在 ModEntities 注册为 `tgceaddon:wingman_laser`（ID 3033）；
- 新增 `RenderWingmanLaser extends Techguns RenderLaserProjectile`：复用完整光柱渲染，仅通过反射把私有 `laserWidth` 从 3.0 调大到 **12.0（4 倍粗细，最粗约 0.6 格宽）**；只注册给僚机激光，不影响科技枪原版激光枪/激光炮塔；
- `LASER_TTL` 8 → 10 tick；`TGSounds.LASERGUN_FIRE` 音量 2.5→8.0（可闻半径 16×8=128 格，覆盖 110 格射程；原 2.5 仅 40 格导致远程开火听不到）、音高 0.9~1.1 随机（每发三道光束一组播放一次；已核对 TGSounds.LASERGUN_FIRE 字段存在，与激光炮塔同源音效）。
- 实体 ID：wingman=3032，wingman_laser=3033。

#### 流程加固：僚机也按需强制加载
- `FBChunkLoader` 增加 `EntityWingman` 重载（同策略：玩家 512 格内持票并强制加载所在 3×3 区块、跨区块先解旧再锁新、远离释放、死亡 `onDeath` 释放）；`ticketsLoaded` 恢复/超时清理同时覆盖 FB 与僚机。防止僚机追逐时落入未加载区块冻结，导致“僚机永远杀不完 → FB 永远无敌”的死局。
- 已知边界/注意点（排查清单）：
  1. 护航期间 FB 无敌（含 `/kill` 等所有 DamageSource）→ 调试时须先击杀三架僚机；创造模式/旁观不算玩家攻击目标但可被僚机忽略（旁观者除外）。
  2. FB 盘旋锚点跟随玩家：玩家远离时 FB 仍会保持在玩家 140 格半径的高空轨道（自身也在移动），不会留在出生点。
  3. 僚机只攻击最近的存活玩家（500 格内），多人时其余玩家可自由输出；僚机死亡 20 tick 常规消失（无爆炸），母机 health≤0 时僚机最多 10 tick 内自毁并释放 ticket。
  4. 僚机仍使用普通受伤规则（可被火焰/辐射伤害）；FB 仍保留原有火焰/辐射免疫。
  5. 激光仍是即时光束：三束分别独立 raycast，只有最靠近目标的那一束会命中玩家，其余两束因 ±15° 大散布通常打偏（近距离更易全部命中）。
  6. 侍从 `EntityWingman` 与 `WingmanLaserProjectile` 使用新实体 ID，老存档兼容（首次加载自动补生成僚机并写 FBWingmenSpawned）。

### 11.28 1.30.2 僚机多方向包抄 AI（破除编队感 + 轮流攻击 + 僚机互避撞）

#### 问题
- 三架僚机同批出生、原先 AI 完全相同（都朝目标前置点直线追逐），出生位置只左右相距 24 格 → 看起来是一支编队跟在玩家身后排队，被一起扫射。

#### 新 AI：环绕层包抄 + 错峰攻击航路
- `WingmanPilot.configureSlot(variant, rand)` 按 variant(1..3) 分配各自包抄参数（同 variant 多只再加随机抖动）：

| variant | 环绕半径 | 方向 | 高度层(相对玩家身体中心) | 首次攻击延迟 | 攻击航路时长 | 攻击后冷却(基准+0~24随机) |
|---|---:|---|---:|---:|---:|---:|
| 1 | 46±4 | 逆时针 | +10 | 20 tick(1s) | 46 tick(2.3s) | 90 |
| 2 | 62±4 | 顺时针 | +2 | 70 tick(3.5s) | 54 tick(2.7s) | 120 |
| 3 | 76±4 | 逆时针 | +18 | 120 tick(6s) | 60 tick(3s) | 145 |

- **环绕层（非攻击时）**：`ringAim` = 绕玩家（不是固定锚点，玩家移动时环随之移动）的切向 + 径向纠偏（保持自己的半径）+ 高度纠偏（保持自己的高度层） → 三架在不同方位/半径/高度/方向上围着玩家转，从四面八方施压、绕到不同侧；此阶段机头沿切线不对着玩家，不满足 24° 开火锥故不开火。
- **攻击航路**：冷却结束且距玩家 ≤120 格 → `attacking=true`，直接对玩家前置点追逐（油门 1.0），机头对准则由 `tryFireLaser` 发射三道散射激光；到达航路时长 / 距玩家 <7 格 / 已冲过目标 → 结束航路，进入 90~169 tick 不等的盘旋冷却，回到自己的环绕层从另一方向再来。三架首次攻击延迟与冷却错开 → 玩家看到的是轮流从不同方向切入的攻击，而不是一队一起尾追。
- **僚机互避撞**（`WingmanPilot.separation`，每 tick 叠加到最终 aimDir，盘旋与攻击航路都生效）：
  1. 近距斥力：对 30 格内的其他僚机（对母机 FB 36 格）沿远离方向推开，越近越强；水平接近时按槽位附加垂直让开（variant 2 向下，其余向上）；
  2. 航迹预判：对 95 格内的僚机/FB 用当前速度线性外推未来 25 tick 的最近接近点，若最近距离 <15 格则提前向远离最接近点方向让开（横向为主 + 少量纵向），越紧迫权重越高；
  3. 完全重叠时按槽位强推分开。
- **出生散开**：`EntityFB.spawnWingmen` 出生偏移改为左前(10,右-20,上3)、右前(8,右20,上1)、后上(-18,右0,上8)，初始航向分别偏 -22° / +22° / 0°（相对 FB 航向）→ 出生即分头散开。
- 自身激光冷却（26 tick）、三道 ±15° 散射激光、视觉/音效均不变。
- 行为注意：攻击航路中仍与玩家保持无脱离的持续追逐；僚机包裹/预判只做转向避让，不做瞬移。

### 11.29 1.30.3 护航阶段去热诱弹 / 盘旋高度随玩家10秒均高 / 僚机攻击性强化 / 僚机火控雷达氛围 / Boss干雷暴+核爆橙黄天空

- **护航阶段 FB 不放热诱弹**：`triggerFlareResponse`/`updateFlareResponse`/`spawnFlarePair` 去掉 1.30.0 的“无限热诱弹”，改为 `isEscortProtected()` 时直接 return（并清空遗留轮次）；护航期间无敌保护不变。僚机全灭后恢复原有限库存规则（20 发）。`updateFBFlight` 护航分支不再强行补满 `flareStock`。
- **盘旋高度=玩家近10秒平均高度+100**：`EntityFB.updateEscortPatrolAltitude(player)` 逐 tick 把玩家 Y 写入 200 长度环形缓冲；进入护航（或切换玩家）时先以 `玩家当前Y+100` 为初始目标，此后每 200 tick（10 秒）计算一次最近窗口平均高度，`escortPatrolAltitude = clamp(avg + 100, 90, 400)`，交给 `FBAIPilot.setEscortAnchor`；`setEscortAnchor` 的高度上限由 220 放宽到 400（支持玩家在高空飞行）。重算时打印 `[FB] 护航盘旋高度重算: …`。
- **僚机攻击意愿强化**（代码分析：原版首攻延迟 20/70/120 tick、冷却 90~169 tick、攻击航路仅 46~60 tick、开火锥 24°、激光冷却 26 tick，导致每次航路只够对准后打 0~1 轮）：
  - 首次攻击延迟 → 0 / 20 / 45 tick；攻击航路时长 → 70 / 80 / 86 tick；攻击后冷却基准 → 35 / 48 / 60（+0~24 随机）；
  - 攻击开始距离 120 → 150 格；远距（>160 格）时叠加朝玩家方向 1.2 权重加速靠拢；
  - 开火锥 24° → 30°；激光冷却 26 → 16 tick（一次航路可打多轮）；
  - 攻击航路中避撞分离权重降到 0.55（仍避免相撞），确保机头压向目标；
  - 调试 `[WINGMAN]` 增加 `attacking` 与 `atkCD` 字段便于从日志核对攻击频率。
- **僚机同款火控雷达（氛围用）**：`RadarWarningProvider` 把每个存活 `EntityWingman` 作为与 FB 同款的 `TYPE_FB_RADAR`（RWR“？”）信号源上报（500 格内），僚机处于攻击航路时 `tracking=true`（显示“敌跟踪”）；独立 `W:` 去重键，不参与实际索敌/火控/伤害计算。
- **Boss 在场 → 干雷暴 + 核爆橙黄天空**：
  - 服务端 `NukeAftermathManager`：每 tick 检查世界中是否存在存活 FB（`!isDead && health>0`；死亡滑翔阶段不算）；Overworld 等有天空光的维度在 Boss 存活期间强制干雷暴（`thundering=true, raining=false`、锁定雷暴计时），并复用核爆干雷暴的周期闪电（`nukeThunderLightningEnabled`、300 tick 间隔、玩家附近落雷）；Boss 消失后结束 Boss 雷暴：无核爆余波状态则恢复晴朗，有则继续核爆余波流程；切换时打印 `[Boss][天气] …` 日志。
  - 客户端 `NukeClientState`：每 tick 扫描 loadedEntityList 中存活 FB，`tint()` 在 Boss 存在且非热成像时把天空/雾以满强度混到核爆同款橙黄色（`nukeSkyTintColor`，默认 255,110,45）；核爆余波原有时间曲线保持不变，热成像时仍让位黑天空。

### 11.30 1.30.4 Boss 干雷暴/橙黄天空改为持续刷新 + 消失后 30 秒倒计时

- **问题**：FB 会脱离玩家（加力飞远）；一旦超出客户端实体追踪范围/暂时不在已加载实体列表，1.30.3 的“存在存活 FB 才染色/保雷暴”判断会在脱离期间失效，天空变回原色，雷暴也提前结束。
- **服务端 `NukeAftermathManager`（干雷暴）**：
  - `BOSS_STORM_EXPIRE` 记录到期 tick；每个 WorldTick 只要发现存活 FB（`!isDead && health>0`）就刷新 `expire = now + 600 tick（30 秒）`，同时记录 `BOSS_LAST_SEEN` 并维持干雷暴（`thundering=true, raining=false` + 周期闪电）；
  - Boss 暂不可见（脱离飞出追踪范围/区块暂未加载/已死亡）后**不立即结束**，只要 `now < expire` 就继续每 tick 维护干雷暴并继续周期闪电，即进入 30 秒倒计时；
  - Boss 在倒计时期间重新出现 → 到期时间再次刷新为 30 秒（日志“倒计时重置为 30 秒”）；
  - 只有倒计时到期才真正结束：清除该维度状态并恢复天气（无核爆余波状态→晴朗；有则恢复核爆余波流程）；启动/进入倒计时/重置/结束均有 `[Boss][天气]` 日志。
- **客户端 `NukeClientState`（橙黄天空/雾）**：
  - `bossTintExpireClientTick` 记录到期客户端 tick；每 tick 扫描到存活 FB 就刷新为 `clientTicks + 600`；
  - `bossPresentCache = bossTintExpireClientTick >= clientTicks` → FB 脱离飞出追踪范围或死亡后，橙黄天空继续保留 30 秒倒计时；
  - 断开世界/切换维度重置倒计时；热成像模式仍让位黑天空；核爆余波原有染色不变。
