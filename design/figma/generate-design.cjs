const fs = require('node:fs');
const path = require('node:path');
const ROOT = __dirname;
const OUT = path.join(ROOT, 'preview');
fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(path.join(ROOT, 'exports'), { recursive: true });
const C = {
  primary:'#0F766E', primaryDark:'#092F2D', primaryHover:'#115E59', mint:'#DDF2EB', mintText:'#126653',
  bg:'#F6F8F7', white:'#FFFFFF', ink:'#182C29', muted:'#596E66', soft:'#64776F', line:'#E4EBE7', control:'#83978D',
  green:'#18734F', greenBg:'#E7F5ED', amber:'#99631C', amberBg:'#FFF3DF', red:'#BA4145', redBg:'#FCEBED',
  blue:'#346699', blueBg:'#EAF1FA', purple:'#77549A', purpleBg:'#F1EBF8', grayBg:'#EDF1EF',
};
const ROLE = { admin:'Quản trị viên', manager:'Quản lý', accountant:'Kế toán', technician:'Kỹ thuật viên', resident:'Cư dân' };
const NAV = [
  ['overview','Tổng quan','grid','overview'], ['apartments','Căn hộ','building','apartments'],
  ['residents','Cư dân','users','residents'], ['invoices','Hóa đơn & thu phí','receipt','invoices'],
  ['financial','Báo cáo tài chính','chart','financial'], ['devices','Thiết bị','cpu','devices'],
  ['maintenance','Bảo trì','tool','maintenance'], ['feedback','Phản ánh','message','feedback'],
  ['notifications','Thông báo','bell','notifications'], ['events','Lịch sự kiện','calendar','events'],
  ['votes','Biểu quyết','check-square','votes'], ['accounts','Tài khoản','shield','accounts'],
];
const ACCESS = {
  admin:NAV.map(n=>n[0]), manager:NAV.map(n=>n[0]).filter(n=>n!=='financial'),
  accountant:['overview','invoices','financial','feedback','events'],
  technician:['overview','devices','maintenance','feedback','events'],
  resident:['overview','invoices','feedback','notifications','events','votes'],
};
const ICONS = {
 grid:'<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
 building:'<path d="M4 21V5l8-3 8 3v16M2 21h20M9 21v-4h6v4M8 7h1m6 0h1M8 11h1m6 0h1"/>',
 users:'<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2m20 0v-2a4 4 0 0 0-3-3.87"/><circle cx="9" cy="7" r="4"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
 receipt:'<path d="M5 3l3 2 4-2 4 2 3-2v18l-3-2-4 2-4-2-3 2V3zm4 5h6m-6 4h6m-6 4h3"/>',
 chart:'<path d="M3 3v18h18M7 16v-4m5 4V8m5 8V5"/>',
 cpu:'<rect x="5" y="5" width="14" height="14" rx="3"/><rect x="9" y="9" width="6" height="6" rx="1"/><path d="M9 2v3m6-3v3M9 19v3m6-3v3M2 9h3m-3 6h3m14-6h3m-3 6h3"/>',
 tool:'<path d="M21 3a6 6 0 0 1-7.5 7.5L5 19a2.12 2.12 0 0 1-3-3l8.5-8.5A6 6 0 0 1 18 0l-4 4 3 3 4-4z" transform="translate(1 1) scale(.9)"/>',
 message:'<path d="M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7a8.4 8.4 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8z"/>',
 bell:'<path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9m-11 12a2 2 0 0 0 4 0"/>',
 calendar:'<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M16 3v4M8 3v4M3 11h18m-13 4h1m6 0h1m-8 3h1"/>',
 'check-square':'<rect x="3" y="3" width="18" height="18" rx="3"/><path d="m7 12 3 3 7-7"/>',
 shield:'<path d="m12 2 8 3v6c0 5-8 11-8 11S4 16 4 11V5l8-3z"/><path d="m8 12 3 3 5-6"/>',
 search:'<circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/>',
 chevron:'<path d="m9 5 7 7-7 7"/>', down:'<path d="m6 9 6 6 6-6"/>',
 plus:'<path d="M12 5v14M5 12h14"/>', arrow:'<path d="M5 12h14m-5-5 5 5-5 5"/>',
 arrowup:'<path d="m7 17 10-10M7 7h10v10"/>', download:'<path d="M12 3v12m-4-4 4 4 4-4M4 16v5h16v-5"/>',
 check:'<path d="m5 12 4 4L19 6"/>', clock:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
 filter:'<path d="M3 5h18l-7 8v7l-4-2v-5L3 5z"/>', more:'<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>',
 pin:'<path d="M20 10c0 6-8 12-8 12S4 16 4 10a8 8 0 0 1 16 0z"/><circle cx="12" cy="10" r="2.5"/>',
 home:'<path d="m3 10 9-8 9 8v11h-7v-7h-4v7H3V10z"/>',
 info:'<circle cx="12" cy="12" r="9"/><path d="M12 11v6m0-10v1"/>',
 alert:'<path d="m12 3 10 18H2L12 3zM12 9v5m0 3v1"/>', lock:'<rect x="4" y="10" width="16" height="12" rx="3"/><path d="M8 10V6a4 4 0 0 1 8 0v4m-4 5v3"/>',
 logout:'<path d="M9 3H4v18h5m6-14 5 5-5 5M8 12h12"/>', eye:'<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
 menu:'<path d="M4 6h16M4 12h16M4 18h16"/>', x:'<path d="m6 6 12 12M6 18 18 6"/>',
 refresh:'<path d="M20 7a8 8 0 1 0 1 8M20 3v5h-5"/>', copy:'<rect x="8" y="8" width="13" height="13" rx="2"/><path d="M16 8V3H3v13h5"/>',
 mail:'<rect x="3" y="5" width="18" height="14" rx="2"/><path d="m3 6 9 7 9-7"/>',
};
const boards=[];
const rect=(x,y,w,h,fill=C.white,r=12,stroke=null,extra={})=>({kind:'rect',x,y,w,h,fill,r,stroke,...extra});
const text=(value,x,y,size=14,color=C.ink,weight=400,w=900,extra={})=>({kind:'text',text:String(value),x,y,w,h:size*1.5,size,color,weight,...extra});
const icon=(name,x,y,color=C.muted,size=20)=>({kind:'icon',name,x,y,w:size,h:size,color});
const line=(x,y,w,color=C.line)=>rect(x,y,w,1,color,0);
const group=(name,x,y,w,h,children,extra={})=>({kind:'group',name,x,y,w,h,children,...extra});
function button(label,x,y,w=150,variant='primary',action=null,ic=null){return {kind:'button',label,x,y,w,h:44,variant,action,icon:ic};}
function badge(label,x,y,tone='green',w=null){return {kind:'badge',label,x,y,w:w||Math.max(68,label.length*6.8+24),h:28,tone};}
function field(label,placeholder,x,y,w=400,{value='',type='text',helper='',error='',options=null}={}){
 return {kind:'field',label,placeholder,value,type,options,x,y,w,h:helper||error?96:80,helper,error};
}
function card(x,y,w,h,children=[],extra={}) {return group('Card',x,y,w,h,[rect(0,0,w,h,C.white,16,C.line),...children],extra);}
function header(title,sub='',action=null,role='admin'){
 return [text(title,280,112,28,C.ink,650,800),text(sub,280,157,14,C.muted,400,850),...(action?[button(action[0],1188,121,188,'primary',action[1],'plus')]:[])];
}
function navTarget(key,role){
 const map={resident:{overview:'resident-home',invoices:'resident-invoices',feedback:'resident-feedback',votes:'resident-vote',notifications:'resident-notifications',events:'resident-events'},technician:{overview:'technician-home',maintenance:'technician-home',feedback:'technician-feedback',devices:'technician-devices',events:'technician-events'},accountant:{overview:'accountant-home',invoices:'accountant-invoices',financial:'financial',feedback:'accountant-feedback',events:'accountant-events'}};
 return map[role]?.[key]||key;
}
function shell(role='admin',active='overview'){
 let arr=[rect(0,0,1440,1024,C.bg,0),rect(0,0,248,1024,C.primaryDark,0),rect(248,0,1192,80,C.white,0),line(248,79,1192),
  rect(24,25,40,40,C.mint,12),text('H',34,27,25,C.primary,750,30),text('Hưng Thịnh',78,23,19,C.white,650,155),text('RESIDENCE',79,49,10,'#A8C8BF',500,140,{tracking:2}),
  text(role==='resident'?'KHÔNG GIAN CƯ DÂN':role==='technician'?'CÔNG VIỆC CỦA TÔI':'KHÔNG GIAN QUẢN LÝ',24,105,10,'#85ADA0',600,215,{tracking:1.3}),
  text('Hưng Thịnh Residence',280,29,15,C.ink,600,350),icon('chevron',463,31,C.soft,14),text(ROLE[role],489,30,13,C.muted,400,210),
  icon('calendar',1034,29,C.muted),text('25 Th12, 2026',1065,30,13,C.muted,500,125),
  rect(1220,20,1,40,C.line,0),rect(1244,20,40,40,C.mint,20),text(role==='resident'?'MA':role==='technician'?'KT':'HT',1253,30,13,C.primary,700,32),
  text(role==='resident'?'minh.anh':role==='technician'?'kythuat.huy':role==='accountant'?'ketoan.lan':'admin',1296,19,13,C.ink,600,125),text(ROLE[role],1296,42,12,C.muted,400,125),
 ];
 let yy=141;
 for(const [key,label,ic] of NAV.filter(n=>ACCESS[role].includes(n[0]))){
  const selected=key===active;
  arr.push(group(label,16,yy,216,44,[rect(0,0,216,44,selected?'#245148':C.primaryDark,10),
   ...(selected?[rect(0,12,3,20,'#9ED7BC',2)]:[]),icon(ic,16,12,selected?'#C3ECD7':'#9ABCB0',20),
   text(role==='resident'&&key==='invoices'?'Hóa đơn của tôi':label,48,11,13,selected?C.white:'#BCD0C7',selected?600:450,165)],{action:navTarget(key,role)})); yy+=49;
 }
 arr.push(line(24,916,200,'#2B4D43'),group('Account',16,939,216,52,[icon('lock',16,14,'#A4C5B8',18),text('Tài khoản cá nhân',48,13,13,'#C6DAD0',500,150)],{action:role==='resident'?'resident-profile':'profile'}));
 return arr;
}
function board(id,title,nodes,{role='admin',active='overview',mobile=false,standalone=false,section='Quản trị'}={}){
 const b={id,title,role,section,width:mobile?390:1440,height:mobile?844:1024,nodes:[...(!standalone&&!mobile?shell(role,active):[]),...nodes],mobile};boards.push(b);return b;
}
function metric(x,y,w,label,value,note,ic='building',tone='green'){
 return card(x,y,w,154,[text(label,20,19,13,C.muted,500,w-74),rect(w-54,17,34,34,C.grayBg,10),icon(ic,w-46,25,C.primary,18),text(value,20,51,29,C.ink,650,w-32),text(note,20,111,12,tone==='red'?C.red:C.muted,400,w-34)]);
}
function sectionHead(title,caption,x=280,y=220,w=1096){return [text(title,x,y,18,C.ink,600,w),...(caption?[text(caption,x,y+31,13,C.muted,400,w)]:[])];}
function notice(title,detail,x,y,w,tone='blue',action=null){
 const bg=C[tone+'Bg']||C.mint,fg=C[tone]||C.primary;
 return group(title,x,y,w,74,[rect(0,0,w,74,bg,12),icon(tone==='amber'?'alert':'info',16,18,fg,20),text(title,48,13,13,fg,600,w-75),text(detail,48,37,12,fg,400,w-75)],{action});
}
function filters(x,y,{search='Tìm kiếm…',chips=['Tất cả trạng thái'],width=1096}={}){
 const children=[{kind:'search',x:0,y:0,w:Math.min(350,width*.4),h:44,placeholder:search}];let xx=Math.min(350,width*.4)+12;
 for(const c of chips){children.push(group(c,xx,0,Math.min(200,(width-xx)/Math.max(1,chips.length)),44,[rect(0,0,Math.min(200,(width-xx)/Math.max(1,chips.length)),44,C.white,9,C.line),text(c,13,12,12,C.muted,450,150),icon('down',Math.min(200,(width-xx)/Math.max(1,chips.length))-29,14,C.muted,16)],{action:'filter'}));xx+=Math.min(200,(width-xx)/Math.max(1,chips.length))+12;}
 return group('Bộ lọc',x,y,width,44,children);
}
function table(x,y,width,columns,rows,{rowH=64,total='320',action='apartment-detail',height=null}={}){
 const cols=columns.map(c=>typeof c==='string'?{label:c}:c);let widths=cols.map(c=>c.w||Math.floor(width/cols.length));
 widths[widths.length-1]+=width-widths.reduce((a,b)=>a+b,0);
 const h=height||52+rows.length*rowH+68;const n=[rect(0,0,width,h,C.white,14,C.line),rect(1,1,width-2,50,C.bg,13),line(0,51,width)];
 let xx=20;cols.forEach((c,i)=>{n.push(text(c.label,xx,17,11,C.muted,600,widths[i]-22,{tracking:.3}));xx+=widths[i];});
 rows.forEach((row,ri)=>{
  let cells=[],cx=20;const vals=Array.isArray(row)?row:row.cells;
  vals.forEach((v,ci)=>{
   const cell=typeof v==='object'?v:{text:v};
   if(cell.badge)cells.push(badge(cell.badge,cx,Math.round((rowH-28)/2),cell.tone||'green',Math.min(widths[ci]-28,cell.w||Math.max(74,cell.badge.length*6.6+22))));
   else {cells.push(text(cell.text??'',cx,cell.sub?13:Math.round((rowH-21)/2),ci===0?13:12,cell.color||(ci===0?C.ink:C.muted),cell.bold||ci===0?550:400,widths[ci]-24)); if(cell.sub)cells.push(text(cell.sub,cx,35,11,C.soft,400,widths[ci]-24));}
   cx+=widths[ci];
  });
  cells.push(line(0,rowH-1,width));
  n.push(group('Row '+(ri+1),0,52+ri*rowH,width,rowH,cells,{action:(!Array.isArray(row)&&row.action)||action,filterText:JSON.stringify(vals)}));
 });
 n.push(text(`Hiển thị 1–${rows.length} trong ${total} kết quả`,20,h-42,12,C.muted,400,440),button('Trước',width-250,h-52,75,'ghost','page'),rect(width-164,h-47,34,34,C.mint,8),text('1',width-151,h-41,12,C.primary,600,20),text('2',width-112,h-41,12,C.muted,400,20),text('3',width-77,h-41,12,C.muted,400,20),icon('chevron',width-40,h-40,C.muted,18));
 return group('Data table',x,y,width,h,n);
}
function progress(label,value,x,y,w,tone='primary',valueLabel=null){const vw=valueLabel?220:68;return group(label,x,y,w,56,[text(label,0,0,13,C.ink,500,w-vw-12),text(valueLabel||`${value}%`,w-vw,0,13,C.muted,600,vw,{align:'right'}),rect(0,32,w,7,C.grayBg,4),rect(0,32,w*Math.min(value/100,1),7,C[tone]||tone,4)]);}
function formPanel(title,sub,fields,{x=280,y=216,w=1096,h=680,cta='Lưu thay đổi',action='saved'}={}){
 const bw=Math.max(190,cta.length*8+40);const n=[text(title,28,24,18,C.ink,600,w-56),text(sub,28,58,13,C.muted,400,w-56),line(28,95,w-56),...fields, line(28,h-85,w-56),button('Hủy',w-bw-144,h-64,100,'secondary','back'),button(cta,w-bw-28,h-64,bw,'primary',action)];return card(x,y,w,h,n);
}
function summaryList(items,x,y,w=500,rowH=46){let a=[];items.forEach(([label,value,tone],i)=>a.push(text(label,x,y+i*rowH,13,C.muted,400,w*.55),text(value,x+w*.48,y+i*rowH,13,C[tone]||C.ink,550,w*.52,{align:'right'})));return a;}

