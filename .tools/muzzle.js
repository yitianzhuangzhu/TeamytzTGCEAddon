// 分析炮塔模型:输出每个分组在 bbmodel 空间的范围与"最前端"元素(用于定炮口)
// 说明:转换器保持绝对位置不变,故 bbmodel 坐标 (x,y,z) 对应 Java 模型空间 (-x, 24-y, z);
// 渲染器世界偏移 = (-x/16, (N - (24-y))/16, -z/16),N = 25 → y 项 = (1+y)/16。
// 模型前向 = bbmodel 的 -Z(与 BMPT 一致)。
const fs = require('fs'), path = require('path');

const files = {
  'ModelTurret(普通)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\turret\\modelturret.bbmodel',
  'ModelLaserTurret(激光)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel',
  'ModelLaserTurretMark1(Mk.1)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturretMark1\\ModelLaserturretMark1.bbmodel',
  'ModelLightningTurret(闪电)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\lightningturret\\lightningturret.bbmodel'
};

for (const [label, file] of Object.entries(files)) {
  const bb = JSON.parse(fs.readFileSync(file, 'utf8'));
  const groupByUuid = {}; for (const g of (bb.groups || [])) groupByUuid[g.uuid] = g;
  const elemByUuid = {}; for (const e of bb.elements) elemByUuid[e.uuid] = e;

  // 归组:每个元素记录所在链路上的组名
  const owner = {};
  const walk = (nodes, topName) => {
    for (const n of nodes) {
      if (typeof n === 'string') { owner[n] = topName; continue; }
      const g = groupByUuid[n.uuid];
      walk(n.children || [], topName === null ? g.name : topName);
      // 记录每一层归属,便于按任意层级分组
      const mark = (nodes2, name) => {
        for (const m of nodes2) { if (typeof m === 'string') owner[m] = owner[m] || name; else mark(m.children || [], name); }
      };
      mark(n.children || [], g.name);
    }
  };
  walk(bb.outliner || [], null);

  console.log('\n================ ' + label + ' ================');
  const groups = {};
  for (const e of bb.elements) {
    const gname = owner[e.uuid] || '(顶层)';
    (groups[gname] = groups[gname] || []).push(e);
  }
  for (const [gname, els] of Object.entries(groups)) {
    let minZ = Infinity, maxZ = -Infinity, minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
    for (const e of els) {
      minZ = Math.min(minZ, e.from[2]); maxZ = Math.max(maxZ, e.to[2]);
      minX = Math.min(minX, e.from[0]); maxX = Math.max(maxX, e.to[0]);
      minY = Math.min(minY, e.from[1]); maxY = Math.max(maxY, e.to[1]);
    }
    console.log(`  组 ${gname}: ${els.length} 个元素  X[${minX},${maxX}] Y[${minY},${maxY}] Z[${minZ},${maxZ}]`);
    // 最前端(z 最小)的 3 个元素
    const front = els.slice().sort((a, b) => a.from[2] - b.from[2]).slice(0, 3);
    for (const e of front) {
      const cx = (e.from[0] + e.to[0]) / 2, cy = (e.from[1] + e.to[1]) / 2, cz = e.from[2];
      console.log(`     前端: 元素中心 bb=(${cx.toFixed(2)}, ${cy.toFixed(2)}, ${cz.toFixed(2)})`
        + `  -> 世界偏移 ($ {(-cx / 16).toFixed(4)}, ${((1 + cy) / 16).toFixed(4)}, ${(-cz / 16).toFixed(4)})`
        + `  from=${JSON.stringify(e.from)} to=${JSON.stringify(e.to)}`);
    }
  }
}
