// Keep the page, rules, catalog fingerprints and model together. A new worker
// takes over after the last game window using the previous revision has closed.
const prefix = 'muzayede-' + self.registration.scope + '-'
const cacheName = prefix + '1.3.1'
const assets = [
  './', './index.html', './manifest.webmanifest', './style.css', './privacy.html',
  './engine.js', './art.js', './app.js', './judge.bin',
  './gavel.wav', './victory.wav', './music.wav',
  './categories.json', './categories_en.json',
  './icon-180.png', './icon-192.png', './icon-512.png'
]
self.addEventListener('install', e => e.waitUntil(
  caches.open(cacheName).then(cache => cache.addAll(
    assets.map(asset => new Request(new URL(asset, self.registration.scope), {cache:'reload'}))
  ))
))
self.addEventListener('activate', e => e.waitUntil((async () => {
  for (const name of await caches.keys()) {
    if (name.startsWith(prefix) && name !== cacheName) await caches.delete(name)
  }
  await self.clients.claim()
})()))
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || !e.request.url.startsWith(self.registration.scope)) return
  e.respondWith((async () => {
    const cache = await caches.open(cacheName)
    const result = await cache.match(e.request, {ignoreSearch:true})
    return result || fetch(e.request)
  })())
})