// Screen definitions are appended below. All board data is synthetic.
const apartmentRows=[
 ['A-1208','A','12','82 m²',{badge:'Đang sử dụng'},'Xem chi tiết'],
 ['A-1209','A','12','68 m²',{badge:'Đang sử dụng'},'Xem chi tiết'],
 ['A-1210','A','12','96 m²',{badge:'Còn trống',tone:'blue'},'Xem chi tiết'],
 ['B-0603','B','6','74 m²',{badge:'Đang sử dụng'},'Xem chi tiết'],
 ['B-0604','B','6','82 m²',{badge:'Đang sửa chữa',tone:'amber'},'Xem chi tiết'],
 ['C-0902','C','9','65 m²',{badge:'Đang sử dụng'},'Xem chi tiết'],
];
const invoiceRows=[
 [{text:'HD-A1208-1226',sub:'Phí dịch vụ tháng 12/2026'},'A-1208','1.850.000 đ','750.000 đ','1.100.000 đ',{badge:'Chờ thanh toán',tone:'amber'}],
 [{text:'HD-A1209-1226',sub:'Phí dịch vụ tháng 12/2026'},'A-1209','1.620.000 đ','1.620.000 đ','0 đ',{badge:'Đã thanh toán'}],
 [{text:'HD-B0603-1126',sub:'Phí dịch vụ tháng 11/2026'},'B-0603','2.100.000 đ','0 đ','2.100.000 đ',{badge:'Quá hạn',tone:'red'}],
 [{text:'HD-C0902-1226',sub:'Phí dịch vụ tháng 12/2026'},'C-0902','1.450.000 đ','1.450.000 đ','0 đ',{badge:'Đã thanh toán'}],
 [{text:'HD-B0604-1226',sub:'Phí dịch vụ tháng 12/2026'},'B-0604','1.780.000 đ','800.000 đ','980.000 đ',{badge:'Chờ thanh toán',tone:'amber'}],
];
const feedbackRows=[
 [{text:'Rò rỉ nước hành lang tầng 12',sub:'Bảo trì · 25/12/2026, 08:35'},'A-1208','minh.anh','kythuat.huy',{badge:'Đang xử lý',tone:'blue'}],
 [{text:'Đèn khu vực để xe không sáng',sub:'Bảo trì · 24/12/2026, 17:20'},'B-0603','quang.minh','Chưa phân công',{badge:'Chờ xử lý',tone:'amber'}],
 [{text:'Đề xuất thêm ghế khu sinh hoạt',sub:'Đề xuất · 24/12/2026, 14:10'},'C-0902','thanh.ha','quanly.nam',{badge:'Chờ xử lý',tone:'amber'}],
 [{text:'Tiếng ồn sau giờ nghỉ',sub:'Khiếu nại · 23/12/2026, 22:05'},'A-1209','ngoc.lan','quanly.nam',{badge:'Đã xử lý'}],
];
function overview(role='admin',id='overview'){
 const n=[...header(role==='technician'?'Chào Huy, sẵn sàng cho hôm nay?':role==='accountant'?'Tổng quan thu phí':'Một ngày vận hành hiệu quả',role==='technician'?'Công việc được phân công và những việc cần ưu tiên.':'Thứ Sáu, 25 tháng 12, 2026 · Hưng Thịnh Residence'),
  metric(280,213,259,'Căn hộ đang sử dụng','286 / 320','89,4% tổng số căn hộ','building'),metric(559,213,259,'Phản ánh chờ xử lý','08','03 phản ánh cần phân công','message','red'),
  metric(838,213,259,'Bảo trì hôm nay','05','02 công việc đang thực hiện','tool'),metric(1117,213,259,'Hóa đơn còn dư nợ','34','18 hóa đơn đã quá hạn','receipt','red')];
 n.push(card(280,391,688,292,[text('Vận hành trong tuần',24,22,18,C.ink,600,460),text('Phản ánh tiếp nhận và đã xử lý',24,53,13,C.muted,400,500),badge('Tuần này',546,24,'gray',116),
  ...[0,1,2,3].flatMap(i=>[line(52,102+i*39,606),text(String(15-i*5),19,91+i*39,11,C.soft,400,30)]),
  {kind:'path',x:54,y:98,w:597,h:145,d:'M0 115 C45 105 45 45 99 62 S150 105 199 72 S265 90 299 25 S365 40 399 19 S455 80 498 36 S560 30 597 5',stroke:C.primary,strokeWidth:3},
  {kind:'path',x:54,y:98,w:597,h:145,d:'M0 140 C40 130 60 100 99 109 S150 145 199 112 S250 105 299 90 S350 121 399 79 S460 101 498 78 S565 88 597 51',stroke:'#8AB7A5',strokeWidth:2.5},
  ...['T2','T3','T4','T5','T6','T7','CN'].map((d,i)=>text(d,52+i*96,252,11,C.muted,400,40)),
 ]));
 n.push(card(988,391,388,292,[text('Cần chú ý',22,22,18,C.ink,600,340),
  ...[['amber','Bảo hành sắp kết thúc','02 thiết bị trong 30 ngày tới','devices'],['red','Hóa đơn quá hạn','18 hóa đơn cần đối soát','invoices'],['blue','Biểu quyết đang mở','Cải tạo khu sinh hoạt cộng đồng','votes']].map((r,i)=>group(r[1],20,70+i*67,348,57,[rect(0,1,36,36,C[r[0]+'Bg'],10),icon(i===0?'cpu':i===1?'receipt':'check-square',8,9,C[r[0]],20),text(r[1],49,0,13,C.ink,550,282),text(r[2],49,25,12,C.muted,400,282),icon('chevron',323,13,C.soft,16)],{action:r[3]}))]));
 n.push(text('Công việc ưu tiên',280,715,18,C.ink,600,600),button('Xem tất cả',1235,701,141,'ghost','maintenance','arrow'),table(280,757,1096,[{label:'CÔNG VIỆC',w:390},{label:'VỊ TRÍ',w:230},{label:'PHỤ TRÁCH',w:210},{label:'TRẠNG THÁI',w:266}],
 [[{text:'Kiểm tra thang máy định kỳ',sub:'BT-2026-0128'},'Block A · Thang máy 01','kythuat.huy',{badge:'Đang thực hiện',tone:'blue'}],[{text:'Kiểm tra hệ thống báo cháy',sub:'BT-2026-0129'},'Block B · Tầng 6','kythuat.long',{badge:'Đã lên lịch',tone:'amber'}]],{total:'5',action:'maintenance-detail',rowH:58,height:232}));
 return board(id,'Tổng quan vận hành',n,{role,section:ROLE[role]});
}
overview();
board('apartments','Quản lý căn hộ',[
 ...header('Căn hộ','Quản lý thông tin căn hộ, tình trạng sử dụng và thành viên cư trú.',['Thêm căn hộ','apartment-form']),
 metric(280,213,352,'Tổng số căn hộ','320','03 block · 24 tầng','building'),metric(652,213,352,'Đang sử dụng','286','89,4% tổng số căn hộ','users'),metric(1024,213,352,'Còn trống','28','06 căn hộ đang sửa chữa','home'),
 filters(280,393,{search:'Tìm theo số căn hộ…',chips:['Tất cả block','Tất cả trạng thái']}),
 table(280,457,1096,[{label:'CĂN HỘ',w:190},{label:'BLOCK',w:120},{label:'TẦNG',w:130},{label:'DIỆN TÍCH',w:180},{label:'TRẠNG THÁI',w:270},{label:'',w:206}],apartmentRows),
],{active:'apartments'});
board('apartment-detail','Chi tiết căn hộ A-1208',[
 ...header('Căn hộ A-1208','Căn hộ / A-1208'),button('Chỉnh sửa',1206,121,170,'secondary','apartment-form'),
 card(280,216,350,310,[rect(24,24,54,54,C.mint,14),icon('building',39,39,C.primary,24),text('A-1208',24,98,29,C.ink,650,300),badge('Đang sử dụng',24,145),line(24,193,302),...summaryList([['Block','A'],['Tầng / Diện tích','12 / 82 m²']],24,214,302,36)]),
 card(650,216,726,310,[text('Thông tin cư trú',24,25,18,C.ink,600,650),text('Các thành viên và tài khoản đã được BQL liên kết.',24,59,13,C.muted,400,650),
  ...[['Nguyễn Minh Anh','Chủ hộ · minh.anh','MA'],['Trần Ngọc Lan','Vợ / Chồng · ngoc.lan','NL']].map((r,i)=>group(r[0],24,108+i*79,678,64,[rect(0,0,44,44,i?C.blueBg:C.mint,22),text(r[2],11,11,14,i?C.blue:C.primary,600,36),text(r[0],60,0,15,C.ink,600,460),text(r[1],60,27,12,C.muted,400,460),icon('chevron',647,12,C.soft)],{action:'resident-detail'})),button('Xem hồ sơ cư dân',24,250,190,'ghost','residents','arrow')]),
 card(280,550,1096,228,[text('Chuyển nhượng / đổi chủ căn hộ',24,24,18,C.ink,600,950),text('Chọn tài khoản chủ mới và xác nhận việc thu hồi quyền của chủ cũ.',24,60,14,C.muted,400,970),
 notice('Quyền truy cập sẽ thay đổi','Liên kết cư trú của chủ cũ tại căn hộ này sẽ được gỡ sau khi chuyển nhượng.',24,100,822,'amber'),button('Đổi chủ sở hữu',871,121,200,'secondary','transfer')]),
],{active:'apartments'});
board('apartment-form','Thêm / chỉnh sửa căn hộ',[
 ...header('Thêm căn hộ','Căn hộ / Thêm mới'),formPanel('Thông tin căn hộ','Nhập thông tin căn hộ và tạo tài khoản cư dân cho chủ hộ.',[
 field('Số căn hộ','Ví dụ A-1208',28,122,496),field('Block','Chọn block',550,122,518,{options:['A','B','C']}),field('Tầng','Nhập số tầng',28,222,496),field('Diện tích (m²)','82',550,222,518),
 line(28,322,1040),text('Tài khoản chủ hộ',28,345,16,C.ink,600,900),field('Tên đăng nhập','Tên đăng nhập của chủ hộ',28,389,496),field('Mật khẩu ban đầu','Ít nhất 8 ký tự',550,389,518,{type:'password',helper:'Chủ hộ có thể đổi mật khẩu sau khi đăng nhập.'}),
 ],{cta:'Tạo căn hộ',action:'apartments'})],{active:'apartments'});
board('transfer','Xác nhận đổi chủ',[
 ...header('Đổi chủ căn hộ A-1208','Căn hộ / A-1208 / Đổi chủ sở hữu'),formPanel('Chủ sở hữu mới','Tìm tài khoản cư dân hiện có để nhận quyền sở hữu căn hộ.',[
 field('Tài khoản cư dân','Tìm username cư dân…',28,127,720,{value:'hoang.nam'}),
 notice('Xác nhận thu hồi quyền của chủ cũ','Sau khi lưu, tài khoản minh.anh không còn quyền căn hộ qua tư cách chủ cũ.',28,245,1040,'amber'),
 text('Lịch sử chuyển nhượng sẽ được lưu lại. Hóa đơn và khoản thu vẫn thuộc căn hộ.',28,350,14,C.muted,400,1010),
 {kind:'checkbox',x:28,y:410,w:1020,h:44,label:'Tôi đã kiểm tra tài khoản nhận quyền và thông tin chuyển nhượng.'},
 ],{h:650,cta:'Xác nhận đổi chủ',action:'apartment-detail'})],{active:'apartments'});
board('residents','Quản lý cư dân',[
 ...header('Cư dân','Hồ sơ cư trú và tài khoản liên kết trong chung cư.',['Thêm cư dân','resident-form']),
 filters(280,215,{search:'Tìm họ tên, email, số điện thoại…',chips:['Tất cả căn hộ']}),
 table(280,279,1096,[{label:'HỌ VÀ TÊN',w:290},{label:'CĂN HỘ',w:140},{label:'QUAN HỆ',w:170},{label:'SỐ ĐIỆN THOẠI',w:190},{label:'TÀI KHOẢN',w:306}],
 [[{text:'Nguyễn Minh Anh',sub:'minhanh@example.com'},'A-1208','Chủ hộ','0900 000 101','minh.anh'],[{text:'Trần Ngọc Lan',sub:'ngoclan@example.com'},'A-1208','Vợ / Chồng','0900 000 102','ngoc.lan'],[{text:'Lê Quang Minh',sub:'quangminh@example.com'},'B-0603','Người thuê','0900 000 103','quang.minh'],[{text:'Phạm Thanh Hà',sub:'thanhha@example.com'},'C-0902','Chủ hộ','0900 000 104','thanh.ha'],[{text:'Nguyễn Hoàng Nam',sub:'hoangnam@example.com'},'B-0604','Chủ hộ','0900 000 105','Chưa liên kết']],{total:'862',action:'resident-detail',rowH:72}),
],{active:'residents'});
board('resident-detail','Hồ sơ cư dân',[
 ...header('Nguyễn Minh Anh','Cư dân / Hồ sơ chi tiết'),button('Chỉnh sửa hồ sơ',1188,121,188,'secondary','resident-form'),
 card(280,215,1096,570,[rect(28,28,68,68,C.mint,34),text('MA',46,46,22,C.primary,650,56),text('Nguyễn Minh Anh',118,28,24,C.ink,650,820),text('Căn hộ A-1208 · Chủ hộ',118,67,14,C.muted,400,820),line(28,125,1040),
  ...summaryList([['Ngày sinh','12/08/1991'],['Số điện thoại','0900 000 101'],['Email','minhanh@example.com'],['Quan hệ với chủ hộ','Chủ hộ']],28,159,1000,47),line(28,366,1040),text('Tài khoản liên kết',28,394,17,C.ink,600,900),text('minh.anh',28,433,15,C.primary,600,600),text('Liên kết này xác định quyền truy cập dữ liệu căn hộ.',28,463,13,C.muted,400,850),button('Đổi liên kết',870,424,198,'secondary','link-account')]),
],{active:'residents'});
board('resident-form','Thông tin cư dân',[
 ...header('Thêm cư dân','Cư dân / Hồ sơ cư trú'),formPanel('Thông tin cá nhân','Thông tin cư trú thuộc căn hộ được BQL lựa chọn.',[
 field('Họ và tên','Nhập họ và tên',28,122,496),field('Căn hộ','Chọn căn hộ',550,122,518,{options:['A-1208','A-1209','B-0603']}),field('Ngày sinh','dd/mm/yyyy',28,222,496),field('Quan hệ với chủ hộ','Chọn quan hệ',550,222,518,{options:['Chủ hộ','Vợ / Chồng','Con','Bố / Mẹ','Người thân','Người thuê']}),field('Số điện thoại','Nhập số điện thoại',28,322,496),field('Email','ten@example.com',550,322,518,{type:'email'}),
 notice('Liên kết tài khoản sau khi lưu hồ sơ','Thông tin họ tên hoặc email không tự cấp quyền truy cập căn hộ.',28,442,1040,'blue'),
 ],{cta:'Lưu hồ sơ',action:'residents'})],{active:'residents'});
