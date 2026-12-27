const fs=require('node:fs'),path=require('node:path');const root=__dirname;
const scene=JSON.parse(fs.readFileSync(path.join(root,'exports/scenes.json'),'utf8'));const state=JSON.parse(fs.readFileSync(path.join(root,'figma-state.json'),'utf8')).foundations;
const out=path.join(root,'exports/batches');fs.mkdirSync(out,{recursive:true});
const builder=fs.readFileSync(path.join(root,'build-scenes.js'),'utf8');
const groups={system:[],operations:[],resident:[]};
for(const b of scene.boards){const key=b.section==='Trạng thái'?'system':b.role==='resident'||b.section==='Xác thực'?'resident':'operations';groups[key].push(b);}
function layout(boards){let y=80;const names=[...new Set(boards.map(b=>b.mobile?'Mobile':b.section))];for(const section of names){const items=boards.filter(b=>(b.mobile?'Mobile':b.section)===section);const cols=section==='Mobile'?6:4;items.forEach((b,i)=>{b.canvasX=80+(i%cols)*(b.mobile?510:1536);b.canvasY=y+Math.floor(i/cols)*(b.mobile?964:1160);});y+=Math.ceil(items.length/cols)*(section==='Mobile'?964:1160)+180;}}
Object.values(groups).forEach(layout);
function codeFor(group,boards){const pool=[],map=new Map();const data={pageId:state.pages[group],colors:scene.colors,icons:scene.icons,pool,boards:boards.map(b=>{const {nodes,...rest}=b;return {...rest,nodeRefs:nodes.map(n=>{const raw=JSON.stringify(n);if(!map.has(raw)){map.set(raw,pool.length);pool.push(n);}return map.get(raw);})};})};return builder.replace('SCENE_DATA',JSON.stringify(data)).replace('FOUNDATION_STATE',JSON.stringify(state));}
const manifests=[];let index=0;
for(const [group,boards]of Object.entries(groups)){let batch=[];function flush(){if(!batch.length)return;const name=String(index++).padStart(3,'0')+'-'+group+'.js';const code=codeFor(group,batch);fs.writeFileSync(path.join(out,name),code);manifests.push({name,page:group,boards:batch.map(b=>b.id),bytes:Buffer.byteLength(JSON.stringify({code}))});batch=[];}
for(const b of boards){const next=[...batch,b];const nextCode=codeFor(group,next);if((Buffer.byteLength(JSON.stringify({code:nextCode}))>92000||nextCode.length>48000||batch.length>=8)&&batch.length)flush();batch.push(b);}flush();}
fs.writeFileSync(path.join(root,'exports/batch-manifest.json'),JSON.stringify(manifests,null,2));console.log(JSON.stringify(manifests.map(b=>({name:b.name,count:b.boards.length,bytes:b.bytes}))));
