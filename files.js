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
let st={}, view={v:'home'}, stack=[], items=[], sel=new Set(), selecting=false, clip=null, tab='ai';
let sort=get('sort','name'), hidden=get('hidden',false), favs=get('favs',[]);

document.head.insertAdjacentHTML('beforeend',`<style>
body{padding-bottom:80px}svg{width:26px;height:26px;fill:none;stroke:#fff;stroke-width:1.7}
nav{position:fixed;bottom:0;left:0;right:0;display:flex;background:#000;border-top:1px solid #333;z-index:2;padding-bottom:env(safe-area-inset-bottom)}
nav button{flex:1;padding:16px;border:0;background:none;color:#777;font-size:15px}nav button.on{color:#fff;font-weight:700}
.big{text-align:center;font-size:38px;font-weight:700;padding:48px 0}
.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}
.grid button,.row{border:0;background:#111;color:#fff}.grid button{border-radius:16px;padding:24px 2px;font-size:13px}.grid svg,.grid b{display:block;margin:0 auto 8px;height:26px}
.row{display:flex;gap:14px;align-items:center;width:100%;padding:14px 8px;background:none;border-bottom:1px solid #222;text-align:left;font-size:16px;word-break:break-all}
.row img{width:36px;height:36px;object-fit:cover;border-radius:8px}.row>b,.row>svg{width:36px;flex:none}.row span{flex:1}.row small{display:block;color:#888;font-size:12px}.row.sel{background:#fff;color:#000}.sel svg{stroke:#000}.sel small{color:#333}
#bar{position:fixed;left:0;right:0;bottom:56px;background:#000;border-top:1px solid #444;display:flex;overflow-x:auto;margin-bottom:env(safe-area-inset-bottom)}
#bar button{flex:1 0 auto;padding:15px 12px;background:none;border:0;color:#fff;font-size:14px}
#find{background:none;border:0;width:44px;height:52px}</style>`);
const main=q('main');
main.insertAdjacentHTML('afterend','<main id="files" hidden></main><main id="access" hidden></main><div id="bar" hidden></div><nav><button data-t="ai" class="on">AI</button><button data-t="files">Files</button><button data-t="access">Access</button></nav>');
q('#more').insertAdjacentHTML('beforebegin',`<button id="find" aria-label="Search" hidden>${ic('<circle cx="10" cy="10" r="7"/><path d="m15 15 6 6"/>')}</button>`);
const box=q('#files'), bar=q('#bar');

async function run(op,a={}){
  if(!F){alert('APK app එක ඇතුළේ විතරයි වැඩ කරන්නේ.');return null}
  try{return (await F.run({op,...a})).files}catch(e){alert(e.message);return null}
}
async function refresh(){try{if(F)st=await F.status()}catch(e){}}

function open(v){stack.push(view);view=v;sel.clear();selecting=false;load()}
window.wntBack=()=>{
  if(!q('#support').hidden){q('#support').hidden=true;return true}
  if(selecting){selecting=false;sel.clear();render();return true}
  if(tab==='files'&&stack.length){view=stack.pop();load();return true}
  if(tab!=='ai'){show('ai');return true}
  return false;
};
async function load(){
  const v=view; let r=[];
  if(v.v!=='home'){
    box.innerHTML='<p>Loading…</p>';bar.hidden=true;
    r=v.v==='dir'?await run('list',{path:v.path}):v.v==='bin'?await run('binlist'):v.v==='fav'?favs:
      await run(v.v,{name:v.name,path:st.root});
    if(v!==view)return;
  }
  items=r||[];render();
}
function sorted(){
  let a=items.filter(f=>hidden||view.v==='bin'||!f.name.startsWith('.'));
  if(view.v==='dir'||view.v==='bin')a.sort((x,y)=>y.dir-x.dir||(sort==='size'?y.size-x.size:sort==='date'?y.time-x.time:x.name.localeCompare(y.name)));
  return a;
}
const kind=n=>/\.(jpe?g|png|gif|webp|bmp)$/i.test(n)?'image':/\.(mp4|mkv|webm|mov|3gp)$/i.test(n)?'video':/\.(mp3|m4a|wav|ogg|flac|aac)$/i.test(n)?'audio':/\.apk$/i.test(n)?'apk':'doc';
const row=(icon,title,sub,attr)=>`<button class="row" ${attr}>${icon}<span>${esc(title)}<small>${esc(sub||'')}</small></span></button>`;