board('link-account','Liên kết tài khoản cư dân',[
 ...header('Liên kết tài khoản','Cư dân / Nguyễn Minh Anh / Tài khoản'),formPanel('Tài khoản cư dân','Chỉ chọn tài khoản có vai trò cư dân.',[
 field('Tài khoản','Tìm theo username…',28,122,720,{value:'minh.anh'}),notice('Quyền truy cập theo căn hộ','Tài khoản được liên kết có thể xem dữ liệu được phép của căn hộ A-1208.',28,238,1040,'blue'),button('Bỏ liên kết tài khoản',28,355,240,'danger','resident-detail'),
 ],{h:600,cta:'Lưu liên kết',action:'resident-detail'})],{active:'residents'});

function invoicesScreen(id='invoices',role='admin'){
 return board(id,'Hóa đơn & thu phí',[
 ...header('Hóa đơn & thu phí','Theo dõi khoản phải thu, thanh toán nhiều đợt và công nợ.',role==='manager'?null:['Tạo hóa đơn','invoice-form'],role),
 metric(280,213,352,'Tổng phí đã lập','734.500.000 đ','Kỳ hóa đơn tháng 12/2026','receipt'),metric(652,213,352,'Đã ghi nhận thu','646.360.000 đ','88,0% tổng phí đã lập','check'),metric(1024,213,352,'Còn phải thu','88.140.000 đ','34 hóa đơn còn dư nợ','clock','red'),
 filters(280,393,{search:'Tìm mã hóa đơn, căn hộ…',chips:['Tháng 12/2026','Tất cả trạng thái']}),
 table(280,457,1096,[{label:'MÃ HÓA ĐƠN',w:264},{label:'CĂN HỘ',w:117},{label:'TỔNG PHÍ',w:180},{label:'ĐÃ THU',w:170},{label:'CÒN PHẢI TRẢ',w:185},{label:'TRẠNG THÁI',w:180}],invoiceRows,{total:'320',rowH:72,action:role==='accountant'?'accountant-invoice-detail':'invoice-detail'})],{active:'invoices',role,section:ROLE[role]});
}
invoicesScreen();
function invoiceDetail(id='invoice-detail',role='admin',resident=false){
 const n=[...header(resident?'Hóa đơn tháng 12/2026':'HD-A1208-1226',`Hóa đơn / ${resident?'A-1208':'Chi tiết hóa đơn'} · Hạn thanh toán 30/12/2026`),badge('Chờ thanh toán',280,207,'amber',155),text('Đã thanh toán một phần',451,210,13,C.muted,400,500),
  card(280,260,688,430,[text('Chi tiết các khoản phí',24,22,18,C.ink,600,630),text('Căn hộ A-1208 · Tháng 12/2026',24,56,13,C.muted,400,630),line(24,94,640),
   ...summaryList([['Phí quản lý','820.000 đ'],['Tiền nước','180.000 đ'],['Tiền điện','500.000 đ'],['Phí gửi xe','350.000 đ'],['Phí khác','0 đ']],24,117,640,43),line(24,345,640),text('Tổng phí',24,366,16,C.ink,600,350),text('1.850.000 đ',382,361,23,C.ink,650,280,{align:'right'})]),
  card(988,260,388,430,[text('Tổng quan thanh toán',24,22,18,C.ink,600,340),...summaryList([['Đã ghi nhận thu','750.000 đ'],['Còn phải trả','1.100.000 đ']],24,84,340,47),line(24,194,340),text('1.100.000 đ',24,219,31,C.primary,650,340),text('Số dư cần thanh toán',24,265,13,C.muted,400,340),
   button(resident?'Xem hướng dẫn VietQR':'Ghi nhận khoản thu',24,310,340,'primary',resident?'resident-qr':'payment-form',resident?'receipt':'plus'),text(resident?'Khoản thu được kế toán xác nhận sau khi nhận tiền.':'Không thể hủy hóa đơn đã có khoản thu.',24,374,11,C.muted,400,340)]),
  card(280,714,1096,246,[text('Lịch sử ghi nhận thu',24,21,18,C.ink,600,940),...[
   ['24/12/2026 · 14:30','Chuyển khoản · GD-2412-008','400.000 đ'],['25/12/2026 · 08:15','Chuyển khoản · GD-2512-003','350.000 đ']].map((r,i)=>group('Khoản thu',24,75+i*68,1048,60,[rect(0,2,36,36,C.greenBg,18),icon('check',8,10,C.green),text(r[0],52,0,13,C.ink,550,600),text(r[1],52,25,12,C.muted,400,680),text(r[2],800,10,17,C.ink,600,245,{align:'right'}),line(0,58,1048)]))]),
 ];
 return board(id,resident?'Hóa đơn của tôi — chi tiết':'Chi tiết hóa đơn',n,{role:resident?'resident':role,active:'invoices',section:resident?'Cư dân':ROLE[role]});
}
invoiceDetail();
board('invoice-form','Tạo hóa đơn',[
 ...header('Tạo hóa đơn','Hóa đơn / Tạo mới'),formPanel('Thông tin kỳ thu','Một căn hộ chỉ có một hóa đơn trong cùng kỳ tháng/năm.',[
  badge('Một căn hộ',28,117,'green',134),badge('Tạo hàng loạt',176,117,'gray',146),field('Căn hộ','Chọn căn hộ',28,173,496,{options:['A-1208','A-1209','B-0603']}),field('Kỳ thu / Hạn thanh toán','Tháng 12/2026 · 30/12/2026',550,173,518),
  field('Phí quản lý (đ)','0',28,273,326),field('Tiền nước (đ)','0',380,273,326),field('Tiền điện (đ)','0',732,273,336),field('Phí gửi xe (đ)','0',28,373,496),field('Phí khác (đ)','0',550,373,518),
  text('Tổng phí dự kiến',28,491,14,C.muted,500,500),text('1.850.000 đ',730,477,27,C.primary,650,338,{align:'right'}),
 ],{h:708,cta:'Tạo hóa đơn',action:'invoices'})],{active:'invoices'});
board('payment-form','Ghi nhận khoản thu',[
 ...header('Ghi nhận khoản thu','Hóa đơn / HD-A1208-1226 / Khoản thu mới'),formPanel('Xác nhận tiền thực nhận','Chỉ ghi nhận sau khi đối soát giao dịch hoặc thu tiền mặt.',[
  notice('Còn phải trả: 1.100.000 đ','Số tiền ghi nhận phải lớn hơn 0 và không vượt quá số dư hóa đơn.',28,116,1040,'blue'),field('Số tiền (đ)','Nhập số tiền thực nhận',28,220,496,{value:'1.100.000'}),field('Phương thức','Chuyển khoản',550,220,518,{options:['Chuyển khoản','Tiền mặt','Quét QR','Ví điện tử']}),field('Mã giao dịch','Nhập mã giao dịch ngân hàng / ví',28,320,1040,{helper:'Bắt buộc với các phương thức ngoài tiền mặt. Không dùng lại mã giao dịch đã có.'}),field('Ghi chú','Nội dung đối soát hoặc đợt thanh toán…',28,426,1040),
 ],{h:708,cta:'Xác nhận khoản thu',action:'invoice-detail'})],{active:'invoices'});

board('financial','Báo cáo tài chính',[
 ...header('Báo cáo tài chính','Bức tranh tài chính theo kỳ hóa đơn và chi phí bảo trì đã hoàn thành.'),
 group('Kỳ báo cáo',280,207,1096,44,[badge('Báo cáo tháng',0,7,'green',151),badge('Báo cáo năm',162,7,'gray',141),badge('Công nợ',314,7,'gray',109),button('Tháng 12 / 2026',726,0,179,'secondary','filter','calendar'),button('Tất cả block',917,0,179,'secondary','filter','down')]),
 metric(280,278,259,'Tổng phí theo hóa đơn','734,5 triệu','320 hóa đơn trong kỳ','receipt'),metric(559,278,259,'Chi phí bảo trì','48,6 triệu','Công việc đã hoàn thành','tool'),metric(838,278,259,'Lợi nhuận theo kỳ','685,9 triệu','Tổng phí trừ chi phí bảo trì','chart'),metric(1117,278,259,'Công nợ hiện tại','88,14 triệu','Tỷ lệ thu: 88,0%','clock','red'),
 card(280,458,715,359,[text('Tổng phí và chi phí bảo trì',24,22,18,C.ink,600,610),text('Năm 2026 · Đơn vị: triệu đồng',24,54,13,C.muted,400,610),
  ...[0,1,2,3].flatMap(i=>[line(51,108+i*54,635),text(String(750-i*250),10,97+i*54,11,C.soft,400,40)]),
  ...[510,548,582,560,590,612,600,648,672,690,710,734.5].flatMap((v,i)=>[rect(58+i*52,270-v/4.5,19,v/4.5,i===11?C.primary:'#8FBFAE',4),rect(81+i*52,270-(26+i*2)/4.5,9,(26+i*2)/4.5,C.amber,2),text(String(i+1).padStart(2,'0'),57+i*52,289,11,C.muted,400,39)]),
  rect(27,331,9,9,C.primary,2),text('Tổng phí',44,326,11,C.muted,400,130),rect(159,331,9,9,C.amber,2),text('Chi phí bảo trì',176,326,11,C.muted,400,210)
 ]),
 card(1015,458,361,359,[text('Tình hình thu phí',23,22,18,C.ink,600,320),{kind:'ring',x:93,y:79,w:176,h:176,value:.88,color:C.primary,track:C.grayBg,thickness:18},text('88,0%',127,134,29,C.ink,650,150),text('đã ghi nhận thu',117,177,11,C.muted,400,155),line(23,278,315),text('Đã thu',24,299,12,C.muted,400,160),text('646,36 triệu',183,296,16,C.primary,600,153,{align:'right'})]),
 notice('Báo cáo theo kỳ hóa đơn','Tổng phí không đồng nghĩa tiền đã thu. Lợi nhuận lọc theo block để trống khi chưa có cơ sở phân bổ chi phí.',280,843,1096,'blue'),
],{role:'accountant',active:'financial',section:'Kế toán'});

const deviceRows=[
 [{text:'Thang máy A-01',sub:'TB-TM-A01'},'Thang máy','Block A · Sảnh chính',{badge:'Hoạt động'},'Còn 18 ngày'],
 [{text:'Bơm nước tầng mái B',sub:'TB-BN-B02'},'Máy bơm','Block B · Tầng mái',{badge:'Đang bảo trì',tone:'blue'},'Còn 09 ngày'],
 [{text:'Camera sảnh C',sub:'TB-CAM-C03'},'Camera','Block C · Tầng 1',{badge:'Hỏng',tone:'red'},'Còn 120 ngày'],
 [{text:'Tủ điện trung tâm A',sub:'TB-TD-A01'},'Tủ điện','Block A · Tầng hầm',{badge:'Hoạt động'},'Còn 240 ngày'],
 [{text:'Hệ thống báo cháy B',sub:'TB-BC-B01'},'Báo cháy','Block B · Tầng 6',{badge:'Hoạt động'},'Chưa cập nhật'],
];
function devicesScreen(id='devices',role='admin'){
 return board(id,'Thiết bị',[
 ...header('Thiết bị','Theo dõi tình trạng, bảo hành và chu kỳ bảo trì thiết bị.',role==='technician'?null:['Thêm thiết bị','device-form']),
 metric(280,213,352,'Tổng thiết bị','128','Trong toàn bộ chung cư','cpu'),metric(652,213,352,'Sắp hết bảo hành','02','Trong vòng 30 ngày','clock','red'),metric(1024,213,352,'Đến kỳ bảo trì','05','03 sắp đến hạn · 02 quá hạn','tool','red'),
 filters(280,393,{search:'Tìm mã, tên thiết bị…',chips:['Tất cả loại','Tất cả trạng thái']}),
 table(280,457,1096,[{label:'THIẾT BỊ',w:300},{label:'LOẠI',w:160},{label:'VỊ TRÍ',w:245},{label:'TRẠNG THÁI',w:210},{label:'BẢO HÀNH',w:181}],deviceRows,{total:'128',action:'device-detail',rowH:72})
 ],{active:'devices',role,section:ROLE[role]});
}
devicesScreen();
board('device-detail','Thang máy A-01',[
 ...header('Thang máy A-01','Thiết bị / TB-TM-A01'),button('Lập lịch bảo trì',1188,121,188,'primary','maintenance-form','plus'),
 notice('Bảo hành kết thúc sau 18 ngày','Kiểm tra hợp đồng và lập kế hoạch gia hạn trước ngày 12/01/2027.',280,213,1096,'amber'),
 card(280,311,636,371,[text('Thông tin thiết bị',24,24,18,C.ink,600,580),badge('Hoạt động',470,23),line(24,76,588),...summaryList([['Mã thiết bị','TB-TM-A01'],['Loại thiết bị','Thang máy'],['Vị trí','Block A · Sảnh chính'],['Ngày lắp đặt','12/01/2024'],['Kết thúc bảo hành','12/01/2027']],24,102,588,45)]),
 card(936,311,440,371,[text('Kế hoạch bảo trì',24,24,18,C.ink,600,380),...summaryList([['Chu kỳ bảo trì','30 ngày'],['Bảo trì gần nhất','25/11/2026'],['Lần tiếp theo','25/12/2026']],24,91,392,48),notice('Đến kỳ bảo trì hôm nay','Đã có lịch BT-2026-0128.',24,253,392,'blue','maintenance-detail')]),
 table(280,706,1096,[{label:'CÔNG VIỆC',w:430},{label:'NGÀY',w:210},{label:'KỸ THUẬT VIÊN',w:240},{label:'TRẠNG THÁI',w:216}],[[{text:'Kiểm tra thang máy định kỳ',sub:'BT-2026-0128'},'25/12/2026','kythuat.huy',{badge:'Đang thực hiện',tone:'blue'}],[{text:'Bảo trì định kỳ tháng 11',sub:'BT-2026-0102'},'25/11/2026','kythuat.long',{badge:'Hoàn thành'}]],{total:'12',action:'maintenance-detail',rowH:64})
],{active:'devices'});
board('device-form','Thêm thiết bị',[
 ...header('Thêm thiết bị','Thiết bị / Thông tin mới'),formPanel('Thông tin thiết bị','Thông tin bảo hành và chu kỳ bảo trì dùng để tạo cảnh báo.',[
 field('Mã thiết bị','TB-TM-A01',28,120,496),field('Tên thiết bị','Nhập tên thiết bị',550,120,518),field('Loại thiết bị','Ví dụ Thang máy',28,220,496),field('Vị trí','Block, tầng, khu vực…',550,220,518),field('Ngày lắp đặt','dd/mm/yyyy',28,320,496),field('Hết hạn bảo hành','dd/mm/yyyy',550,320,518),field('Chu kỳ bảo trì (ngày)','30',28,420,496),field('Bảo trì gần nhất','dd/mm/yyyy',550,420,518),
 ],{h:708,cta:'Lưu thiết bị',action:'devices'})],{active:'devices'});
