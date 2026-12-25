// Keeps the app itself on the phone so it opens without internet. Songs are not here: they are in IndexedDB.
const V='nl-__VERSION__',F=['./','app.css','app.js','art.js','db.js','player.js','tags.js','video.js','manifest.webmanifest','icons/icon-192.png','icons/icon-512.png','fonts/dm-sans-latin-wght-normal.woff2','fonts/dm-sans-latin-ext-wght-normal.woff2'];
addEventListener('install',(e)=>e.waitUntil(caches.open(V).then((c)=>c.addAll(F.map((u)=>new Request(u,{cache:'reload'})))).then(()=>skipWaiting())));
addEventListener('activate',(e)=>e.waitUntil(caches.keys().then((k)=>Promise.all(k.filter((x)=>x.startsWith('nl-')&&x!==V).map((x)=>caches.delete(x)))).then(()=>clients.claim())));
addEventListener('fetch',(e)=>{const u=new URL(e.request.url);if(e.request.method!=='GET'||u.origin!==location.origin)return;
 e.respondWith(caches.open(V).then(async(c)=>await c.match(e.request.mode==='navigate'?'./':e.request,{ignoreSearch:true})||fetch(e.request)))});
