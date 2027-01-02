// Các màn hình. Mỗi hàm trả về { node, … }; dữ liệu và hành động do app.js đưa vào.

import { crew, localNow } from './activity.js';
import { campfire, caveMouth, caveman, caveScene, confetti, recentSayings } from './scene.js';
import { ask, clay, confirmAction, el, sheet, svg } from './ui.js';

const FIRE_MINUTES = 30; // LIGHT_MINUTES trên máy chủ
const GROUP_NAME_MAX = 60; // như máy chủ
const DEMO_CREW = [-11, -12, -13, -14].map((id) => ({ id, nickname: '' }));

function person(id, width, options, name) {
  const man = caveman(id, width);
  man.set(options);
  if (name === undefined) return man.node;
  return el(`div.person${options.me ? '.me' : ''}`, man.node, el('span', options.me ? 'Bạn' : name));
}

function welcome(...content) {
  const scene = caveScene({ fireY: 0.31, avatarScale: 0.72 });
  scene.node.classList.add('fixed');
  scene.update({ people: DEMO_CREW, burning: true });
  return {
    node: el('main.screen.welcome', scene.node, el('div.scroll', el('div.window'), el('h1.logo', 'VÀO HANG'), ...content)),
    destroy: scene.destroy,
  };
}

const codeBox = (code, button) => el('div.invite', el('div.grow', el('span.kicker', '🔑 MÃ MỜI'), el('strong', code)), button);

// ---- iPhone mở bằng Safari thường -------------------------------------------------------------

/** `code`: mã trong link mời. App cài xong không đọc được link này, nên chép sẵn để dán. */
export function installScreen({ code, copyCode, inSafari }) {
  const step = (icon, text) => el('li', el('span', text), el('i', { 'aria-hidden': 'true' }, icon));
  // Đúng hình nút Chia sẻ của iPhone: khung vuông hở nóc, mũi tên đi lên.
  const share = svg('svg', { class: 'share', viewBox: '0 0 24 24' },
    svg('path', { d: 'M8 9H5.5V21.5H18.5V9H16M12 15V2.5M8 6L12 2.2L16 6' }));
  const copy = clay('📋 Chép', async () => { if (await copyCode(code)) copy.firstChild.textContent = '✓ Đã chép'; }, { kind: 'stone' });
  return welcome(code && codeBox(code, copy), el('ol.steps',
    !inSafari && step('🧭', 'Mở trang này bằng Safari'),
    step(share, 'Bấm Chia sẻ'),
    step('➕', 'Chọn “Thêm vào MH chính”'),
    step('🔥', 'Mở Vào Hang từ màn hình chính')));
}

// ---- Đăng ký ------------------------------------------------------------------------------------

export function onboardingScreen({ register }) {
  const rule = (icon, text) => el('div.rule', el('i', { 'aria-hidden': 'true' }, icon), text);
  const go = clay('🔥  Vào hang', null, { disabled: true });
  go.type = 'submit';
  const input = el('input', {
    type: 'text', id: 'nickname', maxLength: 40, placeholder: 'vd. Tuấn Tối Cổ', autocomplete: 'off', spellcheck: false,
    oninput: () => { go.disabled = !input.value.trim(); },
  });
  return welcome(el('form.stack', { onsubmit: (e) => { e.preventDefault(); register(input.value.trim()); } },
    el('div.field', el('label', { htmlFor: 'nickname' }, 'Biệt danh trong hang'), input),
    el('div.rules', rule('🤝', 'Chỉ anh em'), rule('🤐', 'Không chat'), rule('📵', 'Không chụp'), rule('🙅', 'Không chê')),
    go));
}

// ---- Hội anh em -----------------------------------------------------------------------------------

const WEEKDAYS = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];

