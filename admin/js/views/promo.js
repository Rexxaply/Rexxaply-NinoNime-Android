// Promo & Event: buat/edit event, aktif/nonaktif, dan kirim push FCM (Edge Function promo-broadcast) dengan konfirmasi.
import { h, field, bindInput, bindTextarea, bindSelect, bindCheck, chip, errorBox, toast, busy, confirmDialog } from "../ui.js";
import { sb, callFn } from "../api.js";
import * as R from "../rules.js";

const STATUS_CLS = { berlangsung: "ok", terjadwal: "gold", berakhir: "dim", nonaktif: "dim" };

export function promo() {
  const root = h("div");
  let rows = [];

  async function load() {
    root.replaceChildren(h("p", { class: "muted" }, "Memuat promo…"));
    const { data, error } = await sb.from("promo_events").select("*").order("created_at", { ascending: false }).limit(100);
    if (error) { root.replaceChildren(h("p", { class: "errbox" }, R.friendlyError(error))); return; }
    rows = data; list();
  }

  function detail(p) {
    return p.event_type === "topup_bonus" ? `Top-up ${Number(p.multiplier)}x` : p.event_type === "shop_discount" ? `Diskon ${p.discount_percent}%` : "Pengumuman";
  }

  function list() {
    root.replaceChildren(
      h("div", { class: "row between wrap" }, h("h2", null, `Promo & Event (${rows.length})`),
        h("button", { class: "btn primary", type: "button", onclick: () => form(null) }, "+ Event baru")),
      rows.length ? h("div", { class: "cards" }, rows.map(card)) : h("p", { class: "muted" }, "Belum ada event."));
  }

  function card(p) {
    const st = R.promoStatus(p);
    const block = R.pushBlocker(p);
    const toggle = h("button", { class: "btn sm ghost", type: "button" }, p.is_active ? "Nonaktifkan" : "Aktifkan");
    toggle.onclick = () => busy(toggle, "…", async () => {
      const { error } = await sb.from("promo_events").update({ is_active: !p.is_active }).eq("id", p.id);
      if (error) return toast(R.friendlyError(error), "err");
      toast("Tersimpan."); load();
    });
    const push = h("button", { class: "btn sm " + (block ? "ghost" : "primary"), type: "button", disabled: !!block, title: block || "" }, p.push_sent_at ? "Push terkirim" : "Kirim push");
    push.onclick = async () => {
      const ok = await confirmDialog({
        title: "Kirim push ke semua pengguna?",
        body: h("div", null, h("p", null, h("b", null, p.title)), h("p", { class: "muted" }, p.message || "(pesan bawaan sesuai tipe event)"),
          h("p", null, "Push hanya bisa dikirim SEKALI untuk event ini dan tidak bisa ditarik kembali.")),
        okText: "Ya, kirim sekarang",
      });
      if (!ok) return;
      busy(push, "Mengirim…", async () => {
        try { const r = await callFn("promo-broadcast", { promo_event_id: p.id }); toast("Push terkirim ke topic: " + r.sent.join(", ")); }
        catch (e) { toast(R.friendlyError(e), "err"); }
        load();
      });
    };
    return h("div", { class: "card item" + (st === "nonaktif" || st === "berakhir" ? " off" : "") },
      p.banner_url ? h("img", { class: "thumb wide", src: p.banner_url, alt: "", loading: "lazy", referrerpolicy: "no-referrer" }) : h("div", { class: "thumb wide ph" }, R.EVENT_LABEL[p.event_type]),
      h("div", { class: "grow" }, h("b", null, p.title), h("div", { class: "muted small" }, p.message || "—"),
        h("div", { class: "chips" }, chip(st, STATUS_CLS[st]), chip(detail(p), "gold"), chip(R.fmtWib(p.starts_at) + " → " + R.fmtWib(p.ends_at), "dim"),
          p.push_sent_at ? chip("push terkirim " + R.fmtWib(p.push_sent_at), "ok") : chip("push belum dikirim", "dim"))),
      h("div", { class: "col gap" }, h("button", { class: "btn sm", type: "button", onclick: () => form(p) }, "Edit"), toggle, push));
  }

  function form(p) {
    const f = p ? { ...p, banner_url: p.banner_url ?? "", starts_at: R.isoToWib(p.starts_at), ends_at: R.isoToWib(p.ends_at), multiplier: Number(p.multiplier), discount_percent: p.discount_percent }
      : { title: "", message: "", event_type: "topup_bonus", multiplier: 2, discount_percent: 20, banner_url: "", starts_at: "", ends_at: "", is_active: true };
    const errHost = h("div");
    const multF = field("Pengganda top-up", bindInput(f, "multiplier", { type: "number", step: "0.25", min: "1.25", max: "10" }), "mis. 2 = koin top-up 2×. Tidak berpengaruh ke pembayaran sampai top-up disambungkan ke promo.");
    const discF = field("Diskon toko (%)", bindInput(f, "discount_percent", { type: "number", step: "1", min: "1", max: "90" }), "Berlaku untuk pembelian item & bundle.");
    const show = () => { multF.hidden = f.event_type !== "topup_bonus"; discF.hidden = f.event_type !== "shop_discount"; };
    const save = h("button", { class: "btn primary", type: "button" }, p ? "Simpan perubahan" : "Buat event");
    save.onclick = () => {
      const r = R.validatePromo(f);
      errHost.replaceChildren(r.errors.length ? errorBox(r.errors) : "");
      if (r.errors.length) return errHost.scrollIntoView({ behavior: "smooth", block: "center" });
      busy(save, "Menyimpan…", async () => {
        const q = p ? sb.from("promo_events").update(r.value).eq("id", p.id) : sb.from("promo_events").insert(r.value);
        const { error } = await q;
        if (error) return toast(R.friendlyError(error), "err");
        toast("Event tersimpan."); load();
      });
    };
    root.replaceChildren(
      h("div", { class: "row between" }, h("h2", null, p ? "Edit event" : "Event baru"), h("button", { class: "btn ghost", type: "button", onclick: load }, "← Kembali")),
      p?.push_sent_at ? h("p", { class: "note" }, "Push untuk event ini sudah terkirim; mengubah isi tidak mengirim ulang.") : null,
      field("Judul", bindInput(f, "title", { maxlength: 80 })),
      field("Pesan (opsional, jadi isi notifikasi)", bindTextarea(f, "message", { rows: 2, maxlength: 300 })),
      field("Tipe event", bindSelect(f, "event_type", R.EVENT_TYPES.map((x) => [x, R.EVENT_LABEL[x]]), show)), multF, discF,
      h("div", { class: "grid2" }, field("Mulai (WIB)", bindInput(f, "starts_at", { type: "datetime-local" })), field("Selesai (WIB)", bindInput(f, "ends_at", { type: "datetime-local" }))),
      field("URL banner (https, opsional)", bindInput(f, "banner_url", { type: "url" })),
      bindCheck(f, "is_active", "Aktif"), errHost, h("div", { class: "row end" }, save));
    show();
  }

  load();
  return root;
}
