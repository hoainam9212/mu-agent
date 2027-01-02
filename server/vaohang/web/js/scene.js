// Cảnh hang: nền, đống lửa, cả hội. Số đo chép từ CaveArt.kt của app (1dp = 1px).

import { POSE, box, crew, daylight, localNow, mix, restSeats } from './activity.js';
import { el, svg } from './ui.js';

const IMG = '/web/img';
const mod = (a, n) => ((a % n) + n) % n;
const variant = (id) => mod(id, 6);

/** Một anh em. `action`: tên việc lúc lửa tắt, hoặc 'fire' (ngồi bên lửa), 'toast', 'cheer'. */
export function caveman(id, width) {
  const img = el('img', { alt: '', draggable: false });
  const flip = el('div.flip', img);
  const node = el('div.man', el('div.halo'), flip);
  node.style.setProperty('--delay', `${-variant(id) * 290}ms`);
  let shown = '';
  const set = ({ action, width: w = width, me = false, flipped = false, tilt = 0 }) => {
    const pose = POSE[action] || 'sitting';
    const size = box(pose, w);
    node.style.width = `${size.w}px`;
    node.style.height = `${size.h}px`;
    node.style.transform = tilt ? `rotate(${tilt}deg)` : '';
    flip.style.transform = flipped ? 'scaleX(-1)' : '';
    const sprite = { SIT: 'sit', fire: 'sit' }[action] || action.toLowerCase();
    const src = `${IMG}/caveman_${variant(id)}_${sprite}.webp`;
    if (src !== shown) img.src = shown = src;
    node.className = `man act-${action.toLowerCase()}${me ? ' me' : ''}`;
    return size;
  };
  return { node, set };
}

export function campfire(size, burning) {
  const node = el('div.campfire', { style: { width: `${size}px`, height: `${size}px` } },
    el('div.glow'),
    el('img.out', { src: `${IMG}/fire_out.webp`, alt: '' }),
    el('img.burning', { src: `${IMG}/fire_burning.webp`, alt: '' }),
    ...[0, 1, 2, 3, 4, 5].map((i) => el('i.spark', { style: { '--i': i, '--x': `${[8, -9, 4, 11, -5, -12][i]}%` } })),
    ...[0, 1, 2, 3].map((i) => el('i.smoke', { style: { '--i': i } })));
  node.classList.toggle('on', burning);
  return node;
}

const CAVE_W = 1536, CAVE_H = 2752, GLOW_X = 0.5, GLOW_Y = 0.685;
const FLOOR = [[0.12, 0.54], [0.88, 0.54], [0.95, 0.60], [0.97, 1.3], [0.03, 1.3], [0.05, 0.60]];

// Bãi cỏ trước cửa hang: đất trống từ dưới chân cửa hang trở xuống, hết bề ngang.
const GRASS = [[0.02, 0.57], [0.98, 0.57], [0.98, 1.3], [0.02, 1.3]];

