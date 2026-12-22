// Audit Log (khusus developer): riwayat aksi staf dari admin_audit_logs, hanya-baca. Server tetap menolak non-developer lewat RLS.
import { h, chip, toast, busy, bindInput } from "../ui.js";
import { sb } from "../api.js";
import * as R from "../rules.js";

const PAGE = 50;

export function audit() {
  const root = h("div");
  const body = h("div", { class: "cards" });
  const filt = { q: "" };
  let rows = [], names = {}, done = false, loading = false;
  const more = h("button", { class: "btn ghost", type: "button" }, "Muat lebih banyak");

  async function loadMore(reset = false) {
    if (loading) return;
    loading = true;
    try {
      if (reset) { rows = []; names = {}; done = false; body.replaceChildren(); }
      const from = rows.length;
      let q = sb.from("admin_audit_logs").select("*").order("id", { ascending: false }).range(from, from + PAGE - 1);
      const s = filt.q.trim();
      if (s) q = q.or(`action.ilike.%${s.replace(/[%,()]/g, "")}%,target_table.ilike.%${s.replace(/[%,()]/g, "")}%`);
      const { data, error } = await q;
      if (error) { toast(R.friendlyError(error), "err"); return; }
      if (data.length < PAGE) done = true;
      const ids = [...new Set(data.map((r) => r.actor_id).filter((x) => x && !(x in names)))];
      if (ids.length) {
        const n = await sb.from("nn_profiles").select("user_id,username").in("user_id", ids);
        for (const r of n.data || []) names[r.user_id] = r.username;
        for (const i of ids) if (!(i in names)) names[i] = null;
      }
      rows.push(...data);
      body.append(...data.map(row));
      if (!rows.length) body.replaceChildren(h("p", { class: "muted" }, "Belum ada catatan."));
      more.hidden = done;
    } finally { loading = false; }
  }

  function row(r) {
    const who = (r.actor_id && names[r.actor_id] ? "@" + names[r.actor_id] : (r.actor_id || "(sistem)").toString().slice(0, 8));
    return h("details", { class: "card audit" },
      h("summary", null, h("b", null, r.action), " ", chip(r.actor_role), " ", h("span", { class: "muted small" }, who + " · " + R.fmtWib(r.created_at))),
      h("div", { class: "muted small" }, "Target: " + (r.target_table || "-") + (r.target_id ? " / " + r.target_id : "")),
      r.reason ? h("div", null, "Alasan: ", r.reason) : null,
      h("pre", { class: "json" }, JSON.stringify(r.payload ?? {}, null, 2)));
  }

  more.onclick = () => busy(more, "Memuat…", () => loadMore());
  const search = bindInput(filt, "q", { type: "search", placeholder: "Filter aksi / tabel (mis. promo, grant)…" });
  search.onkeydown = (e) => { if (e.key === "Enter") loadMore(true); };
  root.append(h("div", { class: "row between wrap" }, h("h2", null, "Audit Log"), h("span", { class: "chip dim" }, "hanya-baca")),
    h("div", { class: "row gap" }, search, h("button", { class: "btn", type: "button", onclick: () => loadMore(true) }, "Terapkan")), body, h("div", { class: "row center" }, more));
  loadMore(true);
  return root;
}
