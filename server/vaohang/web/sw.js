// Chỉ nhận Web Push. Không lưu trang ngoại tuyến, để sau khi deploy không ai kẹt bản cũ.

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

// Safari thu quyền nếu nhận tin mà không hiện gì, nên tin hỏng vẫn hiện một thông báo.
self.addEventListener('push', (event) => {
  let message = {};
  try {
    message = event.data.json() || {};
  } catch { /* tin rỗng hoặc hỏng */ }
  event.waitUntil(self.registration.showNotification(message.title || 'Vào Hang', {
    body: message.body || '',
    icon: '/web/img/icon-192.png',
    data: { url: message.url || '/' },
    ...(message.tag ? { tag: message.tag, renotify: true } : {}),
  }));
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const url = new URL(event.notification.data?.url || '/', self.location.origin);
  if (url.origin !== self.location.origin) return;
  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    const open = windows.find((w) => new URL(w.url).pathname === '/');
    if (!open) return self.clients.openWindow(url.href);
    open.postMessage({ open: url.hash });
    return open.focus();
  })());
});
