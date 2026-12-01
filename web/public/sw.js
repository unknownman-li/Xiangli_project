/* 巷里 Service Worker：静态资源缓存优先，接口一律走网络，避免脏数据 */
const VERSION = 'xiangli-v1'
const STATIC_CACHE = `${VERSION}-static`
const IMAGE_CACHE = `${VERSION}-img`

const PRECACHE = ['/', '/index.html', '/manifest.webmanifest', '/icons/icon-192.png']

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches
      .open(STATIC_CACHE)
      .then((cache) => cache.addAll(PRECACHE))
      .then(() => self.skipWaiting())
  )
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(keys.filter((k) => !k.startsWith(VERSION)).map((k) => caches.delete(k)))
      )
      .then(() => self.clients.claim())
  )
})

self.addEventListener('fetch', (event) => {
  const { request } = event
  if (request.method !== 'GET') return

  const url = new URL(request.url)
  if (url.origin !== self.location.origin) return

  // 接口不缓存：秒杀、登录态、信息流都要求实时
  if (url.pathname.startsWith('/api/')) return

  // 页面导航：网络优先，离线回退到首页
  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request).catch(() => caches.match('/index.html').then((r) => r || Response.error()))
    )
    return
  }

  // 图片：缓存优先 + 后台补缓存
  if (url.pathname.startsWith('/imgs/')) {
    event.respondWith(
      caches.open(IMAGE_CACHE).then(async (cache) => {
        const hit = await cache.match(request)
        if (hit) return hit
        try {
          const res = await fetch(request)
          if (res.ok) cache.put(request, res.clone())
          return res
        } catch {
          return Response.error()
        }
      })
    )
    return
  }

  // 其余静态资源（带 hash 的 js/css）：缓存优先，回源后写入
  event.respondWith(
    caches.open(STATIC_CACHE).then(async (cache) => {
      const hit = await cache.match(request)
      if (hit) return hit
      try {
        const res = await fetch(request)
        if (res.ok) cache.put(request, res.clone())
        return res
      } catch {
        return Response.error()
      }
    })
  )
})
