// Everything lives in this phone's own storage: songs, covers, playlists, saved parts.
let db;
const wrap=(r)=>new Promise((ok,no)=>{r.onsuccess=()=>ok(r.result);r.onerror=()=>no(r.error)});
export async function open(){
 const r=indexedDB.open('nightlisten',1);
 r.onupgradeneeded=()=>{for(const s of['songs','lists','parts'])r.result.createObjectStore(s,{keyPath:'id'});for(const s of['files','covers','kv'])r.result.createObjectStore(s)};
 db=await wrap(r);db.onversionchange=()=>db.close();
}
export const all=(s)=>wrap(db.transaction(s).objectStore(s).getAll());
export const get=(s,k)=>wrap(db.transaction(s).objectStore(s).get(k));
export async function entries(s){const o=db.transaction(s).objectStore(s),[k,v]=await Promise.all([wrap(o.getAllKeys()),wrap(o.getAll())]);return k.map((x,i)=>[x,v[i]])}
// one transaction, so a song never ends up half saved
export function write(fn,...stores){return new Promise((ok,no)=>{const t=db.transaction(stores,'readwrite');t.oncomplete=()=>ok();t.onerror=t.onabort=()=>no(t.error||new Error('storage'));try{fn(...stores.map((s)=>t.objectStore(s)))}catch(e){t.abort();no(e)}})}
export const put=(s,v,k)=>write((o)=>k===undefined?o.put(v):o.put(v,k),s);
export const del=(s,k)=>write((o)=>o.delete(k),s);
