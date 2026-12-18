/* UTH STATUS Service Worker v1.0 (Network-First for PHP/API, Cache-First for static assets) */
const CACHE_NAME = 'uth-status-static-v3';
const OFFLINE_URL = '/offline.html';
const PRECACHE_ASSETS = [
  '/offline.html',
  '/favicon.ico',
  '/assets/img/uth-mark.png',
  '/assets/img/icons/icon-192.png',
  '/assets/img/icons/icon-512.png'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(PRECACHE_ASSETS))
      .then(() => self.skipWaiting())
      .catch(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;

  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  // Never cache dynamic PHP pages, API endpoints, or verification links
  const isDynamic = req.mode === 'navigate'
    || url.pathname.endsWith('.php')
    || url.pathname.startsWith('/api/')
    || url.pathname === '/';

  if (isDynamic) {
    event.respondWith(
      fetch(req).catch(() => {
        if (req.mode === 'navigate') {
          return caches.match(OFFLINE_URL);
        }
        return new Response(
          JSON.stringify({ success: false, error: 'Thiết bị đang ngoại tuyến.' }),
          { status: 503, headers: { 'Content-Type': 'application/json; charset=utf-8' } }
        );
      })
    );
    return;
  }

  // Static assets: cache-first with background refresh
  event.respondWith(
    caches.match(req).then((cached) => {
      if (cached) {
        fetch(req).then((fresh) => {
          if (fresh && fresh.ok) {
            caches.open(CACHE_NAME).then((cache) => cache.put(req, fresh));
          }
        }).catch(() => {});
        return cached;
      }
      return fetch(req).then((res) => {
        if (res && res.ok) {
          const clone = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, clone));
        }
        return res;
      });
    })
  );
});