const maintenanceRows=[
 [{text:'Kiểm tra thang máy định kỳ',sub:'Thang máy A-01 · TB-TM-A01'},'25/12/2026','kythuat.huy','Định kỳ',{badge:'Đang thực hiện',tone:'blue'}],
 [{text:'Kiểm tra hệ thống báo cháy',sub:'Hệ thống báo cháy B · TB-BC-B01'},'25/12/2026','kythuat.long','Định kỳ',{badge:'Đã lên lịch',tone:'amber'}],
 [{text:'Khắc phục camera mất kết nối',sub:'Camera sảnh C · TB-CAM-C03'},'26/12/2026','Chưa phân công','Sửa chữa',{badge:'Đã lên lịch',tone:'amber'}],
 [{text:'Thay van bơm nước',sub:'Bơm nước B · TB-BN-B02'},'24/12/2026','kythuat.huy','Sửa chữa',{badge:'Hoàn thành'}],
];
board('maintenance','Bảo trì thiết bị',[
 ...header('Bảo trì','Lập lịch, phân công và theo dõi công việc bảo trì.',['Lập lịch bảo trì','maintenance-form']),
 filters(280,216,{search:'Tìm công việc, thiết bị…',chips:['Tháng 12/2026','Tất cả trạng thái']}),
 table(280,281,1096,[{label:'CÔNG VIỆC / THIẾT BỊ',w:406},{label:'NGÀY DỰ KIẾN',w:170},{label:'PHỤ TRÁCH',w:190},{label:'LOẠI',w:130},{label:'TRẠNG THÁI',w:200}],maintenanceRows,{total:'24',action:'maintenance-detail',rowH:80}),
 notice('Công việc chưa phân công','Phân công kỹ thuật viên trước khi bắt đầu thực hiện.',280,753,1096,'amber')
],{active:'maintenance'});
function maintenanceDetail(id='maintenance-detail',role='admin'){
 const tech=role==='technician';return board(id,'Chi tiết bảo trì',[
 ...header('Kiểm tra thang máy định kỳ','Bảo trì / BT-2026-0128'),badge('Đang thực hiện',280,211,'blue',159),
 card(280,265,688,445,[text('Thông tin công việc',24,23,18,C.ink,600,630),...summaryList([['Thiết bị','Thang máy A-01'],['Vị trí','Block A · Sảnh chính'],['Ngày dự kiến','25/12/2026'],['Loại bảo trì','Định kỳ'],['Kỹ thuật viên','kythuat.huy']],24,86,640,47),line(24,331,640),text('Nội dung',24,354,13,C.muted,500,620),text('Kiểm tra vận hành, hệ thống phanh và cửa cabin.',24,384,14,C.ink,400,620)]),
 card(988,265,388,445,[text('Tiến độ',24,23,18,C.ink,600,330),...['Đã lên lịch','Đang thực hiện','Hoàn thành'].flatMap((s,i)=>[rect(26,89+i*68,24,24,i<2?C.primary:C.grayBg,12),...(i<2?[icon('check',30,93,C.white,16)]:[]),text(s,68,87+i*68,14,i===1?C.primary:C.muted,i===1?600:400,270),...(i<2?[rect(37,116+i*68,2,35,C.line,0)]:[])]),button('Hoàn thành công việc',24,312,340,'primary',tech?'technician-complete':'maintenance-complete','check'),text('Nhập ngày hoàn thành và chi phí thực tế.',24,373,12,C.muted,400,340)]),
 card(280,734,1096,194,[text('Ghi chú công việc',24,22,18,C.ink,600,980),text('Kiểm tra kỹ độ cân bằng và hệ thống an toàn trước khi đưa thang máy vào sử dụng.',24,66,14,C.muted,400,1020),...(tech?[]:[button('Đổi người phụ trách',24,116,232,'secondary','maintenance-assignment')])])
 ],{active:'maintenance',role,section:ROLE[role]});
}
maintenanceDetail();
board('maintenance-form','Lập lịch bảo trì',[
 ...header('Lập lịch bảo trì','Bảo trì / Lịch mới'),formPanel('Nội dung công việc','Có thể phân công kỹ thuật viên ngay hoặc bổ sung sau.',[
 field('Thiết bị','Chọn thiết bị',28,122,1040,{options:['Thang máy A-01','Bơm nước B','Camera sảnh C']}),field('Ngày dự kiến','25/12/2026',28,222,496),field('Kỹ thuật viên','Chưa phân công',550,222,518,{options:['Chưa phân công','kythuat.huy','kythuat.long']}),field('Loại bảo trì','Định kỳ',28,322,496),field('Nội dung','Kiểm tra thang máy định kỳ',550,322,518),field('Ghi chú','Nhập lưu ý cho kỹ thuật viên…',28,422,1040),
 ],{h:708,cta:'Tạo lịch bảo trì',action:'maintenance'})],{active:'maintenance'});
board('maintenance-assignment','Phân công bảo trì',[
 ...header('Phân công kỹ thuật viên','Bảo trì / BT-2026-0128 / Phân công'),formPanel('Người phụ trách','Chọn tài khoản kỹ thuật viên đang có trong hệ thống.',[
 field('Kỹ thuật viên','Chọn người phụ trách',28,124,720,{options:['kythuat.huy','kythuat.long']}),notice('Thay đổi quyền công việc','Kỹ thuật viên cũ sẽ không còn thao tác công việc này sau khi đổi phân công.',28,242,1040,'amber'),
 ],{h:570,cta:'Lưu phân công',action:'maintenance-detail'})],{active:'maintenance'});
function completionScreen(id='maintenance-complete',role='admin'){
 board(id,'Hoàn thành bảo trì',[
 ...header('Hoàn thành công việc','Bảo trì / Kiểm tra thang máy định kỳ'),formPanel('Kết quả thực hiện','Xác nhận nội dung đã hoàn thành và chi phí bảo trì.',[
 field('Ngày hoàn thành','25/12/2026',28,122,496),field('Chi phí thực tế (đ)','1.500.000',550,122,518),field('Ghi chú kết quả','Đã kiểm tra hệ thống an toàn và thay linh kiện…',28,222,1040),
 notice('Cập nhật thông tin bảo trì','Ngày bảo trì gần nhất của thiết bị được cập nhật khi hoàn thành.',28,355,1040,'blue'),
 ],{h:636,cta:'Xác nhận hoàn thành',action:role==='technician'?'technician-home':'maintenance'})],{active:'maintenance',role,section:ROLE[role]});
}
completionScreen();
function feedbackScreen(id='feedback',role='admin'){
 const resident=role==='resident',staff=role==='technician'||role==='accountant';
 return board(id,resident?'Phản ánh của tôi':'Phản ánh cư dân',[
 ...header(resident?'Phản ánh của tôi':staff?'Phản ánh được giao':'Phản ánh cư dân',resident?'Theo dõi các phản ánh bạn đã gửi và phản hồi từ ban quản lý.':staff?'Chỉ hiển thị phản ánh được phân công cho bạn.':'Tiếp nhận ý kiến và phối hợp xử lý cùng cư dân.',resident?['Gửi phản ánh','resident-feedback-create']:null),
 group('Trạng thái',280,212,1096,44,[badge('Tất cả',0,8,'green',93),badge('Chờ xử lý · 08',108,8,'gray',152),badge('Đang xử lý · 12',274,8,'gray',161),badge('Đã xử lý',449,8,'gray',124)]),
 filters(280,278,{search:'Tìm theo căn hộ, nội dung…',chips:['Tất cả danh mục','Tháng 12/2026']}),
 table(280,344,1096,[{label:'NỘI DUNG PHẢN ÁNH',w:435},{label:'CĂN HỘ',w:123},{label:'NGƯỜI GỬI',w:175},{label:'NGƯỜI XỬ LÝ',w:182},{label:'TRẠNG THÁI',w:181}],resident?[feedbackRows[0]]:staff?[feedbackRows[0],feedbackRows[3]]:feedbackRows,{total:resident?'1':staff?'2':'56',action:resident?'resident-feedback-detail':staff?`${role}-feedback-detail`:'feedback-detail',rowH:84})
 ],{active:'feedback',role,section:ROLE[role]});
}
feedbackScreen();
function feedbackDetail(id='feedback-detail',role='admin'){
 const resident=role==='resident',staff=role==='technician'||role==='accountant';
 board(id,'Chi tiết phản ánh',[
 ...header('Rò rỉ nước hành lang tầng 12','Phản ánh / PA-2026-0125 · 25/12/2026, 08:35'),badge('Đang xử lý',280,210,'blue',139),badge('Bảo trì',432,210,'gray',96),
 card(280,265,688,257,[text('Nội dung phản ánh',24,23,18,C.ink,600,620),text('Khu vực trước căn hộ A-1208 có nước rò rỉ từ đường ống.',24,80,15,C.ink,400,630),text('Nhờ BQL kiểm tra để tránh trơn trượt khi đi lại. Cảm ơn BQL.',24,115,15,C.ink,400,630),line(24,177,640),text('Người gửi: minh.anh · Căn hộ A-1208',24,199,13,C.muted,500,630)]),
 card(988,265,388,257,[text('Xử lý phản ánh',24,23,18,C.ink,600,340),text('Nhân sự được giao',24,81,12,C.muted,400,330),text('kythuat.huy',24,108,17,C.ink,600,330),button(resident?'Xem căn hộ':staff?'Cập nhật trạng thái':'Đổi người xử lý',24,175,340,'secondary',resident?'resident-home':staff?'feedback-resolve':'feedback-assignment')]),
 card(280,546,1096,318,[text('Phản hồi hiện tại',24,24,18,C.ink,600,1010),rect(24,74,1048,115,C.bg,12),text('BQL đã tiếp nhận. Kỹ thuật viên đang kiểm tra đường ống',46,95,15,C.ink,400,990),text('và xử lý trong hôm nay. Cảm ơn anh/chị đã thông báo.',46,129,15,C.ink,400,990),text('Cập nhật gần nhất: 25/12/2026, 09:10',24,211,12,C.muted,400,900),
 ...(resident?[notice('Theo dõi kết quả xử lý','Bạn có thể xác nhận đóng khi phản ánh chuyển sang Đã xử lý.',24,244,1048,'blue')]:[button('Cập nhật phản hồi',24,254,228,'primary','feedback-response'),button('Cập nhật trạng thái',268,254,229,'secondary','feedback-resolve')])]),
 ],{active:'feedback',role,section:ROLE[role]});
}
feedbackDetail();
board('feedback-assignment','Phân công xử lý phản ánh',[
 ...header('Phân công phản ánh','Phản ánh / Rò rỉ nước hành lang tầng 12'),formPanel('Nhân sự xử lý','Phân công không tự chuyển trạng thái phản ánh.',[
 field('Người xử lý','Tìm nhân sự…',28,122,720,{options:['kythuat.huy','kythuat.long','quanly.nam','ketoan.lan']}),notice('Người phụ trách có quyền xem phản ánh','Chỉ người được giao và BQL được thao tác xử lý phản ánh này.',28,245,1040,'blue')
 ],{h:560,cta:'Lưu phân công',action:'feedback-detail'})],{active:'feedback'});
board('feedback-response','Cập nhật phản hồi',[
 ...header('Phản hồi cư dân','Phản ánh / Rò rỉ nước hành lang tầng 12'),formPanel('Phản hồi hiện tại','Nội dung lưu mới sẽ thay thế phản hồi hiện tại.',[
 {kind:'textarea',x:28,y:124,w:1040,h:220,label:'Nội dung phản hồi',value:'BQL đã xử lý đường ống. Khu vực hành lang đã được kiểm tra an toàn. Cảm ơn anh/chị đã phản ánh.'},text('Tối đa 5.000 ký tự.',28,374,12,C.muted,400,1000),
 ],{h:620,cta:'Lưu phản hồi',action:'feedback-detail'})],{active:'feedback'});
board('feedback-resolve','Cập nhật trạng thái phản ánh',[
 ...header('Cập nhật tiến độ','Phản ánh / Rò rỉ nước hành lang tầng 12'),formPanel('Tiến độ xử lý','Chuyển trạng thái theo tiến độ thực tế, không bỏ qua bước xử lý.',[
 progress('Chờ xử lý  →  Đang xử lý  →  Đã xử lý  →  Đã đóng',50,28,126,1040),field('Trạng thái tiếp theo','Đã xử lý',28,228,720,{options:['Đã xử lý']}),notice('Cư dân sẽ xem được trạng thái mới','Sau khi đã xử lý, cư dân có thể xác nhận đóng phản ánh của mình.',28,355,1040,'blue')
 ],{h:620,cta:'Lưu trạng thái',action:'feedback-detail'})],{active:'feedback'});

