// Web Push trên máy này. iOS chỉ cho xin quyền ngay khi người dùng chạm, nên enable() phải được gọi thẳng từ nút.

import { api } from './api.js';

const WANTED = 'vh.push'; // '1': người này đã bật trên máy này
const supported = 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;
const worker = supported ? navigator.serviceWorker.register('/sw.js').catch(() => null) : Promise.resolve(null);
const timezone = () => Intl.DateTimeFormat().resolvedOptions().timeZone;

function bytes(base64url) {
  const text = atob(base64url.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(base64url.length / 4) * 4, '='));
  return Uint8Array.from(text, (c) => c.charCodeAt(0));
}

const sameKey = (buffer, key) => {
  const a = new Uint8Array(buffer);
  return a.length === key.length && a.every((b, i) => b === key[i]);
};

async function register(publicKey) {
  const registration = await worker;
  if (!registration) throw new Error('no service worker');
  const key = bytes(publicKey);
  let sub = await registration.pushManager.getSubscription();
  // Máy chủ đã đổi khoá: đăng ký cũ không nhận được tin nữa.
  if (sub?.options.applicationServerKey && !sameKey(sub.options.applicationServerKey, key)) {
    await sub.unsubscribe();
    sub = null;
  }
  sub ||= await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: key });
  const { endpoint, keys } = sub.toJSON();
  await api.pushSubscribe({ endpoint, keys, timezone: timezone() });
}

/** Đọc tình trạng; đã bật thì gửi lại đăng ký (máy có thể đã đổi đăng ký, khoá hoặc múi giờ). null: ẩn thẻ. */
export async function pushState() {
  if (!supported) return null;
  const server = await api.push();
  if (!server.enabled) return null;
  let on = false;
  if (localStorage.getItem(WANTED) === '1' && Notification.permission === 'granted') {
    try {
      await register(server.public_key);
      on = true;
    } catch { /* hiện lại nút bật */ }
  }
  return { ...server, on, denied: Notification.permission === 'denied' };
}

export async function enable(state) {
  const permission = await Notification.requestPermission(); // phải là việc đầu tiên sau cú chạm
  if (permission !== 'granted') return { ...state, on: false, denied: permission === 'denied' };
  const saved = await api.pushSettings({ mode: state.mode, morning_time: state.morning_time, timezone: timezone() });
  await register(state.public_key);
  localStorage.setItem(WANTED, '1');
  return { ...state, ...saved, on: true, denied: false };
}

export async function disable(state) {
  localStorage.removeItem(WANTED);
  const sub = await (await worker)?.pushManager.getSubscription();
  if (sub) {
    await api.pushUnsubscribe(sub.endpoint);
    await sub.unsubscribe();
  }
  return { ...state, on: false };
}

/** Chọn kiểu báo hoặc giờ sáng: đã bật thì lưu ngay, chưa bật thì giữ tới lúc bấm nút. */
export async function choose(state, change) {
  if (!state.on) return { ...state, ...change };
  return { ...state, ...await api.pushSettings(change) };
}

export function onNotificationTap(handler) {
  if (supported) navigator.serviceWorker.addEventListener('message', (e) => e.data?.open !== undefined && handler(e.data.open));
}
