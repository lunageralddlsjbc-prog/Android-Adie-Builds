const CACHE_NAME = 'guitarsongbook-v1';
const CORE_ASSETS = ['./', './index.html', './manifest.json', './icon.svg'];
self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE_NAME).then((c) => c.addAll(CORE_ASSETS)));
  self.skipWaiting();
});
self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))));
  self.clients.claim();
});
self.addEventListener('fetch', (e) => {
  e.respondWith(
    caches.match(e.request).then((c) => c || fetch(e.request).then((r) => {
      if (r && r.status === 200 && e.request.method === 'GET') {
        const copy = r.clone();
        caches.open(CACHE_NAME).then((cache) => cache.put(e.request, copy));
      }
      return r;
    }).catch(() => caches.match('./index.html')))
  );
});
