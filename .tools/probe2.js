const fs=require('fs');
const files=[
 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\turret\\modelturret.bbmodel',
 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel',
 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturretMark1\\ModelLaserturretMark1.bbmodel',
 'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\lightningturret\\lightningturret.bbmodel',
 'S:\\mc\\mod\\TGCEAddon\\models\\blocks\\bmpt\\Modelbmpt.bbmodel',
 'S:\\mc\\mod\\TGCEAddon\\models\\blocks\\Roland\\ModelRoland.bbmodel'
];
for(const f of files){
  if(!fs.existsSync(f)){ console.log('缺失 '+f); continue; }
  const j=JSON.parse(fs.readFileSync(f,'utf8'));
  console.log('=== '+f.split('\\').slice(-2).join('/')+' ===');
  console.log('  name='+j.name+' flip_y='+j.modded_entity_flip_y+' res='+JSON.stringify(j.resolution)+' elems='+(j.elements||[]).length+' groups='+(j.groups||[]).length);
  const g=(j.groups||[]).map(x=>x.name+' origin='+JSON.stringify(x.origin)+' rot='+JSON.stringify(x.rotation||[0,0,0])+' children='+(x.children||[]).length);
  console.log('  groups: '+JSON.stringify(g,null,0));
  const rots=(j.elements||[]).filter(e=>e.rotation&&e.rotation.some(v=>v!==0)).length;
  console.log('  elements with rotation: '+rots);
}
