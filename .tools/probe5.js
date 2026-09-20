const fs=require('fs');
const bb=JSON.parse(fs.readFileSync('S:\\mc\\mod\\TGCEAddon\\models\\blocks\\bmpt\\Modelbmpt.bbmodel','utf8'));
for(const e of bb.elements){ if(e.name==='rocketleft'||e.name==='rocketright'){ console.log(JSON.stringify({name:e.name,box_uv:e.box_uv,uv_offset:e.uv_offset,from:e.from,to:e.to,rotation:e.rotation,origin:e.origin})); } }