function notificationScreen(id='notifications',role='admin'){
 const resident=role==='resident';const n=[...header('Thông báo',resident?'Các thông báo đã được gửi tới tài khoản của bạn.':'Gửi thông tin đến đúng khu vực và nhóm cư dân.',resident?null:['Gửi thông báo','notification-compose']),filters(280,215,{search:'Tìm trong các thông báo…',chips:['Tất cả mức ưu tiên']})];
 const items=[['amber','Bảo trì thang máy Block A','Thang máy số 1 tạm ngừng từ 09:00–11:00 ngày 26/12.','Block A','Ưu tiên cao','25 Th12, 09:30'],['blue','Họp cư dân tháng 12','Kính mời cư dân tham dự buổi họp tại hội trường tầng 1.','Toàn tòa nhà','Thông thường','24 Th12, 16:00'],['green','Vệ sinh bể nước định kỳ','Cư dân vui lòng chủ động dự trữ nước theo lịch được thông báo.','Block A · Tầng 12','Thông thường','23 Th12, 10:00']];
 items.forEach((r,i)=>n.push(card(280,288+i*190,1096,168,[rect(24,24,44,44,C[r[0]+'Bg'],13),icon('bell',36,36,C[r[0]],20),text(r[1],87,25,18,C.ink,600,760),text(r[2],87,64,14,C.muted,400,920),badge(r[3],87,109,'gray',180),text(r[5],876,113,12,C.muted,400,190,{align:'right'}),...(i===0?[badge('Ưu tiên cao',889,27,'amber',175)]:[])],{action:resident?'resident-notification-detail':'notification-detail'})));
 return board(id,'Thông báo',n,{active:'notifications',role,section:ROLE[role]});
}
notificationScreen();
function notificationDetail(id='notification-detail',role='admin'){
 board(id,'Chi tiết thông báo',[
 ...header('Thông báo cư dân','Thông báo / Chi tiết'),card(280,217,1096,613,[badge('Ưu tiên cao',28,29,'amber',142),badge('Block A',184,29,'gray',100),text('Bảo trì thang máy Block A',28,88,29,C.ink,650,1010),text('Ban quản lý · 25/12/2026, 09:30',28,140,13,C.muted,400,1020),line(28,185,1040),
 text('Kính gửi Quý cư dân,',28,218,16,C.ink,550,1020),text('Để đảm bảo an toàn trong quá trình vận hành, thang máy số 1',28,267,16,C.ink,400,1000),text('tại Block A sẽ được bảo trì vào ngày 26/12/2026, từ 09:00 đến 11:00.',28,302,16,C.ink,400,1000),text('Trong thời gian này, Quý cư dân vui lòng sử dụng thang máy số 2.',28,360,16,C.ink,400,1000),text('Ban quản lý xin lỗi vì sự bất tiện và cảm ơn sự phối hợp của Quý cư dân.',28,419,16,C.ink,400,1000),text('Trân trọng,',28,487,16,C.ink,500,1000),text('Ban quản lý Hưng Thịnh Residence',28,521,16,C.primary,600,1000)])
 ],{active:'notifications',role,section:ROLE[role]});
}
notificationDetail();
board('notification-compose','Soạn thông báo',[
 ...header('Gửi thông báo','Thông báo / Soạn mới'),formPanel('Nội dung thông báo','Thông báo được gửi ngay tới các cư dân thuộc phạm vi đã chọn.',[
 field('Tiêu đề','Nhập tiêu đề thông báo',28,120,1040),field('Phạm vi gửi','Block',28,220,330,{options:['Toàn tòa nhà','Block','Tầng','Căn hộ']}),field('Block','A',383,220,330,{options:['A','B','C']}),field('Mức độ ưu tiên','Cao',738,220,330,{options:['Thấp','Thông thường','Cao','Khẩn cấp']}),
 {kind:'textarea',x:28,y:325,w:1040,h:190,label:'Nội dung',value:'Nhập nội dung muốn gửi đến cư dân…'},text('Kiểm tra phạm vi và nội dung trước khi gửi. Thông báo sẽ được gửi ngay.',28,534,12,C.muted,400,1030),
 ],{h:738,cta:'Gửi thông báo',action:'notifications'})],{active:'notifications'});
function calendarScreen(id='events',role='admin'){
 const edit=['admin','manager'].includes(role), n=[...header('Lịch sự kiện',edit?'Lịch công khai cho cư dân và các lịch nội bộ của BQL.':'Lịch sự kiện công khai dành cho cư dân và nhân sự.',edit?['Tạo sự kiện','event-form']:null),
 card(280,216,772,706,[text('Tháng 12, 2026',24,24,22,C.ink,650,510),button('Hôm nay',628,19,119,'secondary','calendar-today'),...['T2','T3','T4','T5','T6','T7','CN'].map((d,i)=>text(d,28+i*107,91,12,C.muted,600,80,{align:'center'})),
 ...Array.from({length:35},(_,i)=>{const col=i%7,row=Math.floor(i/7),day=i===0?30:i<=31?i:i-31;return group('Ngày '+day,14+col*107,126+row*108,107,108,[rect(0,0,107,108,day===25?C.mint:C.white,0,C.line),text(day,13,10,12,day===25?C.primary:C.muted,day===25?700:400,60),...([25,26,28].includes(day)&&i<=31?[rect(6,43,95,39,day===28?C.blueBg:C.greenBg,6),text(day===25?'Bảo trì':' '+(day===26?'Vệ sinh':'Họp cư dân'),10,52,10,day===28?C.blue:C.green,550,88)]:[])],{action:role==='resident'?'resident-event-detail':'event-detail'});})]),
 card(1072,216,304,706,[text('Sắp diễn ra',21,24,18,C.ink,600,260),...[
 ['26','TH12','Vệ sinh bể nước','08:00–10:00','Block A'],['28','TH12','Họp cư dân tháng 12','18:30–20:00','Hội trường tầng 1'],['30','TH12','Sinh hoạt cộng đồng','17:00–18:30','Khu sinh hoạt chung']].map((r,i)=>group(r[2],20,83+i*174,264,157,[rect(0,0,48,59,C.mint,10),text(r[0],8,3,22,C.primary,650,40),text(r[1],8,35,10,C.primary,500,40),text(r[2],60,2,13,C.ink,600,196),icon('clock',0,85,C.muted,16),text(r[3],24,82,12,C.muted,400,230),icon('pin',0,113,C.muted,16),text(r[4],24,110,12,C.muted,400,230),line(0,154,264)],{action:role==='resident'?'resident-event-detail':'event-detail'}))])];
 return board(id,'Lịch sự kiện',n,{role,active:'events',section:ROLE[role]});
}
calendarScreen();
function eventDetail(id='event-detail',role='admin'){
 board(id,'Chi tiết sự kiện',[
 ...header('Họp cư dân tháng 12','Lịch sự kiện / Họp cư dân'),card(280,218,1096,557,[badge('Công khai',28,28,'green',125),text('Họp cư dân tháng 12',28,86,30,C.ink,650,1010),...summaryList([['Thời gian','28/12/2026 · 18:30–20:00'],['Địa điểm','Hội trường tầng 1'],['Loại sự kiện','Họp cư dân']],28,151,1035,49),line(28,322,1040),text('Nội dung',28,350,18,C.ink,600,1020),text('Trao đổi về công tác vận hành, kế hoạch năm mới và tiếp nhận',28,397,16,C.muted,400,1010),text('ý kiến đóng góp từ Quý cư dân. Kính mời các hộ tham dự đầy đủ.',28,433,16,C.muted,400,1010),...(['admin','manager'].includes(role)?[button('Chỉnh sửa sự kiện',28,490,221,'secondary','event-form')]:[])])
 ],{role,active:'events',section:ROLE[role]});
}
eventDetail();
board('event-form','Tạo sự kiện',[
 ...header('Tạo sự kiện','Lịch sự kiện / Sự kiện mới'),formPanel('Thông tin sự kiện','Chọn rõ phạm vi công khai hoặc chỉ nội bộ BQL.',[
 field('Tên sự kiện','Họp cư dân tháng 12',28,120,1040),field('Bắt đầu','28/12/2026, 18:30',28,220,496),field('Kết thúc','28/12/2026, 20:00',550,220,518),field('Địa điểm','Hội trường tầng 1',28,320,496),field('Loại sự kiện','Họp cư dân',550,320,518),{kind:'checkbox',x:28,y:425,w:1020,h:44,label:'Công khai cho các tài khoản đã đăng nhập'},text('Bỏ chọn để chỉ ADMIN và Quản lý xem được lịch nội bộ.',28,483,13,C.muted,400,1010)
 ],{h:708,cta:'Tạo sự kiện',action:'events'})],{active:'events'});
board('votes','Biểu quyết cư dân',[
 ...header('Biểu quyết','Tạo các cuộc lấy ý kiến minh bạch và theo dõi kết quả tổng hợp.',['Tạo biểu quyết','vote-editor']),filters(280,215,{search:'Tìm theo tiêu đề…',chips:['Tất cả trạng thái','Tất cả loại']}),
 ...[
 ['Đang mở','green','Ưu tiên cải tạo khu sinh hoạt cộng đồng','Một lựa chọn','25–31/12/2026','vote-results'],['Bản nháp','gray','Thời gian vận hành phòng sinh hoạt chung','Nhiều lựa chọn','02–07/01/2027','vote-editor'],['Hoàn thành','blue','Phương án trang trí sảnh năm mới','Có / Không','15–20/12/2026','vote-results']].map((r,i)=>card(280,284+i*202,1096,180,[badge(r[0],24,21,r[1],130),badge(r[3],167,21,'gray',171),text(r[2],24,68,19,C.ink,600,985),icon('calendar',24,118,C.muted,18),text(r[4],53,116,13,C.muted,400,700),button(r[0]==='Bản nháp'?'Tiếp tục chỉnh sửa':'Xem kết quả',865,111,207,r[0]==='Đang mở'?'primary':'secondary',r[5],r[0]==='Bản nháp'?null:'chart')]))
],{active:'votes'});
board('vote-editor','Tạo cuộc biểu quyết',[
 ...header('Tạo cuộc biểu quyết','Biểu quyết / Bản nháp mới'),formPanel('Nội dung và phương án','Cuộc biểu quyết được lưu dạng nháp trước khi mở cho cư dân.',[
 field('Tiêu đề','Ưu tiên cải tạo khu sinh hoạt cộng đồng',28,120,1040),field('Bắt đầu','25/12/2026, 08:00',28,220,496),field('Kết thúc','31/12/2026, 20:00',550,220,518),field('Loại biểu quyết','Một lựa chọn',28,320,1040,{options:['Có / Không','Một lựa chọn','Nhiều lựa chọn']}),
 text('Các phương án',28,416,14,C.ink,600,1010),...[['Cải tạo sân chơi trẻ em',0],['Bổ sung khu tập thể dục',1],['Nâng cấp không gian sinh hoạt',2]].map(([v,i])=>group('Phương án '+(i+1),28,455+i*56,1040,46,[rect(0,0,1040,44,C.white,8,C.line),text(String(i+1).padStart(2,'0'),13,12,12,C.soft,500,40),text(v,62,11,14,C.ink,400,930)])),
 ],{h:768,cta:'Lưu bản nháp',action:'vote-draft'})],{active:'votes'});
board('vote-draft','Công bố biểu quyết',[
 ...header('Ưu tiên cải tạo khu sinh hoạt cộng đồng','Biểu quyết / Bản nháp'),badge('Bản nháp',280,209,'gray',120),
 card(280,263,1096,572,[text('Kiểm tra trước khi mở biểu quyết',28,26,23,C.ink,600,1010),...summaryList([['Loại biểu quyết','Một lựa chọn'],['Bắt đầu','25/12/2026 · 08:00'],['Kết thúc','31/12/2026 · 20:00'],['Số phương án','03']],28,92,1035,51),notice('Không sửa nội dung sau khi mở','Mỗi tài khoản và mỗi căn hộ chỉ có một lượt bỏ phiếu trong cuộc này.',28,330,1040,'amber'),button('Quay lại chỉnh sửa',28,451,233,'secondary','vote-editor'),button('Mở biểu quyết',826,451,242,'primary','vote-results','check')])
],{active:'votes'});
board('vote-results','Kết quả biểu quyết',[
 ...header('Kết quả biểu quyết','Biểu quyết / Ưu tiên cải tạo khu sinh hoạt cộng đồng'),badge('Đang mở',280,209,'green',118),text('Kết thúc 31/12/2026 · 20:00',415,211,13,C.muted,400,650),
 card(280,264,1096,509,[text('Ưu tiên cải tạo khu sinh hoạt cộng đồng',28,24,24,C.ink,600,1010),text('Một lựa chọn · Mỗi căn hộ/người chỉ bầu một lần',28,68,14,C.muted,400,1010),
 ...[['Cải tạo sân chơi trẻ em',54.46,'116 phiếu'],['Bổ sung khu tập thể dục',28.17,'60 phiếu'],['Nâng cấp không gian sinh hoạt',17.37,'37 phiếu']].map((r,i)=>progress(r[0],r[1],28,133+i*92,1040,'primary',`${r[1].toFixed(2).replace('.',',')}% · ${r[2]}`)),
 line(28,423,1040),text('213 phiếu bầu',28,447,15,C.ink,600,360),text('213 lượt chọn · Không hiển thị danh tính người bầu',500,447,13,C.muted,400,568,{align:'right'})]),
 notice('Kết quả khi cuộc biểu quyết đang mở chỉ dành cho BQL','Cư dân được xem kết quả sau khi cuộc biểu quyết hoàn thành.',280,799,1096,'blue'),
 button('Đóng biểu quyết',1140,909,236,'secondary','vote-close')
],{active:'votes'});
board('vote-close','Đóng biểu quyết',[
 ...header('Đóng cuộc biểu quyết','Biểu quyết / Xác nhận kết thúc'),formPanel('Kết thúc nhận phiếu','Cư dân sẽ xem được kết quả sau khi hoàn thành cuộc biểu quyết.',[
 notice('Không thể mở lại sau khi kết thúc','Hệ thống sẽ giữ nguyên các phiếu đã ghi nhận và ngừng nhận phiếu mới.',28,126,1040,'amber'),
 text('Ưu tiên cải tạo khu sinh hoạt cộng đồng',28,252,20,C.ink,600,1010),text('213 phiếu đã được ghi nhận.',28,300,15,C.muted,400,1010)
 ],{h:564,cta:'Xác nhận kết thúc',action:'vote-results'})],{active:'votes'});
