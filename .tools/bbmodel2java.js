// Blockbench .bbmodel -> Minecraft 1.12 Java 模型类（ModelBase）转换器
//
// 为什么需要它：Blockbench 的「导出 Java 实体（Modded Entity）」在本机跑不了，
// 而新炮塔只给了 .bbmodel。本脚本按 Blockbench 5.x 的导出规则生成同风格代码，
// 并用工作区里已有的导出产物（models/blocks/bmpt/Modelbmpt.java、
// models/blocks/Roland/ModelRoland.java）做回归校验。
//
// 坐标变换（modded_entity_flip_y = true 时）：
//   绝对变换 A(x,y,z) = (-x, 24 - y, z)
//   组渲染点  = A(group.origin) - A(parent.origin)      （顶层父组视作原点）
//   方块      = A(element.to) - A(group.origin) 为最小角，尺寸 = to - from
//   旋转子节点旋转点 = A(element.origin) - A(group.origin)
//
// 用法：node bbmodel2java.js <input.bbmodel> <ClassName> [package]
//       输出到 stdout

const fs = require('fs');

const args = process.argv.slice(2).filter(a => a !== '');
if (args.length < 2) {
  console.error('用法: node bbmodel2java.js <input.bbmodel> <ClassName> [package] [--pitch <组名>]');
  process.exit(2);
}
let pitchGroup = null;
const pIdx = args.indexOf('--pitch');
if (pIdx >= 0) { pitchGroup = args[pIdx + 1]; args.splice(pIdx, 2); }
const [inputPath, className, pkg] = args;
const model = JSON.parse(fs.readFileSync(inputPath, 'utf8'));

const flipY = model.modded_entity_flip_y !== false;   // 默认按 true 处理
const res = model.resolution || { width: 64, height: 32 };

// ---------- 变换 ----------
function A(p) {                     // 绝对变换
  return [ -p[0], flipY ? 24 - p[1] : p[1], p[2] ];
}
function sub(a, b) { return [a[0] - b[0], a[1] - b[1], a[2] - b[2]]; }
function fmt4(v) {                  // Blockbench 风格：4 位小数（实测其对 18.578949999 输出 18.5789）
  const r = Number(v.toFixed(4));   // 不要用 Math.fround：会把尾数推高成 18.579
  let s = String(r);
  if (s.indexOf('.') < 0) s += '.0';
  return s + 'F';
}
function f(v) { return fmt4(v); }   // 坐标
function num(v) {                   // 尺寸用整数
  return String(Math.round(v));
}
function rad(deg) {                 // 角度 -> 弧度，4 位小数
  return fmt4(deg * Math.PI / 180);
}
function radf(deg) { return rad(deg); }
function ident(name) {
  let s = String(name == null ? 'group' : name).replace(/[^0-9a-zA-Z_]/g, '_');
  if (/^[0-9]/.test(s)) s = '_' + s;
  return s.replace(/^_+/, m => m);
}

// ---------- 建立索引 ----------
const groupByUuid = {};
for (const g of (model.groups || [])) groupByUuid[g.uuid] = g;
const elemByUuid = {};
for (const e of (model.elements || [])) elemByUuid[e.uuid] = e;

// 遍历 outliner 生成树（区分元素/组），并记录父组
const roots = [];
function build(nodes, parent) {
  const out = [];
  for (const n of nodes) {
    if (typeof n === 'string') {
      const el = elemByUuid[n];
      if (el) out.push({ kind: 'element', el });
      continue;
    }
    const g = groupByUuid[n.uuid];
    if (!g) continue;
    const node = { kind: 'group', g, parent, children: build(n.children || [], g) };
    out.push(node);
  }
  return out;
}
roots.push(...build(model.outliner || [], null));

