(()=>{
const F=window.Capacitor?.Plugins?.Files, O=window.Capacitor?.Plugins?.Overlay, q=s=>document.querySelector(s);
const esc=s=>s.replace(/[&<>"]/g,c=>'&#'+c.charCodeAt(0)+';');
const ic=p=>`<svg viewBox="0 0 24 24">${p}</svg>`;
const I={image:ic('<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8.5" cy="8.5" r="1.5"/><path d="m4 18 6-6 4 4 3-3 4 4"/>'),
video:ic('<rect x="3" y="3" width="18" height="18" rx="3"/><path d="m10 8 6 4-6 4z"/>'),
audio:ic('<circle cx="8" cy="17" r="3"/><path d="M11 17V4c5 0 7 3 7 6"/>'),
doc:ic('<path d="M6 3h8l5 5v13H6zM14 3v5h5"/>'),
download:ic('<path d="M12 3v13m-6-6 6 6 6-6M5 21h14"/>'),
apk:'<b>APK</b>',dir:ic('<path d="M3 6h7l2 2h9v11H3z"/>')};
const size=n=>{const u=['B','KB','MB','GB','TB'];let i=0;while(n>=1000&&i<4){n/=1000;i++}return (i?n.toFixed(1):n)+' '+u[i]};
const get=(k,d)=>{try{return JSON.parse(localStorage.getItem(k))??d}catch(e){return d}};
let st={}, view={v:'home'}, stack=[], sel=new Set(), selecting=false, more=false, clip=null, tab='ai', limit=150;
let sort=get('sort','name'), asc=get('asc',true), hidden=get('hidden',false), favs=get('favs',[]), grid=get('grid',{});
const save=(k,v)=>localStorage.setItem(k,JSON.stringify(v));
const P={back:'<path d="m15 4-8 8 8 8"/>',home:'<path d="m3 11 9-8 9 8v10H3z"/>',Move:'<path d="M4 12h15m-6-6 6 6-6 6"/>',Copy:'<path d="M8 8h12v13H8zM4 16V3h12"/>',Share:'<circle cx="6" cy="12" r="3"/><circle cx="18" cy="5" r="3"/><circle cx="18" cy="19" r="3"/><path d="m9 11 6-5M9 13l6 5"/>',Delete:'<path d="M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14"/>',Restore:'<path d="M5 8a8 8 0 1 1-1 5M4 3v6h6"/>',Details:'<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7v1"/>',More:'<path d="M12 5v1M12 12v1M12 19v1"/>'};

document.head.insertAdjacentHTML('beforeend',`<style>
body{padding-bottom:150px}svg{width:26px;height:26px;fill:none;stroke:#fff;stroke-width:1.7;stroke-linecap:round}
nav{position:fixed;bottom:0;left:0;right:0;display:flex;background:#000;border-top:1px solid #333;z-index:2;padding-bottom:env(safe-area-inset-bottom)}
nav button{flex:1;padding:16px;border:0;background:none;color:#777;font-size:15px}nav button.on{color:#fff;font-weight:700}
.big{text-align:center;font-size:38px;font-weight:700;padding:48px 0}
.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}
.grid button{border:0;background:#111;color:#fff;border-radius:16px;padding:24px 2px;font-size:13px}.grid svg,.grid b{display:block;margin:0 auto 8px;height:26px}
.row{display:flex;gap:14px;align-items:center;width:100%;padding:14px 4px;border:0;border-bottom:1px solid #222;background:none;color:#fff;text-align:left;font-size:17px;word-break:break-all;content-visibility:auto;contain-intrinsic-size:70px}
.ico{width:44px;height:44px;flex:none;display:flex;align-items:center;justify-content:center;background:#1a1a1a;border-radius:14px;overflow:hidden;font-size:11px;font-weight:800}.ico img{width:100%;height:100%;object-fit:cover}
.row span.t{flex:1}.row small{display:flex;justify-content:space-between;gap:8px;color:#888;font-size:13px;margin-top:4px}
.dot{width:22px;height:22px;flex:none;border-radius:50%;border:2px solid #666}[data-s] .dot{background:#fff;box-shadow:inset 0 0 0 4px #000;border-color:#fff}
.top{display:flex;align-items:center;gap:12px;padding:6px 0}.top h2{flex:1;margin:0;font-size:22px}
.lnk{background:none;border:0;color:#fff;font-size:15px;padding:10px 6px}
.crumb{display:flex;align-items:center;overflow-x:auto;white-space:nowrap;color:#666}.crumb .lnk{font-weight:700}
.thumbs{display:grid;grid-template-columns:repeat(4,1fr);gap:6px}.tile{position:relative;aspect-ratio:1;border:0;padding:0;border-radius:6px;overflow:hidden;background:#161616;color:#fff}.tile img{width:100%;height:100%;object-fit:cover}.tile small{position:absolute;left:0;right:0;bottom:0;background:#000a;font-size:10px;white-space:nowrap;overflow:hidden}.tile[data-s]{outline:3px solid #fff;outline-offset:-3px}.tile .dot{position:absolute;left:4px;top:4px}
.meter{display:flex;height:34px;border-radius:20px;background:#1a1a1a;overflow:hidden;margin:12px 0}
#bar{position:fixed;left:0;right:0;bottom:56px;background:#000;border-top:1px solid #444;display:flex;z-index:2;margin-bottom:env(safe-area-inset-bottom)}
#bar button{flex:1;padding:10px 2px;background:none;border:0;color:#fff;font-size:12px}#bar svg{display:block;margin:0 auto 4px}
#find{background:none;border:0;width:44px;height:52px}</style>`);
const main=q('main');
main.insertAdjacentHTML('afterend','<main id="files" hidden></main><main id="access" hidden></main><div id="bar" hidden></div><nav><button data-t="ai" class="on">AI</button><button data-t="files">Files</button><button data-t="access">Access</button></nav>');
q('#more').insertAdjacentHTML('beforebegin',`<button id="find" aria-label="Search" hidden>${ic('<circle cx="10" cy="10" r="7"/><path d="m15 15 6 6"/>')}</button>`);
const box=q('#files'), bar=q('#bar'), menu=q('#menu'), support=q('#openSupport');
const titles={image:'Images',video:'Videos',audio:'Audio files',doc:'Documents',download:'Downloads',apk:'Installation files',zip:'Compressed files',recent:'Recent files',large:'Large files'};
const ext=n=>n.includes('.')?n.split('.').pop().toLowerCase():'';
const kind=n=>/\.(jpe?g|png|gif|webp|bmp|heic)$/i.test(n)?'image':/\.(mp4|mkv|webm|mov|3gp|avi)$/i.test(n)?'video':/\.(mp3|m4a|wav|ogg|flac|aac|opus)$/i.test(n)?'audio':/\.apk$/i.test(n)?'apk':'doc';
const date=t=>new Date(t).toLocaleString([], {day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'});

async function call(op,a={}){
  if(!F){alert('APK app එක ඇතුළේ විතරයි වැඩ කරන්නේ.');return null}
  try{return await F.run({op,...a})}catch(e){if(op!=='thumb')alert(e.message);return null}
}
async function refresh(){try{if(F)st=await F.status()}catch(e){}}
const seen=new IntersectionObserver(list=>list.forEach(async x=>{
  if(!x.isIntersecting)return;const e=x.target;seen.unobserve(e);
  const r=await call('thumb',{path:e.dataset.th});if(r)e.innerHTML=`<img src="${esc(Capacitor.convertFileSrc(r.thumb))}">`+(e.dataset.cap||'');
}),{rootMargin:'200px'});

function open(v){view.y=scrollY;stack.push(view);view=v;sel.clear();selecting=more=false;limit=150;scrollTo(0,0);load()}
function home(){stack=[];view={v:'home'};sel.clear();selecting=false;load()}
window.wntBack=()=>{
  if(!menu.hidden){menu.hidden=true;return true}
  if(!q('#support').hidden){q('#support').hidden=true;return true}
  if(tab!=='files'){if(tab==='ai')return false;show('ai');return true}
  if(selecting){selecting=more=false;sel.clear();render();return true}
  if(view.v==='home'){show('ai');return true}
  view=stack.pop()||{v:'home'};load().then(()=>scrollTo(0,view.y||0));return true;
};
async function load(){
  const v=view;render();
  let r;
  if(v.v==='dir')r=(await call('list',{path:v.path}))?.files;
  else if(v.v==='bin')r=(await call('binlist'))?.files;
  else if(v.v==='fav')r=favs;
  else if(v.v==='dups')r=(await call('dups'))?.files;
  else if(v.v==='cat'||v.v==='search')r=(await call(v.v,{name:v.name}))?.files;
  else if(v.v==='manage'){const s=await call('stats');if(s)v.stats=s}
  if(['dir','bin','fav','dups','cat','search'].includes(v.v))v.items=r||[];
  if(v===view)render();
}
function sorted(){
  let a=(view.items||[]).filter(f=>hidden||view.v==='bin'||!f.name.startsWith('.'));
  if(view.v==='dups'||(view.v==='cat'&&['recent','large'].includes(view.name)))return a;
  const by=view.v==='cat'&&!view.sorted?'date':sort, up=view.v==='cat'&&!view.sorted?false:asc;
  return a.sort((x,y)=>y.dir-x.dir||(by==='size'?x.size-y.size:by==='date'?x.time-y.time:x.name.localeCompare(y.name))*(up?1:-1));
}
const isGrid=()=>grid[view.name||view.v]??['image','video'].includes(view.name);
function item(f,i){
  const k=f.dir?'dir':kind(f.name), pic=!f.dir&&(k==='image'||k==='video'), on=sel.has(f.path)?' data-s':'';
  const icon=f.dir?I.dir:pic||k==='audio'||k==='apk'?I[k]:ext(f.name).slice(0,4).toUpperCase()||I.doc;
  const dot=selecting?'<i class="dot"></i>':'';
  if(isGrid()){const cap=dot+`<small>${esc(f.name)}</small>`;return `<button class="tile" data-i="${i}"${on} ${pic?`data-th="${esc(f.path)}" data-cap="${esc(cap)}"`:''}>${icon}${cap}</button>`}
  return `<button class="row" data-i="${i}"${on}>${dot}<span class="ico" ${pic?`data-th="${esc(f.path)}"`:''}>${icon}</span><span class="t">${esc(f.name)}<small><span>${date(f.time)}</span><b>${f.dir?(f.count??0)+' items':size(f.size)}</b></small></span></button>`;
}
const line=(icon,title,sub,attr)=>`<button class="row" ${attr}><span class="ico">${icon}</span><span class="t">${esc(title)}<small><span>${esc(sub||'')}</span></small></span></button>`;

function menuItems(){
  menu.querySelectorAll('.fm').forEach(b=>b.remove());
  if(tab!=='files')return;
  const list=view.items?['Select','View']:[];
  if(view.v==='dir')list.push('Create folder','Create file');
  if(view.v==='bin')list.push('Empty');else list.push('Recycle bin');
  list.push('Settings');
  list.forEach(t=>{const b=document.createElement('button');b.className='fm';b.textContent=t;b.onclick=()=>action(t);menu.insertBefore(b,support)});
}
function render(){
  menuItems();bar.hidden=true;seen.disconnect();
  if(view.v==='home'){
    box.innerHTML='<div class="big">My Files</div>'+(st.storage?'':line(I.dir,'Allow file access','Tap to open settings','data-a="grant"'))+
    line(I.doc,'Recent files','','data-c="recent"')+'<h3>Categories</h3><div class="grid">'+['image','video','audio','doc','download','apk'].map(c=>`<button data-c="${c}">${I[c]}${titles[c]}</button>`).join('')+'</div><h3>Storage</h3>'+
    line(I.dir,'Internal storage',st.total?size(st.total-st.free)+' / '+size(st.total):'','data-a="int"')+
    line(I.dir,'SD card',st.sd?'':'Not inserted','data-a="sd"')+'<h3>Utilities</h3>'+
    line(I.doc,'Favourites','','data-a="fav"')+line(ic(P.Delete),'Recycle bin','','data-a="bin"')+line(I.doc,'Manage storage','','data-a="manage"');
    return;
  }
  const title=view.title, head=selecting?`<div class="top"><button class="lnk" data-a="All">○ All</button><h2>${sel.size} selected</h2><button class="lnk" data-a="Cancel">Cancel</button></div>`:
    `<div class="top"><button class="lnk" data-a="back" aria-label="Back">${ic(P.back)}</button><h2>${esc(title)}</h2></div>`;
  let crumbs=`<div class="crumb"><button class="lnk" data-a="home">${ic(P.home)}</button>`;
  if(view.v==='dir'){
    const root=st.sd&&view.path.startsWith(st.sd)?st.sd:st.root;let p=root;
    crumbs+=`▸<button class="lnk" data-p="${esc(p)}">${root===st.sd?'SD card':'Internal storage'}</button>`+view.path.slice(root.length).split('/').filter(Boolean).map(n=>`▸<button class="lnk" data-p="${esc(p+='/'+n)}">${esc(n)}</button>`).join('');
  }else crumbs+=`▸<button class="lnk">${esc(title)}</button>`;
  crumbs+='</div>';
  if(view.v==='manage'){
    const s=view.stats, used=st.total-st.free;
    if(!s){box.innerHTML=head+'<p>Calculating…</p>';return}
    const cats=['video','image','apk','doc','audio','zip'].map(c=>[titles[c],s[c]||0,`data-c="${c}"`]);
    const known=cats.reduce((n,c)=>n+c[1],s.bin||0);
    cats.push(['Apps, system & other',Math.max(0,used-known),''],['Recycle bin',s.bin||0,'data-a="bin"']);
    const shade=i=>`hsl(0 0% ${95-i*10}%)`;
    box.innerHTML=head+`<p>Internal storage</p><h1 style="text-align:left">${Math.round(used/st.total*100)}% used</h1><p>${size(used)} / ${size(st.total)}</p><div class="meter">${cats.map((c,i)=>`<i style="width:${c[1]/st.total*100}%;background:${shade(i)}"></i>`).join('')}</div>`+
    cats.map((c,i)=>`<button class="row" ${c[2]}><i class="dot" style="background:${shade(i)}"></i><span class="t">${c[0]}</span><b>${size(c[1])}</b></button>`).join('')+'<h3>Clean up</h3>'+
    line(I.doc,'Duplicate files','Files you have multiple copies of','data-a="dups"')+line(I.doc,'Large files','Files bigger than 25 MB','data-c="large"')+line(I.apk,'Apps','Open Android app settings','data-a="apps"');
    return;
  }
  if(view.v==='settings'){
    box.innerHTML=head+line(I.doc,'Show hidden files',hidden?'On':'Off','data-a="hidden"')+line(I.doc,'Permissions','','data-a="perm"')+line(I.doc,'About','WNT ai STUDIO','')+line(I.doc,'Contact us','visionm48@gmail.com','data-a="mail"');
    return;
  }
  const a=view.items&&sorted();
  box.innerHTML=head+crumbs+(view.v==='bin'?'<p>Recycle bin එකේ දවස් 30කට වඩා තියෙන files ස්ථිරවම delete වෙනවා.</p>':'')+
    (!a?'<p>Loading…</p>':`<div style="text-align:right"><button class="lnk" data-a="sort">Sort: ${view.v==='cat'&&!view.sorted?'date':sort}</button><button class="lnk" data-a="asc">${(view.v==='cat'&&!view.sorted?false:asc)?'↑':'↓'}</button></div>`+
    (a.length?`<div class="${isGrid()?'thumbs':''}">${a.slice(0,limit).map(item).join('')}</div>`:'<p style="text-align:center">No files</p>'));
  box.querySelectorAll('[data-th]').forEach(e=>seen.observe(e));
  const b=selecting?(view.v==='bin'?['Restore','Details','Delete']:more?['Rename','Zip','Unzip','Favourite','Details','Back']:['Move','Copy','Share','Delete','More']):
    clip&&view.v==='dir'?['Paste here','Create folder','Cancel']:[];
  bar.hidden=!b.length;
  bar.innerHTML=b.map(x=>`<button data-a="${x}">${P[x]?ic(P[x]):''}${x}</button>`).join('');
}
addEventListener('scroll',()=>{
  if(tab==='files'&&view.items&&limit<view.items.length&&innerHeight+scrollY>document.body.offsetHeight-600){limit+=150;render()}
});

async function action(x){
  const paths=[...sel], items=view.items||[], one=items.find(f=>f.path===paths[0]), dir=view.path;
  const done=()=>{selecting=more=false;sel.clear();load()};
  if(x==='Cancel'){if(!selecting)clip=null;selecting=more=false;sel.clear();return render()}
  if(x==='Select'){selecting=true;return render()}
  if(x==='All'){const a=sorted();if(sel.size===a.length)sel.clear();else a.forEach(f=>sel.add(f.path));return render()}
  if(x==='More'||x==='Back'){more=x==='More';return render()}
  if(x==='View'){grid[view.name||view.v]=!isGrid();save('grid',grid);return render()}
  if(x==='Recycle bin')return open({v:'bin',title:x});
  if(x==='Settings')return open({v:'settings',title:x});
  if(x==='Empty'){if(confirm('Recycle bin එක සම්පූර්ණයෙන්ම හිස් කරන්නද?')){await call('empty');load()}return}
  if(x==='Create folder'||x==='Create file'){
    const n=prompt(x.slice(7)+' name');
    if(n){await call(x==='Create folder'?'mkdir':'newfile',{path:dir,name:n.trim()});load()}
    return;
  }
  if(x==='Paste here'){const c=clip;clip=null;view.items=null;render();await call(c.op,{path:dir,paths:c.paths});return load()}
  if(!paths.length)return alert('Select items first');
  if(x==='Copy'||x==='Move'){
    clip={op:x.toLowerCase(),paths};selecting=false;sel.clear();
    stack=[{v:'home'}];view={v:'dir',path:st.root,title:'Internal storage'};return load();
  }
  if(x==='Delete'){
    const bin=view.v==='bin';
    if(confirm(bin?`Permanently delete ${paths.length} item(s)?`:`Move ${paths.length} item(s) to Recycle bin?`)){await call(bin?'delete':'trash',{paths});done()}
    return;
  }
  if(x==='Restore'){await call('restore',{paths});return done()}
  if(x==='Share')return call('share',{paths});
  if(x==='Favourite'){
    paths.forEach(p=>{const f=items.find(i=>i.path===p);favs=favs.some(v=>v.path===p)?favs.filter(v=>v.path!==p):[...favs,f]});
    save('favs',favs);if(view.v==='fav')view.items=favs;return done();
  }
  if(x==='Zip'){
    const n=prompt('Zip name','archive');
    if(n&&!n.includes('/')){await call('zip',{path:one.path.slice(0,one.path.lastIndexOf('/')),name:n,paths});done()}
    return;
  }
  if(paths.length>1)return alert('Select one item only');
  if(x==='Details')return alert(`${one.name}\n${one.path}\n${one.dir?(one.count??0)+' items':size(one.size)}\n${date(one.time)}`);
  if(x==='Rename'){const n=prompt('New name',one.name);if(n&&n!==one.name){await call('rename',{path:one.path,name:n.trim()});done()}return}
  if(x==='Unzip'){if(ext(one.name)!=='zip')return alert('Select a .zip file');await call('unzip',{path:one.path});done()}
}

let timer, held=false;
box.addEventListener('contextmenu',e=>{
  const r=e.target.closest('[data-i]');if(!r)return;
  e.preventDefault();held=true;selecting=true;sel.add(sorted()[r.dataset.i].path);render();
});
box.addEventListener('pointerdown',()=>held=false);
box.onclick=e=>{
  const b=e.target.closest('button');if(!b||held)return;
  const d=b.dataset;
  if(d.c)return open({v:'cat',name:d.c,title:titles[d.c]});
  if(d.p)return d.p!==view.path&&open({v:'dir',path:d.p,title:b.textContent});
  if(d.a){
    const a=d.a;
    if(a==='back')return wntBack();
    if(a==='home')return home();
    if(a==='grant')return F?.request({name:'storage'});
    if(a==='apps')return F?.request({name:'apps'});
    if(a==='int')return open({v:'dir',path:st.root,title:'Internal storage'});
    if(a==='sd')return st.sd&&open({v:'dir',path:st.sd,title:'SD card'});
    if(a==='perm')return show('access');
    if(a==='mail')return location.href='mailto:visionm48@gmail.com';
    if(a==='hidden'){hidden=!hidden;save('hidden',hidden);return render()}
    if(a==='sort'){sort={name:'date',date:'size',size:'name'}[sort];view.sorted=true;save('sort',sort);return render()}
    if(a==='asc'){asc=!asc;view.sorted=true;save('asc',asc);return render()}
    if(a==='All'||a==='Cancel')return action(a);
    return open({v:a,title:{bin:'Recycle bin',fav:'Favourites',manage:'Manage storage',dups:'Duplicate files'}[a]});
  }
  if(d.i===undefined)return;
  const f=sorted()[d.i];
  if(selecting){sel.has(f.path)?sel.delete(f.path):sel.add(f.path);render()}
  else if(view.v==='bin'){selecting=true;sel.add(f.path);render()}
  else if(f.dir)open({v:'dir',path:f.path,title:f.name});
  else call('open',{path:f.path});
};
bar.onclick=e=>{const b=e.target.closest('button');if(b)action(b.dataset.a)};
q('#find').onclick=()=>{const n=prompt('Search files');if(n)open({v:'search',name:n,title:'Search: '+n})};

async function access(){
  await refresh();let o={};try{if(O)o=await O.status()}catch(e){}
  const l=[['storage','All files access','Files manager',st.storage],['overlay','Display over other apps','Floating button',o.overlay],
  ['a11y','Accessibility','AI tap / swipe',o.accessibility],['notify','Notifications','Running status',st.notify],
  ['install','Install unknown apps','Open APK files',st.install],['battery','Unrestricted battery','Keep running in background',st.battery],
  ['app','App info','All settings and restricted settings',null]];
  q('#access').innerHTML='<h3>Access</h3>'+l.map(([k,t,d,on])=>row('',t,d+(on==null?'':on?' · Allowed':' · Not allowed'),`data-k="${k}"`)).join('')+'<p>Screen capture: AI Start ඔබන හැම වෙලාවකම Android එකෙන් අහනවා.</p>';
}
q('#access').onclick=e=>{
  const k=e.target.closest('[data-k]')?.dataset.k;if(!k)return;
  if(k==='overlay')O?.openOverlaySettings();else if(k==='a11y')O?.openAccessibilitySettings();else F?.request({name:k});
};

async function show(t){
  tab=t;main.hidden=t!=='ai';box.hidden=t!=='files';q('#access').hidden=t!=='access';
  bar.hidden=true;q('#find').hidden=t!=='files';menuItems();
  document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('on',b.dataset.t===t));
  if(t==='files'){await refresh();load()}
  if(t==='access')access();
}
q('nav').onclick=e=>{const t=e.target.dataset.t;if(t)t==='files'&&tab==='files'?home():show(t)};
document.addEventListener('visibilitychange',async()=>{
  if(document.hidden)return;
  if(tab==='access')access();
  if(tab==='files'&&!selecting){await refresh();load()}
});
})();
