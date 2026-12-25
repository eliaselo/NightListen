// The sound engine. One <audio> element for the app's whole life.
//
// iPhone rules this file is built around:
// - iOS ends the app's audio session when a song ends on its own, and then the
//   next song can't start while the phone is locked (WebKit bug 261858). So the
//   element always loops, and we change song just before the end; if the phone
//   was too busy to do that, the jump back to 0:00 tells us the song ended.
// - Web Audio is suspended on lock, so nothing here may route through it.
//   That rules out an equalizer. iOS also ignores audio.volume, so no fades.
export const el=new Audio();
el.loop=true;el.preload='auto';el.playsInline=true;el.preservesPitch=true;el.webkitPreservesPitch=true;
try{navigator.audioSession.type='playback'}catch(_){}
let hooks={},own=false,lastT=0,lastWall=0,timer=0,tries=0,watch=0;
export const st={id:null,a:null,b:null,rate:1,want:false};
export const on=(h)=>{hooks=h};
export const dur=()=>Number.isFinite(el.duration)?el.duration:0;
const mark=()=>{lastT=el.currentTime;lastWall=performance.now()};
export function load(id,url,at=0){
 clearTimeout(timer);clearTimeout(watch);st.id=id;st.a=st.b=null;own=true;tries=0;st.at=at;
 el.src=url;el.defaultPlaybackRate=el.playbackRate=st.rate;lastT=at;lastWall=performance.now();
}
el.addEventListener('loadedmetadata',()=>{el.playbackRate=st.rate;if(st.at>0&&st.at<dur()-1){own=true;el.currentTime=st.at}else own=false;st.at=0;mark();hooks.meta?.(dur())});
export function play(){st.want=true;const p=el.play();p?.catch((e)=>{if(e.name==='AbortError')return;if(e.name==='NotAllowedError'){st.want=false;hooks.state?.()}});guard();return p}
export function pause(){st.want=false;clearTimeout(timer);clearTimeout(watch);el.pause()}
// iOS 26 can say "playing" without moving (WebKit bug 295518): load the song again once
function guard(){clearTimeout(watch);const t0=el.currentTime,id=st.id;watch=setTimeout(()=>{if(st.want&&st.id===id&&!el.paused&&el.readyState>2&&el.currentTime===t0&&!tries){tries=1;hooks.reload?.(id,t0)}},2500)}
export function seek(t){const d=dur();if(!d){st.at=Math.max(0,t);return}own=true;el.currentTime=Math.max(0,Math.min(d-.3,t));mark();arm()}
export function rate(r){st.rate=r;el.defaultPlaybackRate=el.playbackRate=r;arm()}
export function part(a,b){st.a=a;st.b=b;arm()}
function edge(){clearTimeout(timer);if(st.a!=null&&st.b!=null){own=true;el.currentTime=st.a;mark();return}own=true;hooks.ended?.()}
export function restart(){own=true;el.currentTime=0;mark()}
// close to the end (or to B) the 4-times-a-second clock is too coarse, so use a timer
function arm(){clearTimeout(timer);const d=dur();if(!d||el.paused||el.seeking)return;const end=st.b!=null?Math.min(st.b,d-.12):d-.12,left=(end-el.currentTime)/st.rate;if(left<=0)edge();else if(left<1.5)timer=setTimeout(()=>{if(!el.paused&&!el.seeking&&el.currentTime>=end-.15)edge();else arm()},left*1000)}
el.addEventListener('timeupdate',()=>{
 const t=el.currentTime,d=dur();
 if(!own&&!el.seeking&&d&&t+1<lastT){const should=lastT+(performance.now()-lastWall)/1000*st.rate;if(should>d-1.5){edge();return}}
 if(own&&!el.seeking)own=false;
 mark();if(!own)arm();hooks.time?.(t)});
el.addEventListener('seeked',()=>{own=false;mark();arm();hooks.time?.(el.currentTime)});
el.addEventListener('playing',()=>{hooks.playing?.()});
for(const e of['play','pause','ratechange'])el.addEventListener(e,()=>hooks.state?.());
// a call or another app took the sound: show it as paused, keep the place
el.addEventListener('pause',()=>{clearTimeout(timer);hooks.paused?.()});
el.addEventListener('error',()=>{if(!el.getAttribute('src'))return;if(!tries){tries=1;hooks.reload?.(st.id,lastT)}else hooks.broken?.(st.id)});
export const keepTry=()=>{tries=1};
