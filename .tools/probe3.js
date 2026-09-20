const fs=require('fs');
const bb=JSON.parse(fs.readFileSync('S:\\mc\\mod\\TGCEAddon\\models\\blocks\\bmpt\\Modelbmpt.bbmodel','utf8'));
const groups={}; for(const g of (bb.groups||[])) groups[g.uuid]=g;
const els={}; for(const e of bb.elements) els[e.uuid]=e;
// 建立 父组 -> 子元素 关系
const parent={};
const walk=(nodes,parentUuid)=>{ for(const n of nodes){ if(typeof n==='string'){ parent[n]=parentUuid; } else { walk(n.children||[], n.uuid); } } };
walk(bb.outliner||[], null);
console.log('组 origin(bbmodel):');
for(const g of (bb.groups||[])) console.log('  '+g.name+' -> '+JSON.stringify(g.origin));
console.log('\n前 10 个元素 (按 UV 匹配导出行):');
let i=0;
for(const e of bb.elements){
  if(i++>=10) break;
  const pg = parent[e.uuid] ? groups[parent[e.uuid]].name : '(无父组/顶层)';
  const pgo = parent[e.uuid] ? groups[parent[e.uuid]].origin : null;
  console.log(`  uv=${JSON.stringify(e.uv_offset)} from=${JSON.stringify(e.from)} to=${JSON.stringify(e.to)} rot=${JSON.stringify(e.rotation||[0,0,0])} parent=${pg}${pgo?' origin='+JSON.stringify(pgo):''}`);
}
