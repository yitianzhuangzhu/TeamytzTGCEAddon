// 按分组列出元素(正确处理 outliner 嵌套),用于判断炮口属于哪个分组
// 世界偏移 = (-x_bb/16, (1 + y_bb)/16, -z_bb/16)   [实体原点为基准, 朝向 SOUTH, 无俯仰]
const fs = require('fs');
const files = {
  'ModelLaserTurret(激光)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel',
  'ModelLaserTurretMark1(Mk.1)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturretMark1\\ModelLaserturretMark1.bbmodel',
  'ModelLightningTurret(闪电)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\lightningturret\\lightningturret.bbmodel'
};
const W = (x, y, z) => `(${(-x / 16).toFixed(4)}, ${((1 + y) / 16).toFixed(4)}, ${(-z / 16).toFixed(4)})`;

for (const [label, file] of Object.entries(files)) {
  const bb = JSON.parse(fs.readFileSync(file, 'utf8'));
  const g = {}; for (const x of (bb.groups || [])) g[x.uuid] = x;
  const el = {}; for (const e of bb.elements) el[e.uuid] = e;
  const byGroup = {};
  const walk = (nodes, chain) => {
    for (const n of nodes) {
      if (typeof n === 'string') {
        const e = el[n]; if (!e) continue;
        for (const c of chain) (byGroup[c] = byGroup[c] || []).push(e);
        continue;
      }
      const grp = g[n.uuid]; if (!grp) continue;
      walk(n.children || [], chain.concat([grp.name]));
    }
  };
  walk(bb.outliner || [], []);
  console.log('\n================ ' + label + ' ================');
  for (const [name, els] of Object.entries(byGroup)) {
    const uniq = [...new Set(els)];
    const minZ = Math.min(...uniq.map(e => e.from[2]));
    const frontEls = uniq.filter(e => e.from[2] <= minZ + 0.01);
    const bx = [Math.min(...frontEls.map(e => e.from[0])), Math.max(...frontEls.map(e => e.to[0]))];
    const by = [Math.min(...frontEls.map(e => e.from[1])), Math.max(...frontEls.map(e => e.to[1]))];
    console.log(`  组 ${name}: ${uniq.length} 元素, 最前端 z=${minZ}, 前端面 X[${bx[0]},${bx[1]}] Y[${by[0]},${by[1]}]`);
    // 逐个数出前端元素(便于识别细长炮管)
    for (const e of frontEls.sort((a, b) => (a.to[0] - a.from[0]) - (b.to[0] - b.from[0]))) {
      const cx = (e.from[0] + e.to[0]) / 2, cy = (e.from[1] + e.to[1]) / 2;
      const w = e.to[0] - e.from[0], h = e.to[1] - e.from[1], d = e.to[2] - e.from[2];
      console.log(`     ${w}x${h}x${d}  bb中心(${cx}, ${cy}, ${e.from[2]})  世界 ${W(cx, cy, e.from[2])}`);
    }
  }
}
