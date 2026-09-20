const fs=require('fs');
const f='S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel';
const bb=JSON.parse(fs.readFileSync(f,'utf8'));
console.log('groups:', (bb.groups||[]).map(g=>g.name+' origin='+JSON.stringify(g.origin)+' rot='+JSON.stringify(g.rotation||[0,0,0])).join(' | '));
console.log('elements:', bb.elements.length, ' flip_y:', bb.modded_entity_flip_y, ' res:', JSON.stringify(bb.resolution));
const g={}; for(const x of (bb.groups||[])) g[x.uuid]=x;
const el={}; for(const e of bb.elements) el[e.uuid]=e;
const byGroup={};
const walk=(nodes,chain)=>{ for(const n of nodes){ if(typeof n==='string'){ const e=el[n]; if(!e) continue; for(const c of chain)(byGroup[c]=byGroup[c]||[]).push(e); continue;} const grp=g[n.uuid]; if(!grp) continue; walk(n.children||[],chain.concat([grp.name])); } };
walk(bb.outliner||[],[]);
for(const [name,els] of Object.entries(byGroup)){
  const uniq=[...new Set(els)];
  const minZ=Math.min(...uniq.map(e=>e.from[2])), maxZ=Math.max(...uniq.map(e=>e.to[2]));
  const minX=Math.min(...uniq.map(e=>e.from[0])), maxX=Math.max(...uniq.map(e=>e.to[0]));
  const minY=Math.min(...uniq.map(e=>e.from[1])), maxY=Math.max(...uniq.map(e=>e.to[1]));
  console.log(`组 ${name}: ${uniq.length} 元素 X[${minX},${maxX}] Y[${minY},${maxY}] Z[${minZ},${maxZ}]`);
  // 两端面各取元素
  for(const [label,zv,pick] of [['前端(z最小)',minZ,e=>e.from[2]<=minZ+0.01],['后端(z最大)',maxZ,e=>e.to[2]>=maxZ-0.01]]){
    const fe=uniq.filter(pick);
    const bx=[Math.min(...fe.map(e=>e.from[0])),Math.max(...fe.map(e=>e.to[0]))];
    const by=[Math.min(...fe.map(e=>e.from[1])),Math.max(...fe.map(e=>e.to[1]))];
    const cx=(bx[0]+bx[1])/2, cy=(by[0]+by[1])/2;
    console.log(`   ${label} z=${zv}: 面 X[${bx[0]},${bx[1]}] Y[${by[0]},${by[1]}] 中心 bb=(${cx}, ${cy}, ${zv})  Java=(${-cx}, ${24-cy}, ${zv})`);
  }
}
