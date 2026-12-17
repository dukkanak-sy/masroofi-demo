const CACHE_NAME = "masroofi-v1.6";

const FILES_TO_CACHE = [
  "./",
  "./index.html",
  "./manifest.json",
  "./066bae50-fa1a-11f1-8411-df5181013001%20(1).png",
  "./0677e350-fa1a-11f1-8411-df5181013001%20(1).png"
];

self.addEventListener("install", event => {
  event.waitUntil(
    caches.open(CACHE_NAME).then(cache => {
      return cache.addAll(FILES_TO_CACHE);
    })
  );

  self.skipWaiting();
});

self.addEventListener("activate", event => {
  event.waitUntil(
    caches.keys().then(keys => {
      return Promise.all(
        keys
          .filter(key => key !== CACHE_NAME)
          .map(key => caches.delete(key))
      );
    })
  );

  self.clients.claim();
});

self.addEventListener("fetch", event => {
  event.respondWith(
    caches.match(event.request).then(cachedResponse => {
      return cachedResponse || fetch(event.request);
    })
  );
});