// ---------- 组旋转 ----------
// 组旋转**照抄**成组渲染器上的 setRotationAngle（与 Blockbench 导出行为一致）。
//
// 为什么不能"烘焙进元素坐标"（0.23.0 踩过的坑）：MC 的 ModelBox 用固定的 6 面 UV 布局，
// 只有一对 (u,v)；把盒子坐标镜像后，几何翻转了但 UV 布局没跟着走 →
// 左右/前后的贴图会被贴到错误的面上，表现为"贴图错位"。
// 因此必须保留组旋转，让几何与贴图一起被旋转。
//
// 副作用（务必注意）：MC 的 ModelRenderer 按 Rz*Ry*Rx 复合，
// 组自身的 Ry 会排在我们对同一分组设置的俯仰 Rx **之前** →
// 若俯仰分组带 180° 组旋转，该炮塔的俯仰方向会与其它炮塔相反，
// 需要在实体侧用 EntityBaseTurret.getModelPitchSign() 返回 -1 修正（脚本会提示）。
const bakedNotes = [];
function noteGroupRotations(node) {
  if (node.kind !== 'group') return;
  const grp = node.g;
  if (grp.rotation && grp.rotation.some(v => v !== 0)) {
    bakedNotes.push(`组 ${grp.name} 带组旋转 ${JSON.stringify(grp.rotation)}（已照抄为 setRotationAngle）`);
  }
  for (const c of node.children) if (c.kind === 'group') noteGroupRotations(c);
}
for (const r of roots) noteGroupRotations(r);

// ---------- 收集输出 ----------
const fields = [];        // {name}
const body = [];          // 构造器代码行
const usedNames = new Set();
const rCounters = {};     // 旋转子渲染器命名计数（按元素名）
function uniqueName(base) {
  const b = ident(base);
  if (!usedNames.has(b)) { usedNames.add(b); return b; }
  let i = 2;
  while (usedNames.has(b + i)) i++;
  usedNames.add(b + i);
  return b + i;
}

let nonBoxUv = 0;
const renderRoots = [];   // 顶层渲染器的名字（render() 里逐个渲染，多顶层组时才不会丢几何）
const nameToGroup = {};   // 渲染器名 -> 组定义（用于俯仰符号自检）

function emitRenderer(node, parentRenderer, parentOriginAbs) {
  const g = node.g;
  const name = uniqueName(g.name);
  const originAbs = A(g.origin || [0, 0, 0]);
  const rel = sub(originAbs, parentOriginAbs);

  fields.push(name);
  nameToGroup[name] = g;
  body.push(`${name} = new ModelRenderer(this);`);
  body.push(`${name}.setRotationPoint(${f(rel[0])}, ${f(rel[1])}, ${f(rel[2])});`);
  if (parentRenderer) body.push(`${parentRenderer}.addChild(${name});`);
  // 无法烘焙的组旋转(非单轴 180°)：照抄成组渲染器上的旋转
  if (g.rotation && g.rotation.some(v => v !== 0)) {
    body.push(`setRotationAngle(${name}, ${radf(-(g.rotation[0] || 0))}, ${radf(-(g.rotation[1] || 0))}, ${radf(g.rotation[2] || 0)});`);
  }

  // 该组直属的方块（未旋转的元素）
  const rotElems = [];
  for (const c of node.children) {
    if (c.kind !== 'element') continue;
    const el = c.el;
    const rot = el.rotation && el.rotation.some(v => v !== 0);
    if (rot) { rotElems.push(el); continue; }
    body.push(...boxLines(name, el, originAbs));
  }
  // 旋转元素 -> 独立子渲染器
  // Blockbench 行为（由参照导出反推）：
  //   1) 处理顺序为 outliner 子节点顺序的**逆序**
  //   2) 旋转角与 origin 完全相同的多个元素**合并**到同一个子渲染器（如 cube_r5 装 2 个方块）
  //   3) 命名 <元素名>_r<N>，N 为同名元素的全局递增计数
  //   4) 方块坐标相对**子渲染器**（即 A(元素origin)），不是相对组原点
  const merged = [];
  for (const el of rotElems.slice().reverse()) {
    const key = JSON.stringify([el.rotation, el.origin]);
    let m = merged.find(x => x.key === key);
    if (!m) { m = { key, el, els: [] }; merged.push(m); }
    m.els.push(el);
  }
  for (const m of merged) {
    const el = m.el;
    const base = ident(el.name || 'cube');
    rCounters[base] = (rCounters[base] || 0) + 1;
    const cname = uniqueName(base + '_r' + rCounters[base]);
    const eoAbs = A(el.origin || [0, 0, 0]);
    const erel = sub(eoAbs, originAbs);
    fields.push(cname);
    body.push('');
    body.push(`${cname} = new ModelRenderer(this);`);
    body.push(`${cname}.setRotationPoint(${f(erel[0])}, ${f(erel[1])}, ${f(erel[2])});`);
    body.push(`${name}.addChild(${cname});`);
    body.push(...angleLines(cname, el));
    for (const e2 of m.els) {
      body.push(...boxLines(cname, e2, eoAbs));
    }
  }
  // 子组
  for (const c of node.children) {
    if (c.kind === 'group') { body.push(''); emitRenderer(c, name, originAbs); }
  }
  return name;
}

