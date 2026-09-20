const fs=require('fs');
const bb=JSON.parse(fs.readFileSync('S:\\mc\\mod\\TGCEAddon\\models\\blocks\\bmpt\\Modelbmpt.bbmodel','utf8'));
const groups={}; for(const g of (bb.groups||[])) groups[g.uuid]=g;
const parent={}; const order=[];
const walk=(nodes,pu)=>{ for(const n of nodes){ if(typeof n==='string'){ parent[n]=pu; order.push(n); } else { walk(n.children||[], n.uuid); } } };
walk(bb.outliner||[],null);
console.log('outliner 顺序里的旋转元素(按 outliner 次序):');
let idx=0;
for(const u of order){
  const e=bb.elements.find(x=>x.uuid===u); if(!e) continue;
  idx++;
  const rot=e.rotation||[0,0,0];
  if(rot.some(v=>v!==0)){
    console.log(`  outliner#${idx} name=${e.name} uv=${JSON.stringify(e.uv_offset)} rot=${JSON.stringify(rot)} origin=${JSON.stringify(e.origin)} parent=${parent[u]?groups[parent[u]].name:'?'}`);
  }
}
console.log('\n全部带 rotation 字段的元素(按 elements 数组次序):');
bb.elements.forEach((e,i)=>{ const r=e.rotation||[0,0,0]; if(r.some(v=>v!==0)) console.log(`  elem#${i} name=${e.name} uv=${JSON.stringify(e.uv_offset)} rot=${JSON.stringify(r)} origin=${JSON.stringify(e.origin)}`); });
