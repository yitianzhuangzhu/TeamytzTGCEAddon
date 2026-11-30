#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
armydrone_machinegun —— 无人机挂载重型机枪（v4）

朝向  ：枪口 -Z，底面 y=0，x 向右
尺寸  ：≤ 32 × 32 × 32 单位（2×2×2 格）
风格  ：军事重甲 —— 薄板率 30~45%；主块 2~4 厚；层次靠分块缝隙 + 分层收分
贴图  ：无

骨架
    root
    └─ mount   固定吊架 y0~4（小型夹持座，不是舰炮转台）
       └─ yaw  回转 origin[0,6,0] 绕 Y
          └─ pitch  俯仰 origin[0,12,-3] 绕 X（耳轴在机匣内部）
             └─ barrel  枪管总成

v4 相对 v3：底座 16×14/5 高 → 14×10/4 高；机匣 10→11 长；
            加顶部提把（机枪识别特征）；炮盾 14→12 宽
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bbbuild import Model

OUT = r"S:\mc\mod\TGCEAddon\models\entity\enemy\army\drone\mg\armydrone_machinegun.bbmodel"

m = Model(tex=None, U={}, name="armydrone_machinegun", resolution=(16, 16))
for k in ("armor", "dark", "light", "metal", "black", "accent"):
    m.U[k] = [0, 0]

m.G("root",   [0, 0, 0])
m.G("mount",  [0, 0, 0],  "root")
m.G("yaw",    [0, 6, 0],  "mount")
m.G("pitch",  [0, 12, -3], "yaw")
m.G("barrel", [0, 12, -9], "pitch")

# ============================================================
# 1. mount —— 夹持座（y 0~4）
# ============================================================
A = "mount"
m.B(A, "mount_plate",  -7, 0, -5,   7, 2,  5, "dark")      # 14×2×10
m.B(A, "mount_riser",  -4, 2, -3,   4, 4,  3, "armor")     # 8×2×6
# 四角耳片（夹持爪）
m.B(A, "lug_fr",       -7, 2, -5,  -4, 4, -3, "armor")
m.B(A, "lug_fl",        4, 2, -5,   7, 4, -3, "armor")
m.B(A, "lug_br",       -7, 2,  3,  -4, 4,  5, "armor")
m.B(A, "lug_bl",        4, 2,  3,   7, 4,  5, "armor")
for i, (bx, bz) in enumerate(((-6.5, -4), (-6.5, 4), (5, -4), (5, 4))):
    m.B(A, "bolt_%d" % (i + 1), bx, 2, bz, bx + 1.5, 3.5, bz + 1.5, "metal")
# 前端接线盒
m.B(A, "cable_box",    -3, 2, -8,   3, 6, -5, "dark")      # 6×4×3
m.B(A, "cable_box_top",-3, 6, -8,   3, 7, -5, "armor")
m.B(A, "cable_port",   -1, 3, -9,   1, 6, -8, "black")
m.B(A, "cable_rib",    -3, 3.4, -8.4, 3, 5, -7.9, "black")

# ============================================================
# 2. yaw —— 回转部分（y 4~15）
# ============================================================
A = "yaw"
m.B(A, "deck_base",   -6, 4, -5,   6, 6,  5, "armor")   # 12×2×10（比台座外张 4）
m.B(A, "deck_top",    -5, 6, -4,   5, 7,  4, "dark")    # 10×1×8
m.B(A, "pivot_core",  -3, 6, -2,   3, 8,  2, "armor")   # 6×2×4 回转柱
# 左右支臂（夹住机匣两侧）
m.B(A, "yoke_r",       5, 6, -5,   7, 11, -1, "armor")  # 2×5×4
m.B(A, "yoke_r_up",    5, 11, -5,  7, 15, -1, "armor")  # 2×4×4
m.B(A, "yoke_l",      -7, 6, -5,  -5, 11, -1, "armor")
m.B(A, "yoke_l_up",   -7, 11, -5, -5, 15, -1, "armor")
# 支臂后撑（把支臂连到回转柱）
m.B(A, "brace_r",      3, 6, -3,   5, 9,  2, "armor")
m.B(A, "brace_l",     -5, 6, -3,  -3, 9,  2, "armor")
# 耳轴横梁（藏在机匣里，露出两端）
m.B(A, "trunnion_beam", -5, 10, -5,  5, 14, -1, "dark")
# 耳轴座：45° 菱形 = 圆柱
m.B(A, "trunnion_r",   5, 10, -5,   9, 14, -1, "metal", rot=[45, 0, 0], origin=[7, 12, -3])
m.B(A, "trunnion_l",  -9, 10, -5,  -5, 14, -1, "metal", rot=[45, 0, 0], origin=[-7, 12, -3])
m.B(A, "trunnion_cap_r",  8, 11, -4, 9.4, 13, -2, "dark")
m.B(A, "trunnion_cap_l", -9.4, 11, -4, -8, 13, -2, "dark")
# 俯仰液压（支臂前方）
m.B(A, "hyd_body_r",   3, 7, -5,   5, 11, -3, "metal")
m.B(A, "hyd_rod_r",    3.5, 11, -4.5, 4.5, 14, -3.5, "light")
m.B(A, "hyd_body_l",  -5, 7, -5,  -3, 11, -3, "metal")
m.B(A, "hyd_rod_l",   -4.5, 11, -4.5, -3.5, 14, -3.5, "light")
# 回转驱动（后）
m.B(A, "drive_box",   -3, 6,  3,   3, 9,  6, "armor")
m.B(A, "drive_lid",   -2, 9,  3,   2, 10, 6, "dark")

