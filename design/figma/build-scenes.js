const DATA=SCENE_DATA;
const STATE=FOUNDATION_STATE;
for(const b of DATA.boards)b.nodes=b.nodeRefs.map(i=>DATA.pool[i]);
const page=await figma.getNodeByIdAsync(DATA.pageId);if(page?.type!=='PAGE')throw Error('Missing page');await figma.setCurrentPageAsync(page);
await Promise.all(['Regular','Medium','Semi Bold','Bold'].map(style=>figma.loadFontAsync({family:'Inter',style})));
const variableEntries=await Promise.all(Object.entries(STATE.variables).map(async([k,id])=>[k,await figma.variables.getVariableByIdAsync(id)]));const vars=Object.fromEntries(variableEntries);
const comps=Object.fromEntries(await Promise.all(Object.entries(STATE.components).map(async([k,v])=>{const c=await figma.getNodeByIdAsync(v.id);if(c?.type!=='COMPONENT')throw Error(k);return [k,c];})));
const C=DATA.colors,created=[],actions=[],boards=[];
function own(n){created.push(n.id);return n;}
function rgb(h){return {r:parseInt(h.slice(1,3),16)/255,g:parseInt(h.slice(3,5),16)/255,b:parseInt(h.slice(5,7),16)/255};}
function paint(h){let p={type:'SOLID',color:rgb(h||C.ink)};const key=Object.keys(C).find(k=>C[k]===h);if(vars[key])p=figma.variables.setBoundVariableForPaint(p,'color',vars[key]);return p;}
function bg(n,fill,stroke,r=0){n.fills=fill?[paint(fill)]:[];if(stroke){n.strokes=[paint(stroke)];n.strokeWeight=1;}if('cornerRadius'in n){n.cornerRadius=r;if(vars['radius/'+r])for(const k of ['topLeftRadius','topRightRadius','bottomLeftRadius','bottomRightRadius'])n.setBoundVariable(k,vars['radius/'+r]);}}
function frame(parent,name,w,h,layout=null){const n=own(layout?figma.createAutoLayout(layout):figma.createFrame());parent.appendChild(n);n.name=name;n.resize(Math.max(1,w),Math.max(1,h));n.fills=[];n.clipsContent=false;if(layout){n.primaryAxisSizingMode='FIXED';n.counterAxisSizingMode='FIXED';}return n;}
function pos(n,s){n.x=s.x||0;n.y=s.y||0;return n;}
async function text(parent,s){const t=own(figma.createText());parent.appendChild(t);t.name=s.name||s.text.slice(0,80);const style=s.size>=28?STATE.styles.H1:s.size>=20?STATE.styles.H2:s.size<=12?STATE.styles.Caption:STATE.styles.Body;await t.setTextStyleIdAsync(style);t.fontName={family:'Inter',style:s.weight>=650?'Bold':s.weight>=550?'Semi Bold':s.weight>=450?'Medium':'Regular'};t.fontSize=s.size||14;t.lineHeight={unit:'PERCENT',value:150};t.characters=s.text;t.fills=[paint(s.color||C.ink)];t.textAutoResize='HEIGHT';t.resize(Math.max(1,s.w||300),Math.max(1,s.h||24));t.textAlignHorizontal=s.align==='right'?'RIGHT':s.align==='center'?'CENTER':'LEFT';if(s.tracking)t.letterSpacing={unit:'PIXELS',value:s.tracking};return pos(t,s);}
function svg(parent,s,markup){const n=own(figma.createNodeFromSvg(markup));parent.appendChild(n);created.push(...n.findAll().map(c=>c.id));n.name=s.name||s.kind;n.resize(s.w,s.h);return pos(n,s);}
function icon(parent,s){const body=DATA.icons[s.name]||DATA.icons.info;return svg(parent,s,`<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="${s.color||C.muted}" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">${body}</svg>`);}
function instance(parent,key,w,h,label){const n=comps[key].createInstance();parent.appendChild(n);created.push(n.id,...n.findAll().map(c=>c.id));n.resize(Math.max(1,w),Math.max(1,h));const texts=n.findAllWithCriteria({types:['TEXT']});const t=texts.find(t=>t.name==='Label'||t.name==='Value');if(t){const key=t.componentPropertyReferences?.characters;if(key&&n.componentProperties[key])n.setProperties({[key]:label});else t.characters=label;}return n;}
async function build(parent,s,boardId){let n;
 if(s.kind==='rect'){n=own(figma.createRectangle());parent.appendChild(n);n.resize(Math.max(.01,s.w),Math.max(.01,s.h));bg(n,s.fill,s.stroke,s.r);}
 else if(s.kind==='text')return text(parent,s);
 else if(s.kind==='icon')return icon(parent,s);
 else if(s.kind==='group'){n=frame(parent,s.name,s.w,s.h);for(const child of s.children)await build(n,child,boardId);}
 else if(s.kind==='button'){
  const v=['primary','secondary','ghost','danger'].includes(s.variant)?s.variant:'primary';
  if(s.icon){n=frame(parent,'Button / '+s.label,s.w,s.h);const i=instance(n,'button/'+v+'/Default',s.w,s.h,s.label);i.paddingLeft=37;i.paddingRight=12;icon(n,{kind:'icon',name:s.icon,x:15,y:13,w:18,h:18,color:['primary','danger'].includes(v)?C.white:C.primary});}
  else n=instance(parent,'button/'+v+'/Default',s.w,s.h,s.label);n.name='Button / '+s.label;
 }
 else if(s.kind==='badge'){n=instance(parent,'badge/'+(comps['badge/'+s.tone]?s.tone:'gray'),s.w,s.h,s.label);n.name='Badge / '+s.label;}
 else if(s.kind==='field'||s.kind==='textarea'){
  n=frame(parent,'Field / '+s.label,s.w,s.h,'VERTICAL');n.itemSpacing=8;n.setBoundVariable('itemSpacing',vars['space/8']);n.primaryAxisSizingMode='AUTO';
  const label=await text(n,{text:s.label,size:13,weight:550,color:C.ink,w:s.w,h:20});label.layoutSizingHorizontal='FILL';
  if(s.kind==='textarea'){const input=frame(n,'Text area',s.w,s.h-28,'VERTICAL');input.paddingLeft=14;input.paddingRight=14;input.paddingTop=12;bg(input,C.white,C.control,10);const t=await text(input,{text:s.value,size:14,color:C.muted,w:s.w-28});t.layoutSizingHorizontal='FILL';}
  else {const inputWrap=frame(n,'Input container',s.w,46);const val=s.type==='password'?'••••••••••':s.value||s.placeholder;instance(inputWrap,'input/'+(s.error?'Error':'Default'),s.w,46,val);if(s.options||s.type==='password'){icon(inputWrap,{kind:'icon',name:s.type==='password'?'eye':'down',x:s.w-32,y:14,w:18,h:18,color:C.muted});}if(s.helper||s.error)await text(n,{text:s.error||s.helper,size:12,color:s.error?C.red:C.muted,w:s.w});}
 }
 else if(s.kind==='search'){n=frame(parent,'Search',s.w,s.h);instance(n,'input/Default',s.w,s.h,'');icon(n,{kind:'icon',name:'search',x:13,y:13,w:18,h:18,color:C.muted});await text(n,{text:s.placeholder,x:42,y:11,size:13,color:C.muted,w:s.w-58});}
 else if(s.kind==='checkbox'){n=frame(parent,'Checkbox',s.w,s.h,'HORIZONTAL');n.itemSpacing=12;n.counterAxisAlignItems='CENTER';const r=own(figma.createRectangle());n.appendChild(r);r.resize(22,22);bg(r,C.white,C.control,4);const t=await text(n,{text:s.label,size:14,color:C.ink,w:s.w-40});t.layoutSizingHorizontal='FILL';}
 else if(s.kind==='path'){n=svg(parent,s,`<svg xmlns="http://www.w3.org/2000/svg" width="${s.w}" height="${s.h}" viewBox="0 0 ${s.w} ${s.h}"><path d="${s.d}" fill="none" stroke="${s.stroke}" stroke-width="${s.strokeWidth}" stroke-linecap="round"/></svg>`);}
 else if(s.kind==='ring'){const r=(s.w-s.thickness)/2,c=s.w/2,len=2*Math.PI*r;n=svg(parent,s,`<svg xmlns="http://www.w3.org/2000/svg" width="${s.w}" height="${s.h}" viewBox="0 0 ${s.w} ${s.h}"><circle cx="${c}" cy="${c}" r="${r}" fill="none" stroke="${s.track}" stroke-width="${s.thickness}"/><circle cx="${c}" cy="${c}" r="${r}" fill="none" stroke="${s.color}" stroke-width="${s.thickness}" stroke-dasharray="${len*s.value} ${len}" transform="rotate(-90 ${c} ${c})" stroke-linecap="round"/></svg>`);}
 else throw Error('Unknown '+s.kind);
 pos(n,s);if(s.action)actions.push([n.id,boardId,s.action]);return n;
}
for(const [bi,b] of DATA.boards.entries()){
 if(page.children.some(n=>n.name===b.id+' / '+b.title))throw Error('Already exists '+b.id);
 const f=frame(page,b.id+' / '+b.title,b.width,b.height);f.x=b.canvasX;f.y=b.canvasY;f.clipsContent=true;bg(f,C.bg,null,0);
 for(const s of b.nodes)await build(f,s,b.id);
 boards.push({key:b.id,id:f.id,page:page.id,role:b.role,title:b.title,w:f.width,h:f.height});
}
return {createdNodeIds:created,boards,actions,counts:{nodes:created.length,boards:boards.length,instances:boards.reduce((sum,b)=>sum+0,0)}};
