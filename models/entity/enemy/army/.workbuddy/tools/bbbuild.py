#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
bbbuild.py — 离线生成 modded_entity 格式的 .bbmodel（不依赖 Blockbench MCP）

为什么需要它：Blockbench MCP 的 risky_eval 一次只能跑 <30KB 脚本、还要人工看着；
本模块把同三个 helper（G / B / MC）搬到 Python，一次跑完直接落盘，
再用 bb_analyze.py / bb_render.py 验证。产物是标准 bbmodel，Blockbench 可正常打开。

用法：
    from bbbuild import Model
    m = Model(tex="tex.png", tex_size=(128,128), U={"armor":[2,2], "dark":[66,2]})
    m.G("hips", [0,19.5,0])
    m.G("torso", [0,22,0], "hips")
    m.B("torso", "chest", -7,26,-4.6, 7,35,4.6, "armor")
    m.MC("leg_r", "leg_l")
    m.save(r"...\\x.bbmodel")

铁律（来自交接包 01/02）：
  - box UV only：只设 uv_offset，面 UV 由它算出（Canvas.updateAllUVs 的等价物）
  - rotation 单位是【角度】
  - 镜像时 origin 的 X 也要取负
  - 名字必须唯一（镜像时 _r -> _l）
"""
import base64
import json
import math
import os
import uuid as _uuid

FACES = ("north", "east", "south", "west", "up", "down")


def _u():
    return str(_uuid.uuid4())


def _r(v, nd=4):
    return round(float(v) + 0.0, nd)


class Model:
    def __init__(self, tex=None, tex_size=(128, 128), U=None, name="model",
                 resolution=(16, 16), fmt="modded_entity", format_version="5.0"):
        self.tex_path = tex
        self.tex_size = tex_size
        self.U = dict(U or {})
        self.name = name
        self.resolution = {"width": resolution[0], "height": resolution[1]}
        self.fmt = fmt
        self.format_version = format_version
        self.elements = []          # list of dict
        self.mats = {}              # cube name -> 材质名（只用于预览，不落盘）
        self.groups = {}            # name -> dict
        self.roots = []             # list of child refs (uuid str or nested dict)
        self._order = []             # group 建立顺序
        self._by_uuid = {}           # uuid -> dict (elem or group) 用于查父级

    # ---------------- 骨架 ----------------
    def G(self, name, origin=(0, 0, 0), parent=None, rotation=(0, 0, 0)):
        if name in self.groups:
            raise ValueError("组名重复: " + name)
        g = {
            "name": name, "uuid": _u(), "export": True, "locked": False, "scope": 0,
            "selected": False, "_static": {"properties": {}, "temp_data": {}},
            "origin": [_r(origin[0]), _r(origin[1]), _r(origin[2])],
            "rotation": [_r(rotation[0]), _r(rotation[1]), _r(rotation[2])],
            "color": 0, "children": [], "reset": False, "shade": True,
            "mirror_uv": False, "visibility": True, "autouv": 0, "isOpen": True,
            "primary_selected": False,
        }
        self.groups[name] = g
        self._order.append(name)
        if parent is None:
            self.roots.append({"uuid": g["uuid"], "isOpen": True, "children": g["children"]})
        else:
            pg = self.groups[parent]
            pg["children"].append({"uuid": g["uuid"], "isOpen": True, "children": g["children"]})
        return g

    def _ref(self, gname):
        """拿到某个组在父级 children 里的那个 dict（用于往里追加 cube uuid）"""
        for node in self._walk_refs(self.roots):
            if node["uuid"] == self.groups[gname]["uuid"]:
                return node
        raise KeyError(gname)

    def _walk_refs(self, nodes):
        for n in nodes:
            yield n
            yield from self._walk_refs([c for c in n.get("children", []) if isinstance(c, dict)])

    # ---------------- 几何 ----------------
    def B(self, gname, name, x1, y1, z1, x2, y2, z2, mat="armor", rot=None,
          uv=None, inflate=0, origin=None):
        if any(e["name"] == name for e in self.elements):
            raise ValueError("cube 名重复: " + name)
        f = [_r(min(x1, x2)), _r(min(y1, y2)), _r(min(z1, z2))]
        t = [_r(max(x1, x2)), _r(max(y1, y2)), _r(max(z1, z2))]
        o = origin if origin else [(f[0] + t[0]) / 2, (f[1] + t[1]) / 2, (f[2] + t[2]) / 2]
        uo = uv if uv else (self.U.get(mat) or [2, 2])
        e = {
            "name": name, "box_uv": True, "render_order": "default", "locked": False,
            "export": True, "scope": 0, "allow_mirror_modeling": True,
            "from": f, "to": t, "autouv": 0, "color": 2,
            "origin": [_r(o[0]), _r(o[1]), _r(o[2])],
            "uv_offset": [int(uo[0]), int(uo[1])],
            "faces": self._faces(f, t, uo),
            "type": "cube", "uuid": _u(),
        }
        if rot and any(abs(v) > 1e-6 for v in rot):
            e["rotation"] = [_r(rot[0]), _r(rot[1]), _r(rot[2])]
        if inflate:
            e["inflate"] = _r(inflate)
        self.elements.append(e)
        self.mats[name] = mat
        self._ref(gname)["children"].append(e["uuid"])
        return e

    # 便捷：用"尺寸+角点"写，减少心算
    def BS(self, gname, name, x, y, z, sx, sy, sz, mat="armor", rot=None, **kw):
        return self.B(gname, name, x, y, z, x + sx, y + sy, z + sz, mat, rot, **kw)

    def _faces(self, f, t, uo):
        """Blockbench box UV 展开（顺序 east/north/west/south，上下镜像写反）"""
        dx, dy, dz = t[0] - f[0], t[1] - f[1], t[2] - f[2]
        u, v = int(uo[0]), int(uo[1])
        def R(a, b, c, d):
            return [int(round(a)), int(round(b)), int(round(c)), int(round(d))]
        out = {
            "north": R(u + dz, v + dz, u + dz + dx, v + dz + dy),
            "east": R(u, v + dz, u + dz, v + dz + dy),
            "south": R(u + dz + dx + dz, v + dz, u + 2 * dz + 2 * dx, v + dz + dy),
            "west": R(u + dz + dx, v + dz, u + 2 * dz + dx, v + dz + dy),
            "up": R(u + dz + dx, v + dz, u + dz, v),
            "down": R(u + dz + 2 * dx, v, u + dz + dx, v + dz),
        }
        return {k: {"uv": out[k], "texture": 0} for k in FACES}

    # ---------------- 镜像 ----------------
    def MC(self, src, dst, skip=()):
        """把 src 组里所有 cube 镜像 X 到 dst 组。origin 取负、rotation 不变、名字 _r-> _l"""
        srcg = self.groups[src]
        for cu in [c for c in srcg["children"] if not isinstance(c, dict)]:
            e = next(x for x in self.elements if x["uuid"] == cu)
            f, t = e["from"], e["to"]
            nm = e["name"]
            if nm in skip:
                continue
            if nm.endswith("_r"):
                nm2 = nm[:-2] + "_l"
            elif nm.endswith("_R"):
                nm2 = nm[:-2] + "_L"
            else:
                nm2 = nm + "_l"
            o = e["origin"]
            self.B(dst, nm2,
                   -t[0], f[1], f[2], -f[0], t[1], t[2],
                   uv=e["uv_offset"], rot=e.get("rotation"),
                   inflate=e.get("inflate", 0),
                   origin=[-o[0], o[1], o[2]])

    def count(self):
        return len(self.elements)

    # ---------------- 统计 ----------------
    def bbox(self):
        if not self.elements:
            return None
        lo = [min(e["from"][i] for e in self.elements) for i in range(3)]
        hi = [max(e["to"][i] for e in self.elements) for i in range(3)]
        return lo, hi

    # ---------------- 落盘 ----------------
    def _tex_block(self):
        if not self.tex_path:
            return []
        with open(self.tex_path, "rb") as fh:
            b64 = base64.b64encode(fh.read()).decode()
        return [{
            "name": os.path.basename(self.tex_path),
            "relative_path": os.path.basename(self.tex_path),
            "folder": "block", "namespace": "", "id": "0", "group": "", "scope": 0,
            "width": self.tex_size[0], "height": self.tex_size[1],
            "uv_width": self.tex_size[0], "uv_height": self.tex_size[1],
            "particle": False, "use_as_default": False, "layers_enabled": False,
            "sync_to_project": "", "file_format": "png", "render_mode": "default",
            "render_sides": "auto", "wrap_mode": "limited", "pbr_channel": "color",
            "fps": 7, "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
            "frame_interpolate": False, "visible": True, "internal": True,
            "saved": True, "uuid": _u(),
            "source": "data:image/png;base64," + b64,
        }]

    def to_dict(self):
        return {
            "meta": {"format_version": self.format_version,
                     "model_format": self.fmt, "box_uv": True},
            "name": self.name,
            "model_identifier": "",
            "modded_entity_entity_class": "",
            "modded_entity_version": "",
            "modded_entity_flip_y": True,
            "visible_box": [1, 1, 0],
            "variable_placeholders": "",
            "multi_file_ruleset": "none",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
            "unhandled_root_fields": {},
            "resolution": self.resolution,
            "elements": self.elements,
            "groups": [self.groups[n] for n in self._order],
            "outliner": self.roots,
            "textures": self._tex_block(),
        }

    def save(self, path, indent=None):
        d = self.to_dict()
        _dir = os.path.dirname(os.path.abspath(path))
        if _dir:
            os.makedirs(_dir, exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(d, fh, ensure_ascii=False, indent=indent)
        lo, hi = self.bbox()
        print("[ok] %s  cubes=%d groups=%d bbox=%s" % (
            path, len(self.elements), len(self.groups),
            None if not lo else "×".join("%.2f" % (hi[i] - lo[i]) for i in range(3))))
        return path

    def save_preview(self, path, tex_path, U_col, tex_size):
        """写一份仅供渲染预览的副本：按材质重映射 uv_offset 到彩色图集。
        不改变原模型（贴图不参与交付时用它看材质层次）。"""
        d = json.loads(json.dumps(self.to_dict()))   # 深拷贝
        for e in d["elements"]:
            uo = U_col.get(self.mats.get(e["name"], "armor"), [0, 0])
            e["uv_offset"] = [int(uo[0]), int(uo[1])]
            e["faces"] = self._faces(e["from"], e["to"], uo)
        _old = (self.tex_path, self.tex_size)
        self.tex_path, self.tex_size = tex_path, tex_size
        d["textures"] = self._tex_block()
        self.tex_path, self.tex_size = _old
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(d, fh, ensure_ascii=False)
        return path

    # ---------------- 自检 ----------------
    def check(self):
        """对应 01 §9 的落盘前完整性检查"""
        names = {}
        for e in self.elements:
            names[e["name"]] = names.get(e["name"], 0) + 1
        orphans = len(self.elements) - sum(len([c for c in g["children"] if not isinstance(c, dict)])
                                           for g in self.groups.values())
        noTex = len([e for e in self.elements
                     if any(e["faces"][k].get("texture") is None for k in FACES)])
        rot = len([e for e in self.elements
                   if any(abs(v) > 1e-6 for v in e.get("rotation", [0, 0, 0]))])
        thin = len([e for e in self.elements
                    if min(e["to"][i] - e["from"][i] for i in range(3)) <= 1.001])
        out = {
            "cubes": len(self.elements),
            "groups": len(self.groups),
            "orphan": orphans,
            "noTex": noTex,
            "dupNames": [k for k, v in names.items() if v > 1],
            "rot": "%d/%d = %d%%" % (rot, len(self.elements), round(100 * rot / max(1, len(self.elements)))),
            "thin": "%d/%d = %d%%" % (thin, len(self.elements), round(100 * thin / max(1, len(self.elements)))),
        }
        lo, hi = self.bbox() if self.elements else (None, None)
        if lo:
            out["bbox"] = ["%.2f" % (hi[i] - lo[i]) for i in range(3)]
            out["grid"] = ["%.2f" % ((hi[i] - lo[i]) / 16.0) for i in range(3)]
            out["minY"] = lo[1]
        for k in ("orphan", "noTex"):
            if out[k] != 0:
                out["_WARN_" + k] = "必须为 0"
        if out["dupNames"]:
            out["_WARN_dupNames"] = "重名会让镜像/查找出错"
        return out
