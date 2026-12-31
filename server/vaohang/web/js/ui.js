// Dựng giao diện bằng DOM. Mọi chữ (biệt danh, tên hội, câu Zô…) đi qua textContent, không bao giờ ghép HTML.

/** el('div.lop', { onclick, style: {…} }, con, 'chữ', …) */
export function el(spec, props = {}, ...children) {
  if (typeof props !== 'object' || props === null || props instanceof Node || Array.isArray(props)) {
    children.unshift(props);
    props = {};
  }
  const [tag, ...classes] = spec.split('.');
  const node = document.createElement(tag || 'div');
  if (classes.length) node.className = classes.join(' ');
  for (const [key, value] of Object.entries(props)) {
    if (key === 'style') {
      for (const [k, v] of Object.entries(value)) node.style.setProperty(k, v);
    } else if (key.includes('-') || key === 'role') node.setAttribute(key, value);
    else node[key] = value;
  }
  node.append(...children.flat().filter((c) => c !== null && c !== undefined && c !== false));
  return node;
}

export function svg(tag, attrs = {}, ...children) {
  const node = document.createElementNS('http://www.w3.org/2000/svg', tag);
  for (const [k, v] of Object.entries(attrs)) node.setAttribute(k, v);
  node.append(...children);
  return node;
}

export function clay(text, onclick, { kind = 'red', pulse = false, disabled = false } = {}) {
  return el(`button.clay.${kind}${pulse ? '.pulse' : ''}`, { type: 'button', onclick, disabled }, el('span', text));
}

/** Hộp thoại đè lên trang; chạm nền hoặc bấm Esc là đóng. */
function overlay(className, build) {
  const close = () => {
    shade.remove();
    document.removeEventListener('keydown', onKey);
  };
  const onKey = (e) => e.key === 'Escape' && close();
  const shade = el(`div.shade.${className}`, {
    // Phải có ngoặc nhọn: onclick trả về false là huỷ luôn cú bấm nút gửi bên trong.
    onclick: (e) => { if (e.target === shade) close(); },
  });
  shade.append(build(close));
  document.addEventListener('keydown', onKey);
  document.body.append(shade);
  return close;
}

export function message(text) {
  document.querySelector('.shade.message')?.remove();
  overlay('center.message', (close) => el('div.dialog', { role: 'alertdialog', 'aria-label': text },
    el('p', text), el('div.row.end', el('button.text.gold', { type: 'button', onclick: close }, 'OK'))));
  document.querySelector('.shade.message button').focus();
}

/** Hỏi lại một lần trước việc không quay lại được. Nút xác nhận mang tên việc đó, không phải "OK". */
export function confirmAction(title, consequence, action, onConfirm) {
  overlay('center', (close) => el('div.dialog', { role: 'alertdialog', 'aria-modal': 'true', 'aria-label': title },
    el('h2', title), consequence && el('p', consequence),
    el('div.row.end', el('button.text', { type: 'button', onclick: close }, 'Thôi'),
      el('button.text.warn', { type: 'button', onclick: () => { close(); onConfirm(); } }, action))));
  document.querySelector('.shade .dialog button').focus();
}

/** Hộp nhập một dòng. `value` là chữ đang có: tên thì phải đổi khác đi mới bấm được, mã thì đủ 6 ký tự là được. */
export function ask(label, confirm, onConfirm, { code = false, value = '', max = 40 } = {}) {
  const ready = (text) => (code ? text.length === 6 : text.trim() && text.trim() !== value);
  overlay('center', (close) => {
    const ok = el('button.text.gold', { type: 'submit', disabled: !ready(value) }, confirm);
    const input = el(`input${code ? '.code' : ''}`, {
      type: 'text', value, maxLength: code ? 6 : max, autocomplete: 'off', spellcheck: false, 'aria-label': label,
      autocapitalize: code ? 'characters' : 'sentences',
      oninput: () => {
        if (code) input.value = input.value.toUpperCase().replace(/[^A-Z0-9]/g, '');
        ok.disabled = !ready(input.value);
      },
    });
    const form = el('form.dialog', {
      onsubmit: (e) => { e.preventDefault(); close(); onConfirm(input.value.trim()); },
    }, el('h2', label), input,
    el('div.row.end', el('button.text', { type: 'button', onclick: close }, 'Thôi'), ok));
    setTimeout(() => input.focus(), 0);
    return form;
  });
}

export const sheet = (build) => overlay('bottom', (close) => el('div.sheet', el('div.grip'), ...build(close)));
export const closeOverlays = () => document.querySelectorAll('.shade').forEach((s) => s.remove());