function matchCard(match) {
  const kickoff = new Date(match.kickoff);
  const minutes = Math.floor((kickoff - Date.now()) / 60000);
  // Đếm theo ngày trên lịch: tối T5 nhìn trận sáng T7 là "còn 2 ngày", dù chưa đủ 48 giờ.
  const midnight = (t) => new Date(t.getFullYear(), t.getMonth(), t.getDate());
  const days = Math.round((midnight(kickoff) - midnight(new Date())) / 864e5);
  const live = match.status === 'LIVE' || minutes < 0;
  const goals = match.home ? [match.mu_goals, match.opp_goals] : [match.opp_goals, match.mu_goals];
  const between = match.status === 'LIVE' && goals.every(Number.isInteger) ? goals.join(' – ') : '–';
  const countdown = live ? 'Đang đá'
    : minutes < 60 ? `còn ${minutes} phút`
      : minutes < 1440 ? `còn ${Math.floor(minutes / 60)} giờ` : `còn ${days} ngày`;
  const two = (n) => String(n).padStart(2, '0');
  const when = `${WEEKDAYS[kickoff.getDay()]} ${kickoff.getDate()}/${kickoff.getMonth() + 1} · ${two(kickoff.getHours())}:${two(kickoff.getMinutes())}`;
  return el('section.card.match',
    el('div.ball', { 'aria-hidden': 'true' }, '⚽'),
    el('div.row', !live && el('span.kicker', 'TRẬN TỚI'), el('span.pill', countdown)),
    el('h2', match.home ? `MU  ${between}  ${match.opponent}` : `${match.opponent}  ${between}  MU`),
    el('p', [match.competition, when].filter(Boolean).join(' · ') + (kickoff.getHours() < 6 ? '  🌙' : '')));
}

function pushCard(push, actions) {
  if (push.denied) {
    return el('section.card.push', el('h2', '🔕 Thông báo đang tắt'), el('p', 'Bật lại trong Cài đặt → Thông báo → Vào Hang'));
  }
  const option = (mode, text) => el('button', {
    type: 'button', role: 'radio', 'aria-checked': String(push.mode === mode), onclick: () => actions.choosePush({ mode }),
  }, text);
  const time = el('input', {
    type: 'time', value: push.morning_time, 'aria-label': 'Giờ báo sáng', required: true,
    onchange: () => time.value && actions.choosePush({ morning_time: time.value }),
  });
  return el('section.card.push',
    el('div.row.between', el('h2', '🔔 Thông báo'),
      push.on && el('button.text', { type: 'button', onclick: actions.disablePush }, 'Tắt')),
    el('div.choice', { role: 'radiogroup', 'aria-label': 'Lúc báo' }, option('now', 'Báo luôn'), option('morning', 'Để sáng báo')),
    push.mode === 'morning' && el('label.row.between', '🌅 Báo lúc', time),
    !push.on && clay('Bật thông báo', actions.enablePush));
}

function groupMenu(group, actions) {
  const leaving = group.status === 'pending'
    ? ['✖️', 'Huỷ yêu cầu', `Huỷ yêu cầu vào hội "${group.name}"?`, null]
    : ['🚪', 'Rời hội', `Rời hội "${group.name}"?`,
      !group.is_owner ? null : group.next_owner ? `${group.next_owner.nickname} sẽ làm chủ hội.` : 'Hội sẽ bị xoá.'];
  const [icon, leave, question, consequence] = leaving;
  sheet((close) => {
    const item = (spec, sign, text, act) => el(spec, { type: 'button', onclick: () => { close(); act(); } },
      el('i', { 'aria-hidden': 'true' }, sign), el('span', text));
    return [
      el('h2', group.name),
      group.is_owner && item('button.line.plain', '✏️', 'Đổi tên', () => ask('Đổi tên hội', 'Lưu',
        (name) => actions.renameGroup(group.id, name), { value: group.name, max: GROUP_NAME_MAX })),
      item('button.line.plain', icon, leave, () => confirmAction(question, consequence, leave, () => actions.leaveGroup(group.id))),
      group.is_owner && item('button.line.plain.warn', '🗑️', 'Xoá hội', () => confirmAction(`Xoá hội "${group.name}"?`,
        'Hội mất với tất cả mọi người, không lấy lại được.', 'Xoá hội', () => actions.deleteGroup(group.id))),
    ].filter(Boolean);
  });
}

