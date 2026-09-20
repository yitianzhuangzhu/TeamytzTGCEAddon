const fs=require('fs');
const files={
 'Modelbmpt':'S:\\mc\\mod\\TGCEAddon\\models\\blocks\\bmpt\\Modelbmpt.bbmodel',
 'ModelRoland':'S:\\mc\\mod\\TGCEAddon\\models\\blocks\\Roland\\ModelRoland.bbmodel',
 'ModelTurret':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\turret\\modelturret.bbmodel',
 'ModelLaserTurret':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel',
 'ModelLaserTurretMark1':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturretMark1\\ModelLaserturretMark1.bbmodel',
 'ModelLightningTurret':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\lightningturret\\lightningturret.bbmodel'
};
for(const [k,f] of Object.entries(files)){
  const j=JSON.parse(fs.readFileSync(f,'utf8'));
  const g={}; for(const x of (j.groups||[])) g[x.uuid]=x;
  const names=(j.outliner||[]).map(n=>typeof n==='string'? '<元素>'+n.slice(0,8) : (g[n.uuid]?g[n.uuid].name:'?'));
  console.log(k.padEnd(22)+' 顶层 '+names.length+' 个: '+names.join(', '));
}
