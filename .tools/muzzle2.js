// 精确定位炮口:列出每个模型最前端(z 最小附近)的全部元素,按 x 符号聚类,
// 给出 bbmodel 坐标与对应的世界偏移(以实体原点为基准,朝向 SOUTH,无俯仰)。
// 世界偏移公式 = (-x_bb/16, (1 + y_bb)/16, -z_bb/16)
//   推导:N=25 时 世界偏移 = (mx_java/16, (N - my_java)/16, -mz_java/16),而 java 空间 = (-x, 24-y, z)
//   与 EntityRolandTurret.getMuzzlePos 的实现一致(该实现是权威参照)。
const fs = require('fs');

const files = {
  'ModelLaserTurret(激光,应为中间单束)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel',
  'ModelLaserTurretMark1(Mk.1,应为左右双束)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturretMark1\\ModelLaserturretMark1.bbmodel',
  'ModelLightningTurret(闪电,应为中间单束)': 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\lightningturret\\lightningturret.bbmodel'
};

const world = (x, y, z) => `(${(-x / 16).toFixed(4)}, ${((1 + y) / 16).toFixed(4)}, ${(-z / 16).toFixed(4)})`;

for (const [label, file] of Object.entries(files)) {
  const bb = JSON.parse(fs.readFileSync(file, 'utf8'));
  const minZ = Math.min(...bb.elements.map(e => e.from[2]));
  console.log('\n================ ' + label + ' ================');
  console.log('  全局最前端 z = ' + minZ);
  const front = bb.elements.filter(e => e.from[2] <= minZ + 1);
  // 按 x 区间聚类(正/负/跨零)
  const clusters = {};
  for (const e of front) {
    const key = e.from[0] < -0.01 ? 'X负' : (e.to[0] > 0.01 && e.from[0] >= -0.01 && e.to[0] <= 0.01 ? 'X跨零' : (e.from[0] >= -0.01 && e.to[0] > 0.01 ? 'X正' : 'X跨零'));
    (clusters[key] = clusters[key] || []).push(e);
  }
  for (const [k, els] of Object.entries(clusters)) {
    // 该簇的包围盒
    const bx = [Math.min(...els.map(e => e.from[0])), Math.max(...els.map(e => e.to[0]))];
    const by = [Math.min(...els.map(e => e.from[1])), Math.max(...els.map(e => e.to[1]))];
    const bz = [Math.min(...els.map(e => e.from[2])), Math.max(...els.map(e => e.to[2]))];
    const cx = (bx[0] + bx[1]) / 2, cy = (by[0] + by[1]) / 2;
    console.log(`  ${k}: ${els.length} 元素  X[${bx[0]},${bx[1]}] Y[${by[0]},${by[1]}] Z[${bz[0]},${bz[1]}]`);
    console.log(`     中心 bb=(${cx}, ${cy}, ${bz[0]})  -> 世界偏移 ${world(cx, cy, bz[0])}`);
  }
}