function groupCard(group, meId, actions) {
  const open = group.cave?.status === 'OPEN';
  const pending = group.status === 'pending';
  const head = el('div.row', caveMouth(open), el('div.grow',
    el('h2', group.name), el('p', pending ? '⏳ Chờ duyệt' : `👥 ${group.members.length}${open ? '' : '  ·  MU thua → 🔥'}`)),
  el('button.text.more', { type: 'button', 'aria-label': `Tuỳ chọn hội ${group.name}`, onclick: () => groupMenu(group, actions) }, '⋯'));
  if (pending) return el('section.card.group', head);
  // Hang đóng: mỗi người một việc theo giờ trên máy, chỉ để trang trí.
  const jobs = open ? null : crew(group.members.map((m) => m.id), localNow());
  return el(`section.card.group${open ? '.open' : ''}`, head,
    el('div.members', group.members.map((m) => person(m.id, 46, { action: open ? 'SIT' : jobs.get(m.id), me: m.id === meId }, m.nickname))),
    open && clay('🔥  Vào hang', () => actions.openCave(group.cave.id), { pulse: true }),
    group.invite_code && codeBox(group.invite_code, clay('📤 Gửi', () => actions.shareCode(group), { kind: 'stone' })),
    (group.pending || []).map((p) => el('div.row', person(p.id, 36, { action: 'SIT' }),
      el('span.grow.name', `${p.nickname} 🙋`),
      el('button.text.reject', { type: 'button', 'aria-label': `Từ chối ${p.nickname}`, onclick: () => confirmAction(
        `Từ chối ${p.nickname}?`, null, 'Từ chối', () => actions.reject(group.id, p.id)) }, '✕'), clay('✓ Duyệt', () => actions.approve(group.id, p.id)))));
}

export function homeScreen(actions) {
  const node = el('main.screen.home');
  let last = null;
  const draw = (data) => {
    last = data;
    const { nickname, meId, groups, match, push, offline } = data;
    // Đang mở bộ chọn giờ thì không vẽ lại, kẻo nó đóng mất.
    if (node.contains(document.activeElement) && document.activeElement.type === 'time') return;
    const scrolled = [...node.querySelectorAll('.members')].map((m) => m.scrollLeft);
    // Chưa có hội thì việc đầu tiên là vào hội: hai nút lên trước, trận tới và thông báo xuống dưới.
    const newcomer = groups?.length === 0;
    const news = [match && matchCard(match), push && !push.on && pushCard(push, actions)].filter(Boolean);
    node.replaceChildren(
      el('header.row', el('div.grow', el('span.kicker.gold', 'VÀO HANG'), el('button.hello', {
        type: 'button', title: 'Đổi biệt danh', onclick: () => ask('Biệt danh trong hang', 'Lưu', actions.rename, { value: nickname || '' }),
      }, el('h1', `Chào ${nickname || 'anh em'} 👋`, el('small', { 'aria-hidden': 'true' }, ' ✏️')))),
        el('button.text.refresh', { type: 'button', 'aria-label': 'Tải lại', onclick: actions.refresh }, '↻')),
      ...(offline ? [el('section.card.offline.row', el('h2.grow', '📡 Mất kết nối'), clay('Thử lại', actions.refresh, { kind: 'stone' }))] : []),
      ...(newcomer ? [] : news),
      el('div.pair', clay('＋  Tạo hội', () => ask('Đặt tên hội', 'Tạo hội', actions.createGroup, { max: GROUP_NAME_MAX })),
        clay('🔑  Nhập mã', () => ask('Mã mời (6 ký tự)', 'Xin vào', actions.joinGroup, { code: true }), { kind: 'stone' })),
      ...(groups === null ? (offline ? [] : [el('div.card.ghost', { 'aria-hidden': 'true' })])
        : groups.length ? [el('h3', 'Hội anh em'), ...groups.map((g) => groupCard(g, meId, actions))]
          : [el('div.empty', campfire(120, false), el('p', 'Chưa có hội nào')), ...news]),
      ...(push?.on ? [pushCard(push, actions)] : []),
    );
    node.querySelectorAll('.members').forEach((m, i) => { m.scrollLeft = scrolled[i] || 0; });
  };
  return { node, update: draw, tick: () => last && draw(last) };
}

