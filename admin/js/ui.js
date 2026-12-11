// Pembangun DOM kecil (tanpa innerHTML: semua teks lewat textContent, aman dari XSS) + toast + dialog konfirmasi.

export function h(tag, props, ...kids) {
  const el = document.createElement(tag);
  let value;
  for (const [k, v] of Object.entries(props || {})) {
    if (v == null || v === false) continue;
    if (k === "class") el.className = v;
    else if (k === "style" && typeof v === "object") {
      for (const [a, b] of Object.entries(v)) a.startsWith("--") ? el.style.setProperty(a, b) : (el.style[a] = b);
    } else if (k.startsWith("on") && typeof v === "function") el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === "value") value = v;
    else if (v === true) el.setAttribute(k, "");
    else el.setAttribute(k, String(v));
  }
  const add = (c) => {
    if (c == null || c === false) return;
    if (Array.isArray(c)) return c.forEach(add);
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  };
  kids.forEach(add);
  if (value !== undefined) el.value = value;
  return el;
}

export function field(label, input, hint) {
  return h("label", { class: "fld" }, h("span", { class: "fld-l" }, label), input, hint ? h("span", { class: "fld-h" }, hint) : null);
}

/** Input teks/angka/dll terikat ke state[key]. */
export function bindInput(state, key, props, onChange) {
  const el = h("input", { ...props, value: state[key] ?? "" });
  el.addEventListener("input", () => { state[key] = el.value; onChange?.(); });
  return el;
}
export function bindTextarea(state, key, props, onChange) {
  const el = h("textarea", { ...props, value: state[key] ?? "" });
  el.addEventListener("input", () => { state[key] = el.value; onChange?.(); });
  return el;
}
export function bindSelect(state, key, options, onChange) {
  const el = h("select", { value: state[key] ?? "" }, options.map(([v, l]) => h("option", { value: v }, l)));
  el.value = state[key] ?? "";
  el.addEventListener("change", () => { state[key] = el.value; onChange?.(); });
  return el;
}
export function bindCheck(state, key, label, onChange) {
  const el = h("input", { type: "checkbox" });
  el.checked = !!state[key];
  el.addEventListener("change", () => { state[key] = el.checked; onChange?.(); });
  return h("label", { class: "chk" }, el, h("span", null, label));
}

export const chip = (text, cls = "") => h("span", { class: "chip " + cls }, text);

export function errorBox(list) {
  return h("div", { class: "errbox", role: "alert" }, h("b", null, "Periksa lagi:"), h("ul", null, list.map((x) => h("li", null, x))));
}

let toastBox;
export function toast(msg, kind = "ok") {
  if (!toastBox) { toastBox = h("div", { class: "toasts", "aria-live": "polite" }); document.body.append(toastBox); }
  const t = h("div", { class: "toast " + kind }, msg);
  toastBox.append(t);
  setTimeout(() => t.remove(), kind === "err" ? 7000 : 3500);
}

/** Dialog konfirmasi → Promise<boolean>. */
export function confirmDialog({ title, body, okText = "Ya", danger = false }) {
  return new Promise((resolve) => {
    const done = (v) => { ov.remove(); document.removeEventListener("keydown", onKey); resolve(v); };
    const onKey = (e) => { if (e.key === "Escape") done(false); };
    const ov = h("div", { class: "overlay", onclick: (e) => { if (e.target === ov) done(false); } },
      h("div", { class: "dialog", role: "dialog", "aria-modal": "true" },
        h("h3", null, title),
        h("div", { class: "dialog-b" }, body),
        h("div", { class: "row end" },
          h("button", { class: "btn ghost", type: "button", onclick: () => done(false) }, "Batal"),
          h("button", { class: "btn " + (danger ? "danger" : "primary"), type: "button", onclick: () => done(true) }, okText))));
    document.addEventListener("keydown", onKey);
    document.body.append(ov);
    ov.querySelector(".btn.primary, .btn.danger").focus();
  });
}

/** Jalankan aksi async pada tombol: nonaktif + label sementara; galat → toast. */
export async function busy(btn, label, fn) {
  const old = btn.textContent;
  btn.disabled = true; btn.textContent = label;
  try { return await fn(); } finally { btn.disabled = false; btn.textContent = old; }
}