board('accounts','Tài khoản hệ thống',[
 ...header('Tài khoản','Quản lý tài khoản đăng nhập và vai trò được cấp.',['Thêm tài khoản','account-form']),filters(280,215,{search:'Tìm tên đăng nhập…',chips:['Tất cả vai trò']}),
 table(280,279,1096,[{label:'TÊN ĐĂNG NHẬP',w:315},{label:'VAI TRÒ',w:260},{label:'NGÀY TẠO',w:260},{label:'THAO TÁC',w:261}],
 [['admin',{badge:'Quản trị viên',tone:'purple'},'01/12/2026','Cấp mã khôi phục'],['quanly.nam',{badge:'Quản lý',tone:'blue'},'01/12/2026','Cấp mã khôi phục'],['ketoan.lan',{badge:'Kế toán',tone:'blue'},'01/12/2026','Cấp mã khôi phục'],['kythuat.huy',{badge:'Kỹ thuật viên',tone:'green'},'02/12/2026','Cấp mã khôi phục'],['minh.anh',{badge:'Cư dân',tone:'gray'},'05/12/2026','Cấp mã khôi phục']],{total:'304',action:'reset-token',rowH:72})
],{active:'accounts'});
board('account-form','Thêm tài khoản',[
 ...header('Thêm tài khoản','Tài khoản / Tạo mới'),formPanel('Thông tin tài khoản','Chỉ ADMIN được tạo và thay đổi vai trò nhân sự qua màn hình này.',[
 field('Tên đăng nhập','Nhập username',28,122,720),field('Mật khẩu ban đầu','Ít nhất 8 ký tự',28,222,720,{type:'password'}),field('Vai trò','Chọn vai trò',28,322,720,{options:['Quản trị viên','Quản lý','Kế toán','Kỹ thuật viên','Cư dân']}),
 ],{h:638,cta:'Tạo tài khoản',action:'accounts'})],{active:'accounts'});
board('reset-token','Cấp mã khôi phục',[
 ...header('Cấp mã khôi phục mật khẩu','Tài khoản / minh.anh / Khôi phục'),formPanel('Mã khôi phục một lần','Xác minh chủ tài khoản trước khi cấp và chuyển mã qua kênh riêng.',[
 notice('Mã chỉ hiển thị một lần và có hiệu lực 15 phút','Cấp mã mới sẽ làm mã cũ hết hiệu lực. Không gửi mã trong thông báo công khai.',28,122,1040,'amber'),
 field('Tài khoản nhận mã','minh.anh',28,236,720,{value:'minh.anh'}),button('Tạo mã khôi phục',28,350,260,'primary','reset-token-result','lock'),
 ],{h:600,cta:'Quay lại danh sách',action:'accounts'})],{active:'accounts'});
board('reset-token-result','Mã khôi phục đã tạo',[
 ...header('Mã khôi phục đã sẵn sàng','Tài khoản / minh.anh / Mã mới'),card(280,217,1096,503,[rect(28,28,52,52,C.greenBg,26),icon('check',42,42,C.green,24),text('Đã tạo mã dùng một lần',98,29,24,C.ink,650,950),text('Hạn sử dụng: 25/12/2026, 10:45',98,68,13,C.muted,400,950),
 rect(28,140,1040,91,C.bg,12,C.line),text('ht-demo-x7K9-p2L4-n8Q6-v3R5',52,165,22,C.primary,600,830),button('Sao chép',901,161,138,'secondary','copy','copy'),notice('Chuyển mã riêng cho chủ tài khoản','Mã sẽ không hiển thị lại sau khi bạn rời khỏi màn hình này.',28,270,1040,'amber'),button('Hoàn tất',857,412,211,'primary','accounts')])
],{active:'accounts'});

// Authentication, resident workspace and role-specific operations.
function authFrame(id,title,sub,contents){return board(id,title,[rect(0,0,1440,1024,C.bg,0),rect(0,0,650,1024,C.primaryDark,0),
 text('Hưng Thịnh',64,55,24,C.white,650,500),text('RESIDENCE',65,96,12,'#BBD9CA',500,400,{tracking:3}),
 text('Một nơi ở tốt.',64,294,50,C.white,650,540),text('Một cộng đồng gắn kết.',64,366,40,'#BBD9CA',500,540),
 text('Quản lý minh bạch. Kết nối thuận tiện.',65,456,17,'#C6DBD1',400,520),
 ...[0,1,2].map((i)=>group('Building '+i,66+i*158,660-i*45,130,222+i*45,[rect(0,0,130,222+i*45,'#1B5148',8),...[0,1,2,3].flatMap(r=>[0,1,2].map(c=>rect(18+c*35,22+r*40,19,22,i===1&&c===1?'#D0E5B2':'#57877A',3)))])),
 text('HƯNG THỊNH RESIDENCE · CỔNG THÔNG TIN',65,953,11,'#BBD9CA',500,520,{tracking:1}),
 card(752,132,580,762,[text(title,42,39,31,C.ink,650,496),text(sub,42,94,14,C.muted,400,496),...contents])],{standalone:true,section:'Xác thực'});}
authFrame('login','Chào mừng trở lại','Đăng nhập để truy cập không gian của bạn.',[
 field('Tên đăng nhập','Nhập tên đăng nhập',42,163,496,{value:'minh.anh'}),field('Mật khẩu','Nhập mật khẩu',42,270,496,{type:'password'}),
 button('Quên mật khẩu?',340,359,198,'ghost','forgot-password'),button('Đăng nhập',42,432,496,'primary','resident-home'),line(42,519,496),text('Chưa có tài khoản cư dân?',42,546,14,C.muted,400,300),button('Đăng ký',370,534,168,'ghost','register'),
 text('Xem thử theo vai trò',42,613,12,C.muted,500,480),...['admin','manager','accountant','technician'].map((r,i)=>button(ROLE[r],42+(i%2)*254,645+Math.floor(i/2)*49,242,'secondary',r==='admin'?'overview':r+'-home'))
]);
authFrame('register','Tạo tài khoản cư dân','Sau khi đăng ký, liên hệ BQL để liên kết căn hộ.',[
 field('Tên đăng nhập','Nhập tên đăng nhập',42,160,496),field('Mật khẩu','Ít nhất 8 ký tự',42,263,496,{type:'password'}),field('Nhập lại mật khẩu','Nhập lại mật khẩu',42,366,496,{type:'password'}),button('Tạo tài khoản',42,487,496,'primary','registration-done'),button('Đã có tài khoản? Đăng nhập',42,555,496,'ghost','login')]);
authFrame('registration-done','Đăng ký thành công','Tài khoản cư dân đã sẵn sàng.',[notice('Liên kết căn hộ để sử dụng dịch vụ','Liên hệ BQL xác minh và liên kết tài khoản với hồ sơ cư dân.',42,170,496,'blue'),text('Bạn có thể đăng nhập bằng tên tài khoản vừa tạo.',42,295,15,C.ink,400,496),button('Đến trang đăng nhập',42,393,496,'primary','login')]);
authFrame('forgot-password','Khôi phục mật khẩu','Sử dụng mã dùng một lần do BQL cấp riêng cho bạn.',[
 notice('Chưa có mã khôi phục?','Liên hệ BQL để xác minh tài khoản và nhận mã có hiệu lực 15 phút.',42,152,496,'blue'),field('Tên đăng nhập','Nhập tên đăng nhập',42,258,496),field('Mã khôi phục','Dán mã BQL đã cấp',42,358,496),field('Mật khẩu mới','Ít nhất 8 ký tự',42,458,496,{type:'password'}),button('Đặt lại mật khẩu',42,574,496,'primary','login'),button('Quay lại đăng nhập',42,636,496,'ghost','login')]);
function profile(id,role){board(id,'Tài khoản cá nhân',[
 ...header('Tài khoản cá nhân','Thông tin tài khoản và bảo mật đăng nhập.'),card(280,218,1096,293,[text('Thông tin đăng nhập',28,24,20,C.ink,600,1010),...summaryList([['Tên đăng nhập',role==='resident'?'minh.anh':role==='technician'?'kythuat.huy':'admin'],['Vai trò',ROLE[role]],...(role==='resident'?[['Căn hộ liên kết','A-1208']]:[])],28,90,1035,49),button('Đăng xuất',819,221,249,'secondary','login','logout')]),
 formPanel('Đổi mật khẩu','Nhập mật khẩu hiện tại để xác nhận thay đổi.',[field('Mật khẩu hiện tại','Nhập mật khẩu hiện tại',28,121,495,{type:'password'}),field('Mật khẩu mới','Ít nhất 8 ký tự',550,121,518,{type:'password'})],{y:537,h:379,cta:'Đổi mật khẩu',action:id})],{role,section:ROLE[role]});}