// ---- Trong hang --------------------------------------------------------------------------------------

export function caveScreen(actions) {
  const scene = caveScene({ fireY: 0.6 });
  const title = el('button.text.back', { type: 'button', onclick: actions.home });
  const score = el('div.score');
  const lost = el('div.lost', { hidden: true, role: 'status' }, '📡 Mất kết nối');
  const clock = el('b');
  const bar = el('i');
  const timer = el('div.timer', el('div.row.between', el('span', { 'aria-hidden': 'true' }, '🔥'), clock), el('div.bar', bar));
  const panel = el('div.panel');
  const node = el('main.screen.cave', scene.node, el('div.top', title, score, timer, lost), panel);
  let cave = null, expired = null, shown = '';

  function countdown() {
    const until = cave?.lights.on && cave.status === 'OPEN' ? cave.lights.until : null;
    timer.hidden = !until;
    if (!until) return;
    const left = Math.max(0, Math.floor((new Date(until) - Date.now()) / 1000));
    clock.textContent = `${Math.floor(left / 60)}:${String(left % 60).padStart(2, '0')}`;
    bar.style.width = `${Math.min(100, left / (FIRE_MINUTES * 60) * 100)}%`;
    if (left === 0 && expired !== until) {
      expired = until; // mỗi lượt lửa chỉ hỏi lại một lần
      actions.refresh();
    }
  }
  const every = setInterval(countdown, 1000);

  function openChoices() {
    sheet((close) => [
      ...cave.choices.map((c) => el('button.line', { type: 'button', onclick: () => { close(); actions.pat(c.id); } }, el('i', '🍺'), el('span', c.text))),
      ...[...cave.pats].reverse().map((p) => el('div.pat', person(p.from_id, 34, { action: 'SIT' }),
        el('div', el('b', p.from), el('p', `“${p.text}”`)))),
    ]);
  }

  return {
    node,
    setOffline(off) { lost.hidden = !off; },
    get cave() { return cave; },
    update(next, groupName, meId) {
      cave = next;
      const open = cave.status === 'OPEN', burning = open && cave.lights.on;
      title.textContent = `‹  ${groupName || 'Hội anh em'}`;
      score.textContent = cave.score || '';
      score.hidden = !cave.score;
      scene.update({ people: cave.inside, meId, burning, said: burning ? recentSayings(cave) : new Map() });
      countdown();
      // Chỉ dựng lại nút khi tình trạng đổi, để không mất cú chạm đúng lúc trang tự tải lại.
      const now = [open, burning, cave.me_inside, cave.pats.length === 0].join();
      if (now === shown) return;
      shown = now;
      const out = () => clay('🚪  Ra ngoài thôi!', actions.leave, { kind: 'stone.mute' });
      panel.replaceChildren(...(!open ? []
        : !cave.me_inside ? [clay('🔥  Vào hang', actions.enter, { pulse: true })]
          : burning ? [clay('🍺  Zô!', openChoices, { pulse: !cave.pats.length }),
            el('div.pair', clay('📣  Rủ anh em', actions.invite, { kind: 'stone' }), out())]
            : [out()]));
      scene.update({ reserve: panel.offsetHeight });
    },
    tick: scene.tick,
    destroy() {
      clearInterval(every);
      scene.destroy();
    },
  };
}

// ---- Ra khỏi hang --------------------------------------------------------------------------------------

export function celebrateScreen({ home }) {
  const canvas = el('canvas', { 'aria-hidden': 'true' });
  const node = el('main.screen.celebrate', canvas, el('div.party',
    el('div.jumpers', [-21, -22, -23, -24].map((id, i) => el('div', { style: { '--i': i } }, person(id, 72, { action: 'cheer' })))),
    el('h1', 'RA KHỎI HANG!'),
    clay('🎉  Ăn mừng', home, { kind: 'white' })));
  return { node, destroy: confetti(canvas) };
}
