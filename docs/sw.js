/* Keeps the game's files on the phone (service worker of the hosted page, see mktogether.js).
   Every big file is asked for as name.js?h=<the start of its SHA-256>, so a changed file has another address: what is kept can never be out of date, and only what changed is fetched.
   The page itself always comes from the network first, so the player always gets the newest game. Only without a connection, or on a very slow one, does the last page start whose files are all here. */
const FILES='rook-files',PAGE='rook-page',WAIT=6000;
const hashOf=u=>/^[0-9a-f]{16}$/.exec(new URL(u).searchParams.get('h')||'')?.[0];
const sum=async b=>[...new Uint8Array(await crypto.subtle.digest('SHA-256',b))].slice(0,8).map(x=>x.toString(16).padStart(2,'0')).join('');
addEventListener('install',()=>skipWaiting());
addEventListener('activate',e=>e.waitUntil(clients.claim()));
addEventListener('fetch',e=>{const r=e.request;if(r.method!=='GET'||!r.url.startsWith(registration.scope))return;
  if(r.mode==='navigate')e.respondWith(page(r));else if(hashOf(r.url))e.respondWith(file(r.url))});
/* a file: from the phone if it is there. A fetched one is kept only if it really is the one asked for (while a new version is being published the server may still send the old one, or already the new) */
async function file(u,again){const c=await caches.open(FILES).catch(()=>null),old=await c?.match(u).catch(()=>null);if(old)return old;
  const r=await fetch(u,again?{cache:'reload'}:{});if(!r.ok||!c)return r;const b=await r.arrayBuffer(),good=await sum(b)===hashOf(u);if(!good&&!again)return file(u,1);
  const a=new Response(b,{headers:{'content-type':r.headers.get('content-type')||'text/javascript'}});if(good)await c.put(u,a.clone()).catch(()=>{});else a.wrong=1;return a}
async function page(r){const net=fetch(r.url.split('#')[0],{cache:'no-cache'}).then(a=>a.ok?a:Promise.reject(a)),kept=async()=>(await caches.open(PAGE)).match('page');
  const late=new Promise(ok=>setTimeout(async()=>{const k=await kept().catch(()=>null);if(k)ok(k)},WAIT));
  try{return await Promise.race([net,late])}catch(bad){return await kept().catch(()=>null)||(bad instanceof Response?bad:Response.error())}}
/* the page has started and tells which files it needs: the missing ones are fetched now, one after another, so nothing is left to wait for later. When all are here, this page is the one to start without a connection, and files no longer needed go */
let busy=null;addEventListener('message',e=>{const d=e.data;if(d?.keep)e.waitUntil(busy=(busy||Promise.resolve()).then(()=>keep(d)).catch(()=>{}))});
async function keep({keep:L,v,html}){const at=registration.scope,urls=L.map(f=>new URL(f,at).href).filter(hashOf),c=await caches.open(FILES);
  for(const u of urls){if(await c.match(u))continue;const r=await file(u);if(!r.ok||r.wrong)return}
  const p=await caches.open(PAGE);/* tabs may be of different versions: the last one started wins */await p.put('page',new Response(html,{headers:{'content-type':'text/html; charset=utf-8','x-version':v}}));
  for(const q of await c.keys())if(!urls.includes(q.url))await c.delete(q)}