profile('profile','admin');profile('resident-profile','resident');
board('resident-home','Không gian cư dân',[
 ...header('Xin chào, Minh Anh','Chúc bạn một ngày tốt lành tại Hưng Thịnh Residence.'),
 card(280,212,1096,216,[rect(0,0,1096,216,C.primary,16),text('CĂN HỘ CỦA BẠN',28,24,12,'#D6EBE3',600,700,{tracking:1}),text('A-1208',28,58,36,C.white,650,700),text('Block A · Tầng 12 · 82 m²',28,119,15,'#E1F0E9',400,700),button('Xem thành viên căn hộ',28,159,270,'secondary','resident-members'),text('Còn phải thanh toán',759,31,14,'#E1F0E9',400,307),text('1.100.000 đ',759,69,34,C.white,650,307),button('Xem hóa đơn',759,144,307,'secondary','resident-invoice-detail','receipt')]),
 card(280,452,534,223,[text('Phản ánh của tôi',24,23,19,C.ink,600,470),badge('Đang xử lý · 01',24,68,'blue',177),text('Rò rỉ nước hành lang tầng 12',24,114,16,C.ink,500,480),button('Theo dõi phản ánh',24,161,250,'ghost','resident-feedback-detail','arrow')]),
 card(838,452,538,223,[text('Cùng quyết định, cùng xây dựng',24,23,19,C.ink,600,490),text('Ưu tiên cải tạo khu sinh hoạt cộng đồng',24,74,15,C.ink,500,480),text('Hạn bỏ phiếu · 31/12/2026, 20:00',24,112,13,C.muted,400,480),button('Tham gia biểu quyết',24,161,270,'primary','resident-vote','check-square')]),
 card(280,699,1096,236,[text('Bảng tin cộng đồng',24,23,19,C.ink,600,980),group('Thông báo',24,77,1048,64,[rect(0,0,40,40,C.amberBg,12),icon('bell',10,10,C.amber),text('Bảo trì thang máy Block A',58,1,16,C.ink,550,750),text('26/12 · 09:00–11:00',58,31,13,C.muted,400,750),icon('chevron',1018,17)],{action:'resident-notification-detail'}),line(24,152,1048),group('Sự kiện',24,169,1048,48,[icon('calendar',10,8,C.primary),text('Họp cư dân tháng 12 · 28/12, 18:30',58,6,15,C.ink,500,900),icon('chevron',1018,8)],{action:'resident-event-detail'})])
],{role:'resident',section:'Cư dân'});
board('resident-members','Căn hộ & thành viên',[
 ...header('Căn hộ A-1208','Block A · Tầng 12 · 82 m²'),card(280,218,1096,433,[text('Thành viên đang cư trú',28,25,21,C.ink,600,1000),...['Nguyễn Minh Anh','Trần Ngọc Mai'].map((name,i)=>group(name,28,100+i*116,1040,94,[rect(0,0,48,48,C.mint,24),icon('users',14,14,C.primary),text(name,68,1,18,C.ink,600,800),text(i===0?'Tài khoản của bạn · minh.anh':'Thành viên cư trú',68,34,13,C.muted,400,800),line(0,88,1040)]))]),notice('Cập nhật thông tin cư trú','Liên hệ BQL khi thay đổi thành viên hoặc thông tin căn hộ.',280,679,1096,'blue')
],{role:'resident',section:'Cư dân'});
board('resident-invoices','Hóa đơn của tôi',[
 ...header('Hóa đơn của tôi','Các khoản phí và lịch sử thanh toán của căn hộ được liên kết.'),metric(280,214,534,'Còn phải thanh toán','1.100.000 đ','Hóa đơn tháng 12/2026 · A-1208','receipt','red'),metric(838,214,538,'Đã ghi nhận thu tháng này','750.000 đ','02 lần thanh toán được xác nhận','check'),filters(280,394,{search:'Tìm mã hóa đơn…',chips:['A-1208','Năm 2026']}),table(280,461,1096,[{label:'KỲ THU',w:300},{label:'TỔNG PHÍ',w:220},{label:'CÒN PHẢI TRẢ',w:240},{label:'TRẠNG THÁI',w:336}],[[{text:'Tháng 12/2026',sub:'HD-A1208-1226'},'1.850.000 đ','1.100.000 đ',{badge:'Chờ thanh toán',tone:'amber'}],[{text:'Tháng 11/2026',sub:'HD-A1208-1126'},'1.790.000 đ','0 đ',{badge:'Đã thanh toán'}]],{total:'2',rowH:88,action:'resident-invoice-detail'})
],{role:'resident',active:'invoices',section:'Cư dân'});
invoiceDetail('resident-invoice-detail','resident',true);
board('resident-qr','Hướng dẫn chuyển khoản',[
 ...header('Thanh toán hóa đơn','A-1208 / Tháng 12/2026'),card(280,218,534,651,[text('Chuyển khoản theo hóa đơn',28,25,23,C.ink,600,480),rect(112,99,310,310,C.bg,14,C.control),icon('receipt',242,194,C.primary,52),text('MÃ VIETQR TỪ MÁY CHỦ',124,287,12,C.muted,600,285,{align:'center'}),text('Bản thiết kế không chứa mã giao dịch thật',76,356,12,C.muted,400,385,{align:'center'}),text('1.100.000 đ',28,454,32,C.primary,650,480,{align:'center'}),text('Số dư cần thanh toán',28,506,14,C.muted,400,480,{align:'center'}),button('Quay lại hóa đơn',28,566,478,'secondary','resident-invoice-detail')]),card(838,218,538,444,[text('Thông tin thanh toán',28,27,21,C.ink,600,480),...summaryList([['Ngân hàng','Theo cấu hình BQL'],['Tài khoản thụ hưởng','Hiển thị từ máy chủ'],['Nội dung chuyển khoản','HD-A1208-1226']],28,100,480,70)]),notice('Chờ kế toán xác nhận khoản thu','Chuyển khoản và quét QR chưa tự chuyển hóa đơn sang Đã thanh toán.',838,691,538,'amber')
],{role:'resident',active:'invoices',section:'Cư dân'});
feedbackScreen('resident-feedback','resident');feedbackDetail('resident-feedback-detail','resident');
board('resident-feedback-create','Gửi phản ánh',[
 ...header('Gửi phản ánh mới','BQL sẽ tiếp nhận và phân công người xử lý.'),formPanel('Nội dung phản ánh','Chọn căn hộ đã được liên kết với tài khoản của bạn.',[field('Căn hộ','A-1208',28,122,496,{options:['A-1208']}),field('Danh mục','Chọn danh mục',550,122,518,{options:['Bảo trì','Khiếu nại','Đề xuất','Khác']}),field('Tiêu đề','Mô tả ngắn vấn đề cần phản ánh',28,224,1040),{kind:'textarea',x:28,y:327,w:1040,h:210,label:'Nội dung chi tiết',value:'Mô tả vị trí, thời điểm và tình trạng để BQL hỗ trợ nhanh hơn…'}],{h:738,cta:'Gửi phản ánh',action:'resident-feedback'})
],{role:'resident',active:'feedback',section:'Cư dân'});
notificationScreen('resident-notifications','resident');notificationDetail('resident-notification-detail','resident');calendarScreen('resident-events','resident');eventDetail('resident-event-detail','resident');
const options=['Cải tạo sân chơi trẻ em','Bổ sung khu tập thể dục','Nâng cấp không gian sinh hoạt'];
board('resident-vote','Biểu quyết cộng đồng',[
 ...header('Biểu quyết cộng đồng','Tiếng nói của bạn góp phần xây dựng nơi ở tốt hơn.'),card(280,218,1096,648,[badge('Đang mở',28,26,'green',120),text('Ưu tiên cải tạo khu sinh hoạt cộng đồng',28,89,27,C.ink,650,1020),text('Chọn một phương án mà bạn muốn triển khai trong năm tới.',28,146,15,C.muted,400,1010),text('Hạn bỏ phiếu: 31/12/2026 · 20:00',28,185,13,C.muted,500,1000),...options.map((s,i)=>group(s,28,245+i*82,1040,65,[rect(0,0,1040,65,i===0?C.mint:C.white,11,i===0?C.primary:C.control),rect(20,22,21,21,C.white,11,i===0?C.primary:C.control),...(i===0?[rect(25,27,11,11,C.primary,6)]:[]),text(s,63,20,15,C.ink,500,930)],{action:'resident-vote-confirm'})),text('Mỗi tài khoản và mỗi căn hộ chỉ có một lượt bỏ phiếu.',28,520,13,C.muted,400,1020),button('Tiếp tục',28,574,1040,'primary','resident-vote-confirm')])
],{role:'resident',active:'votes',section:'Cư dân'});
board('resident-vote-confirm','Xác nhận bỏ phiếu',[
 ...header('Xác nhận lựa chọn','Biểu quyết / Ưu tiên cải tạo khu sinh hoạt cộng đồng'),formPanel('Bạn chọn cải tạo sân chơi trẻ em','Phiếu được ghi nhận cho tài khoản minh.anh và căn hộ A-1208.',[notice('Không thể sửa hoặc rút phiếu sau khi xác nhận','Nếu thành viên khác của căn hộ đã bỏ phiếu, hệ thống sẽ không ghi nhận thêm.',28,133,1040,'amber'),text('Cải tạo sân chơi trẻ em',28,267,27,C.primary,600,1000)],{h:554,cta:'Xác nhận bỏ phiếu',action:'resident-vote-done'})
],{role:'resident',active:'votes',section:'Cư dân'});
board('resident-vote-done','Đã ghi nhận phiếu',[
 ...header('Cảm ơn bạn đã tham gia','Biểu quyết cộng đồng'),card(280,218,1096,500,[rect(28,30,64,64,C.greenBg,32),icon('check',46,48,C.green,28),text('Phiếu của căn hộ A-1208 đã được ghi nhận',28,128,27,C.ink,650,1010),text('Lựa chọn: Cải tạo sân chơi trẻ em',28,193,18,C.primary,550,1000),notice('Kết quả sẽ được công bố sau khi kết thúc','Bạn có thể quay lại xem kết quả khi BQL hoàn thành cuộc biểu quyết.',28,265,1040,'blue'),button('Về không gian cư dân',28,399,320,'primary','resident-home')])
],{role:'resident',active:'votes',section:'Cư dân'});
// Accounting and technician screens reuse the same business objects with scoped controls.
invoicesScreen('accountant-invoices','accountant');invoiceDetail('accountant-invoice-detail','accountant');
feedbackScreen('accountant-feedback','accountant');feedbackDetail('accountant-feedback-detail','accountant');calendarScreen('accountant-events','accountant');eventDetail('accountant-event-detail','accountant');
devicesScreen('technician-devices','technician');maintenanceDetail('technician-maintenance-detail','technician');completionScreen('technician-complete','technician');feedbackScreen('technician-feedback','technician');feedbackDetail('technician-feedback-detail','technician');calendarScreen('technician-events','technician');eventDetail('technician-event-detail','technician');
board('technician-home','Công việc của tôi',[
 ...header('Chào Huy, đây là công việc hôm nay','Chỉ hiển thị lịch bảo trì đã phân công cho bạn.'),metric(280,214,352,'Được giao hôm nay','03','25/12/2026','tool'),metric(652,214,352,'Đang thực hiện','01','Kiểm tra thang máy định kỳ','clock'),metric(1024,214,352,'Đã hoàn thành','02','Trong ngày hôm nay','check'),filters(280,394,{search:'Tìm thiết bị, công việc…',chips:['Hôm nay','Tất cả trạng thái']}),table(280,460,1096,[{label:'CÔNG VIỆC',w:430},{label:'THIẾT BỊ / VỊ TRÍ',w:340},{label:'TRẠNG THÁI',w:326}],[[{text:'Kiểm tra thang máy định kỳ',sub:'BT-2026-0128 · 25/12/2026'},'Thang máy A-01 · Block A',{badge:'Đang thực hiện',tone:'blue'}],[{text:'Kiểm tra camera sảnh',sub:'BT-2026-0126 · 25/12/2026'},'Camera C-02 · Block C',{badge:'Hoàn thành'}]],{rowH:90,total:'2',action:'technician-maintenance-detail'})
],{role:'technician',active:'maintenance',section:'Kỹ thuật viên'});
board('accountant-home','Công việc kế toán',[
 ...header('Tổng quan kế toán','Theo dõi kỳ thu, công nợ và báo cáo tài chính.'),metric(280,214,352,'Tổng phí đã lập','734.500.000 đ','Tháng 12/2026','receipt'),metric(652,214,352,'Đã ghi nhận thu','646.360.000 đ','Theo các khoản thu thực tế','check'),metric(1024,214,352,'Còn phải thu','88.140.000 đ','34 hóa đơn còn dư nợ','clock','red'),card(280,397,1096,207,[text('Công việc cần xử lý',28,25,21,C.ink,600,1000),text('Rà soát hóa đơn, đối soát khoản thu và theo dõi hóa đơn quá hạn.',28,76,16,C.muted,400,1010),button('Hóa đơn & thu phí',28,133,305,'primary','accountant-invoices','receipt'),button('Báo cáo tài chính',351,133,305,'secondary','financial','chart')])
],{role:'accountant',section:'Kế toán'});
// Scoped clones keep every prototype destination in the user's role.
function scopedClone(source,id,role,remap={},omitActions=[]){const b=structuredClone(boards.find(b=>b.id===source));if(!b)throw Error(source);b.id=id;b.title=ROLE[role]+' · '+b.title;b.role=role;b.section=ROLE[role];const cut=b.nodes.findIndex(n=>n.kind==='text'&&n.x===280&&n.y===112);b.nodes=[...shell(role,source.includes('feedback')?'feedback':source.includes('device')?'devices':source.includes('payment')||source.includes('invoice')?'invoices':'overview'),...b.nodes.slice(cut)];function walk(nodes){return nodes.filter(n=>!(n.kind==='button'&&omitActions.includes(n.action))).map(n=>{if(omitActions.includes(n.action))delete n.action;if(role==='manager'&&n.text==='Cấp mã khôi phục')n.text='Chỉ xem';if(n.action)n.action=remap[n.action]||n.action;if(n.children)n.children=walk(n.children);return n;});}b.nodes=walk(b.nodes);boards.push(b);return b;}
scopedClone('payment-form','accountant-payment-form','accountant',{'invoice-detail':'accountant-invoice-detail','invoices':'accountant-invoices'});
for(const role of ['accountant','technician']){
 const m={'feedback-detail':role+'-feedback-detail','feedback-response':role+'-feedback-response','feedback-resolve':role+'-feedback-resolve','event-detail':role+'-event-detail','profile':role+'-profile'};
 for(const src of ['feedback-response','feedback-resolve'])scopedClone(src,role+'-'+src,role,m);
 profile(role+'-profile',role);
 for(const b of boards.filter(b=>b.role===role)){const remap=nodes=>nodes.forEach(n=>{if(n.action)n.action=m[n.action]||n.action;if(n.children)remap(n.children);});remap(b.nodes);}
}
scopedClone('device-detail','technician-device-detail','technician',{},['device-form','maintenance-form']);
const managerSources=boards.filter(b=>b.role==='admin'&&!['profile','payment-form','invoice-form','account-form','reset-token','reset-token-result'].includes(b.id)&&b.section!=='Xác thực').map(b=>b.id);
const mm=Object.fromEntries(managerSources.map(id=>[id,'manager-'+id]));mm.profile='manager-profile';
for(const id of managerSources)scopedClone(id,'manager-'+id,'manager',mm,['payment-form','invoice-form','account-form','reset-token']);
profile('manager-profile','manager');
const managerOverview=boards.find(b=>b.id==='manager-overview');if(managerOverview)managerOverview.id='manager-home';
// Mobile: purpose-built 390px layouts for residents and technicians.
function mobileShell(title,active='home'){return [rect(0,0,390,844,C.bg,0),text('9:41',22,12,13,C.ink,650,70),rect(344,17,23,11,C.ink,3),rect(367,20,2,5,C.ink,1),text('Hưng Thịnh',20,49,19,C.primary,650,260),text(title,20,92,25,C.ink,650,350),rect(0,764,390,80,C.white,0),line(0,764,390),...[["home","Trang chủ","home","mobile-home"],["receipt","Hóa đơn","invoices","mobile-invoices"],["message","Phản ánh","feedback","mobile-feedback"],["users","Tài khoản","profile","mobile-profile"]].map((a,i)=>group(a[1],5+i*96,773,92,59,[icon(a[0],36,5,active===a[2]?C.primary:C.muted,21),text(a[1],0,33,11,active===a[2]?C.primary:C.muted,550,92,{align:'center'})],{action:a[3]}))];}
function mobile(id,title,nodes,active='home'){return board(id,title,[...mobileShell(title,active),...nodes],{mobile:true,role:'resident',section:'Mobile'});}
mobile('mobile-home','Chào Minh Anh,',[
 card(20,145,350,214,[rect(0,0,350,214,C.primary,16),text('CĂN HỘ CỦA BẠN',20,18,11,'#E1F0E9',600,310),text('A-1208',20,48,31,C.white,650,300),text('Còn phải thanh toán · 1.100.000 đ',20,100,15,C.white,500,310),button('Xem hóa đơn',20,151,310,'secondary','mobile-invoice-detail')]),
 text('Tiện ích cư dân',20,386,19,C.ink,600,350),...[["message","Gửi phản ánh","mobile-feedback-create"],["check-square","Biểu quyết","mobile-vote"]].map((r,i)=>card(20+i*181,427,169,118,[icon(r[0],20,19,C.primary,25),text(r[1],20,71,14,C.ink,600,140)],{action:r[2]})),
 text('Bảng tin',20,576,19,C.ink,600,350),card(20,616,350,116,[badge('Ưu tiên cao',16,14,'amber',122),text('Bảo trì thang máy Block A',16,55,16,C.ink,600,318),text('26/12 · 09:00–11:00',16,86,12,C.muted,400,318)],{action:'mobile-notification'})]);
mobile('mobile-invoices','Hóa đơn của tôi',[
 card(20,145,350,131,[text('Còn phải thanh toán',20,19,14,C.muted,500,310),text('1.100.000 đ',20,53,30,C.primary,650,310),text('Căn hộ A-1208',20,101,12,C.muted,400,310)]),...['Tháng 12/2026','Tháng 11/2026'].map((s,i)=>card(20,302+i*165,350,143,[text(s,18,19,19,C.ink,600,314),badge(i===0?'Chờ thanh toán':'Đã thanh toán',18,59,i===0?'amber':'green',170),text(i===0?'Còn phải trả: 1.100.000 đ':'Tổng phí: 1.790.000 đ',18,106,14,C.muted,500,310),icon('chevron',309,63)],{action:'mobile-invoice-detail'}))],'invoices');
mobile('mobile-invoice-detail','Hóa đơn tháng 12',[
 badge('Chờ thanh toán',20,143,'amber',169),text('A-1208 · Hạn 30/12/2026',20,188,14,C.muted,400,350),card(20,228,350,333,[text('Chi tiết khoản phí',20,20,18,C.ink,600,310),...summaryList([['Quản lý','820.000 đ'],['Nước','180.000 đ'],['Điện','500.000 đ'],['Gửi xe','350.000 đ']],20,74,310,43),line(20,252,310),text('Tổng phí',20,277,15,C.ink,600,160),text('1.850.000 đ',177,274,19,C.ink,650,150,{align:'right'})]),text('Đã ghi nhận thu: 750.000 đ',20,586,14,C.muted,400,350),text('Còn phải trả: 1.100.000 đ',20,621,20,C.primary,650,350),button('Hướng dẫn chuyển khoản',20,681,350,'primary','mobile-qr')],'invoices');
mobile('mobile-qr','Chuyển khoản',[
 text('HD-A1208-1226',20,145,14,C.muted,500,350),card(20,186,350,388,[rect(66,28,218,218,C.bg,12,C.control),icon('receipt',154,96,C.primary,43),text('VIETQR TỪ MÁY CHỦ',74,185,11,C.muted,600,202,{align:'center'}),text('1.100.000 đ',20,276,29,C.primary,650,310,{align:'center'}),text('Nội dung: HD-A1208-1226',20,331,13,C.muted,500,310,{align:'center'})]),notice('Chờ kế toán xác nhận','QR chưa tự xác nhận thanh toán.',20,596,350,'amber'),button('Quay lại hóa đơn',20,693,350,'secondary','mobile-invoice-detail')],'invoices');
mobile('mobile-feedback','Phản ánh của tôi',[
 button('Gửi phản ánh mới',20,147,350,'primary','mobile-feedback-create','plus'),card(20,218,350,235,[badge('Đang xử lý',18,18,'blue',138),text('Rò rỉ nước hành lang tầng 12',18,67,20,C.ink,600,314),text('A-1208 · Bảo trì',18,137,13,C.muted,400,314),text('BQL đã tiếp nhận, kỹ thuật đang kiểm tra.',18,176,14,C.muted,400,314)],{action:'mobile-feedback-detail'})],'feedback');
