// Nhân vật sống theo giờ thật khi lửa tắt. Chép y hệt luật của app:
// android/core/.../Activity.kt và RestLayout.kt (nhánh dem/hoat-dong); tests/test_activity_js.py đối chiếu số mẫu.
// Chỉ là trang trí theo đồng hồ người xem, không nói ai đang ngủ thật.
// `at` là giờ địa phương: { day: số ngày từ 1/1/1970, hour, minute, second }.

export const POSE = { SLEEP: 'lying', STRETCH: 'sitting', EAT: 'sitting', BALL: 'standing', TABLET: 'sitting', SIT: 'sitting' };
const ORDER = ['SLEEP', 'STRETCH', 'EAT', 'BALL', 'TABLET', 'SIT'];

const PARTS = {
  NIGHT: { SLEEP: 100 },
  MORNING: { STRETCH: 55, EAT: 45 },
  DAY: { BALL: 30, TABLET: 25, SIT: 25, EAT: 20 },
  NOON: { EAT: 55, SLEEP: 45 },
  EVENING: { EAT: 30, SIT: 30, BALL: 20, TABLET: 20 },
};

export function dayPart({ hour, minute }) {
  const m = hour * 60 + minute;
  if (m < 6 * 60 || m >= 23 * 60) return 'NIGHT';
  if (m < 8 * 60) return 'MORNING';
  if (m < 12 * 60) return 'DAY';
  if (m < 13 * 60 + 30) return 'NOON';
  if (m < 18 * 60) return 'DAY';
  return 'EVENING';
}

export function localNow(d = new Date()) {
  return {
    day: Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 86400000,
    hour: d.getHours(), minute: d.getMinutes(), second: d.getSeconds(),
  };
}

const SLOT = 30;
const SALT_OFFSET = 100, SALT_NIGHT_OWL = 101, SALT_LIE_IN = 102, SALT_ODD_ONE = 103;

function fmix(h) {
  h = Math.imul(h ^ (h >>> 16), 0x85EBCA6B);
  h = Math.imul(h ^ (h >>> 13), 0xC2B2AE35);
  return h ^ (h >>> 16);
}

/** 0 .. 2^32-1. `id` có thể lớn hơn 32 bit (tổng mã của hội) nên tách phần cao và phần thấp. */
export function mix(id, slot, salt) {
  const high = Math.floor(id / 4294967296) | 0;
  let h = fmix((id | 0) ^ fmix((high + 0x9E3779B9) | 0));
  h = fmix(h ^ slot);
  h = fmix(h ^ Math.imul(salt, 0x5BD1E995));
  return h >>> 0;
}

export const offsetOf = (id) => mix(id, 0, SALT_OFFSET) % SLOT;

const slotOf = (at, offset) => Math.floor((at.day * 1440 + at.hour * 60 + at.minute + offset) / SLOT);

function ranked(id, at, weights) {
  const s = slotOf(at, offsetOf(id));
  const score = (a) => Math.log((mix(id, s, ORDER.indexOf(a)) + 1) / 4294967297) / weights[a];
  return Object.keys(weights).map((a) => [a, score(a)]).sort((x, y) => y[1] - x[1]).map(([a]) => a);
}

const maxBy = (list, f) => list.reduce((best, x) => (f(x) > f(best) ? x : best));

/** Việc của từng người: Map id → tên việc. Thứ tự danh sách không ảnh hưởng kết quả. */
export function crew(ids, at) {
  const members = [...new Set(ids)].sort((a, b) => a - b);
  const part = dayPart(at);
  const out = new Map(members.map((id) => [id, ranked(id, at, PARTS[part])[0]]));
  if (!members.length) return out;
  const crewId = members.reduce((sum, id) => sum + mix(id, 0, 0), 0);
  const s = slotOf(at, offsetOf(crewId));
  const pick = (salt, oneIn) => (mix(crewId, s, salt) % oneIn ? null : maxBy(members, (id) => mix(id, s, salt)));

  if (part === 'NIGHT' && members.length >= 4) {
    const owl = pick(SALT_NIGHT_OWL, 3);
    if (owl !== null) out.set(owl, ranked(owl, at, { SIT: 1, TABLET: 1 })[0]);
  }
  if (part === 'MORNING' && members.length >= 2) {
    const lazy = pick(SALT_LIE_IN, 2);
    if (lazy !== null) out.set(lazy, 'SLEEP');
  }
  // Ngoài giờ đêm không để cả hội làm y hệt nhau.
  if (part !== 'NIGHT' && members.length >= 2 && new Set(out.values()).size === 1) {
    const odd = maxBy(members, (id) => mix(id, 0, SALT_ODD_ONE));
    out.set(odd, ranked(odd, at, PARTS[part])[1]);
  }
  return out;
}

/** Ánh sáng ngoài cửa hang: 0 là đêm, 1 là ban ngày. */
export function daylight({ hour, minute, second = 0 }) {
  const m = hour * 60 + minute + second / 60;
  const raw = m < 720 ? (m - 330) / 90 : (1110 - m) / 90;
  const x = Math.min(1, Math.max(0, raw));
  return x * x * (3 - 2 * x);
}

export function box(pose, width) {
  if (pose === 'lying') return { w: width * 1.8, h: width * 0.9 };
  if (pose === 'standing') return { w: width + 16, h: width * 1.4 };
  return { w: width + 16, h: width * 1.3 };
}

const SMALL = [[-112, 115], [112, 115], [96, -76], [-96, -76], [-124, 20], [124, 20]];
const LARGE = [[-46, 115], [46, 115], [50, -40], [-50, -40], [-135, 38], [135, 38], [-138, 115], [138, 115], [140, -40], [-140, -40]];

/** Chỗ khi lửa tắt, tính từ gốc đống lửa; đủ rộng cho mọi dáng nên đổi việc vẫn ở yên chỗ cũ. */
export function restSeats(ids, halfWidth = 184) {
  const few = ids.length <= SMALL.length, tiny = ids.length <= 2;
  const spots = few ? SMALL : LARGE;
  const s = Math.min(1, Math.max(0.5, halfWidth / 184));
  const width = s * (tiny ? 78 : few ? 62 : 48);
  return ids.map((id, i) => {
    const [x, y] = spots[i % spots.length];
    const jx = ((mix(id, 0, 200) % 1000) / 999 * 2 - 1) * (tiny ? 2 : few ? 4 : 1);
    const jy = -((mix(id, 0, 201) % 1000) / 999) * (few ? 1 : 0);
    return { x: (x + jx) * s, feetY: y + jy, width, behind: y < 0 };
  });
}
