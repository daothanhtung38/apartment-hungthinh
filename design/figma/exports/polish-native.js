// Final targeted polish of Hưng Thịnh UI. Standard Figma Plugin API via Scripter.
const page=await figma.getNodeByIdAsync('3:174');if(page?.type!=='PAGE')throw Error('Wrong file');await figma.setCurrentPageAsync(page);
await Promise.all(['Regular','Medium','Semi Bold','Bold'].map(style=>figma.loadFontAsync({family:'Inter',style})));
const root=key=>page.children.find(n=>n.type==='FRAME'&&n.name.startsWith(key+' / '));
const first='Cải tạo sân chơi trẻ em',choices=['Bổ sung khu tập thể dục','Nâng cấp không gian sinh hoạt'];
const created=[],changed=[],clones=[];
const link=async(n,d)=>{await n.setReactionsAsync([{trigger:{type:'ON_CLICK'},actions:[{type:'NODE',destinationId:d.id,navigation:'NAVIGATE',transition:{type:'DISSOLVE',duration:.15,easing:{type:'EASE_OUT'}},resetScrollPosition:true}]}]);changed.push(n.id)};
let maxX=Math.max(...page.children.map(n=>n.x+n.width))+200;
function clone(source,key,x,y,choice){let n=root(key);if(n)return n;n=source.clone();page.appendChild(n);n.name=key+' / '+source.name.split(' / ').slice(1).join(' / ');n.x=x;n.y=y;for(const t of n.findAllWithCriteria({types:['TEXT']})){if(t.characters.includes(first))t.characters=t.characters.replace(first,choice);if(t.characters.includes('cải tạo sân chơi trẻ em'))t.characters=t.characters.replace('cải tạo sân chơi trẻ em',choice.toLocaleLowerCase('vi'));}created.push(n.id,...n.findAll().map(c=>c.id));clones.push([key,n.id]);return n;}
for(let i=0;i<choices.length;i++){
 const choice=choices[i],suffix='-'+(i+2),x=maxX+i*1536;
 const done=clone(root('resident-vote-done'),'resident-vote-done'+suffix,x,80,choice);
 const confirm=clone(root('resident-vote-confirm'),'resident-vote-confirm'+suffix,x,1240,choice);
 const submit=confirm.findOne(n=>n.name==='Button / Xác nhận bỏ phiếu');if(submit)await link(submit,done);
 const option=root('resident-vote').findOne(n=>n.type==='FRAME'&&n.name===choice);if(option)await link(option,confirm);
 const mobileConfirm=clone(root('mobile-vote-confirm'),'mobile-vote-confirm'+suffix,maxX+i*510,2420,choice);
 const mobileSubmit=mobileConfirm.findOne(n=>n.name==='Button / Xác nhận bỏ phiếu');if(mobileSubmit)await link(mobileSubmit,root('mobile-vote-done'));
 const mobileOptionText=root('mobile-vote').findOne(n=>n.type==='TEXT'&&n.characters===choice);if(mobileOptionText&&mobileOptionText.parent.type==='FRAME')await link(mobileOptionText.parent,mobileConfirm);
}
const replacements={'MÃ VIETQR TỪ MÁY CHỦ':'CHƯA CÓ MÃ THANH TOÁN','VIETQR TỪ MÁY CHỦ':'CHƯA CÓ MÃ THANH TOÁN','Bản thiết kế không chứa mã giao dịch thật':'Vui lòng liên hệ BQL để được hướng dẫn.','Hiển thị từ máy chủ':'Vui lòng liên hệ BQL','Theo cấu hình BQL':'Chưa được cung cấp'};
for(const key of ['resident-qr','mobile-qr'])for(const t of root(key).findAllWithCriteria({types:['TEXT']}))if(replacements[t.characters]){t.characters=replacements[t.characters];changed.push(t.id);}
const target=root('mobile-vote');figma.currentPage.selection=[target];figma.viewport.scrollAndZoomIntoView([target]);
print({status:'POLISHED',screens:153,choiceStates:clones,qrFallback:'User-facing copy',mutated:changed.length,createdNodes:created.length});
