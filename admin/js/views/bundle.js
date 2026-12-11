// Bundle Builder: paket tema berisi beberapa item, harga + jadwal. Isi bundle disinkronkan (tambah/hapus selisih) saat disimpan.
import { h, field, bindInput, bindTextarea, bindSelect, bindCheck, chip, errorBox, toast, busy } from "../ui.js";
import { sb } from "../api.js";
import * as R from "../rules.js";

export function bundle() {
  const root = h("div");
  let bundles = [], counts = {};

  async function load() {
    root.replaceChildren(h("p", { class: "muted" }, "Memuat bundle…"));
    const [b, bi] = await Promise.all([
      sb.from("cosmetic_bundles").select("*").order("sort_order").order("name"),
      sb.from("cosmetic_bundle_items").select("bundle_id"),
    ]);
    if (b.error || bi.error) { root.replaceChildren(h("p", { class: "errbox" }, R.friendlyError(b.error || bi.error))); return; }
    bundles = b.data; counts = {};
    for (const r of bi.data) counts[r.bundle_id] = (counts[r.bundle_id] || 0) + 1;
    list();
  }

  function list() {
    root.replaceChildren(
      h("div", { class: "row between wrap" }, h("h2", null, `Bundle (${bundles.length})`),
        h("button", { class: "btn primary", type: "button", onclick: () => form(null) }, "+ Bundle baru")),
      bundles.length ? h("div", { class: "cards" }, bundles.map((b) => {
        const toggle = h("button", { class: "btn sm ghost", type: "button" }, b.is_active ? "Nonaktifkan" : "Aktifkan");
        toggle.onclick = () => busy(toggle, "…", async () => {
          const { error } = await sb.from("cosmetic_bundles").update({ is_active: !b.is_active }).eq("id", b.id);
          if (error) return toast(R.friendlyError(error), "err");
          b.is_active = !b.is_active; toast("Tersimpan."); list();
        });
        return h("div", { class: "card item" + (b.is_active ? "" : " off") },
          b.banner_url ? h("img", { class: "thumb wide", src: b.banner_url, alt: "", loading: "lazy", referrerpolicy: "no-referrer" }) : h("div", { class: "thumb wide ph" }, "Bundle"),
          h("div", { class: "grow" }, h("b", null, b.name), h("div", { class: "muted small" }, b.slug),
            h("div", { class: "chips" }, chip(b.rarity, "r-" + b.rarity), chip((counts[b.id] || 0) + " item"), chip(b.price_coins + " koin", "gold"),
              b.original_price_coins != null ? chip("normal " + b.original_price_coins, "dim") : null, b.is_limited ? chip("TERBATAS", "red") : null,
              b.available_from || b.available_until ? chip(R.fmtWib(b.available_from) + " → " + R.fmtWib(b.available_until), "dim") : null,
              b.is_active ? null : chip("nonaktif", "dim"))),
          h("div", { class: "col gap" }, h("button", { class: "btn sm", type: "button", onclick: () => form(b) }, "Edit"), toggle));
      })) : h("p", { class: "muted" }, "Belum ada bundle."));
  }

  async function form(b) {
    root.replaceChildren(h("p", { class: "muted" }, "Memuat…"));
    const [it, cur] = await Promise.all([
      sb.from("cosmetic_items").select("id,slug,name,type,rarity,obtain_method,price_coins,static_url,is_active").order("type").order("name"),
      b ? sb.from("cosmetic_bundle_items").select("item_id").eq("bundle_id", b.id) : Promise.resolve({ data: [] }),
    ]);
    if (it.error || cur.error) { root.replaceChildren(h("p", { class: "errbox" }, R.friendlyError(it.error || cur.error))); return; }
    const all = it.data;
    const before = new Set(cur.data.map((r) => r.item_id));
    const chosen = new Set(before);
    const f = b ? { ...b, original_price_coins: b.original_price_coins ?? "", banner_url: b.banner_url ?? "",
        available_from: R.isoToWib(b.available_from), available_until: R.isoToWib(b.available_until) }
      : { slug: "", name: "", description: "", price_coins: "", original_price_coins: "", banner_url: "", rarity: "epic", is_limited: false,
          available_from: "", available_until: "", is_active: true, sort_order: 0 };
    const errHost = h("div"), q = { v: "" }, sum = h("span", { class: "fld-h" });
    const picker = h("div", { class: "picker" });

    const upd = () => {
      const picked = all.filter((i) => chosen.has(i.id));
      sum.textContent = `${picked.length} item dipilih · total harga normal item toko: ${R.sumPrices(picked)} koin`;
    };
    const drawPicker = () => {
      const s = q.v.trim().toLowerCase();
      picker.replaceChildren(...all.filter((i) => !s || i.name.toLowerCase().includes(s) || i.slug.includes(s)).map((i) => {
        const c = h("input", { type: "checkbox" }); c.checked = chosen.has(i.id);
        c.onchange = () => { c.checked ? chosen.add(i.id) : chosen.delete(i.id); upd(); };
        return h("label", { class: "pick" }, c, h("img", { class: "mini", src: i.static_url, alt: "", loading: "lazy", referrerpolicy: "no-referrer" }),
          h("span", { class: "grow" }, h("b", null, i.name), h("span", { class: "muted small" }, ` ${R.TYPE_LABEL[i.type]} · ${i.rarity}` + (i.price_coins != null ? ` · ${i.price_coins}` : "") + (i.is_active ? "" : " · nonaktif"))));
      }));
    };
    const fillOriginal = h("button", { class: "btn sm ghost", type: "button", onclick: () => {
      f.original_price_coins = R.sumPrices(all.filter((i) => chosen.has(i.id))); origIn.value = f.original_price_coins;
    } }, "Isi dari total item");
    let origIn;

    const save = h("button", { class: "btn primary", type: "button" }, b ? "Simpan perubahan" : "Buat bundle");
    save.onclick = () => {
      const ids = [...chosen];
      const r = R.validateBundle(f, ids);
      errHost.replaceChildren(r.errors.length ? errorBox(r.errors) : "");
      if (r.errors.length) return errHost.scrollIntoView({ behavior: "smooth", block: "center" });
      busy(save, "Menyimpan…", async () => {
        let id = b?.id;
        if (b) { const { error } = await sb.from("cosmetic_bundles").update(r.value).eq("id", id); if (error) return toast(R.friendlyError(error), "err"); }
        else { const { data, error } = await sb.from("cosmetic_bundles").insert(r.value).select("id").single(); if (error) return toast(R.friendlyError(error), "err"); id = data.id; }
        const add = ids.filter((x) => !before.has(x)), del = [...before].filter((x) => !chosen.has(x));
        if (add.length) { const { error } = await sb.from("cosmetic_bundle_items").insert(add.map((item_id) => ({ bundle_id: id, item_id }))); if (error) return toast("Bundle tersimpan, tapi isi gagal ditambah: " + R.friendlyError(error), "err"); }
        if (del.length) { const { error } = await sb.from("cosmetic_bundle_items").delete().eq("bundle_id", id).in("item_id", del); if (error) return toast("Bundle tersimpan, tapi isi gagal dihapus: " + R.friendlyError(error), "err"); }
        toast("Bundle tersimpan."); load();
      });
    };

    root.replaceChildren(
      h("div", { class: "row between" }, h("h2", null, b ? "Edit bundle: " + b.name : "Bundle baru"), h("button", { class: "btn ghost", type: "button", onclick: load }, "← Kembali")),
      h("div", { class: "grid2" }, field("Slug", bindInput(f, "slug", { disabled: !!b, placeholder: "paket-natal" })), field("Nama", bindInput(f, "name", { maxlength: 60 }))),
      field("Deskripsi", bindTextarea(f, "description", { rows: 2, maxlength: 400 })),
      h("div", { class: "grid3" },
        field("Harga bundle (koin)", bindInput(f, "price_coins", { type: "number", min: "0", step: "1" })),
        field("Harga normal (coret)", h("div", { class: "row gap" }, (origIn = bindInput(f, "original_price_coins", { type: "number", min: "0", step: "1" })), fillOriginal)),
        field("Rarity", bindSelect(f, "rarity", R.RARITIES.map((x) => [x, x])))),
      h("div", { class: "grid2" },
        field("Mulai dijual (WIB, opsional)", bindInput(f, "available_from", { type: "datetime-local" })),
        field("Berakhir (WIB, opsional)", bindInput(f, "available_until", { type: "datetime-local" }))),
      h("div", { class: "grid2" }, field("URL banner (https, opsional)", bindInput(f, "banner_url", { type: "url" })), field("Urutan", bindInput(f, "sort_order", { type: "number", step: "1" }))),
      h("div", { class: "row gap wrap" }, bindCheck(f, "is_limited", "Terbatas"), bindCheck(f, "is_active", "Aktif")),
      h("fieldset", null, h("legend", null, "Isi bundle"), h("input", { type: "search", placeholder: "Cari item…", oninput: (e) => { q.v = e.target.value; drawPicker(); } }), sum, picker),
      errHost, h("div", { class: "row end" }, save));
    drawPicker(); upd();
  }

  load();
  return root;
}
