// Search for the Video tab. The YouTube key is the secret YOUTUBE_KEY, set in Cloudflare, never in the app.
const send=(o,status=200,age=0)=>new Response(JSON.stringify(o),{status,headers:{'content-type':'application/json; charset=utf-8','cache-control':age?'public, max-age='+age:'no-store','x-content-type-options':'nosniff'}});
const secs=(d)=>{const m=/^P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(d||'');return m?(+m[1]||0)*86400+(+m[2]||0)*3600+(+m[3]||0)*60+(+m[4]||0):0};
const Y='https://www.googleapis.com/youtube/v3/';
async function yt(path,q,key){const r=await fetch(Y+path+'?'+new URLSearchParams({...q,key})),j=await r.json().catch(()=>({}));if(r.ok)return j;
 const why=j.error?.errors?.[0]?.reason||j.error?.status||'';console.log('youtube',path,r.status,why);throw/quota|rateLimit|RESOURCE_EXHAUSTED/i.test(why)||r.status===429?'limit':r.status===400||r.status===403?'key':'youtube'}
async function search(q,key){
 const s=await yt('search',{part:'id',type:'video',videoEmbeddable:'true',maxResults:'40',q},key),ids=(s.items||[]).map((i)=>i.id?.videoId).filter(Boolean);if(!ids.length)return[];
 const v=await yt('videos',{part:'snippet,contentDetails',id:ids.join(',')},key),by=new Map((v.items||[]).map((i)=>[i.id,i]));
 return ids.map((i)=>by.get(i)).filter(Boolean).map((i)=>({id:i.id,t:i.snippet.title,by:i.snippet.channelTitle,len:secs(i.contentDetails?.duration),live:i.snippet.liveBroadcastContent==='live'}))}
async function info(u){
 const id=u.searchParams.get('v'),list=u.searchParams.get('list');if(!/^[\w-]{11}$/.test(id||'')&&!/^[\w-]{12,60}$/.test(list||''))return send({error:'bad'},400);
 const r=await fetch('https://www.youtube.com/oembed?format=json&url='+encodeURIComponent(id?'https://www.youtube.com/watch?v='+id:'https://www.youtube.com/playlist?list='+list));if(!r.ok)return send({error:'none'},404);
 const j=await r.json();return send({t:j.title||'',by:j.author_name||'',pic:(/\/vi\/([\w-]{11})\//.exec(j.thumbnail_url||'')||[])[1]||null},200,86400)}
export default{async fetch(req,env,ctx){
 const u=new URL(req.url);if(!u.pathname.startsWith('/api/'))return env.ASSETS.fetch(req);
 if(req.method!=='GET')return send({error:'bad'},405);
 // only the app itself may use up the day's searches
 const from=req.headers.get('sec-fetch-site');if(from&&from!=='same-origin')return send({error:'bad'},403);
 const k=new Request(u.origin+u.pathname+'?'+new URLSearchParams([...u.searchParams].filter(([n])=>'q v list'.split(' ').includes(n)).map(([n,v])=>[n,n==='q'?v.trim().toLowerCase():v]))),hit=await caches.default.match(k);if(hit)return hit;
 let out;try{
  if(u.pathname==='/api/info')out=await info(u);
  else if(u.pathname==='/api/search'){const q=(u.searchParams.get('q')||'').trim();if(!q||q.length>120)return send({error:'bad'},400);if(!env.YOUTUBE_KEY)return send({error:'nokey'},503);out=send({items:await search(q,env.YOUTUBE_KEY)},200,43200)}
  else return send({error:'none'},404)}catch(e){return send({error:typeof e==='string'?e:'youtube'},502)}
 if(out.ok)ctx.waitUntil(caches.default.put(k,out.clone()));return out}};
