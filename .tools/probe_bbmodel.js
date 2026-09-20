const fs=require('fs'),path=require('path');
const root='S:\\mc\\mod\\TGCEAddon\\models\\Turret';
for(const d of fs.readdirSync(root)){
  const dir=path.join(root,d);
  if(!fs.statSync(dir).isDirectory()) continue;
  for(const f of fs.readdirSync(dir)){
    if(!f.endsWith('.bbmodel')) continue;
    const j=JSON.parse(fs.readFileSync(path.join(dir,f),'utf8'));
    const counts={};
    const walk=(n)=>{ for(const c of n){ if(typeof c==='string'){ counts.element=(counts.element||0)+1; } else { counts.group=(counts.group||0)+1; walk(c.children||[]); } } };
    walk(j.outliner||[]);
    console.log('=== '+d+'/'+f+' ===');
    console.log('  name:',j.name,'| format:',j.meta&&j.meta.format_version,'| model_format:',j.meta&&j.meta.model_format);
    console.log('  resolution:',JSON.stringify(j.resolution),'| elements:',(j.elements||[]).length,'| groups:',counts.group||0);
    console.log('  textures:',(j.textures||[]).map(t=>t.name+'('+t.width+'x'+t.height+')').join(', ')||'(none)');
    console.log('  top-level outliner:',(j.outliner||[]).map(c=>typeof c==='string'?'<element>':c.name).join(', '));
    const groups=[]; const collect=(n,pref)=>{ for(const c of n){ if(typeof c!=='string'){ groups.push(pref+c.name+' @'+JSON.stringify(c.origin)+(c.rotation&&c.rotation.some(v=>v)?' rot'+JSON.stringify(c.rotation):'')); collect(c.children||[],pref+'  '); } } };
    collect(j.outliner||[],'');
    console.log('  group tree:\n'+groups.map(g=>'    '+g).join('\n'));
  }
}
