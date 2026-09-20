const fs=require('fs'),path=require('path');
const root='S:\\mc\\mod\\TGCEAddon\\models\\Turret';
for(const d of fs.readdirSync(root)){
  const dir=path.join(root,d);
  if(!fs.statSync(dir).isDirectory()) continue;
  for(const f of fs.readdirSync(dir).filter(x=>x.endsWith('.bbmodel'))){
    const j=JSON.parse(fs.readFileSync(path.join(dir,f),'utf8'));
    console.log(d+'/'+f);
    console.log('   entity_class = '+j.modded_entity_entity_class);
    console.log('   identifier   = '+j.model_identifier);
    console.log('   flip_y       = '+j.modded_entity_flip_y+'   res = '+JSON.stringify(j.resolution));
  }
}