function inFloor(x, y, FLOOR) {
  let inside = false;
  for (let i = 0, j = FLOOR.length - 1; i < FLOOR.length; j = i++) {
    const [xi, yi] = FLOOR[i], [xj, yj] = FLOOR[j];
    if ((yi > y) !== (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside;
  }
  return inside;
}

/** Ảnh hang kéo sao cho vệt sáng trên đất nằm đúng gốc đống lửa. */
function placement(w, h, fireY) {
  const s = Math.max(w / CAVE_W, h / CAVE_H);
  const dw = CAVE_W * s, dh = CAVE_H * s;
  return { dw, dh, dx: Math.min(0, Math.max(w - dw, w / 2 - GLOW_X * dw)), dy: Math.min(fireY * h - GLOW_Y * dh, 0) };
}

function fireSeats(people, avatarScale, onFloor) {
  const n = people.length;
  const start = -Math.PI / 2 + (n % 2 === 0 && n > 0 ? Math.PI / n : 0);
  const avatar = avatarScale * (n <= 5 ? 84 : n <= 7 ? 70 : 58);
  const rx = n <= 6 ? 126 : 140, ry = n <= 6 ? 58 : 66;
  return people.map((_, i) => {
    const angle = start + 2 * Math.PI * i / n;
    const depth = Math.sin(angle), side = Math.abs(Math.cos(angle));
    const width = avatar * (0.82 + 0.18 * (depth + 1) / 2);
    let x = Math.cos(angle) * rx;
    let feetY = depth * ry * (depth > 0 ? 1.5 : 0.85 + 0.25 * (1 - side));
    // Kéo về phía lửa cho tới khi cả người nằm trên nền đất, không leo lên vách hang.
    for (let t = 1; t > 0.35; t -= 0.05) {
      const half = width * 0.45;
      if ([0, -half, half].every((d) => onFloor(x * t + d, feetY * t))) {
        x *= t;
        feetY *= t;
        break;
      }
    }
    return { x, feetY, width, depth };
  });
}

/** Câu "Zô" gần nhất của mỗi người, tối đa 3 người. */
export function recentSayings(cave) {
  const inside = new Set(cave.inside.map((m) => m.id));
  const said = new Map();
  for (const p of [...cave.pats].reverse()) {
    const id = p.from_id;
    if (inside.has(id) && !said.has(id) && said.size < 3) said.set(id, p.text);
  }
  return said;
}

/**
 * `mood` khi lửa chưa cháy: 'sit' ngồi chờ, 'cheer' nhảy mừng, 'ember' ngồi bên than hồng; null là mỗi người một việc.
 * `outside`: hang đóng, cả hội ở bãi cỏ trước cửa hang (không có đống lửa); 'ember' thì đá hé, ánh lửa hắt ra.
 * `fireY`: độ cao của tâm chỗ ngồi theo tỉ lệ khung, hoặc hàm nhận chiều cao khung.
 * Cảnh hang phủ kín `node`. update({ people, meId, burning, said }) giữ lại từng nhân vật giữa các lần,
 * nên ai đổi chỗ thì trượt sang chứ không nháy.
 */
export function caveScene({ fireY: wantedFireY = 0.6, avatarScale = 1 } = {}) {
  const layers = { dark: el('img', { src: `${IMG}/cave_dark.webp`, alt: '' }), day: el('img', { alt: '' }), lit: el('img', { alt: '' }) };
  const grass = { night: el('img', { alt: '' }), day: el('img', { alt: '' }), ajar: el('img', { alt: '' }) };
  const fire = campfire(132, false);
  const stage = el('div.stage', el('div.ground'), fire);
  const node = el('div.cave-scene', layers.dark, layers.day, layers.lit, ...Object.values(grass), el('div.fade'), el('div.torch'), el('div.edges'), stage);
  const men = new Map();
  let state = { people: [], meId: 0, burning: false, said: new Map(), reserve: 0, mood: null, outside: false };
  let named = 0;

  /** Chạm vào ai thì hiện tên người đó một lúc (không hiện sẵn: hang đông thì tên đè nhau). */
  function showName(spot, name) {
    clearTimeout(named);
    stage.querySelector('.tag')?.remove();
    spot.append(el('span.tag', name));
    named = setTimeout(() => stage.querySelector('.tag')?.remove(), 2500);
  }

  function draw() {
    const w = node.clientWidth, h = node.clientHeight;
    if (!w || !h) return;
    const { people, meId, burning, said, mood, outside } = state;
    // Màn hình thấp: nâng đống lửa lên, chừa chỗ cho bong bóng phía trước và các nút ở đáy.
    const fireY = typeof wantedFireY === 'function' ? wantedFireY(h) : state.reserve ? Math.min(wantedFireY, (h - 272) / h) : wantedFireY;
    const now = localNow();
    const day = burning ? 0 : daylight(now);
    const p = placement(w, h, fireY);
    // Ảnh lớn: chỉ nạp khi cần tới.
    if (burning && !layers.lit.src) layers.lit.src = `${IMG}/cave_lit.webp`;
    if (day > 0 && !outside && !layers.day.src) layers.day.src = `${IMG}/cave_day.webp`;
    const ajar = outside && mood === 'ember';
    if (outside && day < 1 && !grass.night.src) grass.night.src = `${IMG}/outside_night.webp`;
    if (outside && day > 0 && !grass.day.src) grass.day.src = `${IMG}/outside_day.webp`;
    if (ajar && !grass.ajar.src) grass.ajar.src = `${IMG}/outside_ajar.webp`;
    grass.night.style.opacity = outside ? 1 : 0;
    grass.day.style.opacity = outside ? day : 0;
    grass.ajar.style.opacity = ajar ? 1 : 0;
    node.classList.toggle('outside', outside);
    for (const img of [...Object.values(layers), ...Object.values(grass)]) {
      Object.assign(img.style, { left: `${p.dx}px`, top: `${p.dy}px`, width: `${p.dw}px`, height: `${p.dh}px` });
    }
    layers.day.style.opacity = layers.day.src ? day : 0;
    layers.lit.style.opacity = burning ? 1 : 0;
    node.style.setProperty('--day', day);
    node.style.setProperty('--fire-y', `${fireY * h}px`);
    node.style.setProperty('--photo-bottom', `${p.dy + p.dh}px`);
    node.classList.toggle('burning', burning);
    fire.classList.toggle('on', burning);
    fire.classList.toggle('ember', mood === 'ember');

    const onFloor = (x, y) => inFloor((w / 2 + x - p.dx) / p.dw, (fireY * h + y - p.dy) / p.dh, outside ? GRASS : FLOOR);
    const round = burning || mood; // quây quanh đống lửa, thay vì mỗi người một việc
    const jobs = round ? null : crew(people.map((m) => m.id), now);
    const seats = round ? fireSeats(people, avatarScale, onFloor) : restSeats(people.map((m) => m.id), w / 2 - 6);
    const present = new Set(people.map((m) => m.id));
    for (const [id, man] of men) {
      if (!present.has(id)) {
        man.shadow.remove();
        man.spot.remove();
        men.delete(id);
      }
    }
    stage.querySelectorAll('.bubble').forEach((b) => b.remove());
    people.forEach((m, i) => {
      const seat = seats[i];
      const action = round ? (mood === 'cheer' ? 'cheer' : said.has(m.id) ? 'toast' : 'fire') : jobs.get(m.id);
      let man = men.get(m.id);
      if (!man) {
        man = { ...caveman(m.id, seat.width), spot: m.nickname ? el('button.spot', { type: 'button' }) : el('div.spot'), shadow: el('div.shadow') };
        man.spot.append(man.node);
        stage.append(man.shadow, man.spot);
        men.set(m.id, man);
      }
      if (m.nickname) {
        man.spot.setAttribute('aria-label', m.nickname);
        man.spot.onclick = () => showName(man.spot, m.id === meId ? 'Bạn' : m.nickname);
      }
      const size = man.set({
        action, width: seat.width, me: m.id === meId, flipped: seat.x < 0,
        tilt: action === 'SLEEP' ? (mix(m.id, 0, 202) % 1000 / 999 - 0.5) * 5 : 0,
      });
      const depth = round ? seat.depth : seat.behind ? -0.5 : seat.feetY / 100;
      man.spot.style.transform = `translate(${seat.x - size.w / 2}px, ${seat.feetY - size.h}px)`;
      man.spot.style.zIndex = 200 + Math.round(depth * 100) + (depth >= 0 ? 1 : 0);
      const long = seat.width * (POSE[action] === 'lying' ? 1.7 : 1) * 1.1;
      Object.assign(man.shadow.style, {
        width: `${long}px`, height: `${long * 0.26}px`, transform: `translate(${seat.x - long / 2}px, ${seat.feetY - long * 0.13}px)`,
      });
      if (burning && said.has(m.id)) {
        // Người phía sau lửa: bong bóng trên đầu; phía trước: dưới chân, để không che ai.
        const above = seat.depth < 0.3;
        // Hai người ngồi sát nhau phía trước: tách bong bóng sang hai bên.
        const wide = above || Math.abs(seat.x) < 10 ? seat.x : Math.sign(seat.x) * Math.max(78, Math.abs(seat.x));
        const bx = Math.min(100, Math.max(-100, wide));
        const y = above ? seat.feetY - seat.width * 1.3 - 4 : seat.feetY + 4;
        stage.append(el(`div.bubble.${above ? 'above' : 'below'}`, {
          style: { left: `${bx}px`, top: `${y}px`, '--tail': `${seat.x - bx}px` },
        }, el('span', said.get(m.id))));
      }
    });
    separateBubbles();
    // Câu dài trên màn thấp vẫn có thể chạm nút: kéo bong bóng lên cho đủ hở.
    const limit = node.getBoundingClientRect().bottom - state.reserve;
    for (const b of state.reserve ? stage.querySelectorAll('.bubble.below') : []) {
      const over = b.firstChild.getBoundingClientRect().bottom - limit;
      if (over > 0) b.style.top = `${parseFloat(b.style.top) - over}px`;
    }
  }

  /** Bong bóng đè nhau thì đẩy ra xa: phía sau lửa đẩy lên, phía trước đẩy xuống. */
  function separateBubbles() {
    for (const [side, dir] of [['above', -1], ['below', 1]]) {
      const placed = [];
      const items = [...stage.querySelectorAll(`.bubble.${side}`)].map((b) => ({ b, r: b.firstChild.getBoundingClientRect() }));
      items.sort((p, q) => dir * (p.r.top - q.r.top));
      for (const { b, r } of items) {
        let shift = 0;
        for (const o of placed) {
          const apart = r.right + 4 <= o.left || o.right + 4 <= r.left;
          const clear = dir < 0 ? r.bottom + shift + 9 <= o.top : r.top + shift - 9 >= o.bottom;
          if (!apart && !clear) shift = dir < 0 ? o.top - 9 - r.bottom : o.bottom + 9 - r.top;
        }
        if (shift) b.style.top = `${parseFloat(b.style.top) + shift}px`;
        placed.push({ left: r.left, right: r.right, top: r.top + shift, bottom: r.bottom + shift });
      }
    }
  }

  const resize = new ResizeObserver(draw);
  resize.observe(node);
  return {
    node,
    update(next) { state = { ...state, ...next }; draw(); },
    tick: draw, // gọi đầu mỗi phút
    destroy() { resize.disconnect(); clearTimeout(named); },
  };
}

/** Cửa hang nhỏ ở thẻ hội: mở thì có lửa bên trong, đóng thì tảng đá chắn cửa; `ajar`: đá hé ra, thấy ánh lửa. */
export function caveMouth(open, ajar = false) {
  const flame = (color, w, h, cls) => svg('path', {
    class: cls, fill: color,
    d: `M${42 - w / 2} 68C${42 - w / 2} ${68 - h * 0.45} ${42 - w * 0.15} ${68 - h * 0.75} 42 ${68 - h}C${42 + w * 0.15} ${68 - h * 0.75} ${42 + w / 2} ${68 - h * 0.45} ${42 + w / 2} 68Z`,
  });
  return svg('svg', { class: 'mouth', viewBox: '0 0 84 70', 'aria-hidden': 'true' },
    svg('path', { d: 'M0 70C0 3.5 84 3.5 84 70Z', fill: '#362C25' }),
    svg('circle', { cx: 15, cy: 43, r: 3.4, fill: '#4A3D33' }),
    svg('circle', { cx: 70.5, cy: 49, r: 2.5, fill: '#4A3D33' }),
    svg('circle', { cx: 25, cy: 21, r: 2.1, fill: '#4A3D33' }),
    svg('path', { d: 'M25 70V43.4C25 19.6 59 19.6 59 43.4V70Z', fill: '#0B0908' }),
    ...(ajar ? [svg('circle', { cx: 42, cy: 60, r: 15, fill: '#FF9F43', opacity: 0.35 }), flame('#DA291C', 11, 20, 'flick'), flame('#F2C200', 5.5, 10, 'flick slow'), svg('circle', { cx: 62, cy: 56, r: 14, fill: '#5E5650' })] : open
      ? [svg('circle', { cx: 42, cy: 60, r: 14, fill: '#FF9F43', opacity: 0.28 }), flame('#DA291C', 13.4, 25, 'flick'), flame('#F2C200', 6.7, 12.6, 'flick slow')]
      : [svg('circle', { cx: 42, cy: 56, r: 16, fill: '#5E5650' }), svg('circle', { cx: 37, cy: 50.4, r: 5.9, fill: '#fff', opacity: 0.1 })]));
}

/** Pháo giấy đỏ – vàng – trắng. Trả về hàm dừng. */
export function confetti(canvas) {
  const ctx = canvas.getContext('2d');
  const colors = ['#DA291C', '#F2C200', '#FFFFFF', '#7A0E10'];
  const flakes = Array.from({ length: 90 }, () => ({
    x: Math.random(), speed: 0.6 + Math.random(), w: 6 + Math.random() * 8,
    color: colors[Math.floor(Math.random() * 4)], phase: Math.random(), spin: Math.PI * (1 + Math.random() * 2),
  }));
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  let frame = 0;
  function draw(ms) {
    const ratio = Math.min(devicePixelRatio || 1, 2), w = canvas.clientWidth, h = canvas.clientHeight;
    if (canvas.width !== Math.round(w * ratio) || canvas.height !== Math.round(h * ratio)) {
      canvas.width = Math.round(w * ratio);
      canvas.height = Math.round(h * ratio);
    }
    ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
    ctx.clearRect(0, 0, w, h);
    for (const f of flakes) {
      const p = ((ms / 5000) * f.speed + f.phase) % 1;
      ctx.save();
      ctx.translate(f.x * w + Math.sin((p * 4 + f.phase) * 2 * Math.PI) * 24, p * (h + 60) - 30);
      ctx.rotate(p * f.spin);
      ctx.fillStyle = f.color;
      ctx.fillRect(-f.w / 2, -f.w / 4, f.w, f.w / 2);
      ctx.restore();
    }
    if (!still) frame = requestAnimationFrame(draw);
  }
  frame = requestAnimationFrame(draw);
  return () => cancelAnimationFrame(frame);
}
