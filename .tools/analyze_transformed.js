// 变换链感知的模型分析:按分组计算元素在应用「组旋转(含嵌套)」后的绝对包围盒,
// 给出最前端(bb -Z,即 Blockbench 正面)与最后端的面心,以及 Java 模型空间坐标。
// Java 模型空间 = A(x,y,z) = (-x, 24-y, z)   [转换器保持绝对位置]
const fs = require('fs');
const files = {
  '激光炮塔(已改方向)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel',
  '激光 Mk.1': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturretMark1\\ModelLaserturretMark1.bbmodel',
  '闪电炮塔': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\lightningturret\\lightningturret.bbmodel',
  '普通炮塔': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\turret\\modelturret.bbmodel'
};

function rotMat(r) {           // 度 -> 3x3 (MC 顺序 M = Rz*Ry*Rx)
  const d = Math.PI / 180, x = (r[0] || 0) * d, y = (r[1] || 0) * d, z = (r[2] || 0) * d;
  const cx = Math.cos(x), sx = Math.sin(x), cy = Math.cos(y), sy = Math.sin(y), cz = Math.cos(z), sz = Math.sin(z);
  // Rx
  const Rx = [[1, 0, 0], [0, cx, -sx], [0, sx, cx]];
  const Ry = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]];
  const Rz = [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]];
  const mul = (A, B) => A.map((row, i) => [0, 1, 2].map(j => A[i][0] * B[0][j] + A[i][1] * B[1][j] + A[i][2] * B[2][j]));
  return mul(mul(Rz, Ry), Rx);
}
const apply = (M, v) => [0, 1, 2].map(i => M[i][0] * v[0] + M[i][1] * v[1] + M[i][2] * v[2]);
const hasRot = r => r && r.some(v => v !== 0);

for (const [label, file] of Object.entries(files)) {
  const bb = JSON.parse(fs.readFileSync(file, 'utf8'));
  const gByU = {}; for (const g of (bb.groups || [])) gByU[g.uuid] = g;
  const elByU = {}; for (const e of bb.elements) elByU[e.uuid] = e;

  // 计算每个元素的绝对 AABB(应用父链组旋转,以及元素自身旋转的近似:变换 8 角点)
  const bounds = {};   // groupName -> [minX,minY,minZ,maxX,maxY,maxZ]
  const note = [];

  const walk = (nodes, chain, name) => {
    for (const n of nodes) {
      if (typeof n === 'string') {
        const e = elByU[n]; if (!e) continue;
        let corners = [];
        for (const X of [e.from[0], e.to[0]]) for (const Y of [e.from[1], e.to[1]]) for (const Z of [e.from[2], e.to[2]]) corners.push([X, Y, Z]);
        // 元素自身旋转(绕自身 origin)
        if (hasRot(e.rotation)) {
          const M = rotMat(e.rotation), o = e.origin || [0, 0, 0];
          corners = corners.map(c => apply(M, [c[0] - o[0], c[1] - o[1], c[2] - o[2]]).map((v, i) => v + o[i]));
        }
        // 父链组旋转(由内向外)
        for (let i = chain.length - 1; i >= 0; i--) {
          const grp = chain[i];
          if (!hasRot(grp.rotation)) continue;
          const M = rotMat(grp.rotation), o = grp.origin || [0, 0, 0];
          corners = corners.map(c => apply(M, [c[0] - o[0], c[1] - o[1], c[2] - o[2]]).map((v, k) => v + o[k]));
        }
        const key = name || '(顶层)';
        const b = bounds[key] = bounds[key] || [Infinity, Infinity, Infinity, -Infinity, -Infinity, -Infinity];
        for (const c of corners) {
          b[0] = Math.min(b[0], c[0]); b[1] = Math.min(b[1], c[1]); b[2] = Math.min(b[2], c[2]);
          b[3] = Math.max(b[3], c[0]); b[4] = Math.max(b[4], c[1]); b[5] = Math.max(b[5], c[2]);
        }
        continue;
      }
      const grp = gByU[n.uuid]; if (!grp) continue;
      if (hasRot(grp.rotation)) note.push(`组 ${grp.name} 有旋转 ${JSON.stringify(grp.rotation)} (origin ${JSON.stringify(grp.origin)})`);
      walk(n.children || [], chain.concat([grp]), grp.name);
    }
  };
  walk(bb.outliner || [], [], null);

  console.log('\n================ ' + label + ' ================');
  for (const n of note) console.log('  [变换] ' + n);
  for (const [name, b] of Object.entries(bounds)) {
    const [x0, y0, z0, x1, y1, z1] = b;
    const front = `bb z=${z0.toFixed(2)} 面 X[${x0.toFixed(1)},${x1.toFixed(1)}] Y[${y0.toFixed(1)},${y1.toFixed(1)}] 中心 bb=(${((x0 + x1) / 2).toFixed(1)}, ${((y0 + y1) / 2).toFixed(1)}, ${z0.toFixed(1)})`;
    const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
    console.log(`  组 ${name}: bb范围 X[${x0.toFixed(1)},${x1.toFixed(1)}] Y[${y0.toFixed(1)},${y1.toFixed(1)}] Z[${z0.toFixed(1)},${z1.toFixed(1)}]`);
    console.log(`     前端(-Z): ${front}  -> Java=(${(-cx).toFixed(1)}, ${(24 - cy).toFixed(1)}, ${z0.toFixed(1)})`);
  }
}
