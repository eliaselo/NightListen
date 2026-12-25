// Reads title, artist, album and cover from MP3 (ID3v2/v1), M4A and FLAC files.
const bytes=async(f,a,n)=>new Uint8Array(await f.slice(a,a+n).arrayBuffer());
const str=(b,e='latin1')=>new TextDecoder(e).decode(b);
const u32=(b,i)=>((b[i]<<24)|(b[i+1]<<16)|(b[i+2]<<8)|b[i+3])>>>0;
const clean=(s)=>s.replace(/\0+$/,'').split('\0')[0].trim();
// many older Amharic and other files store UTF-8 but say latin-1
const latin=(b)=>{try{return new TextDecoder('utf-8',{fatal:true}).decode(b)}catch(_){return str(b,'windows-1252')}};
function text(b){const e=b[0],d=b.subarray(1);if(e===1)return clean(d[0]===0xfe&&d[1]===0xff?str(d.subarray(2),'utf-16be'):str(d[0]===0xff?d.subarray(2):d,'utf-16le'));if(e===2)return clean(str(d,'utf-16be'));return clean(e===3?str(d,'utf-8'):latin(d))}
const pic=(b,type)=>b.length>100?new Blob([b],{type:/png/i.test(type)?'image/png':'image/jpeg'}):null;
async function id3(f,h){
 const v=h[3],syn=(b,i)=>(b[i]&127)<<21|(b[i+1]&127)<<14|(b[i+2]&127)<<7|b[i+3]&127,size=syn(h,6);
 if(size>30e6)return{};
 let b=await bytes(f,10,size);const o={};
 if(h[5]&128&&v<4){const u=new Uint8Array(b.length);let n=0;for(let i=0;i<b.length;i++){u[n++]=b[i];if(b[i]===255&&b[i+1]===0)i++}b=u.subarray(0,n)}
 let i=0;if(h[5]&64)i=v===4?syn(b,0):u32(b,0)+4;
 const old=v===2,H=old?6:10,N={TIT2:'title',TT2:'title',TPE1:'artist',TP1:'artist',TALB:'album',TAL:'album'};
 while(i+H<b.length&&b[i]){const k=str(b.subarray(i,i+(old?3:4))),n=old?b[i+3]<<16|b[i+4]<<8|b[i+5]:v===4?syn(b,i+4):u32(b,i+4);let d=b.subarray(i+H,i+H+n);if(!n||i+H+n>b.length)break;i+=H+n;
  if(v===4&&b[i-n-1]&1)d=d.subarray(4);
  if(N[k])o[N[k]]=text(d);
  else if((k==='APIC'||k==='PIC')&&!o.cover){let p,m;if(old){m=str(d.subarray(1,4));p=5}else{p=d.indexOf(0,1);m=str(d.subarray(1,p));p+=2}
   if(d[0]===1||d[0]===2){while(p+1<d.length&&(d[p]||d[p+1]))p+=2;p+=2}else p=d.indexOf(0,p)+1;
   o.cover=pic(d.subarray(p),m)}}
 return o}
async function mp4(f){
 const o={};let p=0;
 while(p+8<f.size){const h=await bytes(f,p,16);let n=u32(h,0);const k=str(h.subarray(4,8));if(n===1)n=u32(h,8)*4294967296+u32(h,12);if(n===0)n=f.size-p;if(n<8)break;
  if(k==='moov'){if(n>60e6)return o;const b=await bytes(f,p,n);
   const walk=(i,e,path)=>{while(i+8<=e){const z=u32(b,i),t=str(b.subarray(i+4,i+8));if(z<8||i+z>e)return;
     if(t==='udta'||t==='ilst')walk(i+8,i+z,t);else if(t==='meta')walk(i+12,i+z,t);
     else if(path==='ilst'){const d=b.subarray(i+24,i+z);if(t==='\xa9nam')o.title=clean(str(d,'utf-8'));else if(t==='\xa9ART')o.artist=clean(str(d,'utf-8'));else if(t==='\xa9alb')o.album=clean(str(d,'utf-8'));else if(t==='covr')o.cover=pic(b.subarray(i+24,i+8+u32(b,i+8)),b[i+19]===14?'png':'jpeg')}
     i+=z}};
   walk(8,n,'');return o}
  p+=n}
 return o}
async function flac(f){
 const o={};let p=4;
 for(let g=0;g<64;g++){const h=await bytes(f,p,4),n=h[1]<<16|h[2]<<8|h[3],t=h[0]&127;
  if(t===4){const b=await bytes(f,p+4,n),le=(i)=>(b[i]|b[i+1]<<8|b[i+2]<<16|b[i+3]<<24)>>>0;let i=4+le(0),c=le(i);i+=4;while(c--&&i+4<=n){const z=le(i),s=str(b.subarray(i+4,i+4+z),'utf-8'),q=s.indexOf('='),k=s.slice(0,q).toLowerCase();if(['title','artist','album'].includes(k)&&!o[k])o[k]=s.slice(q+1).trim();i+=4+z}}
  if(t===6&&!o.cover){const b=await bytes(f,p+4,n);let i=4,z=u32(b,i);const m=str(b.subarray(8,8+z));i=8+z;z=u32(b,i);i+=4+z+16;z=u32(b,i);o.cover=pic(b.subarray(i+4,i+4+z),m)}
  p+=4+n;if(h[0]&128||p>=f.size)break}
 return o}
export async function readTags(f){
 let o={};
 try{const h=await bytes(f,0,12),m=str(h.subarray(0,4));
  if(m.startsWith('ID3'))o=await id3(f,h);else if(m==='fLaC')o=await flac(f);else if(str(h.subarray(4,8))==='ftyp')o=await mp4(f);
  if(!o.title&&f.size>128&&/mp3|mpeg/i.test(f.type+f.name)){const t=await bytes(f,f.size-128,128);if(str(t.subarray(0,3))==='TAG'){o.title=clean(latin(t.subarray(3,33)));o.artist||=clean(latin(t.subarray(33,63)));o.album||=clean(latin(t.subarray(63,93)))}}
 }catch(_){}
 if(!o.title){const n=f.name.replace(/\.[a-z0-9]{2,5}$/i,'').replace(/_/g,' ').replace(/^\d{1,3}[.\s-]+(?=\D)/,'').trim(),s=n.split(/\s+[-–]\s+/);if(s.length>1&&!o.artist){o.artist=s.shift();o.title=s.join(' - ')}else o.title=n||'Song'}
 return o}
