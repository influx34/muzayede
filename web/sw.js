// Injected by scripts/web.mjs. Only take over after the complete revision
// (including its two catalogs and audio) has passed integrity checks.
const prefix = 'muzayede-' + self.registration.scope + '-'
const build = '__BUILD__'
const assets = __INTEGRITY__
const cacheName = prefix + build
const url = file => new URL(file+'?v='+build,self.registration.scope).href
self.addEventListener('install', e => e.waitUntil((async () => {
  const cache = await caches.open(cacheName)
  await cache.addAll(Object.entries(assets).map(([file,integrity]) =>
    new Request(url(file), {cache:'reload',integrity})
  ))
  await self.skipWaiting()
})()))
self.addEventListener('activate', e => e.waitUntil((async () => {
  await self.clients.claim()
  for (const name of await caches.keys()) {
    if (name.startsWith(prefix) && name !== cacheName) await caches.delete(name)
  }
})()))
self.addEventListener('message', e => {
  if (e.data==='game-build') e.source?.postMessage({type:'game-build',build})
})
self.addEventListener('fetch', e => {
  const {request} = e
  if (request.method!=='GET' || !request.url.startsWith(self.registration.scope)) return
  const file = request.url.slice(self.registration.scope.length).split('?')[0] || 'index.html'
  if (!Object.hasOwn(assets,file)) return
  e.respondWith((async () => {
    const result = await caches.match(url(file),{cacheName})
    return result || fetch(request)
  })())
})
