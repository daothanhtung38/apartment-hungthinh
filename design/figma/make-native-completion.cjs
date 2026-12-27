// Builds a self-contained script for the official Figma Plugin API in Scripter.
// This is independent of the MCP runtime, whose helper APIs differ.
const fs=require('node:fs'),path=require('node:path');const root=__dirname;
const source=JSON.parse(fs.readFileSync(path.join(root,'exports/scenes.json'),'utf8'));
const state=JSON.parse(fs.readFileSync(path.join(root,'figma-state.json'),'utf8'));const ledgers=fs.readdirSync(path.join(root,'exports')).filter(f=>/^ledger-\d+\.json$/.test(f)).map(f=>JSON.parse(fs.readFileSync(path.join(root,'exports',f),'utf8')));
state.boards=ledgers.flatMap(l=>l.boards);state.actions=ledgers.flatMap(l=>l.actions);state.batches=ledgers.map((l,i)=>({createdNodeIds:l.createdNodeIds}));fs.writeFileSync(path.join(root,'figma-state.json'),JSON.stringify(state,null,2));
let body=fs.readFileSync(path.join(root,'build-scenes.js'),'utf8');body=body.replace('const DATA=SCENE_DATA;','').replace('const STATE=FOUNDATION_STATE;','').replace('for(const b of DATA.boards)b.nodes=b.nodeRefs.map(i=>DATA.pool[i]);','').replace(/figma\.createAutoLayout\(layout\)/g,'nativeAuto(layout)').replace("throw Error('Already exists '+b.id)",'continue').replace("boards.push({key:b.id,id:f.id,page:page.id,role:b.role,title:b.title,w:f.width,h:f.height});","boards.push({key:b.id,id:f.id,page:page.id,role:b.role,title:b.title,w:f.width,h:f.height});print('Building: '+b.id);");
const prefix=`// Hưng Thịnh Residence — complete the existing file only. Synthetic UI data.\n// Uses standard Figma Plugin API, not MCP-only helper methods.\nconst SOURCE=${JSON.stringify(source)};\nconst BASE=${JSON.stringify(state)};\nfunction nativeAuto(layout){const n=figma.createFrame();n.layoutMode=layout;return n;}\nasync function buildPage(DATA,STATE){\n${body}\n}\n`;
const runner=`
const done=new Set(BASE.boards.map(b=>b.key));
const allBoards=[...BASE.boards],allActions=[...BASE.actions],allCreated=[],mutated=[];
const groups={system:[],operations:[],resident:[]};
for(const b of SOURCE.boards){const group=b.section==='Trạng thái'?'system':b.role==='resident'||b.section==='Xác thực'?'resident':'operations';groups[group].push(b);}
for(const [group,items]of Object.entries(groups)){
 let y=group==='system'?3600:80;
 for(const section of [...new Set(items.map(b=>b.mobile?'Mobile':b.section))]){const a=items.filter(b=>(b.mobile?'Mobile':b.section)===section),cols=section==='Mobile'?6:4;for(let i=0;i<a.length;i++){a[i].canvasX=80+(i%cols)*(a[i].mobile?510:1536);a[i].canvasY=y+Math.floor(i/cols)*(a[i].mobile?964:1160);}y+=Math.ceil(a.length/cols)*(section==='Mobile'?964:1160)+180;}
 const page=await figma.getNodeByIdAsync(BASE.foundations.pages[group]);if(!page||page.type!=='PAGE')throw Error('Wrong destination file');
 await figma.setCurrentPageAsync(page);
 for(const b of items.filter(b=>done.has(b.id))){const record=BASE.boards.find(r=>r.key===b.id);const n=await figma.getNodeByIdAsync(record.id);if(n&&n.type==='FRAME'&&n.parent?.id===page.id){n.x=b.canvasX;n.y=b.canvasY;mutated.push(n.id);}}
 const pending=items.filter(b=>!done.has(b.id));
 if(pending.length){const result=await buildPage({pageId:page.id,colors:SOURCE.colors,icons:SOURCE.icons,boards:pending},BASE.foundations);allBoards.push(...result.boards);allActions.push(...result.actions);allCreated.push(...result.createdNodeIds);}
}
await Promise.all(['Regular','Medium','Semi Bold','Bold'].map(style=>figma.loadFontAsync({family:'Inter',style})));
// Role-specific presentation fixes and shared text-style references.
for(const entry of Object.values(BASE.foundations.components)){const c=await figma.getNodeByIdAsync(entry.id);if(c?.type!=='COMPONENT')continue;for(const t of c.findAllWithCriteria({types:['TEXT']})){const original={fontName:t.fontName,fontSize:t.fontSize};await t.setTextStyleIdAsync(t.name==='Label'?BASE.foundations.styles.Label:BASE.foundations.styles.Body);t.fontName=original.fontName;t.fontSize=original.fontSize;mutated.push(t.id);}}
const map=new Map(allBoards.map(b=>[b.key,b]));let wired=0;const wireErrors=[];
for(const [nodeId,from,target]of allActions){const src=map.get(from),dst=map.get(target);if(target!=='back'&&(!src||!dst||src.page!==dst.page||src.id===dst.id))continue;const node=await figma.getNodeByIdAsync(nodeId);if(!node||!('setReactionsAsync'in node))continue;try{const action=target==='back'?{type:'BACK'}:{type:'NODE',destinationId:dst.id,navigation:'NAVIGATE',transition:{type:'DISSOLVE',duration:.15,easing:{type:'EASE_OUT'}},resetScrollPosition:true};await node.setReactionsAsync([{trigger:{type:'ON_CLICK'},actions:[action]}]);if(node.reactions.length)wired++;mutated.push(node.id);}catch(e){wireErrors.push({from,target,error:String(e)})}}
// Consistent identity on personal-account screens.
for(const [key,username]of [['manager-profile','quanly.nam'],['accountant-profile','ketoan.lan'],['technician-profile','kythuat.huy']]){const record=map.get(key);if(!record)continue;const frame=await figma.getNodeByIdAsync(record.id);if(frame?.type!=='FRAME')continue;for(const t of frame.findAllWithCriteria({types:['TEXT']}))if(t.characters==='admin'){t.characters=username;mutated.push(t.id);}}
const home=await figma.getNodeByIdAsync(map.get('resident-home').id);await figma.setCurrentPageAsync(home.parent);figma.currentPage.selection=[home];figma.viewport.scrollAndZoomIntoView([home]);
print({status:'COMPLETE',screens:allBoards.length,newScreens:allBoards.length-BASE.boards.length,nativeNodesCreated:allCreated.length,prototypeConnections:wired,wireErrors:wireErrors.slice(0,6),mobile:SOURCE.boards.filter(b=>b.mobile).length,roles:[...new Set(SOURCE.boards.map(b=>b.role))],roots:allBoards.filter(b=>['overview','resident-home','mobile-home','login','financial','admin-financial','manager-home','accountant-home','technician-home'].includes(b.key)).map(b=>({key:b.key,id:b.id}))});
`;
fs.writeFileSync(path.join(root,'exports/complete-native.js'),prefix+runner);
console.log(JSON.stringify({existing:state.boards.length,pending:source.boards.length-state.boards.length,scriptBytes:Buffer.byteLength(prefix+runner)}));
