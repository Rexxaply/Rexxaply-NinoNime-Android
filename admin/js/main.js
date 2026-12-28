// Panel Admin NinoNime: masuk (email/password) → cek staf → menu per peran. Hak sebenarnya tetap dijaga RLS & RPC di server.
import { h, field, toast, busy } from "./ui.js";
import { signIn, signOut, currentSession, loadRoles, sb } from "./api.js";
import { friendlyError } from "./rules.js";
import { katalog } from "./views/katalog.js";
import { bundle } from "./views/bundle.js";
import { promo } from "./views/promo.js";
import { grant } from "./views/grant.js";
import { audit } from "./views/audit.js";

// Situs lain tidak boleh menampilkan panel ini di dalam bingkai (clickjacking). GitHub Pages tidak bisa mengirim header frame-ancestors.
if (self !== top) { document.body.textContent = "Panel tidak boleh dibingkai."; throw new Error("framed"); }

const app = document.getElementById("app");
const TABS = [
  { id: "katalog", label: "Katalog", view: katalog },
  { id: "bundle", label: "Bundle", view: bundle },
  { id: "promo", label: "Promo & Broadcast", view: promo },
  { id: "grant", label: "Grant Item", view: grant },
  { id: "audit", label: "Audit Log", view: audit, devOnly: true },
];

function loginScreen(msg) {
  const email = h("input", { type: "email", autocomplete: "username", required: true, placeholder: "email@contoh.com" });
  const pass = h("input", { type: "password", autocomplete: "current-password", required: true, placeholder: "Password" });
  const btn = h("button", { class: "btn primary block", type: "submit" }, "Masuk");
  const err = h("div", { class: "errbox", hidden: !msg, role: "alert" }, msg || "");
  const form = h("form", { class: "login card", onsubmit: (e) => {
    e.preventDefault();
    busy(btn, "Masuk…", async () => {
      try { await signIn(email.value, pass.value); await boot(); }
      catch (x) { err.hidden = false; err.textContent = friendlyError(x); }
    });
  } }, h("h1", null, "NinoNime Admin"), h("p", { class: "muted" }, "Khusus staf (admin / developer)."), err,
    field("Email", email), field("Password", pass), btn);
  app.replaceChildren(h("div", { class: "center-screen" }, form));
}

function denied(session) {
  app.replaceChildren(h("div", { class: "center-screen" }, h("div", { class: "login card" },
    h("h1", null, "Akses ditolak"),
    h("p", null, "Akun ", h("b", null, session.user.email || session.user.id), " bukan staf. Panel ini hanya untuk role admin atau developer."),
    h("p", { class: "muted" }, "Jika seharusnya punya akses, minta developer menetapkan role akunmu."),
    h("button", { class: "btn block", type: "button", onclick: async () => { await signOut(); loginScreen(); } }, "Keluar"))));
}

function shell(session, roles) {
  const tabs = TABS.filter((t) => !t.devOnly || roles.developer);
  const main = h("main", { class: "main" });
  const nav = h("nav", { class: "tabs" });
  const show = () => {
    let id = location.hash.slice(1);
    if (!tabs.some((t) => t.id === id)) id = tabs[0].id;
    for (const a of nav.children) a.classList.toggle("on", a.dataset.id === id);
    main.replaceChildren(tabs.find((t) => t.id === id).view());
  };
  tabs.forEach((t) => nav.append(h("a", { href: "#" + t.id, "data-id": t.id }, t.label)));
  window.onhashchange = show;
  app.replaceChildren(
    h("header", { class: "top" }, h("b", { class: "brand" }, "NinoNime Admin"),
      h("span", { class: "chip " + (roles.developer ? "red" : "gold") }, roles.developer ? "developer" : "admin"),
      h("span", { class: "grow" }), h("span", { class: "muted small hide-s" }, session.user.email || ""),
      h("button", { class: "btn sm ghost", type: "button", onclick: async () => { await signOut(); loginScreen(); } }, "Keluar")),
    nav, main);
  show();
}

async function boot() {
  const session = await currentSession();
  if (!session) return loginScreen();
  let roles;
  try { roles = await loadRoles(); } catch (e) { toast(friendlyError(e), "err"); return loginScreen(friendlyError(e)); }
  if (!roles.staff) return denied(session);
  shell(session, roles);
}

sb.auth.onAuthStateChange((ev) => { if (ev === "SIGNED_OUT") loginScreen(); });
boot();
