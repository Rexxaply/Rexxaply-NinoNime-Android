// Grant Item ke pengguna: cari (RPC nn_staff_find_user) → pilih item → alasan wajib → RPC staff_grant_cosmetic (tercatat di audit).
import { h, field, chip, errorBox, toast, busy, confirmDialog } from "../ui.js";
import { sb } from "../api.js";
import * as R from "../rules.js";

export function grant() {
  const st = { q: "", user: null, item: "", source: "compensation", reason: "" };
  const root = h("div");
  let items = [];

  const results = h("div", { class: "cards" });
  const picked = h("div");
  const errHost = h("div");

  const search = h("input", { type: "search", placeholder: "Username, nama tampilan, atau UUID…" });
  const btnSearch = h("button", { class: "btn", type: "button" }, "Cari");
  const doSearch = () => busy(btnSearch, "Mencari…", async () => {
    st.q = search.value;
    const { data, error } = await sb.rpc("nn_staff_find_user", { p_query: st.q });
    if (error) return toast(R.friendlyError(error), "err");
    if (!data.ok) return toast(data.error, "err");
    results.replaceChildren(...(data.users.length ? data.users.map(userCard) : [h("p", { class: "muted" }, "Tidak ada pengguna yang cocok.")]));
  });
  btnSearch.onclick = doSearch;
  search.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); doSearch(); } };

  function userCard(u) {
    return h("div", { class: "card item" }, h("div", { class: "grow" }, h("b", null, u.display_name || u.username || "(tanpa username)"),
      h("div", { class: "muted small" }, (u.username ? "@" + u.username + " · " : "") + u.user_id), h("div", { class: "chips" }, chip(u.role))),
      h("button", { class: "btn sm", type: "button", onclick: () => { st.user = u; drawPicked(); picked.scrollIntoView({ behavior: "smooth", block: "center" }); } }, "Pilih"));
  }

  const itemSel = h("select", null, h("option", { value: "" }, "Memuat item…"));
  itemSel.onchange = () => { st.item = itemSel.value; };
  const srcSel = h("select", null, R.GRANT_SOURCES.map((s) => h("option", { value: s }, R.GRANT_LABEL[s])));
  srcSel.onchange = () => { st.source = srcSel.value; };
  const reason = h("textarea", { rows: 2, maxlength: 300, placeholder: "Alasan (wajib, 3–300 karakter) — tercatat di audit log" });
  reason.oninput = () => { st.reason = reason.value; };
  const send = h("button", { class: "btn primary", type: "button" }, "Beri item");

  send.onclick = async () => {
    const e = [];
    if (!st.user) e.push("Pilih pengguna dulu.");
    if (!st.item) e.push("Pilih item.");
    const r = st.reason.trim();
    if (r.length < 3 || r.length > 300) e.push("Alasan wajib 3–300 karakter.");
    errHost.replaceChildren(e.length ? errorBox(e) : "");
    if (e.length) return;
    const it = items.find((x) => x.id === st.item);
    const ok = await confirmDialog({ title: "Beri item ini?", okText: "Ya, beri",
      body: h("div", null, h("p", null, h("b", null, it.name), " → ", h("b", null, st.user.display_name || st.user.username || st.user.user_id)),
        h("p", { class: "muted" }, `Sumber: ${R.GRANT_LABEL[st.source]}. Alasan: ${r}`)) });
    if (!ok) return;
    busy(send, "Memproses…", async () => {
      const { data, error } = await sb.rpc("staff_grant_cosmetic", { p_target_user_id: st.user.user_id, p_item_id: st.item, p_reason: r, p_source: st.source });
      if (error) return toast(R.friendlyError(error), "err");
      if (!data.ok) return toast(data.error, "err");
      toast(data.granted ? "Item berhasil diberikan." : "Pengguna sudah punya item ini (tidak ada perubahan).", data.granted ? "ok" : "warn");
      if (data.granted) { reason.value = ""; st.reason = ""; }
    });
  };

  function drawPicked() {
    picked.replaceChildren(st.user ? h("div", { class: "note" }, "Penerima: ", h("b", null, st.user.display_name || st.user.username || "(tanpa username)"), " · " + st.user.user_id) : h("p", { class: "muted" }, "Belum ada penerima dipilih."));
  }

  root.append(h("h2", null, "Grant Item ke User"),
    h("div", { class: "row gap" }, search, btnSearch), results, picked,
    field("Item", itemSel), h("div", { class: "grid2" }, field("Sumber", srcSel), h("div")), field("Alasan", reason), errHost, h("div", { class: "row end" }, send));
  drawPicked();

  (async () => {
    const { data, error } = await sb.from("cosmetic_items").select("id,name,slug,type,is_active").order("type").order("name");
    if (error) { itemSel.replaceChildren(h("option", { value: "" }, "Gagal memuat item")); return toast(R.friendlyError(error), "err"); }
    items = data;
    itemSel.replaceChildren(h("option", { value: "" }, "— pilih item —"),
      ...data.map((i) => h("option", { value: i.id }, `${i.name} (${R.TYPE_LABEL[i.type]})${i.is_active ? "" : " — nonaktif"}`)));
  })();
  return root;
}