mobile('mobile-feedback-create','Gửi phản ánh',[
 field('Căn hộ','A-1208',20,145,350,{options:['A-1208']}),field('Danh mục','Chọn danh mục',20,246,350,{options:['Bảo trì','Khiếu nại','Đề xuất','Khác']}),field('Tiêu đề','Mô tả ngắn vấn đề',20,348,350),{kind:'textarea',x:20,y:451,w:350,h:180,label:'Nội dung chi tiết',value:'Vị trí, thời điểm và tình trạng…'},button('Gửi phản ánh',20,680,350,'primary','mobile-feedback')],'feedback');
mobile('mobile-feedback-detail','Chi tiết phản ánh',[
 badge('Đang xử lý',20,145,'blue',138),text('Rò rỉ nước hành lang tầng 12',20,192,24,C.ink,600,350),card(20,281,350,171,[text('Nội dung',18,17,16,C.ink,600,314),text('Trước căn hộ A-1208 có nước rò rỉ từ đường ống. Nhờ BQL kiểm tra để tránh trơn trượt.',18,58,15,C.ink,400,314)]),card(20,476,350,222,[text('Phản hồi hiện tại',18,18,18,C.ink,600,314),text('BQL đã tiếp nhận. Kỹ thuật viên đang kiểm tra đường ống và xử lý trong hôm nay.',18,65,15,C.ink,400,314),text('Cập nhật 25/12 · 09:10',18,179,12,C.muted,400,314)])],'feedback');
mobile('mobile-vote','Biểu quyết',[
 badge('Đang mở',20,145,'green',110),text('Ưu tiên cải tạo khu sinh hoạt cộng đồng',20,192,25,C.ink,650,350),text('Chọn một phương án · Hạn 31/12, 20:00',20,289,13,C.muted,400,350),...options.map((s,i)=>card(20,337+i*87,350,71,[rect(18,24,22,22,i===0?C.primary:C.white,11,i===0?C.primary:C.control),...(i===0?[icon('check',21,27,C.white,16)]:[]),text(s,57,20,14,C.ink,500,275)],{action:'mobile-vote-confirm'})),text('Mỗi tài khoản/căn hộ chỉ bỏ phiếu một lần.',20,626,12,C.muted,400,350),button('Tiếp tục',20,681,350,'primary','mobile-vote-confirm')]);
mobile('mobile-vote-confirm','Xác nhận bỏ phiếu',[
 card(20,145,350,213,[text('Lựa chọn của bạn',20,21,16,C.muted,500,310),text('Cải tạo sân chơi trẻ em',20,70,25,C.primary,650,310),text('minh.anh · Căn hộ A-1208',20,164,13,C.muted,400,310)]),notice('Không thể sửa hoặc rút phiếu','Vui lòng kiểm tra lựa chọn trước khi xác nhận.',20,384,350,'amber'),button('Xác nhận bỏ phiếu',20,493,350,'primary','mobile-vote-done'),button('Quay lại lựa chọn',20,554,350,'secondary','mobile-vote')]);
mobile('mobile-vote-done','Đã ghi nhận phiếu',[
 card(20,145,350,402,[rect(137,30,76,76,C.greenBg,38),icon('check',161,54,C.green,28),text('Cảm ơn bạn đã tham gia',20,141,25,C.ink,650,310,{align:'center'}),text('Phiếu của căn hộ A-1208 đã được ghi nhận. Kết quả sẽ hiển thị sau khi cuộc biểu quyết hoàn thành.',20,228,15,C.muted,400,310,{align:'center'})]),button('Về trang chủ',20,580,350,'primary','mobile-home')]);
mobile('mobile-notification','Thông báo',[
 badge('Ưu tiên cao',20,145,'amber',143),text('Bảo trì thang máy Block A',20,196,27,C.ink,650,350),text('BQL · 25/12/2026, 09:30',20,293,13,C.muted,400,350),card(20,338,350,336,[text('Kính gửi Quý cư dân,',20,23,16,C.ink,550,310),text('Thang máy số 1 tại Block A sẽ tạm ngừng để bảo trì ngày 26/12, từ 09:00 đến 11:00.\n\nTrong thời gian này, vui lòng sử dụng thang máy số 2. Cảm ơn sự phối hợp của Quý cư dân.',20,74,16,C.ink,400,310)])]);
mobile('mobile-profile','Tài khoản',[
 card(20,145,350,217,[rect(20,22,52,52,C.mint,26),text('MA',31,36,18,C.primary,650,40),text('minh.anh',90,24,21,C.ink,600,240),text('Cư dân · A-1208',90,62,14,C.muted,400,240),line(20,105,310),button('Đổi mật khẩu',20,132,310,'secondary','mobile-password','lock')]),button('Đăng xuất',20,394,350,'secondary','login','logout')],'profile');
mobile('mobile-password','Đổi mật khẩu',[
 field('Mật khẩu hiện tại','Nhập mật khẩu hiện tại',20,145,350,{type:'password'}),field('Mật khẩu mới','Ít nhất 8 ký tự',20,254,350,{type:'password'}),field('Nhập lại mật khẩu mới','Nhập lại mật khẩu',20,363,350,{type:'password'}),button('Lưu mật khẩu',20,490,350,'primary','mobile-profile')],'profile');
// Specific state specimens are reviewed on the foundations page.
for(const [id,title,body] of [['empty','Chưa có dữ liệu','Thử thay đổi bộ lọc hoặc tạo bản ghi đầu tiên.'],['forbidden','Bạn không có quyền truy cập','Về trang chủ để tiếp tục với dữ liệu được cấp quyền.'],['rate-limit','Bạn thao tác hơi nhanh','Vui lòng đợi một lát rồi thử lại.'],['unavailable','Dịch vụ tạm gián đoạn','Chúng tôi đang khôi phục kết nối. Vui lòng thử lại sau.']])board(id,title,[rect(0,0,1440,1024,C.bg,0),card(400,235,640,508,[rect(280,35,80,80,C.mint,40),icon(id==='empty'?'search':id==='forbidden'?'lock':'refresh',304,59,C.primary,32),text(title,36,159,28,C.ink,650,568,{align:'center'}),text(body,40,226,16,C.muted,400,560,{align:'center'}),button('Quay về trang chủ',120,348,400,'primary','overview')])],{standalone:true,section:'Trạng thái'});

// Financial views keep yearly and block-debt reporting explicit.
board('financial-year','Báo cáo tài chính năm',[
 ...header('Báo cáo năm 2026','Tổng hợp 12 tháng theo kỳ hóa đơn và chi phí bảo trì hoàn thành.'),button('Báo cáo tháng',280,211,190,'secondary','financial'),button('Báo cáo năm',482,211,190,'primary','financial-year'),button('Công nợ',684,211,190,'secondary','financial-debt'),
 metric(280,287,352,'Tổng phí cả năm','7,46 tỷ','Tổng các kỳ hóa đơn năm 2026','receipt'),metric(652,287,352,'Chi phí bảo trì','492,6 triệu','Bảo trì hoàn thành trong năm','tool'),metric(1024,287,352,'Lợi nhuận theo kỳ','6,97 tỷ','Chưa bao gồm các loại chi phí khác','chart'),
 table(280,470,1096,[{label:'THÁNG',w:220},{label:'TỔNG PHÍ',w:285},{label:'CHI PHÍ BẢO TRÌ',w:285},{label:'LỢI NHUẬN',w:306}],Array.from({length:6},(_,i)=>['Tháng '+(12-i),[734.5,710,690,672,648,600][i]+' triệu',(48.6-i*2).toFixed(1)+' triệu',([734.5,710,690,672,648,600][i]-48.6+i*2).toFixed(1)+' triệu']),{total:'12',rowH:58,action:'financial'})
],{role:'accountant',active:'financial',section:'Kế toán'});
board('financial-debt','Báo cáo công nợ theo block',[
 ...header('Công nợ theo block','Số dư còn phải trả sau khi cộng dồn các khoản thu thực tế.'),button('Báo cáo tháng',280,211,190,'secondary','financial'),button('Báo cáo năm',482,211,190,'secondary','financial-year'),button('Công nợ',684,211,190,'primary','financial-debt'),filters(280,288,{search:'Tìm căn hộ…',chips:['Block A','Tháng 12/2026']}),
 metric(280,360,534,'Công nợ Block A','42.650.000 đ','18 căn hộ còn dư nợ','receipt','red'),metric(838,360,538,'Trong đó đã quá hạn','18.300.000 đ','08 hóa đơn cần theo dõi','clock','red'),
 table(280,550,1096,[{label:'CĂN HỘ',w:240},{label:'TỔNG PHÍ',w:280},{label:'ĐÃ GHI NHẬN THU',w:280},{label:'CÔNG NỢ',w:296}],[['A-1208','1.850.000 đ','750.000 đ','1.100.000 đ'],['A-1210','2.150.000 đ','0 đ','2.150.000 đ'],['A-1003','1.780.000 đ','800.000 đ','980.000 đ']],{total:'18',rowH:68,action:'accountant-invoice-detail'})
],{role:'accountant',active:'financial',section:'Kế toán'});
const month=boards.find(b=>b.id==='financial');month.nodes=month.nodes.map(n=>n.name==='Kỳ báo cáo'?group('Kỳ báo cáo',280,207,1096,44,[button('Báo cáo tháng',0,0,190,'primary','financial'),button('Báo cáo năm',202,0,190,'secondary','financial-year'),button('Công nợ',404,0,190,'secondary','financial-debt'),button('Tháng 12 / 2026',862,0,234,'secondary','filter','calendar')]):n);
for(const src of ['financial','financial-year','financial-debt'])scopedClone(src,'admin-'+src,'admin',{'financial':'admin-financial','financial-year':'admin-financial-year','financial-debt':'admin-financial-debt','accountant-invoice-detail':'invoice-detail'});
// Separate staff and resident prototype entry points keep navigation on its own page.
const staffLogin=structuredClone(boards.find(b=>b.id==='login'));staffLogin.id='staff-login';staffLogin.title='Đăng nhập nhân sự';staffLogin.section='Nhân sự';staffLogin.nodes.forEach(n=>{if(n.children)for(const child of n.children){if(child.action==='resident-home')child.action='overview';if(child.action==='register')child.action='staff-login';if(child.action==='forgot-password')child.action='staff-forgot-password';}});boards.push(staffLogin);
const staffForgot=structuredClone(boards.find(b=>b.id==='forgot-password'));staffForgot.id='staff-forgot-password';staffForgot.section='Nhân sự';staffForgot.nodes.forEach(n=>{if(n.children)for(const c of n.children)if(c.action==='login')c.action='staff-login';});boards.push(staffForgot);
const residentLogin=boards.find(b=>b.id==='login');residentLogin.nodes.forEach(n=>{if(n.children)n.children=n.children.filter(c=>!['overview','manager-home','accountant-home','technician-home'].includes(c.action)&&c.text!=='Xem thử theo vai trò');});
// Normalize role destinations and text accessibility before exporting the scene.
const roleAliases={manager:{overview:'manager-home'},accountant:{'payment-form':'accountant-payment-form','invoice-detail':'accountant-invoice-detail',profile:'accountant-profile'},technician:{'device-detail':'technician-device-detail',profile:'technician-profile'}};
for(const b of boards){const walk=nodes=>nodes.forEach(n=>{if(n.kind==='text'&&n.size<12){n.size=12;n.h=18;}if(n.action){n.action=roleAliases[b.role]?.[n.action]||n.action;if(n.action==='manager-overview')n.action='manager-home';if(b.role==='admin'&&n.action==='financial')n.action='admin-financial';if(b.role!=='resident'&&b.section!=='Xác thực'&&n.action==='login')n.action='staff-login';}if(n.children)walk(n.children);});walk(b.nodes);}
// Choice-specific confirmations avoid changing the user's selected option in the prototype.
function replaceText(nodes,from,to){for(const n of nodes){if(typeof n.text==='string')n.text=n.text.replaceAll(from,to);if(typeof n.value==='string')n.value=n.value.replaceAll(from,to);if(n.children)replaceText(n.children,from,to);}}
for(const [i,choice]of options.entries())if(i>0){
 for(const src of ['resident-vote-confirm','resident-vote-done','mobile-vote-confirm']){const b=structuredClone(boards.find(b=>b.id===src));b.id=src+'-'+(i+1);b.title+=' · Phương án '+(i+1);replaceText(b.nodes,options[0],choice);replaceText(b.nodes,'cải tạo sân chơi trẻ em',choice.toLocaleLowerCase('vi'));if(src==='resident-vote-confirm'){const walk=ns=>ns.forEach(n=>{if(n.action==='resident-vote-done')n.action='resident-vote-done-'+(i+1);if(n.children)walk(n.children)});walk(b.nodes);}boards.push(b);}
 const desktop=boards.find(b=>b.id==='resident-vote');const option=desktop.nodes.flatMap(n=>n.children||[]).find(n=>n.name===choice);if(option)option.action='resident-vote-confirm-'+(i+1);
 const mobile=boards.find(b=>b.id==='mobile-vote');const card=mobile.nodes.find(n=>n.children?.some(c=>c.text===choice));if(card)card.action='mobile-vote-confirm-'+(i+1);
}
for(const b of boards){replaceText(b.nodes,'MÃ VIETQR TỪ MÁY CHỦ','CHƯA CÓ MÃ THANH TOÁN');replaceText(b.nodes,'VIETQR TỪ MÁY CHỦ','CHƯA CÓ MÃ THANH TOÁN');replaceText(b.nodes,'Bản thiết kế không chứa mã giao dịch thật','Vui lòng liên hệ BQL để được hướng dẫn.');replaceText(b.nodes,'Hiển thị từ máy chủ','Vui lòng liên hệ BQL');replaceText(b.nodes,'Theo cấu hình BQL','Chưa được cung cấp');}
const ids=new Set(boards.map(b=>b.id));if(ids.size!==boards.length)throw Error('Duplicate board id');
const scene={title:'Hưng Thịnh Residence',version:1,colors:C,icons:ICONS,boards};
fs.writeFileSync(path.join(ROOT,'exports','scenes.json'),JSON.stringify(scene));
fs.writeFileSync(path.join(ROOT,'exports','screen-inventory.json'),JSON.stringify(boards.map(({id,title,role,section,width,height})=>({id,title,role,section,width,height})),null,2));
console.log(JSON.stringify({screens:boards.length,byRole:boards.reduce((a,b)=>(a[b.role]=(a[b.role]||0)+1,a),{}),bytes:Buffer.byteLength(JSON.stringify(scene))}));
