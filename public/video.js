// The YouTube player: YouTube's own embedded player, nothing drawn over it (their rules).
// It stops when the phone locks or the Video tab is left. No background play here.
let P=null,ready=null,hooks={},timer=0;
export const V={cur:null,a:null,b:null,rate:1,on:false,err:''};
export const hook=(h)=>{hooks=h};
/* a pasted link, or null when it's just words */
export function link(t){t=t.trim();let u;try{u=new URL(/^https?:/i.test(t)?t:'https://'+t)}catch(_){return null}
 const h=u.hostname.replace(/^(www|m|music)\./,''),ok=(v)=>/^[\w-]{11}$/.test(v||'')?v:null,list=/^[\w-]{12,60}$/.test(u.searchParams.get('list')||'')?u.searchParams.get('list'):null;
 if(h==='youtu.be'){const id=ok(u.pathname.slice(1,12));return id&&{id}}
 if(h!=='youtube.com'&&h!=='youtube-nocookie.com')return null;
 const id=ok(u.searchParams.get('v'))||ok((u.pathname.match(/^\/(?:shorts|live|embed)\/([\w-]{11})/)||[])[1]);
 return id?{id}:list?{list}:null}
const api=()=>new Promise((yes,no)=>{if(window.YT?.Player)return yes();window.onYouTubeIframeAPIReady=yes;const s=document.createElement('script');s.src='https://www.youtube.com/iframe_api';s.onerror=()=>{s.remove();no(new Error('net'))};document.head.append(s)});
const call=(f,...a)=>{try{return P?.[f]?.(...a)}catch(_){}};
export const time=()=>call('getCurrentTime')||0,len=()=>call('getDuration')||0;
export async function open(v,at=0){
 V.cur=v;V.a=V.b=null;V.err='';V.on=false;clearInterval(timer);
 try{
  if(!ready)ready=api().then(()=>new Promise((ok)=>{P=new YT.Player('yt',{width:'100%',height:'100%',playerVars:{playsinline:1,rel:0,origin:location.origin},events:{onReady:ok,
   onStateChange:(e)=>{V.on=e.data===1||e.data===3;if(e.data===1){call('setPlaybackRate',V.rate);hooks.playing?.()}hooks.state?.(e.data)},
   onError:(e)=>{V.on=false;V.err=[101,150].includes(e.data)?'The owner of this video only lets it play on YouTube.':e.data===100?'This video was removed or is private.':'This video can’t be played here.';hooks.state?.(-2)}}})}));
  await ready;
 }catch(_){ready=null;if(V.cur===v){V.err='YouTube didn’t open. Check your internet and try again.';hooks.state?.(-2)}return}
 if(V.cur!==v)return;
 if(v.list)call('loadPlaylist',{list:v.list,listType:'playlist'});else call('loadVideoById',{videoId:v.id,startSeconds:at});
 timer=setInterval(()=>{if(!V.on)return;const t=time();if(V.b!=null&&(t>=V.b||t<V.a-2))call('seekTo',V.a,true);hooks.time?.(t)},250)}
export function pause(){if(V.cur){V.on=false;call('pauseVideo')}}
export function close(){V.cur=null;V.on=false;V.err='';clearInterval(timer);call('stopVideo')}
export const seek=(t)=>call('seekTo',Math.max(0,t),true);
export function rate(r){V.rate=r;call('setPlaybackRate',r)}