# ============================================================
# 3. pitch —— 机匣（y 8~16，z -6~+5）
# ============================================================
A = "pitch"
m.B(A, "recv_core",   -5,  8, -6,   5, 16,  5, "armor")   # 10×8×11
m.B(A, "recv_belly",  -4,  6, -5,   4,  8,  4, "dark")    # 8×2×9 下机匣
m.B(A, "recv_top",    -4, 16, -5,   4, 18,  4, "light")   # 8×2×9 上盖
m.B(A, "recv_back",   -4,  9,  5,   4, 15,  7, "armor")   # 8×6×2 后箱
m.B(A, "recv_back_cap",-3, 15,  5,  3, 16,  7, "dark")
# 侧装甲分前后两块，中间留缝 = 抛壳窗
m.B(A, "side_r_f",     5,  9, -5,   6.6, 15, -2, "armor")
m.B(A, "side_r_b",     5,  9,  1,   6.6, 15,  4, "armor")
m.B(A, "side_l_f",    -6.6, 9, -5,  -5, 15, -2, "armor")
m.B(A, "side_l_b",    -6.6, 9,  1,  -5, 15,  4, "armor")
m.B(A, "eject_well",   4.2, 10, -2,  5, 14,  1, "black")
# 顶部装甲带中缝
m.B(A, "top_r",       -4, 18, -4,  -1, 19,  3, "armor")
m.B(A, "top_l",        1, 18, -4,   4, 19,  3, "armor")
# 提把（机枪识别特征）
m.B(A, "handle_post_f", -1, 19, -2,  1, 21, -1, "metal")
m.B(A, "handle_post_b", -1, 19,  2,  1, 21,  3, "metal")
m.B(A, "handle_bar",    -1, 20, -2,  1, 21,  3, "dark")
# 前脸 + 炮盾（3 厚，12 宽）
m.B(A, "recv_face",   -5,  8, -9,   5, 16, -6, "dark")
m.B(A, "mantlet",     -6,  7, -12,  6, 16, -9, "armor")   # 12×9×3
m.B(A, "mantlet_lip", -5, 16, -12,  5, 18, -9, "light")   # 10×2×3
m.B(A, "mantlet_edge_r",  5, 7, -12,  6, 16, -9, "dark")
m.B(A, "mantlet_edge_l", -6, 7, -12, -5, 16, -9, "dark")
# 光电球
m.B(A, "sight_base",  -2, 19, -6,   2, 20, -3, "dark")
m.B(A, "sight_body",  -2, 20, -6,   2, 22, -4, "metal")
m.B(A, "sight_lens",  -2, 20, -7,   2, 22, -6, "black")
# 弹箱（右侧外挂）
m.B(A, "ammo_box",     5,  7,  0,  11, 13,  6, "dark")    # 6×6×6
m.B(A, "ammo_lid",     5, 13,  0,  11, 15,  6, "armor")
m.B(A, "ammo_lip",     5,  7,  6,  11, 13,  7, "armor")
m.B(A, "ammo_rib_1",   5,  8,  2,  11, 12,  2.6, "black")
m.B(A, "ammo_rib_2",   5,  8,  4,  11, 12,  4.6, "black")
m.B(A, "feed_chute",   3,  9, -2,   5, 13,  2, "metal")
# 拉机柄（左侧）
m.B(A, "charge_handle",-7.6, 12, -5, -6.6, 14, -2, "metal")
m.B(A, "charge_knob",  -8.6, 11.5, -4.5, -7.6, 14.5, -2.5, "dark")

# ============================================================
# 4. barrel —— 双管总成（z -12 ~ -24）
# ============================================================
A = "barrel"
m.B(A, "collar",      -5,  8, -16,  5, 16, -12, "armor")  # 10×8×4
m.B(A, "collar_top",  -4, 16, -15,  4, 17, -13, "light")
m.B(A, "collar_bolt_r",  4, 9, -15, 5, 12, -13, "dark")
m.B(A, "collar_bolt_l", -5, 9, -15, -4, 12, -13, "dark")
for x1, x2, tag in ((1, 4, "r"), (-4, -1, "l")):
    m.B(A, "barrel_%s" % tag,        x1, 10, -24, x2, 14, -13, "metal")
    m.B(A, "barrel_%s_jacket" % tag, x1,  9, -21, x2, 15, -19, "armor")
    m.B(A, "brake_%s_back" % tag,  x1 - 1,  9, -23, x2 + 1, 15, -22, "dark")
    m.B(A, "brake_%s_front" % tag, x1 - 1,  9, -24, x2 + 1, 15, -23.4, "dark")
    m.B(A, "bore_%s" % tag,        x1 + 0.5, 11, -24.2, x2 - 0.5, 13, -24, "black")
m.B(A, "clamp",       -5,  9.5, -18, 5, 14.5, -16.5, "metal")
m.B(A, "clamp_bolt_r", 4.2, 10, -17.7, 5.2, 14, -16.8, "dark")
m.B(A, "clamp_bolt_l",-5.2, 10, -17.7, -4.2, 14, -16.8, "dark")

# ============================================================
m.save(OUT)
import json
print(json.dumps(m.check(), indent=1, ensure_ascii=False))

UC = {"armor": [2, 2], "dark": [66, 2], "light": [2, 34], "metal": [66, 34],
      "accent": [2, 66], "black": [66, 98]}
m.save_preview("_preview.bbmodel", "_prev_tex.png", UC, (128, 128))
print("[preview] _preview.bbmodel")