function render(){
  if(view.v==='home'){
    bar.hidden=true;
    const cats=[['image','Images'],['video','Videos'],['audio','Audio files'],['doc','Documents'],['download','Downloads'],['apk','Installation files']];
    box.innerHTML='<div class="big">My Files</div>'+(st.storage?'':row(I.dir,'Allow file access','Tap to open settings','data-a="grant"'))+
    row(I.doc,'Recent files','','data-c="recent"')+'<h3>Categories</h3><div class="grid">'+cats.map(c=>`<button data-c="${c[0]}">${I[c[0]]}${c[1]}</button>`).join('')+'</div><h3>Storage</h3>'+
    row(I.dir,'Internal storage',st.total?size(st.total-st.free)+' / '+size(st.total):'','data-a="int"')+
    row(I.dir,'SD card',st.sd?'':'Not inserted','data-a="sd"')+'<h3>Utilities</h3>'+
    row(I.doc,'Favourites','','data-a="fav"')+row(I.doc,'Recycle bin','','data-a="bin"')+row(I.doc,'Manage storage','Largest files','data-c="large"');
  }else{
    const a=sorted();
    box.innerHTML=`<h3>${esc(view.title)}</h3>`+(a.length?a.map((f,i)=>row(
      !f.dir&&kind(f.name)==='image'?`<img loading="lazy" src="${esc(Capacitor.convertFileSrc(f.path))}">`:I[f.dir?'dir':kind(f.name)],
      f.name,(f.dir?'Folder':size(f.size))+', '+new Date(f.time).toLocaleDateString(),`data-i="${i}"${sel.has(f.path)?' data-s':''}`)).join(''):'<p>No files here.</p>');
    box.querySelectorAll('[data-s]').forEach(e=>e.classList.add('sel'));
    const b=selecting?(view.v==='bin'?['Restore','Delete','All','Cancel']:['Copy','Move','Delete','Rename','Share','Zip','Unzip','Favourite','Details','All','Cancel']):
      clip&&view.v==='dir'?['Paste here','New folder','Cancel']:view.v==='dir'?['New folder','New file','Select']:a.length?['Select']:[];
    bar.hidden=!b.length;
    bar.innerHTML=b.map(x=>`<button>${x}</button>`).join('');
  }
}

async function action(x){
  const paths=[...sel], one=items.find(f=>f.path===paths[0]), dir=view.path;
  const done=()=>{selecting=false;sel.clear();load()};
  if(x==='Cancel'){if(!selecting)clip=null;selecting=false;sel.clear();return render()}
  if(x==='Select'){selecting=true;return render()}
  if(x==='All'){sorted().forEach(f=>sel.add(f.path));return render()}
  if(x==='New folder'||x==='New file'){
    const n=prompt(x+' name');
    if(n){await run(x==='New folder'?'mkdir':'newfile',{path:dir,name:n.trim()});load()}
    return;
  }
  if(x==='Paste here'){const c=clip;clip=null;box.innerHTML='<p>Working…</p>';bar.hidden=true;await run(c.op,{path:dir,paths:c.paths});return load()}
  if(!paths.length)return alert('Select items first');
  if(x==='Copy'||x==='Move'){
    clip={op:x.toLowerCase(),paths};selecting=false;sel.clear();
    stack=[{v:'home'}];view={v:'dir',path:st.root,title:'Internal storage'};return load();
  }
  if(x==='Delete'){
    const bin=view.v==='bin';
    if(confirm(bin?`Permanently delete ${paths.length} item(s)?`:`Move ${paths.length} item(s) to Recycle bin?`)){await run(bin?'delete':'trash',{paths});done()}
    return;
  }
  if(x==='Restore'){await run('restore',{paths});return done()}
  if(x==='Share')return run('share',{paths});
  if(x==='Favourite'){
    paths.forEach(p=>{const f=items.find(i=>i.path===p);favs=favs.some(v=>v.path===p)?favs.filter(v=>v.path!==p):[...favs,f]});
    localStorage.setItem('favs',JSON.stringify(favs));if(view.v==='fav')items=favs;selecting=false;sel.clear();return render();
  }
  if(x==='Zip'){
    const n=prompt('Zip name','archive');
    if(n&&!n.includes('/')){await run('zip',{path:one.path.slice(0,one.path.lastIndexOf('/')),name:n,paths});done()}
    return;
  }
  if(paths.length>1)return alert('Select one item only');
  if(x==='Details')return alert(`${one.name}\n${one.path}\n${one.dir?'Folder':size(one.size)}\n${new Date(one.time).toLocaleString()}`);
  if(x==='Rename'){const n=prompt('New name',one.name);if(n&&n!==one.name){await run('rename',{path:one.path,name:n.trim()});done()}return}
  if(x==='Unzip'){if(!/\.zip$/i.test(one.name))return alert('Select a .zip file');await run('unzip',{path:one.path});done()}
}

