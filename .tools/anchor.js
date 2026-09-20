const fs=require('fs');
const files={
 'BMPT(已知 N=25, 实体 +17/16)':'S:\\mc\\mod\\TGCEAddon\\models\\blocks\\bmpt\\Modelbmpt.bbmodel',
 'Roland(已知 N=33, 实体 +9/16)':'S:\\mc\\mod\\TGCEAddon\\models\\blocks\\Roland\\ModelRoland.bbmodel',
 'turret':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\turret\\modelturret.bbmodel',
 'laserturret':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturret\\modelLASERturret.bbmodel',
 'laserturretMark1':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\laserturretMark1\\ModelLaserturretMark1.bbmodel',
 'lightningturret':'S:\\mc\\mod\\TGCEAddon\\models\\Turret\\lightningturret\\lightningturret.bbmodel'
};
for(const [k,f] of Object.entries(files)){
  const j=JSON.parse(fs.readFileSync(f,'utf8'));
  let minFrom=Infinity, maxTo=-Infinity, minFromX=Infinity, maxToX=-Infinity, minFromZ=Infinity, maxToZ=-Infinity;
  for(const e of j.elements){
    minFrom=Math.min(minFrom,e.from[1]); maxTo=Math.max(maxTo,e.to[1]);
    minFromX=Math.min(minFromX,e.from[0]); maxToX=Math.max(maxToX,e.to[0]);
    minFromZ=Math.min(minFromZ,e.from[2]); maxToZ=Math.max(maxToZ,e.to[2]);
  }
  const mMax = 24 - minFrom;            // 变换后模型最高点（模型空间 y 最大值）
  console.log(k.padEnd(30)+' 最小from_y='+minFrom+'  变换后顶部 m_max='+mMax+'  => 建议 N='+(mMax+1)
    +'   | X范围['+(-maxToX)+','+(-minFromX)+']  Z范围['+minFromZ+','+maxToZ+']');
}
