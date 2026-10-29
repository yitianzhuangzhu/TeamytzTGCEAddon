# HUD 系统（0.34.0）

炮塔扩展的所有屏幕叠加内容都走这一套，**不要再各自 hook `RenderGameOverlayEvent`**。

## 结构

```
client/hud/
├── HudElement.java      元素接口（新 HUD 内容实现它）
├── HudManager.java      注册表 + 唯一次绘制入口
├── HudProjection.java   世界坐标 → 屏幕坐标（含矩阵抓取）
└── elements/
    └── HmdImpactMarkerElement.java   头瞄落点十字准星
client/HmdClientState.java            服务端状态在客户端的镜像（HUD 读它）
```

## 加一个新的 HUD 元素

1. 在 `client/hud/elements/` 下实现 `HudElement`：

```java
public class MyElement implements HudElement {
    public String getId() { return "my_element"; }          // 唯一 id
    public int getPriority() { return 100; }                 // 越小越先画（在下面）
    public boolean shouldRender(Minecraft mc, float pt) { return mc.player != null; }
    public void render(Minecraft mc, float pt, ScaledResolution res) {
        Gui.drawRect(10, 10, 50, 20, 0x8000FF88);            // GUI 缩放坐标，左上角原点
    }
}
```

2. 在 `HudManager.registerDefaults()` 里加一行 `register(new MyElement());`

其余（事件注册、玩家存在性检查、F1 隐藏、异常隔离）都由 `HudManager` 统一处理。
某个元素抛异常只会打一条错误日志，不会影响其它元素或游戏。

## 世界坐标 → 屏幕坐标

HUD 阶段 GL 矩阵已经是 GUI 正交矩阵，读不到 3D 矩阵，所以 `HudProjection` 在
`RenderWorldLastEvent`（相机矩阵还在）抓一份 ModelView/Projection，HUD 阶段再算：

```java
HudProjection.ScreenPos p = HudProjection.project(new Vec3d(x, y, z));
if (p.visible) { /* p.x, p.y 直接喂给 Gui.drawRect */ }
```

- 返回坐标为 GUI 缩放坐标，和 `ScaledResolution` 一致
- `visible == false` 表示在相机背后或屏幕外
- `depth` 是相机空间深度，可用于按距离淡出

## 服务端状态怎么给 HUD 用

状态真值在服务端时：服务端状态变化 → 发 `HMDStateMessage(boolean)` →
客户端 `HmdClientState.set(...)` → HUD 元素读静态字段。以后加新状态照这个模式即可
（`network/` 下加一个包 + `client/` 下加一个静态镜像类）。

## 现有元素

| 元素 | id | 说明 |
|---|---|---|
| 头瞄落点标记 | `hmd_impact_marker` | 开启头瞄火控后，在视线大致落点投影一个绿色半透明十字准星；**尺寸固定**，不随距离缩放（臂长 7px、间隙 3px、线宽 1px，外层加一圈荧光） |
