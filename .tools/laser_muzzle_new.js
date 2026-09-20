const fs=require('fs');
const bb=JSON.parse(fs.readFileSync('S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel','utf8'));
const gByU={}; for(const g of (bb.groups||[])) gByU[g.uuid]=g;
const elByU={}; for(const e of bb.elements) elByU[e.uuid]=e;
const conn=[];
const walk=(nodes,inConn)=>{ for(const n of nodes){ if(typeof n==='string'){ if(inConn&&elByU[n]) conn.push(elByU[n]); continue;} const grp=gByU[n.uuid]; if(!grp) continue; walk(n.children||[], inConn||grp.name==='connection'); } };
walk(bb.outliner||[],false);
// 组旋转: Ry(-180) 绕 origin (0,7,-1)  =>  (x,y,z) -> (-x, y, -2-z)
const T=(x,y,z)=>[-x, y, -2-z];
const items=conn.map(e=>{ const a=T(...e.from), b=T(...e.to);
  return { from:[Math.min(a[0],b[0]),Math.min(a[1],b[1]),Math.min(a[2],b[2])], to:[Math.max(a[0],b[0]),Math.max(a[1],b[1]),Math.max(a[2],b[2])] }; });
const minZ=Math.min(...items.map(e=>e.from[2]));
const front=items.filter(e=>e.from[2]<=minZ+0.01);
console.log('旋转后 connection 组最前端 z='+minZ+'，该端面元素（'+front.length+' 个）:');
const bx=[Math.min(...front.map(e=>e.from[0])),Math.max(...front.map(e=>e.to[0]))];
const by=[Math.min(...front.map(e=>e.from[1])),Math.max(...front.map(e=>e.to[1]))];
for(const e of front.sort((a,b)=>(a.to[0]-a.from[0])-(b.to[0]-b.from[0])))
  console.log(`  ${(e.to[0]-e.from[0]).toFixed(1)}x${(e.to[1]-e.from[1]).toFixed(1)}x${(e.to[2]-e.from[2]).toFixed(1)} @(${e.from[0]},${e.from[1]},${e.from[2]})`);
const cx=(bx[0]+bx[1])/2, cy=(by[0]+by[1])/2;
console.log(`端面范围 X[${bx[0]},${bx[1]}] Y[${by[0]},${by[1]}]  中心 bb=(${cx}, ${cy}, ${minZ})`);
console.log(`-> Java 模型空间 = (${-cx}, ${24-cy}, ${minZ})`);
console.log(`-> 世界偏移(朝南, N=25) = (${(-(-cx)/16).toFixed(4)}, ${((1+cy)/16).toFixed(4)}, ${(-minZ/16).toFixed(4)})`);
