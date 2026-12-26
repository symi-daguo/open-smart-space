/* 基础离线壳：静态资源缓存优先，业务接口始终走网络，避免缓存敏感数据 */
const CACHE = 'open-smart-space-shell-v1'
const SHELL = ['/', '/favicon.svg', '/logo-mark.png', '/manifest.webmanifest']
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(SHELL)).then(() => self.skipWaiting()))
})
self.addEventListener('activate', (event) => {
  event.waitUntil(caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()))
})
self.addEventListener('fetch', (event) => {
  const req = event.request
  const url = new URL(req.url)
  if (req.method !== 'GET' || url.pathname.startsWith('/admin-api') || url.pathname.startsWith('/app-api')) return
  if (req.mode === 'navigate') {
    event.respondWith(fetch(req).catch(() => caches.match('/')))
    return
  }
  event.respondWith(fetch(req).catch(() => caches.match(req)))
})