let held=false;
box.addEventListener('contextmenu',e=>{
  const r=e.target.closest('[data-i]');if(!r)return;
  e.preventDefault();held=true;selecting=true;sel.add(sorted()[r.dataset.i].path);render();
});
box.addEventListener('pointerdown',()=>held=false);
box.onclick=e=>{
  const b=e.target.closest('button');if(!b||held)return;
  const d=b.dataset;
  if(d.c)return open({v:'cat',name:d.c,title:{image:'Images',video:'Videos',audio:'Audio files',doc:'Documents',download:'Downloads',apk:'Installation files',recent:'Recent files',large:'Largest files'}[d.c]});
  if(d.a==='grant')return F?.request({name:'storage'});
  if(d.a==='int')return open({v:'dir',path:st.root,title:'Internal storage'});
  if(d.a==='sd')return st.sd&&open({v:'dir',path:st.sd,title:'SD card'});
  if(d.a)return open({v:d.a,title:d.a==='bin'?'Recycle bin':'Favourites'});
  const f=sorted()[d.i];
  if(selecting){sel.has(f.path)?sel.delete(f.path):sel.add(f.path);render()}
  else if(view.v==='bin')alert('Long press to restore or delete.');
  else if(f.dir)open({v:'dir',path:f.path,title:f.name});
  else run('open',{path:f.path});
};
bar.onclick=e=>{if(e.target.tagName==='BUTTON')action(e.target.textContent)};
q('#find').onclick=()=>{const n=prompt('Search files');if(n)open({v:'search',name:n,title:'Search: '+n})};

const menu=q('#menu'), support=q('#openSupport');
[['Sort by name',()=>sort='name'],['Sort by date',()=>sort='date'],['Sort by size',()=>sort='size'],['Show / hide hidden files',()=>hidden=!hidden]].forEach(([t,fn])=>{
  const b=document.createElement('button');b.textContent=t;b.className='fm';b.hidden=true;
  b.onclick=()=>{fn();localStorage.setItem('sort',JSON.stringify(sort));localStorage.setItem('hidden',JSON.stringify(hidden));render()};
  menu.insertBefore(b,support);
});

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
  bar.hidden=true;q('#find').hidden=t!=='files';
  document.querySelectorAll('.fm').forEach(b=>b.hidden=t!=='files');
  document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('on',b.dataset.t===t));
  if(t==='files'){await refresh();load()}
  if(t==='access')access();
}
q('nav').onclick=e=>{if(e.target.dataset.t)show(e.target.dataset.t)};
document.addEventListener('visibilitychange',async()=>{
  if(document.hidden)return;
  if(tab==='access')access();
  if(tab==='files'&&!selecting){await refresh();load()}
});
})();
