// Điều phối: đang ở màn nào, tải dữ liệu, gọi API, mở từ thông báo.

import { account, api } from './api.js';
import { choose, disable, enable, onNotificationTap, pushState } from './push.js';
import { caveScreen, celebrateScreen, homeScreen, installScreen, onboardingScreen } from './screens.js';
import { ask, closeOverlays, message } from './ui.js';

const root = document.getElementById('app');
const busyBar = document.getElementById('busy');
const POLL_MS = 15000;

let screen = null;
let busy = false;
let groups = null, match = null, push = null;

function show(next) {
  screen?.destroy?.();
  closeOverlays();
  screen = next;
  root.replaceChildren(next.node);
  scrollTo(0, 0);
}

/** Chạy một việc do người dùng bấm: hiện vạch chờ, bấm liên tiếp thì bỏ qua, lỗi thì hiện lời giải thích. */
async function run(task) {
  if (busy) return;
  busy = true;
  busyBar.hidden = false;
  try {
    await task();
  } catch (error) {
    if (signedOut(error)) return;
    if (error.gone) await backHome();
    else message(error.name === 'Error' && error.status !== undefined ? error.message : 'Có lỗi. Thử lại sau.');
  } finally {
    busy = false;
    busyBar.hidden = true;
  }
}

/** Như `run`, nhưng đang dở việc khác thì đợi: người dùng đã xác nhận rồi, đừng lặng lẽ bỏ qua. */
function runNext(task) {
  if (busy) setTimeout(() => runNext(task), 200);
  else run(task);
}

/** Máy chủ không còn nhận tài khoản này: về màn đăng ký. */
function signedOut(error) {
  if (error.status !== 401) return false;
  account.clear();
  groups = match = push = null;
  offline = false;
  start();
  return true;
}

// ---- Hội anh em ----

const homeActions = {
  refresh: () => run(load),
  createGroup: (name) => run(async () => { await api.createGroup(name); await load(); }),
  joinGroup: (code) => run(async () => {
    const { status } = await api.joinGroup(code);
    await load();
    if (status === 'pending') message('Đã gửi xin vào hội. Đợi chủ hội duyệt nhé.');
  }),
  renameGroup: (id, name) => runNext(async () => { await api.renameGroup(id, name); await load(); }),
  leaveGroup: (id) => runNext(async () => { await api.leaveGroup(id); await load(); }),
  deleteGroup: (id) => runNext(async () => { await api.deleteGroup(id); await load(); }),
  approve: (groupId, userId) => run(async () => { await api.approve(groupId, userId); await load(); }),
  reject: (groupId, userId) => runNext(async () => { await api.reject(groupId, userId); await load(); }),
  rename: (nickname) => runNext(async () => { await api.rename(nickname); account.rename(nickname); await load(); }),
  openCave: (id) => run(() => openCave(id)),
  shareCode,
  enablePush: () => run(async () => { push = await enable(push); drawHome(); }),
  disablePush: () => run(async () => { push = await disable(push); drawHome(); }),
  choosePush: (change) => run(async () => { push = await choose(push, change); drawHome(); }),
};
const home = homeScreen(homeActions);

let offline = false;
let drawn = '';

/** `quiet`: tự tải lại, chỉ vẽ khi có gì mới để không làm mất cú chạm đang dở. */
function drawHome(quiet = false) {
  const data = { nickname: account.nickname, meId: account.userId, groups, match, push, offline };
  const now = JSON.stringify(data);
  if (quiet && now === drawn) return;
  drawn = now;
  home.update(data);
}

let loads = 0;

/** Tải màn chính. Không có mạng thì giữ danh sách cũ và hiện nút "Thử lại", không ném lỗi. */
async function load({ quiet = false } = {}) {
  const turn = ++loads;
  try {
    // Trận tới và thẻ thông báo: lỗi thì bỏ qua, không chặn danh sách hội.
    const [g, m, p] = await Promise.all([
      api.groups(), api.nextMatch().catch(() => match), quiet ? push : pushState().catch(() => push)]);
    if (turn !== loads) return; // đã có lần tải mới hơn, đừng để hội vừa xoá hiện lại
    groups = account.groups = g;
    match = m;
    // Chưa bật thì lựa chọn mới chỉ nằm trên trang: giữ lại, đừng để lần tải này xoá mất.
    if (!quiet) push = p && push && !p.on && !push.on ? { ...p, mode: push.mode, morning_time: push.morning_time } : p;
    offline = false;
  } catch (error) {
    if (turn !== loads || signedOut(error)) return;
    offline = true;
  }
  drawHome(quiet);
}

// Màn chính đang mở thì tự tải lại, để thấy người xin vào, người được duyệt, hang vừa mở.
home.refresh = () => { if (!busy) load({ quiet: true }); };

function goHome() {
  drawHome();
  show(home);
  run(load);
}

/** Hội không còn (bị xoá, hoặc mình đã rời): lặng lẽ về màn chính với danh sách mới. */
async function backHome() {
  if (screen !== home) {
    drawHome();
    show(home);
  }
  await load();
}

