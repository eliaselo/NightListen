import*as DB from'./db.js';import{readTags}from'./tags.js';import*as A from'./player.js';import*as VV from'./video.js';import{PAL,KINDS,draw,markUrl,rnd1}from'./art.js';
const V=VV.V;
const $=(q)=>document.querySelector(q),root=$('.nl'),el=A.el;
const esc=(s)=>String(s??'').replace(/[&<>"']/g,(c)=>'&#'+c.charCodeAt(0)+';');
const fmt=(s)=>{s=Math.max(0,Math.floor(s||0));const h=Math.floor(s/3600),m=Math.floor(s/60)%60,x=String(s%60).padStart(2,'0');return h?h+':'+String(m).padStart(2,'0')+':'+x:m+':'+x};
const left=(s)=>{const m=Math.max(1,Math.round(s/60));return m>=60?Math.floor(m/60)+' h '+(m%60?m%60+' min ':'')+'left':m+' min left'};
const uid=()=>Date.now().toString(36)+Math.random().toString(36).slice(2,8);
const many=(n,w)=>n+' '+w+(n===1?'':'s');
/* ---------- icons ---------- */
const I=(p,z=22,f)=>`<svg width="${z}" height="${z}" viewBox="0 0 24 24" ${f?'fill="currentColor"':'fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"'} aria-hidden="true">${p}</svg>`;
const PLAY='<path d="M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5Z"/>',PAUSE='<rect x="5" y="4" width="5" height="16" rx="1"/><rect x="14" y="4" width="5" height="16" rx="1"/>',
HOME='<path d="M3 11 12 3.5 21 11v8.5a1.5 1.5 0 0 1-1.500 1.500H15v-6H9v6H4.500A1.500 1.500 0 0 1 3 19.500Z"/>',NOTE='<path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/>',
HEART='<path d="M19 14c1.5-1.5 3-3.2 3-5.5A5.5 5.5 0 0 0 12 5a5.5 5.5 0 0 0-10 3.5c0 2.3 1.5 4 3 5.500l7 7Z"/>',SPD='<path d="m12 14 4-4M3.3 19a10 10 0 1 1 17.4 0"/>',SLP='<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2 2M5 3 2 6M22 6l-3-3"/>',
QUE='<path d="M3 6h18M3 12h11M3 18h8M17 14l5 3-5 3Z"/>',PLUS='<path d="M12 5v14M5 12h14"/>',X='<path d="M18 6 6 18M6 6l12 12"/>',FIND='<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>',SHUF='<path d="M16 3h5v5M4 20 21 3M21 16v5h-5M15 15l6 6M4 4l5 5"/>',
REP='<path d="m17 2 4 4-4 4M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v1a4 4 0 0 1-4 4H3"/>',ONE=REP+'<path d="M11 10h1v4"/>',BACK='<path d="M3 12a9 9 0 1 0 9-9 9.750 9.750 0 0 0-6.740 2.740L3 8"/><path d="M3 3v5h5"/>',FWD='<path d="M21 12a9 9 0 1 1-9-9c2.520 0 4.930 1 6.740 2.740L21 8"/><path d="M21 3v5h-5"/>',
DOTS='<path d="M12 5h.01M12 12h.01M12 19h.01" stroke-width="3"/>',DOWN='<path d="m5 9 7 7 7-7"/>',LEFT='<path d="m15 5-7 7 7 7"/>',SAVE='<path d="M6 3h12v18l-6-5-6 5Z"/>',TICK='<path d="m5 12 5 5 9-10"/>',SHARE='<path d="M12 15V3M8 7l4-4 4 4M7 11H5v10h14V11h-2"/>',PREV='<path d="M19 20 9 12l10-8ZM5 19V5"/>',NEXT='<path d="m5 4 10 8-10 8ZM19 5v14"/>',FILM='<rect x="2.500" y="5" width="19" height="14" rx="3.500"/><path d="m10 9 5 3-5 3Z"/>',OUT='<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/>';
/* ---------- state ---------- */
const songs=new Map,files=new Map,urls=new Map,covers=new Map,arts=new Map;let lists=[],parts=[],vids=[];
const S={tab:'H',seg:'S',list:null,open:false,sheet:null,q:'',queue:[],qi:-1,from:'My music',shuf:false,rep:0,sleep:null,sleepT:'Sleep',vq:'',vr:null};
const cur=()=>songs.get(A.st.id),playing=()=>!el.paused;
const SP=[.5,.75,.9,1,1.25,1.5,2];
const save=(s)=>DB.put('songs',s).catch(()=>{});
const keep=()=>DB.put('kv',{queue:S.queue,qi:S.qi,from:S.from,shuf:S.shuf,rep:S.rep,rate:A.st.rate,id:A.st.id},'now').catch(()=>{});
const url=(id)=>{if(!urls.has(id)&&files.has(id))urls.set(id,URL.createObjectURL(files.get(id)));return urls.get(id)};
/* covers: the song's own picture, or one drawn for it */
const seed=(id)=>{let h=7;for(const c of id)h=(h*31+c.charCodeAt(0))%9973;return h};
const look=(s)=>{const h=seed(s.id),k=Object.keys(PAL);return{pal:k[h%k.length],kind:KINDS[Math.floor(h/7)%KINDS.length],h}};
function pic(s){if(covers.has(s.id))return covers.get(s.id);if(!arts.has(s.id)){const l=look(s);arts.set(s.id,URL.createObjectURL(new Blob([draw(l.kind,l.pal,l.h%89,360,360)],{type:'image/svg+xml'})))}return arts.get(s.id)}
const tone=(s)=>s.tint?{tint:s.tint,hi:s.hi}:{tint:PAL[look(s).pal][3],hi:PAL[look(s).pal][2]};
const image=(src)=>new Promise((ok,no)=>{const i=new Image;i.onload=()=>ok(i);i.onerror=no;i.src=src});
async function shrink(blob){ // smaller cover, plus the page colour taken from it
 const u=URL.createObjectURL(blob);try{const i=await image(u),n=Math.min(600,Math.min(i.naturalWidth,i.naturalHeight)),c=document.createElement('canvas');c.width=c.height=n;const x=c.getContext('2d',{willReadFrequently:true}),k=n/Math.min(i.naturalWidth,i.naturalHeight),w=i.naturalWidth*k,h=i.naturalHeight*k;x.drawImage(i,(n-w)/2,(n-h)/2,w,h);
  const d=x.getImageData(0,0,n,n).data;let r=0,g=0,b=0,t=0;for(let p=0;p<d.length;p+=404){const v=1+Math.max(d[p],d[p+1],d[p+2])-Math.min(d[p],d[p+1],d[p+2]);r+=d[p]*v;g+=d[p+1]*v;b+=d[p+2]*v;t+=v}r/=t;g/=t;b/=t;const m=Math.max(r,g,b,1),f=(q,z)=>'rgb('+[r,g,b].map((v)=>Math.round(v/m*z+q)).join(' ')+')';
  const out=await new Promise((ok)=>c.toBlob(ok,'image/jpeg',.86));return{blob:out,tint:f(0,78),hi:f(150,95)}}finally{URL.revokeObjectURL(u)}}
/* ---------- adding songs ---------- */
let toastT;function toast(t,stay){const n=$('#toast');n.textContent=t;n.hidden=false;clearTimeout(toastT);if(!stay)toastT=setTimeout(()=>n.hidden=true,4200)}
const length=(blob)=>new Promise((ok)=>{const a=document.createElement('audio'),u=URL.createObjectURL(blob);let t;const end=(v)=>{clearTimeout(t);a.onerror=a.onloadedmetadata=null;a.removeAttribute('src');a.load();URL.revokeObjectURL(u);ok(v)};t=setTimeout(()=>end(0),6000);a.preload='metadata';a.muted=true;a.onloadedmetadata=()=>end(Number.isFinite(a.duration)?a.duration:0);a.onerror=()=>end(-1);a.src=u;a.load()});
let adding=false;
async function add(list){
 const fs=[...list];if(!fs.length||adding)return;adding=true;navigator.storage?.persist?.().catch(()=>{});
 let ok=0,dup=0;const bad=[];let full=false,n=0;
 for(const f of fs){n++;toast(fs.length>1?`Adding ${n} of ${fs.length}`:'Adding your song',true);
  if([...songs.values()].some((s)=>s.file===f.name&&s.size===f.size)){dup++;continue}
  try{const type=f.type||({mp3:'audio/mpeg',m4a:'audio/mp4',aac:'audio/aac',wav:'audio/wav',flac:'audio/flac'}[f.name.split('.').pop().toLowerCase()]||'');
   const len=await length(f.slice(0,f.size,type));if(len<0){bad.push(f.name);continue}
   const t=await readTags(f);let c=null;if(t.cover)try{c=await shrink(t.cover)}catch(_){}
   const s={id:uid(),file:f.name,size:f.size,t:t.title,by:t.artist||'',al:t.album||'',len,added:Date.now(),last:0,pos:0,fav:false,tint:c?.tint,hi:c?.hi};
   const blob=f.slice(0,f.size,type);
   await DB.write((a,b,d)=>{a.put(s);b.put(blob,s.id);if(c)d.put(c.blob,s.id)},'songs','files','covers');
   // use the stored copy, not the picked file, which iOS may take away
   files.set(s.id,await DB.get('files',s.id));if(c)covers.set(s.id,URL.createObjectURL(c.blob));songs.set(s.id,s);ok++;render();
  }catch(e){if(/quota/i.test(e?.name+e?.message)){full=true;break}bad.push(f.name)}}
 adding=false;render();
 toast([ok?many(ok,'song')+' added.':'',dup?many(dup,'song')+(dup===1?' was':' were')+' already here.':'',full?'This phone is out of space, so the rest were not added.':'',bad.length?(bad.length===1?bad[0]+' can’t be played on this phone.':many(bad.length,'file')+' can’t be played on this phone.'):''].filter(Boolean).join(' ')||'Nothing was added.');
}
/* ---------- playing ---------- */
function start(id,at){const s=songs.get(id);if(!s||!url(id))return;if(cur()&&cur()!==s)note();const go=at??(s.len>600&&s.pos<s.len-15?s.pos:0);A.load(id,url(id),go);s.last=Date.now();s.pos=go;save(s);meta(s);keep()}
function playList(ids,i=0,from='My music',{open=true,at,shuffle=false}={}){if(!ids.length)return;
 let q=ids.slice();if(shuffle){q=mix(q);i=0;S.shuf=true}else if(S.shuf&&q.length>1){const f=q[i];q=[f,...mix(q.filter((_,k)=>k!==i))];i=0}
 S.queue=q;S.qi=i;S.from=from;if(open)S.open=true;S.sheet=null;start(q[i],at);A.play();render()}
const mix=(l)=>{l=l.slice();for(let i=l.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[l[i],l[j]]=[l[j],l[i]]}return l};
function toggle(){if(!cur())return;playing()?A.pause():A.play();render()}
function step(n){if(!S.queue.length)return;if(n<0&&el.currentTime>4){A.seek(0);tick();return}
 const on=playing()||A.st.want;S.qi=(S.qi+n+S.queue.length)%S.queue.length;start(S.queue[S.qi],0);if(on)A.play();render()}
function ended(){const s=cur();
 if(S.sleep==='song'){S.sleep=null;A.pause();A.restart();if(s){s.pos=0;save(s)}render();return}
 if(S.rep===2){A.restart();return}
 if(s){s.pos=0;save(s)}
 if(S.qi+1<S.queue.length||S.rep===1){S.qi=(S.qi+1)%S.queue.length;start(S.queue[S.qi],0);A.play();render()}
 else{A.pause();A.restart();render()}}
let noted=0;function note(){const s=cur();if(!s||el.readyState<1)return;s.pos=el.currentTime;noted=Date.now();save(s)}
A.on({
 ended,paused:()=>{note();render()},state:()=>{render();session()},
 meta:(d)=>{const s=cur();if(s&&d&&Math.abs(s.len-d)>1){s.len=d;save(s)}render();session()},
 // iOS shows next/previous only if these are set again once sound has started
 playing:()=>{VV.pause();controls();session();render()},
 time:()=>{if(Date.now()-noted>5000&&playing())note();if(typeof S.sleep==='number'&&Date.now()>=S.sleep){S.sleep=null;A.pause();toast('Sleep timer: stopped');render()}tick()},
 reload:async(id,at)=>{const b=await DB.get('files',id).catch(()=>null);if(!b||A.st.id!==id)return;const{a,b:z,want}=A.st;URL.revokeObjectURL(urls.get(id));urls.delete(id);files.set(id,b);A.load(id,url(id),at);A.part(a,z);A.keepTry();if(want)A.play()},
 broken:(id)=>{A.pause();toast((songs.get(id)?.t||'This song')+' can’t be played on this phone.');render()}});
/* lock screen */
const MS=navigator.mediaSession;let shown='';
function controls(){if(!MS)return;const h={play:()=>{A.play()},pause:()=>A.pause(),previoustrack:()=>step(-1),nexttrack:()=>step(1),seekto:(e)=>{A.seek(e.seekTime);session()},seekbackward:null,seekforward:null};for(const k in h)try{MS.setActionHandler(k,h[k])}catch(_){}}
function session(){if(!MS)return;MS.playbackState=playing()?'playing':'paused';const d=A.dur();if(d)try{MS.setPositionState({duration:d,position:Math.min(d,Math.max(0,el.currentTime)),playbackRate:A.st.rate})}catch(_){}}
const jpg=new Map;async function art512(s){if(!jpg.has(s.id)){const i=await image(pic(s)),c=document.createElement('canvas');c.width=c.height=512;c.getContext('2d').drawImage(i,0,0,512,512);if(jpg.size>12)jpg.clear();jpg.set(s.id,c.toDataURL('image/jpeg',.85))}return jpg.get(s.id)}
async function meta(s){if(!MS||!window.MediaMetadata)return;shown=s.id;const m={title:s.t,artist:s.by||'NightListen',album:s.al};const set=(src)=>MS.metadata=new MediaMetadata({...m,artwork:src?[{src,sizes:'512x512',type:'image/jpeg'}]:[]});
 set(jpg.get(s.id));try{const src=await art512(s);if(shown===s.id)set(src);const n=songs.get(S.queue[S.qi+1]);if(n)art512(n).catch(()=>{})}catch(_){}}
/* ---------- pages ---------- */
const byNew=()=>[...songs.values()].sort((a,b)=>b.added-a.added),byName=(l)=>l.sort((a,b)=>a.t.localeCompare(b.t));
const mark='<img class="mk" alt="NightListen" src="'+markUrl+'">',top=(t,x)=>`<div class="top"><h1>${t}</h1>${x}</div>`;
const pp=(on,z)=>I(on?PAUSE:PLAY,z,1);
const row=(s,ctx)=>`<div class="line"><button class="it" data-cur="${s===cur()}" data-act="song" data-id="${s.id}" data-ctx="${ctx}"><img alt="" loading="lazy" src="${pic(s)}"><span class="tx"><b>${esc(s.t)}</b><small>${esc(s.by||s.al||'My song')}</small></span><time>${s.len?fmt(s.len):''}</time></button><button class="ib dots" data-act="menu" data-id="${s.id}" aria-label="More for ${esc(s.t)}">${I(DOTS,22)}</button></div>`;
const quad=(l)=>{const p=l.songs.map((i)=>songs.get(i)).filter(Boolean).slice(0,3).map(pic);if(!p.length)return`<span class="newl">${I(NOTE,34)}</span>`;return`<span class="quad${p.length<3?' one':''}">${(p.length<3?p.slice(0,1):p).map((x)=>`<img alt="" src="${x}">`).join('')}</span>`};
const pl=(l,c='')=>`<button class="${c}" data-act="list" data-id="${l.id}">${quad(l)}<b>${esc(l.name)}</b><small>${many(l.songs.length,'song')}</small></button>`;
const pt=(p,w)=>{const s=songs.get(p.song);if(!s)return'';return`<button class="pt"${w?' style="width:100%"':''} data-act="part" data-id="${p.id}"><img alt="" src="${pic(s)}"><span><b>${esc(p.name)}</b><small>${esc(s.t)}</small></span><span class="bar"><i style="left:${p.a/s.len*100}%;width:${(p.b-p.a)/s.len*100}%"></i></span><time>${fmt(p.a)} to ${fmt(p.b)}</time></button>`};
const addBtn=`<button class="pill" data-act="add">${I(PLUS,20)}Add songs</button>`;
const empty=()=>`<div class="empty">${mark}<h2>Add your first songs</h2><p>Choose music files from this phone, iCloud Drive or Google Drive. They stay on your phone.</p><button class="cta" data-act="add">${I(PLUS,22)}Add songs</button><p>Songs inside Apple Music or Spotify can’t be added. They belong to those apps.</p></div>`;
function home(){
 const hr=new Date().getHours(),hi=hr<5?'Good night':hr<12?'Good morning':hr<18?'Good afternoon':'Good evening',all=[...songs.values()];
 if(!all.length)return top(hi,'')+empty()+watched();
 const pos=(s)=>s===cur()&&el.readyState?el.currentTime:s.pos;
 let cont=all.filter((s)=>s===cur()||s.pos>15&&s.len-s.pos>15).sort((a,b)=>b.last-a.last).slice(0,5);
 const rec=all.filter((s)=>s.last&&!cont.includes(s)).sort((a,b)=>b.last-a.last).slice(0,6);
 const big=(s)=>{const live=s===cur()&&playing();return`<div class="big"><img alt="" src="${pic(s)}"><button class="open" aria-label="Open ${esc(s.t)}" data-act="resume" data-id="${s.id}"></button><div class="in"><div class="tx"><h2>${esc(s.t)}</h2><small>${s.by?esc(s.by)+', ':''}${left(s.len-pos(s))}</small><div class="bar"><i style="width:${s.len?(pos(s)/s.len*100).toFixed(1):0}%"></i></div></div><button class="go" aria-label="${live?'Pause':'Play'} ${esc(s.t)}" data-act="here" data-id="${s.id}">${pp(live,24)}</button></div></div>`};
 return top(hi,mark)+(cont.length?`<p class="lead">Continue listening</p><div class="row" data-keep="cont">${cont.map(big).join('')}</div>`:'')
 +(rec.length?`<div class="tiles">${rec.map((s)=>`<button class="tile" data-act="song" data-id="${s.id}" data-ctx="one"><img alt="" src="${pic(s)}"><span><b>${esc(s.t)}</b></span></button>`).join('')}</div>`:'')
 +(parts.length?`<h3>Parts you repeat</h3><div class="row" data-keep="parts">${parts.map((p)=>pt(p)).join('')}</div>`:'')
 +(lists.length?`<h3>Your playlists</h3><div class="row" data-keep="lists">${lists.map((l)=>pl(l,'sq')).join('')}</div>`:'')
 +watched()+`<h3>Just added</h3><div class="row" data-keep="new">${byNew().slice(0,10).map((s)=>`<button class="sq" data-act="song" data-id="${s.id}" data-ctx="new"><img alt="" src="${pic(s)}"><b>${esc(s.t)}</b><small>${esc(s.by||'My song')}</small></button>`).join('')}</div>`}
const two=(c)=>`<div class="two"><button data-act="all" data-ctx="${c}">${I(PLAY,18,1)}Play all</button><button data-act="mix" data-ctx="${c}">${I(SHUF,20)}Shuffle</button></div>`;
const listOf=(ctx)=>{if(ctx==='S'){const q=S.q.trim().toLowerCase();return byName([...songs.values()]).filter((s)=>!q||(s.t+' '+s.by+' '+s.al).toLowerCase().includes(q))}if(ctx==='F')return byName([...songs.values()].filter((s)=>s.fav));if(ctx==='new')return byNew();const l=lists.find((x)=>x.id===ctx);return l?l.songs.map((i)=>songs.get(i)).filter(Boolean):[]};
const nameOf=(ctx)=>ctx==='F'?'Favourites':ctx==='new'?'Just added':lists.find((x)=>x.id===ctx)?.name||'My music';
function found(){const l=listOf('S');return(l.length?(S.q?'':two('S'))+l.map((s)=>row(s,'S')).join(''):`<p class="none">No song matches “${esc(S.q)}”.</p>`)}
function music(){
 if(S.list){const l=lists.find((x)=>x.id===S.list);if(l){const g=listOf(l.id);return`<button class="back" data-act="unlist">${I(LEFT,20)}Playlists</button>`+top(esc(l.name),`<button class="ib" data-act="listmenu" aria-label="Playlist options">${I(DOTS,24)}</button>`)+(g.length?two(l.id)+g.map((s)=>row(s,l.id)).join(''):'<p class="none">This playlist is empty.</p>')+`<button class="cta" style="margin-top:20px" data-act="fill">${I(PLUS,22)}Choose songs</button>`}S.list=null}
 if(!songs.size)return top('Music','')+empty();
 const chip=(k,t)=>`<button data-on="${S.seg===k}" data-act="seg" data-id="${k}">${t}</button>`;
 let h=top('Music',addBtn)+`<div class="chips">${chip('S','Songs')}${chip('F','Favourites')}${chip('P','Playlists')}${chip('A','A-B')}</div>`;
 if(S.seg==='S')h+=`<label class="find" style="margin:16px 0 0">${I(FIND,22)}<input id="find" type="search" enterkeyhint="search" autocomplete="off" placeholder="Find a song or artist" value="${esc(S.q)}"></label><div id="found">${found()}</div><p class="foot">${many(songs.size,'song')}, ${size([...songs.values()].reduce((a,s)=>a+s.size,0))} on this phone</p>`;
 if(S.seg==='F'){const l=listOf('F');h+=l.length?two('F')+l.map((s)=>row(s,'F')).join(''):'<p class="none">Tap the heart on a song to keep it here.</p>'}
 if(S.seg==='P')h+=`<div class="grid"><button data-act="newlist"><span class="newl">${I(PLUS,36)}</span><b>New playlist</b></button>${lists.map((l)=>pl(l)).join('')}</div>`;
 if(S.seg==='A')h+=parts.length?`<div style="display:grid;gap:12px;margin-top:20px">${parts.map((p)=>`<div class="line" style="gap:4px">${pt(p,1)}<button class="ib dots" data-act="partmenu" data-id="${p.id}" aria-label="More for ${esc(p.name)}">${I(DOTS,22)}</button></div>`).join('')}</div>`:'<p class="none">Play a song, tap Set A and Set B, then Save. The part stays here.</p>';
 return h}
/* ---------- YouTube ---------- */
const thumb=(v)=>'https://i.ytimg.com/vi/'+(v.pic||v.id)+'/mqdefault.jpg',keyOf=(v)=>v.id||v.list,vlen=(v)=>v.live?'Live':v.list?'Playlist':v.len?fmt(v.len):'';
const seen=()=>vids.slice().sort((a,b)=>b.last-a.last);
const watched=()=>vids.length?`<h3>Videos you watched</h3><div class="row" data-keep="vids">${seen().slice(0,10).map((v)=>`<button class="wide" data-act="video" data-id="${keyOf(v)}"><img alt="" loading="lazy" src="${thumb(v)}"><b>${esc(v.t||'YouTube video')}</b><small>${esc(v.by||'YouTube')}</small></button>`).join('')}</div>`:'';
const vrow=(v,x)=>`<div class="line"><button class="it v" data-cur="${!!V.cur&&keyOf(V.cur)===keyOf(v)}" data-act="video" data-id="${keyOf(v)}"><img alt="" loading="lazy" src="${thumb(v)}"><span class="tx"><b>${esc(v.t||'YouTube video')}</b><small>${esc([v.by,vlen(v)].filter(Boolean).join(', '))}</small></span></button>${x?`<button class="ib dots" data-act="forget" data-id="${keyOf(v)}" aria-label="Remove ${esc(v.t)} from this list">${I(X,20)}</button>`:''}</div>`;
const WHY={nokey:'Search isn’t switched on yet. You can still paste a YouTube link above.',key:'Search isn’t set up correctly yet. You can still paste a YouTube link above.',limit:'Today’s YouTube searches are used up. They start again tomorrow. You can still paste a YouTube link above.',net:'No internet, so YouTube can’t be searched now.',youtube:'YouTube didn’t answer. Try again in a moment.'};
function video(){const r=S.vr;
 return(V.cur?'<div style="height:16px"></div>':top('Video',''))+`<div class="find"><span>${I(FIND,22)}</span><input id="vfind" type="search" enterkeyhint="search" autocomplete="off" aria-label="Search YouTube or paste a link" placeholder="Search or paste link" value="${esc(S.vq)}"><button class="vgo" data-act="vsearch">Search</button></div>`
 +(r?(r.busy?'<p class="none" role="status">Searching YouTube…</p>':r.err?`<p class="none">${WHY[r.err]||WHY.youtube}</p>`+(r.err==='net'?'':`<a class="pill out" target="_blank" rel="noopener" href="https://www.youtube.com/results?search_query=${encodeURIComponent(r.q)}">${I(OUT,20)}Search on YouTube’s site</a>`):r.items.length?`<button class="back" style="margin:0 0 4px -6px!important" data-act="vclear">${I(LEFT,20)}Back to your videos</button>`+r.items.map((v)=>vrow(v)).join(''):`<p class="none">No video matches “${esc(r.q)}”.</p>`):'')
 +(!r||r.err?(vids.length?'<h3 style="margin-top:14px">Videos you watched</h3>'+seen().map((v)=>vrow(v,1)).join(''):r?'':'<p class="none">Find sermons, worship and music on YouTube. Videos play while the screen is on, and stop when the phone locks.</p>'):'')}
function vbar(){const v=V.cur;if(!v)return'';const{a,b}=V;
 return`<div class="vt"><div class="tx"><b>${esc(v.t||'YouTube video')}</b><small>${esc(v.by||'')}</small></div><button class="ib" aria-label="Close the video" data-act="vclose">${I(X,24)}</button></div>`
 +(V.err?`<p class="verr">${V.err}</p><a class="pill out" target="_blank" rel="noopener" href="https://www.youtube.com/${v.list?'playlist?list='+v.list:'watch?v='+v.id}">${I(OUT,20)}Open in YouTube</a>`
 :`<div class="ab vab">${sk('Back','vback',BACK,20)}<button class="${a!=null?'ch':''}" data-act="vA">${a!=null?'A '+fmt(a):'Set A'}</button><button class="${b!=null?'ch':''}" data-act="vB">${b!=null?'B '+fmt(b):'Set B'}</button>${a!=null?`<button class="clr" aria-label="Clear A and B" data-act="vclr">${I(X,18)}</button>`:`<button class="spd" aria-label="Speed ${V.rate}x" data-act="vspeed">${V.rate}x</button>`}${sk('Forward','vfwd',FWD,20)}</div>`)}
const keepV=()=>DB.put('kv',vids,'videos').catch(()=>{});
async function watch(v,fresh){
 let x=vids.find((o)=>keyOf(o)===keyOf(v));if(x)Object.assign(x,v.t?{t:v.t,by:v.by,len:v.len??x.len,live:v.live}:{});else vids.push(x={pos:0,...v});x.last=Date.now();vids=seen().slice(0,60);keepV();
 A.pause();S.tab='V';S.open=false;S.sheet=null;const p=VV.open(x,!x.live&&!x.list&&x.len>600&&x.pos<x.len-15?x.pos:0);render();$('#page').scrollTop=0;
 if(!x.t)try{const r=await fetch('api/info?'+new URLSearchParams(x.id?{v:x.id}:{list:x.list}));if(r.ok){const j=await r.json();x.t=j.t;x.by=j.by;if(x.list)x.pic=j.pic;keepV();render()}}catch(_){}
 return p}
let asked=0;async function vsearch(){const q=S.vq.trim();if(!q)return;const l=VV.link(q);$('#vfind')?.blur();typing=false;if(l){S.vq='';S.vr=null;watch(l);return}
 const n=++asked;S.vr={q,busy:true};render();let r;try{const a=await fetch('api/search?'+new URLSearchParams({q}));const j=await a.json();r=a.ok?{q,items:j.items}:{q,err:j.error}}catch(_){r={q,err:navigator.onLine===false?'net':'youtube'}}
 if(n!==asked)return;S.vr=r;render();if(S.tab==='V')$('#page').scrollTop=0}
let vnoted=0;const vnote=()=>{const v=V.cur;if(!v||v.list||V.err)return;const t=VV.time(),d=VV.len();if(d)v.len=d;if(t){v.pos=d&&t>d-15?0:t;vnoted=Date.now();keepV()}};
VV.hook({playing:()=>{A.pause();if(S.tab!=='V'||document.hidden)VV.pause()},state:(s)=>{if(s===0||s===2)vnote();render()},
 time:()=>{if(Date.now()-vnoted>5000)vnote();if(typeof S.sleep==='number'&&Date.now()>=S.sleep){S.sleep=null;VV.pause();render()}}});
const size=(b)=>b>1e9?(b/1e9).toFixed(1)+' GB':Math.max(1,Math.round(b/1e6))+' MB';
const sk=(n,act,ic,z)=>`<button class="ib sk" aria-label="${n} 10 seconds" data-act="${act}">${I(ic,z)}<span>10 s</span></button>`;
function mini(){const s=cur();if(!s)return'';return`<div class="mini"><img alt="" src="${pic(s)}"><button class="mo" data-act="open"><b>${esc(s.t)}</b><small data-t="mini"></small></button>${sk('Back','back',BACK,20)}<button class="ib" aria-label="${playing()?'Pause':'Play'}" data-act="toggle">${pp(playing(),26)}</button>${sk('Forward','fwd',FWD,20)}</div>`}
const tool=(act,ic,t,on)=>`<button data-on="${!!on}" data-act="${act}">${I(ic,22)}<span>${t}</span></button>`;
function player(){const s=cur();if(!s||!S.open)return'';const{a,b}=A.st;
 return`<div class="hd"><button class="ib" aria-label="Close the player" data-act="close">${I(DOWN,26)}</button><p>${esc(S.from)}</p><button class="ib" aria-label="More" data-act="menu" data-id="${s.id}">${I(DOTS,24)}</button></div>
<div class="art"><div class="ring"><img class="disc" alt="" src="${pic(s)}" draggable="false"><svg viewBox="0 0 340 340" aria-hidden="true"><path class="r0"/><path class="rab"/><path class="r1"/></svg></div></div>
<div class="meta"><div class="tx"><h2>${esc(s.t)}</h2><p>${esc(s.by||s.al)}</p></div><button class="ib fav" data-on="${s.fav}" aria-pressed="${s.fav}" aria-label="Favourite" data-act="fav">${I(HEART,26)}</button></div>
<div class="seek"><div class="rail"><i class="band"></i><i class="fill"></i></div><i class="knob"></i><input id="pos" type="range" min="0" max="${s.len||1}" step="0.5" aria-label="Position"></div><div class="times"><span data-t="at"></span><span>${fmt(s.len)}</span></div>
<div class="keys"><button class="ib" aria-label="Previous" data-act="prev">${I(PREV,26)}</button>${sk('Back','back',BACK,24)}<button class="play" aria-label="${playing()?'Pause':'Play'}" data-act="toggle">${pp(playing(),30)}</button>${sk('Forward','fwd',FWD,24)}<button class="ib" aria-label="Next" data-act="next">${I(NEXT,26)}</button></div>
<div class="ab"><button class="${a!=null?'ch':''}" data-act="setA">${a!=null?'A '+fmt(a):'Set A'}</button><button class="${b!=null?'ch':''}" data-act="setB">${b!=null?'B '+fmt(b):'Set B'}</button>${a!=null?`<button class="clr" aria-label="Clear A and B" data-act="clr">${I(X,18)}</button>`:''}${b!=null?`<button class="mid" data-act="savepart">${I(SAVE,18)}Save</button>`:`<button data-act="speed">${I(SPD,20)}${A.st.rate}x</button>`}</div>
<div class="tl">${b!=null?tool('speed',SPD,A.st.rate+'x',A.st.rate!==1):''}${tool('sleep',SLP,S.sleep?S.sleepT:'Sleep',S.sleep)}${tool('shuf',SHUF,'Shuffle',S.shuf)}${tool('rep',S.rep===2?ONE:REP,['Repeat','Repeat all','Repeat song'][S.rep],S.rep)}${tool('queue',QUE,'Queue')}</div>`}
/* sheets: {h:title, p:text, o:[{t,sel,go,danger}]} or a form {h, form:value, ph, go} */
function sheet(){const s=S.sheet;if(!s)return'';
 return`<button class="shade" aria-label="Close" data-act="unsheet"></button><div class="sheet${s.form!=null?' form':''}" role="dialog" aria-label="${esc(s.h)}"><h3>${esc(s.h)}</h3>${s.p?`<p>${esc(s.p)}</p>`:''}${s.form!=null?`<div class="row1"><input class="txt" id="name" maxlength="60" autocomplete="off" placeholder="${esc(s.ph)}" value="${esc(s.form)}"><button class="save" data-act="form">Save</button></div>`:''}${(s.o||[]).map((o,i)=>`<button data-act="opt" data-id="${i}" data-on="${!!o.sel}" class="${o.danger?'danger':''}"><span>${esc(o.t)}</span>${o.sel?I(TICK,22):''}</button>`).join('')}</div>`}
const ask=(x)=>{const h=S.sheet?.h;S.sheet=x;render();if(h!==x.h)$('.sheet').classList.add('rise');if(x.form!=null){const n=$('#name');n.focus({preventScroll:true});n.select()}};
/* ---------- drawing ---------- */
const was={};function put(q,h,n){if(was[q]===h)return;was[q]=h;const e=$(q);e.hidden=!h;if(n)n(e);
 const f=document.activeElement,k=f&&e.contains(f)?f.dataset.act:null,id=f?.dataset?.id,rows={};e.querySelectorAll('[data-keep]').forEach((r)=>rows[r.dataset.keep]=r.scrollLeft);
 e.innerHTML=h;e.querySelectorAll('[data-keep]').forEach((r)=>r.scrollLeft=rows[r.dataset.keep]||0);
 if(k)[...e.querySelectorAll('[data-act="'+k+'"]')].find((b)=>b.dataset.id===id)?.focus({preventScroll:true})}
let typing=false;const main=$('main');
function render(){
 if(!typing)put('#page',S.tab==='H'?home():S.tab==='V'?video():music());
 $('#vid').hidden=!(S.tab==='V'&&V.cur);$('#yt-box').hidden=!!V.err;main.dataset.vid=!$('#vid').hidden;put('#vbar',vbar());
 put('#mini',mini());put('#nav',['H','M','V'].map((k)=>`<button data-on="${S.tab===k}" data-act="tab" data-id="${k}">${I({H:HOME,M:NOTE,V:FILM}[k],24)}<span>${{H:'Home',M:'Music',V:'Video'}[k]}</span></button>`).join(''));
 const p=$('#player'),up=S.open&&!!cur();if(up&&p.hidden)p.classList.add('rise');put('#player',player());$('#under').inert=up||!!S.sheet;p.inert=!!S.sheet;
 put('#sheet',sheet());tick()}
const f1=(x)=>x.toFixed(1),calm=matchMedia('(prefers-reduced-motion: reduce)');let bars=[],barsOf='',drag=false,sliding=null;
function tick(){const s=cur();if(!s||document.hidden)return;const d=s.len||A.dur()||1,t=sliding??(el.readyState?el.currentTime:s.pos),q=Math.min(1,t/d),{a,b}=A.st,set=(n,v)=>root.style.setProperty(n,v),c=tone(s);
 set('--tint',c.tint);set('--hi',c.hi);set('--p',(q*100).toFixed(2)+'%');const ab=a!=null,Ax=ab?a/d:0,Bx=ab?(b??Math.max(t,a+1))/d:0;set('--a',Ax*100+'%');set('--w',Math.max(0,Bx-Ax)*100+'%');
 const T=(k,v)=>{const e=$('[data-t="'+k+'"]');if(e&&e.textContent!==v)e.textContent=v};T('mini',fmt(t)+(s.len?' of '+fmt(s.len):''));T('at',fmt(t));
 const r=$('#pos');if(r){if(sliding==null)r.value=t;r.setAttribute('aria-valuetext',fmt(t)+' of '+fmt(d))}
 if(!S.open)return;if(barsOf!==s.id){barsOf=s.id;const g=rnd1(seed(s.id)+9),i=seed(s.id);bars=Array.from({length:96},(_,j)=>.3+.35*Math.abs(Math.sin(j*.19+i))+.35*g())}
 const o=['','',''],live=playing()&&!calm.matches,z=Date.now()/130;for(let i=0;i<96;i++){const f=i/96,near=Math.max(0,1-Math.abs(f-q)*14);let h=bars[i];if(live)h=Math.min(1.15,h*(.86+.14*Math.sin(z+i*1.7))+near*.3*Math.abs(Math.sin(z*1.3+i)));const g=f<=q?2:ab&&f>=Ax&&f<=Bx?1:0,n=f*2*Math.PI-Math.PI/2,x=Math.cos(n),y=Math.sin(n),r2=139+h*27;o[g]+='M'+f1(170+x*136)+' '+f1(170+y*136)+'L'+f1(170+x*r2)+' '+f1(170+y*r2)}
 ['.r0','.rab','.r1'].forEach((k,i)=>$('#player '+k)?.setAttribute('d',o[i]))}
setInterval(()=>{if(S.open&&playing()&&!document.hidden)tick()},100);
/* ---------- actions ---------- */
const closeSheet=()=>{S.sheet=null;render()},opt=(t,go,x)=>({t,go,...x});
function songMenu(s){const l=S.list&&!S.open&&S.tab==='M'?lists.find((x)=>x.id===S.list):null;
 ask({h:s.t,o:[opt('Play next',()=>{if(!S.queue.length){playList([s.id],0,'My music',{open:false});return}S.queue.splice(S.qi+1,0,s.id);keep();closeSheet();toast('Plays next')}),opt(s.fav?'Remove from favourites':'Add to favourites',()=>{fav(s);closeSheet()}),opt('Add to a playlist',()=>pick(s)),opt('Change the name',()=>ask({h:'Song name',form:s.t,ph:'Name',go:(v)=>{s.t=v;save(s);if(s===cur())meta(s);closeSheet()}})),
 ...(l?[opt('Take out of '+l.name,()=>{l.songs=l.songs.filter((i)=>i!==s.id);DB.put('lists',l);closeSheet()})]:[]),opt('Delete from NightListen',()=>ask({h:'Delete this song?',p:s.t+' will leave this app. A copy you keep somewhere else is not touched.',o:[opt('Delete',()=>remove(s),{danger:1}),opt('Keep it',closeSheet)]}),{danger:1})]})}
const fav=(s)=>{s.fav=!s.fav;save(s)};
function pick(s){ask({h:'Add to a playlist',o:[opt('New playlist',()=>newList([s.id])),...lists.map((l)=>opt(l.name,()=>{if(!l.songs.includes(s.id)){l.songs.push(s.id);DB.put('lists',l)}closeSheet();toast('Added to '+l.name)},{sel:l.songs.includes(s.id)}))]})}
function newList(ids=[]){ask({h:'New playlist',form:'',ph:'Playlist name',go:(v)=>{const l={id:uid(),name:v,songs:ids};lists.push(l);DB.put('lists',l);S.sheet=null;if(!ids.length){S.tab='M';S.seg='P';S.list=l.id;fill(l)}else{render();toast('Added to '+v)}}})}
function fill(l){ask({h:'Choose songs',p:'Tap every song you want in '+l.name+'.',o:byName([...songs.values()]).map((s)=>opt(s.t,()=>{l.songs=l.songs.includes(s.id)?l.songs.filter((i)=>i!==s.id):[...l.songs,s.id];DB.put('lists',l);const e=$('.sheet').scrollTop;fill(l);$('.sheet').scrollTop=e},{sel:l.songs.includes(s.id)}))})}
async function remove(s){
 if(s===cur()){A.pause();const n=S.queue.length>1?S.queue[(S.qi+1)%S.queue.length]:null;S.queue=S.queue.filter((i)=>i!==s.id);if(n&&n!==s.id){S.qi=S.queue.indexOf(n);start(n,0)}else{A.st.id=null;el.removeAttribute('src');el.load();S.qi=-1;S.open=false}}
 else{const c=S.queue[S.qi];S.queue=S.queue.filter((i)=>i!==s.id);S.qi=S.queue.indexOf(c)}
 songs.delete(s.id);files.delete(s.id);URL.revokeObjectURL(urls.get(s.id));urls.delete(s.id);
 lists.forEach((l)=>l.songs=l.songs.filter((i)=>i!==s.id));const gone=parts.filter((p)=>p.song===s.id);parts=parts.filter((p)=>p.song!==s.id);
 closeSheet();keep();await DB.write((a,b,c,d,e)=>{a.delete(s.id);b.delete(s.id);c.delete(s.id);lists.forEach((l)=>d.put(l));gone.forEach((p)=>e.delete(p.id))},'songs','files','covers','lists','parts').catch(()=>{});toast('Deleted')}
const act={
 add:()=>$('#files').click(),tab:(id)=>{if(id!=='V'&&V.cur){vnote();VV.pause()}S.tab=id;S.list=null;S.q='';render();$('#page').scrollTop=0},seg:(id)=>{S.seg=id;S.q='';render()},
 song:(id,c)=>{if(id===A.st.id){S.open=true;if(!playing())A.play();render();return}if(c==='one'){const l=byName([...songs.values()]).map((s)=>s.id);playList(l,l.indexOf(id));return}const l=listOf(c).map((s)=>s.id);playList(l,Math.max(0,l.indexOf(id)),nameOf(c))},
 resume:(id)=>goOn(id,true),here:(id)=>id===A.st.id?toggle():goOn(id,false),
 all:(_,c)=>playList(listOf(c).map((s)=>s.id),0,nameOf(c)),mix:(_,c)=>playList(listOf(c).map((s)=>s.id),0,nameOf(c),{shuffle:true}),
 list:(id)=>{S.tab='M';S.seg='P';S.list=id;render();$('#page').scrollTop=0},unlist:()=>{S.list=null;render()},newlist:()=>newList(),fill:()=>fill(lists.find((l)=>l.id===S.list)),
 listmenu:()=>{const l=lists.find((x)=>x.id===S.list);ask({h:l.name,o:[opt('Choose songs',()=>fill(l)),opt('Change the name',()=>ask({h:'Playlist name',form:l.name,ph:'Name',go:(v)=>{l.name=v;DB.put('lists',l);closeSheet()}})),opt('Delete playlist',()=>ask({h:'Delete this playlist?',p:'The songs stay in NightListen.',o:[opt('Delete',()=>{lists=lists.filter((x)=>x!==l);DB.del('lists',l.id);S.list=null;closeSheet()},{danger:1}),opt('Keep it',closeSheet)]}),{danger:1})]})},
 part:(id)=>{const p=parts.find((x)=>x.id===id);if(p.song!==A.st.id)playList([p.song],0,'Parts you repeat',{at:p.a});else{A.seek(p.a);A.play();S.open=true}A.part(p.a,p.b);render()},
 partmenu:(id)=>{const p=parts.find((x)=>x.id===id);ask({h:p.name,o:[opt('Change the name',()=>ask({h:'Part name',form:p.name,ph:'Name',go:(v)=>{p.name=v;DB.put('parts',p);closeSheet()}})),opt('Delete part',()=>{parts=parts.filter((x)=>x!==p);DB.del('parts',p.id);closeSheet()},{danger:1})]})},
 menu:(id)=>songMenu(songs.get(id)),open:()=>{S.open=true;render()},close:()=>{S.open=false;render()},toggle,prev:()=>step(-1),next:()=>step(1),back:()=>{A.seek(el.currentTime-10);tick()},fwd:()=>{A.seek(el.currentTime+10);tick()},fav:()=>{fav(cur());render()},
 setA:()=>{const t=el.currentTime,b=A.st.b;A.part(t,b!=null&&b>t+1?b:null);render()},
 setB:()=>{const t=el.currentTime,a=A.st.a,b=Math.max(t,1.5);A.part(a!=null&&a<b-1?a:Math.max(0,b-10),b);render()},clr:()=>{A.part(null,null);render()},
 savepart:()=>{const s=cur(),{a,b}=A.st;ask({h:'Save this part',form:'',ph:'For example, Chorus',go:(v)=>{const p={id:uid(),song:s.id,a,b,name:v};parts.unshift(p);DB.put('parts',p);closeSheet();toast('Saved in Music, A-B')}})},
 speed:()=>ask({h:'Speed',o:SP.map((r)=>opt(r+'x'+(r===1?', normal':''),()=>{A.rate(r);keep();closeSheet()},{sel:r===A.st.rate}))}),
 sleep:()=>ask({h:'Sleep timer',o:[opt('Off',()=>{S.sleep=null;closeSheet()},{sel:!S.sleep}),...[15,30,45,60].map((m)=>opt(m===60?'1 hour':m+' minutes',()=>{S.sleep=Date.now()+m*6e4;S.sleepT=m===60?'1 hour':m+' min';closeSheet();toast('Stops in '+(m===60?'1 hour':m+' minutes'))},{sel:!!S.sleep&&S.sleep!=='song'&&S.sleepT===(m===60?'1 hour':m+' min')})),opt('End of song',()=>{S.sleep='song';S.sleepT='End of song';closeSheet()},{sel:S.sleep==='song'})]}),
 shuf:()=>{S.shuf=!S.shuf;const c=S.queue[S.qi];if(S.shuf)S.queue=[c,...mix(S.queue.filter((_,i)=>i!==S.qi))];else S.queue=S.queue.slice().sort((x,y)=>(songs.get(x)?.t||'').localeCompare(songs.get(y)?.t||''));S.qi=S.queue.indexOf(c);keep();render()},
 rep:()=>{S.rep=(S.rep+1)%3;keep();render()},
 queue:()=>ask({h:'Queue',o:S.queue.map((id,i)=>opt(songs.get(id)?.t||'',()=>{S.qi=i;S.sheet=null;start(id,0);A.play();render()},{sel:i===S.qi}))}),
 unsheet:closeSheet,opt:(i)=>S.sheet?.o[i]?.go(),form:()=>{const v=$('#name').value.trim();if(v)S.sheet.go(v);else $('#name').focus()},
 video:(id)=>{const v=[...(S.vr?.items||[]),...vids].find((x)=>keyOf(x)===id);if(v)watch(v)},vsearch,vclear:()=>{S.vr=null;S.vq='';render()},vclose:()=>{vnote();VV.close();render()},forget:(id)=>{vids=vids.filter((v)=>keyOf(v)!==id);keepV();render()},
 vback:()=>VV.seek(VV.time()-10),vfwd:()=>VV.seek(VV.time()+10),vA:()=>{const t=VV.time();V.a=t;if(V.b!=null&&V.b<t+1)V.b=null;render()},vB:()=>{const t=Math.max(VV.time(),1.5);if(V.a==null||V.a>t-1)V.a=Math.max(0,t-10);V.b=t;render()},vclr:()=>{V.a=V.b=null;render()},vspeed:()=>{const l=[1,1.25,1.5,2,.5,.75];VV.rate(l[(l.indexOf(V.rate)+1)%l.length]);render()},
 skip:()=>{$('#inst').hidden=true}};
function goOn(id,open){const s=songs.get(id);if(id===A.st.id){if(open)S.open=true;if(!playing())A.play();render();return}const l=byName([...songs.values()]).map((x)=>x.id);playList(l,l.indexOf(id),'My music',{open,at:s.pos})}
root.addEventListener('click',(e)=>{const b=e.target.closest('[data-act]');if(b)act[b.dataset.act]?.(b.dataset.id,b.dataset.ctx)});
root.addEventListener('input',(e)=>{if(e.target.id==='pos'){sliding=+e.target.value;tick()}if(e.target.id==='vfind')S.vq=e.target.value;if(e.target.id==='find'){S.q=e.target.value;$('#found').innerHTML=found();was['#page']=''}});
root.addEventListener('focusin',(e)=>{if(/^v?find$/.test(e.target.id))typing=true});root.addEventListener('focusout',(e)=>{if(/^v?find$/.test(e.target.id))setTimeout(()=>{typing=false;render()},250)});
const slid=(e)=>{if(e.target.id==='pos'&&sliding!=null){A.seek(sliding);sliding=null;tick();session()}};root.addEventListener('change',slid);
root.addEventListener('keydown',(e)=>{if(e.key==='Enter'&&e.target.id==='name')act.form();if(e.key==='Enter'&&e.target.id==='find')e.target.blur();if(e.key==='Enter'&&e.target.id==='vfind')vsearch();if(e.key==='Escape'){if(S.sheet)closeSheet();else if(S.open)act.close()}});
/* drag round the ring */
const turn=(e)=>{const b=$('.ring').getBoundingClientRect();let a=(Math.atan2(e.clientY-b.top-b.height/2,e.clientX-b.left-b.width/2)+Math.PI/2)/(2*Math.PI);if(a<0)a+=1;const d=cur()?.len||0;
 if(sliding!=null){const q=sliding/d;if(q>.85&&a<.3)a=.999;else if(q<.15&&a>.7)a=0}sliding=a*d;tick()};
root.addEventListener('pointerdown',(e)=>{const r=e.target.closest('.ring');if(!r)return;const b=r.getBoundingClientRect(),x=Math.hypot(e.clientX-b.left-b.width/2,e.clientY-b.top-b.height/2)/(b.width/2);if(x<.72||x>1.08)return;drag=true;r.setPointerCapture(e.pointerId);turn(e)});
root.addEventListener('pointermove',(e)=>{if(drag)turn(e)});
const drop=(ok)=>()=>{if(!drag)return;drag=false;if(ok&&sliding!=null)A.seek(sliding);sliding=null;tick();session()};root.addEventListener('pointerup',drop(1));root.addEventListener('pointercancel',drop(0));
/* swipe the player's header down to close it */
let y0=null;$('#player').addEventListener('touchstart',(e)=>{y0=e.target.closest('.hd,.meta')?e.touches[0].clientY:null},{passive:true});$('#player').addEventListener('touchend',(e)=>{if(y0!=null&&e.changedTouches[0].clientY-y0>70)act.close();y0=null});
$('#player').addEventListener('animationend',(e)=>e.currentTarget.classList.remove('rise'));
$('#files').addEventListener('change',(e)=>{const l=[...e.target.files];e.target.value='';add(l)});
addEventListener('pagehide',()=>{note();vnote();keep()});document.addEventListener('visibilitychange',()=>{if(document.hidden){note();vnote()}else render()});
/* ---------- first open ---------- */
function install(){
 const ua=navigator.userAgent,ios=/iPhone|iPad|iPod/.test(ua)||navigator.platform==='MacIntel'&&navigator.maxTouchPoints>1,app=navigator.standalone||matchMedia('(display-mode: standalone)').matches;if(!ios||app)return;
 const inside=!/Safari\//.test(ua)||/FBAN|FBAV|Instagram|Line\/|Telegram/i.test(ua),li=(...l)=>'<ol>'+l.map((x)=>'<li><span>'+x+'</span></li>').join('')+'</ol>';
 $('#inst').innerHTML=`<img class="ic" alt="" src="icons/icon-192.png"><h1>${inside?'Open this page in Safari':'Put NightListen on your Home Screen'}</h1><p>${inside?'It can’t be installed from inside another app.':'It opens like an app and works without internet.'}</p>`+(inside?li('Copy this address: <b>'+esc(location.host)+'</b>','Open <b>Safari</b> and paste it'):li(`Tap <b>Share</b> ${I(SHARE,22)} in Safari. If you don’t see it, tap the <b>three dots</b> first`,'Choose <b>Add to Home Screen</b>, then <b>Add</b>','Open <b>NightListen</b> from your Home Screen and add your songs there'))+(inside?'':'<button class="skip" data-act="skip">Just look around in Safari</button>');$('#inst').hidden=false}
async function boot(){install();
 try{await DB.open();const[a,b,c,d,e]=await Promise.all([DB.all('songs'),DB.entries('files'),DB.entries('covers'),DB.all('lists'),DB.all('parts')]);
  for(const[k,v]of b)files.set(k,v);for(const[k,v]of c)covers.set(k,URL.createObjectURL(v));for(const s of a)if(files.has(s.id))songs.set(s.id,s);lists=d;parts=e.filter((p)=>songs.has(p.song));
  vids=await DB.get('kv','videos')||[];const n=await DB.get('kv','now');if(n){S.queue=(n.queue||[]).filter((i)=>songs.has(i));S.shuf=!!n.shuf;S.rep=n.rep||0;S.from=n.from||'My music';A.st.rate=n.rate||1;const s=songs.get(n.id);if(s){S.qi=Math.max(0,S.queue.indexOf(s.id));if(!S.queue.length)S.queue=[s.id];A.load(s.id,url(s.id),s.pos);meta(s)}}
 }catch(e){toast('NightListen can’t save songs here. Turn off Private Browsing and open it again.',true)}
 const l=VV.link('youtube.com/watch'+location.search);if(l){history.replaceState(null,'','./');watch(l)}
 render()}
boot();
if('serviceWorker'in navigator)addEventListener('load',()=>navigator.serviceWorker.register('sw.js').catch(()=>{}));
// a new version arrived just after opening: show it now, not next time
if(navigator.serviceWorker?.controller)navigator.serviceWorker.addEventListener('controllerchange',()=>{if(performance.now()<8000&&!playing()&&!V.cur&&!typing&&!adding&&!S.sheet)location.reload()});
