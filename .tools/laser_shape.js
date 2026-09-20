const fs=require('fs');
const bb=JSON.parse(fs.readFileSync('S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel','utf8'));
const g={}; for(const x of (bb.groups||[])) g[x.uuid]=x;
const el={}; for(const e of bb.elements) el[e.uuid]=e;
const conn=[];
const walk=(nodes,inConn)=>{ for(const n of nodes){ if(typeof n==='string'){ if(inConn&&el[n]) conn.push(el[n]); continue;} const grp=g[n.uuid]; if(!grp) continue; walk(n.children||[], inConn||grp.name==='connection'); } };
walk(bb.outliner||[],false);
console.log('connection 组 '+conn.length+' 个元素,按 z 从 -12 到 16 分片:');
const slices={};
for(const e of conn){ const k=e.from[2]; (slices[k]=slices[k]||[]).push(e); }
for(const k of Object.keys(slices).map(Number).sort((a,b)=>a-b)){
  const els=slices[k];
  const bx=[Math.min(...els.map(e=>e.from[0])),Math.max(...els.map(e=>e.to[0]))];
  const by=[Math.min(...els.map(e=>e.from[1])),Math.max(...els.map(e=>e.to[1]))];
  const bz=[Math.min(...els.map(e=>e.from[2])),Math.max(...els.map(e=>e.to[2]))];
  // 找出该片里最大的元素(可能是镜头/端盖)
  const big=els.slice().sort((a,b)=>((b.to[0]-b.from[0])*(b.to[1]-b.from[1]))-((a.to[0]-a.from[0])*(a.to[1]-a.from[1])))[0];
  console.log(`  z=${k}: ${els.length} 元素, 该片 X[${bx[0]},${bx[1]}] Y[${by[0]},${by[1]}] Z[${bz[0]},${bz[1]}]`
    + `  最大块 ${(big.to[0]-big.from[0])}x${(big.to[1]-big.from[1])}x${(big.to[2]-big.from[2])} @(${big.from[0]},${big.from[1]},${big.from[2]})`);
}
console.log('\n细长(疑似炮管/导轨)元素: 长>=8 且 宽<=2');
for(const e of conn){ const w=e.to[0]-e.from[0], h=e.to[1]-e.from[1], d=e.to[2]-e.from[2];
  if(d>=8 && w<=2 && h<=2) console.log(`  ${w}x${h}x${d}  from=${JSON.stringify(e.from)} to=${JSON.stringify(e.to)}`); }