async function shareCode(group) {
  const url = `${location.origin}/#ma=${group.invite_code}`;
  const text = `Vào hội "${group.name}" trên app Vào Hang nhé – MU thua thì cả hội vào hang 🔥\nMã mời: ${group.invite_code}`;
  try {
    if (navigator.share) await navigator.share({ text, url });
    else {
      await navigator.clipboard.writeText(`${text}\n${url}`);
      message('Đã chép mã mời.');
    }
  } catch { /* người dùng đóng bảng chia sẻ */ }
}

// ---- Trong hang ----

async function openCave(id, first = api.cave) {
  groups ??= await api.groups();
  const cave = await first(id);
  let latest = 0, misses = 0;
  const here = caveScreen({
    home: goHome,
    enter: () => run(() => change((c) => api.enter(c, 'app'))),
    pat: (lineId) => run(() => change((c) => api.pat(c, lineId))),
    invite: () => run(async () => {
      const { recipients } = await api.invite(id);
      message(recipients ? `Đã rủ ${recipients} anh em đang thức.` : 'Giờ chưa gọi được ai. Lát nữa rủ lại nhé.');
    }),
    leave: () => run(async () => { await api.leave(id); drawHome(); show(home); await load(); }),
    refresh,
  });
  const apply = (next) => {
    const wasInside = here.cave?.me_inside;
    if (wasInside && next.status === 'CLOSED') return celebrate(); // thông báo có thể trễ hoặc mất
    here.update(next, groups.find((g) => g.id === next.group_id)?.name, account.userId);
  };
  // Câu trả lời cũ về sau câu trả lời mới thì bỏ.
  async function change(call) {
    const turn = ++latest;
    const next = await call(id);
    misses = 0;
    here.setOffline(false);
    if (turn === latest && screen === here) apply(next);
  }
  async function refresh() {
    if (!busy) await change(api.cave).catch((error) => {
      if (signedOut(error) || screen !== here) return;
      if (error.gone) backHome();
      else if (++misses >= 2) here.setOffline(true); // hụt một lần là chuyện thường, hai lần mới báo
    });
  }
  here.refresh = refresh;
  show(here);
  apply(cave);
}

function celebrate() {
  show(celebrateScreen({ home: goHome }));
  api.telemetry('exit_celebration_opened');
}

// ---- Mở từ thông báo ----

function openFromNotification(hash) {
  if (!account.token) return;
  if (busy) return void setTimeout(() => openFromNotification(hash), 200); // đang dở việc khác: đừng làm mất cú chạm
  if (hash === '#celebrate') return celebrate();
  const id = Number(new URLSearchParams(hash.slice(1)).get('cave'));
  if (id > 0) run(() => openCave(id));
  else goHome();
}

// ---- Mở từ link mời ----

const codeIn = (hash) => /^#ma=([A-Z0-9]{6})$/i.exec(hash)?.[1].toUpperCase();

async function copyCode(code) {
  try {
    await navigator.clipboard.writeText(code);
    return true;
  } catch {
    return false; // mã vẫn nằm trên màn hình
  }
}

const askCode = (code) => ask('Mã mời (6 ký tự)', 'Xin vào', homeActions.joinGroup, { code: true, value: code });

// ---- Khởi động ----

const isIos = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
// Chỉ Safari mới thêm được vào màn hình chính theo cách này; Zalo, Messenger, Chrome… tự khai tên trong UA.
const inSafari = /Version\/[\d.]+.*Safari\//.test(navigator.userAgent) && !/CriOS|FxiOS|EdgiOS|GSA|Zalo|FBAN|FBAV|Instagram|Line\//.test(navigator.userAgent);
const installed = navigator.standalone === true || matchMedia('(display-mode: standalone)').matches;

function start() {
  const hash = location.hash;
  const code = codeIn(hash);
  // Màn cài đặt giữ nguyên link, để mở lại bằng Safari vẫn còn mã. Bộ nhớ của Safari và của app trên màn hình chính tách nhau: đăng ký trong Safari là mất tài khoản sau khi cài.
  if (isIos && !installed) return show(installScreen({ code, copyCode, inSafari }));
  if (hash) history.replaceState(null, '', '/');
  if (!account.token) {
    return show(onboardingScreen({
      register: (nickname) => run(async () => {
        const { user_id: userId, token } = await api.createUser(nickname);
        account.save({ token, userId, nickname });
        drawHome();
        show(home);
        await load();
        if (code) askCode(code);
      }),
    }));
  }
  groups = account.groups;
  if (code) {
    goHome();
    return askCode(code);
  }
  if (hash.length > 1) {
    drawHome();
    show(home);
    return openFromNotification(hash);
  }
  goHome();
}

addEventListener('hashchange', () => {
  const hash = location.hash;
  if (hash.length > 1 && account.token) {
    history.replaceState(null, '', '/');
    const code = codeIn(hash);
    if (code) askCode(code);
    else openFromNotification(hash);
  }
});
onNotificationTap(openFromNotification);
document.addEventListener('visibilitychange', () => {
  if (document.hidden || !account.token) return;
  screen?.tick?.();
  if (screen === home) { if (!busy) load(); } else screen?.refresh?.();
});
setInterval(() => { if (!document.hidden) screen?.refresh?.(); }, POLL_MS);
(function everyMinute() {
  setTimeout(() => { if (!document.hidden) screen?.tick?.(); everyMinute(); }, 60000 - (Date.now() % 60000));
})();

start();
