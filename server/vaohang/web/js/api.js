// Gọi API cùng địa chỉ. Tài khoản chỉ nằm trong máy này, như app Android.

const KEYS = { token: 'vh.token', userId: 'vh.userId', nickname: 'vh.nickname', groups: 'vh.groups' };

export const account = {
  get token() { return localStorage.getItem(KEYS.token); },
  get userId() { return Number(localStorage.getItem(KEYS.userId)); },
  get nickname() { return localStorage.getItem(KEYS.nickname); },
  save({ token, userId, nickname }) {
    localStorage.setItem(KEYS.userId, userId);
    localStorage.setItem(KEYS.nickname, nickname);
    localStorage.setItem(KEYS.token, token);
  },
  /** Danh sách hội lần trước, để mở app là có cái xem ngay khi mạng chậm. */
  get groups() { try { return JSON.parse(localStorage.getItem(KEYS.groups)); } catch { return null; } },
  set groups(list) { localStorage.setItem(KEYS.groups, JSON.stringify(list)); },
  rename(nickname) { localStorage.setItem(KEYS.nickname, nickname); },
  clear() { Object.values(KEYS).forEach((k) => localStorage.removeItem(k)); },
};

const FRIENDLY = {
  lights_off: 'Lửa tắt rồi. Trận sau anh em nhóm lửa tiếp.',
  cave_closed: 'Hang đã đóng – MU thắng rồi!',
  already_invited: 'Trận này bạn rủ anh em rồi.',
  too_many_pats: 'Zô đủ rồi, đi ngủ thôi!',
  not_inside: 'Vào hang trước đã.',
  bad_code: 'Mã mời không đúng.',
  group_full: 'Hội đã đủ 10 người.',
};

// Hội đã xoá, mình đã rời, hoặc người xin vào đã rút: không phải lỗi, chỉ cần về màn chính tải lại.
const GONE = ['cave_not_found', 'not_member', 'group_not_found', 'not_owner', 'no_request', 'conflict', 'already_member'];

export class ApiError extends Error {
  constructor(status, detail) {
    super(status ? FRIENDLY[detail] || `Có lỗi (${status}). Thử lại sau.` : 'Không kết nối được máy chủ.');
    this.status = status;
    this.detail = detail;
    this.gone = GONE.includes(detail);
  }
}

async function call(method, path, body) {
  const headers = {};
  if (account.token) headers.Authorization = `Bearer ${account.token}`;
  if (body) headers['Content-Type'] = 'application/json';
  const abort = new AbortController();
  const timer = setTimeout(() => abort.abort(), 15000);
  let response, data;
  try {
    response = await fetch(path, { method, headers, body: body && JSON.stringify(body), signal: abort.signal, cache: 'no-store' });
    data = await response.json().catch(() => null);
  } catch {
    throw new ApiError(0, 'network');
  } finally {
    clearTimeout(timer);
  }
  if (!response.ok) throw new ApiError(response.status, data?.detail);
  return data;
}

export const api = {
  createUser: (nickname) => call('POST', '/v1/users', { nickname }),
  rename: (nickname) => call('PATCH', '/v1/me', { nickname }),
  groups: () => call('GET', '/v1/groups'),
  createGroup: (name) => call('POST', '/v1/groups', { name }),
  joinGroup: (code) => call('POST', '/v1/groups/join', { invite_code: code }),
  renameGroup: (id, name) => call('PATCH', `/v1/groups/${id}`, { name }),
  leaveGroup: (id) => call('DELETE', `/v1/groups/${id}/members/me`),
  deleteGroup: (id) => call('DELETE', `/v1/groups/${id}`),
  approve: (groupId, userId) => call('POST', `/v1/groups/${groupId}/members/${userId}/approve`),
  reject: (groupId, userId) => call('DELETE', `/v1/groups/${groupId}/members/${userId}`),
  nextMatch: () => call('GET', '/v1/matches/next'),
  cave: (id) => call('GET', `/v1/caves/${id}`),
  enter: (id, source) => call('POST', `/v1/caves/${id}/enter`, { source }),
  leave: (id) => call('POST', `/v1/caves/${id}/leave`),
  invite: (id) => call('POST', `/v1/caves/${id}/invite`),
  pat: (id, lineId) => call('POST', `/v1/caves/${id}/pats`, { line_id: lineId }),
  telemetry: (type) => call('POST', '/v1/telemetry', { events: [{ type }] }).catch(() => {}),
  push: () => call('GET', '/v1/web-push'),
  pushSubscribe: (body) => call('POST', '/v1/web-push/subscribe', body),
  pushUnsubscribe: (endpoint) => call('POST', '/v1/web-push/unsubscribe', { endpoint }),
  pushSettings: (body) => call('PUT', '/v1/web-push/settings', body),
};