function boxLines(rendererName, el, refAbs) {
  if (el.box_uv === false) nonBoxUv++;
  const uv = el.uv_offset || [0, 0];
  const from = el.from, to = el.to;
  // 变换后最小角：x 取 -to（x 翻转）、y 取 24-to（y 翻转）、z 取 from（z 不翻转）
  const absMin = [ -to[0], flipY ? 24 - to[1] : Math.min(from[1], to[1]), Math.min(from[2], to[2]) ];
  const rel = sub(absMin, refAbs);
  const dx = Math.abs(to[0] - from[0]);
  const dy = Math.abs(to[1] - from[1]);
  const dz = Math.abs(to[2] - from[2]);
  return [`${rendererName}.cubeList.add(new ModelBox(${rendererName}, ${Math.round(uv[0])}, ${Math.round(uv[1])}, `
    + `${f(rel[0])}, ${f(rel[1])}, ${f(rel[2])}, ${num(dx)}, ${num(dy)}, ${num(dz)}, 0.0F, false));`];
}

// 旋转符号：变换矩阵 D=diag(-1,-1,1) 与旋转矩阵共轭后
//   绕 X: -θ   绕 Y: -θ   绕 Z: +θ（D 是绕 Z 的 180° 旋转，故 Z 轴角度不变）
// 已用参照导出验证：rx=-22.5° -> +0.3927；rz=+30° -> +0.5236
function angleLines(rendererName, el) {
  const r = el.rotation || [0, 0, 0];
  const rx = -(r[0] || 0), ry = -(r[1] || 0), rz = (r[2] || 0);
  return [`setRotationAngle(${rendererName}, ${rad(rx)}, ${rad(ry)}, ${rad(rz)});`];
}

for (const r of roots) {
  if (r.kind === 'group') renderRoots.push(emitRenderer(r, null, [0, 0, 0]));
}
// 顶层裸元素（模型没有 groups，outliner 直接列元素）：全部收进**一个**隐式组。
//
// 必须走 emitRenderer 而不是直接 boxLines：直接写会**丢掉元素自身的 rotation**
// （0.26.1 的 APFSDS 尾翼就是这样被压成零厚度平板、且没有旋转角的——
//  作者在 Blockbench 里就是用「零厚度平面 + 绕 X 旋转 ±45°」做的尾翼）。
// 隐式组原点取 [0,0,0]：未旋转元素的绝对坐标与旧行为完全一致（A([0,0,0]) = [0,24,0]，
// 旋转点与盒子的偏移互相抵消），只是多了个渲染点，不影响几何。
const bareElems = roots.filter(r => r.kind !== 'group');
if (bareElems.length > 0) {
  const implicit = {
    kind: 'group',
    g: { name: 'main', origin: [0, 0, 0] },
    parent: null,
    children: bareElems,
  };
  renderRoots.push(emitRenderer(implicit, null, [0, 0, 0]));
}

// ---------- 输出 ----------
const pitchName = pitchGroup ? ident(pitchGroup) : null;
if (pitchName && !usedNames.has(pitchName)) {
  console.error(`错误: --pitch 指定的组 "${pitchGroup}" 在模型里不存在。可用组: `
    + [...usedNames].join(', '));
  process.exit(3);
}
const L = [];
L.push(`// Made with Blockbench (由 bbmodel2java.js 生成，规则与 Blockbench 1.12 导出一致)`);
for (const n of bakedNotes) L.push(`// ${n}`);
// 俯仰符号自检：俯仰分组若带组旋转，且该旋转把局部 X 轴翻向 -X，
// 则 MC 的 Rz*Ry*Rx 复合会让俯仰方向反掉，实体侧必须让 getModelPitchSign() 返回 -1
if (pitchName) {
  const pg = nameToGroup[pitchName];
  const gr = pg.rotation || [0, 0, 0];
  const ex = -(gr[0] || 0), ey = -(gr[1] || 0), ez = (gr[2] || 0);   // 转换后的角度
  const xSign = Math.cos(ez * Math.PI / 180) * Math.cos(ey * Math.PI / 180);
  if (xSign < 0) {
    L.push(`// 注意: 俯仰分组 ${pitchName} 带组旋转 ${JSON.stringify(gr)}（局部 X 轴被翻向 -X）`);
    L.push(`//       => 该炮塔必须在实体里覆写 EntityBaseTurret.getModelPitchSign() 返回 -1.0F`);
  }
}
L.push('');
if (pkg) L.push(`package ${pkg};`);
if (pkg) L.push('');
L.push('import net.minecraft.client.model.ModelBase;');
L.push('import net.minecraft.client.model.ModelBox;');
L.push('import net.minecraft.client.model.ModelRenderer;');
L.push('import net.minecraft.entity.Entity;');
if (pitchName) L.push('import com.teamytz.tgceaddon.client.models.ITurretModel;');
L.push('');
L.push(`public class ${className} extends ModelBase${pitchName ? ' implements ITurretModel' : ''} {`);
for (const fd of fields) L.push(`\tprivate final ModelRenderer ${fd};`);
L.push('');
L.push(`\tpublic ${className}() {`);
L.push(`\t\ttextureWidth = ${res.width};`);
L.push(`\t\ttextureHeight = ${res.height};`);
L.push('');
for (const b of body) L.push(b === '' ? '' : '\t\t' + b);
L.push('\t}');
L.push('');
L.push('\t@Override');
L.push('\tpublic void render(Entity entity, float f, float f1, float f2, float f3, float f4, float f5) {');
for (const rn of renderRoots) L.push(`\t\t${rn}.render(f5);`);
L.push('\t}');
if (pitchName) {
  L.push('');
  L.push('\t/**');
  L.push('\t * 渲染炮塔(带动画):俯仰组 ' + pitchName + ' 绕自身旋转点绕 X 轴旋转,其余分组不动。');
  L.push('\t * 俯仰角语义与 BMPT 一致(MC 语义:正=低头、负=抬头);渲完必须复位,否则污染下一帧。');
  L.push('\t */');
  L.push('\t@Override');
  L.push('\tpublic void renderTurret(Entity entity, float f, float f1, float f2, float f3, float f4, float f5,');
  L.push('\t                         float turretPitchDeg) {');
  L.push('\t\tfloat pitchRad = (float) Math.toRadians(turretPitchDeg);');
  L.push(`\t\t${pitchName}.rotateAngleX = pitchRad;`);
  for (const rn of renderRoots) L.push(`\t\t${rn}.render(f5);`);
  L.push(`\t\t${pitchName}.rotateAngleX = 0.0F;`);
  L.push('\t}');
}
L.push('');
L.push('\tpublic void setRotationAngle(ModelRenderer modelRenderer, float x, float y, float z) {');
L.push('\t\tmodelRenderer.rotateAngleX = x;');
L.push('\t\tmodelRenderer.rotateAngleY = y;');
L.push('\t\tmodelRenderer.rotateAngleZ = z;');
L.push('\t}');
L.push('}');

process.stdout.write(L.join('\n') + '\n');
if (nonBoxUv > 0) console.error(`警告：有 ${nonBoxUv} 个元素不是 box_uv（逐面 UV），已按 uv_offset 近似处理`);
