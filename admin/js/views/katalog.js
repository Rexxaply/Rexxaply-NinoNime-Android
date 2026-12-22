// Katalog Kosmetik: daftar + filter, form tambah/edit, unggah ke R2 lewat Edge Function r2-presign-upload, pratinjau langsung.
import { h, field, bindInput, bindTextarea, bindSelect, bindCheck, chip, errorBox, toast, busy } from "../ui.js";
import { sb, uploadR2 } from "../api.js";
import * as R from "../rules.js";
import { previewBox } from "./preview.js";

const opt = (arr, labels = {}) => arr.map((v) => [v, labels[v] || v]);

export function katalog() {
  const root = h("div");
  let items = [];
  const flt = { q: "", type: "", rarity: "", active: "" };

  async function load() {
    root.replaceChildren(h("p", { class: "muted" }, "Memuat katalog…"));
    const { data, error } = await sb.from("cosmetic_items").select("*").order("type").order("sort_order").order("name");
    if (error) { root.replaceChildren(h("p", { class: "errbox" }, R.friendlyError(error))); return; }
    items = data; list();
  }

  function list() {
    const q = flt.q.trim().toLowerCase();
    const shown = items.filter((i) =>
      (!flt.type || i.type === flt.type) && (!flt.rarity || i.rarity === flt.rarity) &&
      (flt.active === "" || String(i.is_active) === flt.active) &&
      (!q || i.name.toLowerCase().includes(q) || i.slug.includes(q)));
    const onF = () => list();
    root.replaceChildren(
      h("div", { class: "row between wrap" }, h("h2", null, `Katalog Kosmetik (${shown.length}/${items.length})`),
        h("button", { class: "btn primary", type: "button", onclick: () => form(null) }, "+ Item baru")),
      h("div", { class: "filters" },
        bindInput(flt, "q", { type: "search", placeholder: "Cari nama / slug…" }, onF),
        bindSelect(flt, "type", [["", "Semua tipe"], ...opt(R.TYPES, R.TYPE_LABEL)], onF),
        bindSelect(flt, "rarity", [["", "Semua rarity"], ...opt(R.RARITIES)], onF),
        bindSelect(flt, "active", [["", "Aktif & nonaktif"], ["true", "Aktif"], ["false", "Nonaktif"]], onF)),
      shown.length ? h("div", { class: "cards" }, shown.map(card)) : h("p", { class: "muted" }, "Tidak ada item."));
    const s = root.querySelector("input[type=search]"); if (flt.q && s) { s.focus(); s.setSelectionRange(s.value.length, s.value.length); }
  }

  // nomor urutan yang dipakai lebih dari sekali dalam satu tipe (supaya mudah dirapikan)
  const dupKey = (i) => i.type + ":" + (i.sort_order ?? 0);
  const usedOrders = (type, exceptId) => items.filter((x) => x.type === type && x.id !== exceptId).map((x) => x.sort_order ?? 0);

  function card(i) {
    const toggle = h("button", { class: "btn sm ghost", type: "button" }, i.is_active ? "Nonaktifkan" : "Aktifkan");
    toggle.onclick = () => busy(toggle, "…", async () => {
      const { error } = await sb.from("cosmetic_items").update({ is_active: !i.is_active }).eq("id", i.id);
      if (error) return toast(R.friendlyError(error), "err");
      i.is_active = !i.is_active; toast(i.is_active ? "Item diaktifkan." : "Item dinonaktifkan."); list();
    });
    const dup = items.filter((x) => dupKey(x) === dupKey(i)).length > 1;
    return h("div", { class: "card item" + (i.is_active ? "" : " off") },
      h("div", { class: "ord" + (dup ? " dup" : ""), title: dup ? "Nomor urutan ini dipakai lebih dari satu item" : "Nomor urutan" }, "#" + (i.sort_order ?? 0)),
      h("img", { class: "thumb", src: i.static_url, alt: "", loading: "lazy", referrerpolicy: "no-referrer" }),
      h("div", { class: "grow" },
        h("b", null, i.name), h("div", { class: "muted small" }, i.slug),
        h("div", { class: "chips" }, chip(R.TYPE_LABEL[i.type]), chip(i.rarity, "r-" + i.rarity), chip(R.OBTAIN_LABEL[i.obtain_method]),
          i.price_coins != null ? chip(i.price_coins + " koin", "gold") : null, i.required_role ? chip("role: " + i.required_role) : null,
          i.is_new ? chip("BARU", "red") : null, i.is_limited ? chip("TERBATAS", "red") : null, i.is_active ? null : chip("nonaktif", "dim"), dup ? chip("urutan ganda", "red") : null)),
      h("div", { class: "col gap" }, h("button", { class: "btn sm", type: "button", onclick: () => form(i) }, "Edit"), toggle));
  }

  function form(item) {
    const f = item ? { ...item, bg_col: "bg_color" in item, bg_color: item.bg_color ?? "", price_coins: item.price_coins ?? "", required_role: item.required_role ?? "", intro_url: item.intro_url ?? "", tag: item.tag ?? "" }
      : { slug: "", name: "", description: "", type: "avatar_frame", rarity: "common", obtain_method: "shop", required_role: "", animated_url: "", static_url: "",
          intro_url: "", bg_color: "", scale: 1.22, price_coins: "", tag: "", is_new: false, is_limited: false, is_active: true, sort_order: 0 };
    const up = { folder: "regular", base: item ? item.slug : "" };
    const pv = previewBox();
    const sync = () => pv.update(f);
    const errHost = h("div");
    const urlInputs = {};

    const typeSel = bindSelect(f, "type", opt(R.TYPES, R.TYPE_LABEL), () => { if (!item) { f.sort_order = nextOrder(f.type); ordIn.value = f.sort_order; } drawOrd(); introBox.hidden = f.type !== "profile_effect"; bgBox.hidden = f.type !== "nameplate"; sync(); });
    const scaleNum = h("input", { type: "number", step: "0.01", min: "0.5", max: "3", value: f.scale });
    const scaleRng = h("input", { type: "range", step: "0.01", min: "0.5", max: "3", value: f.scale });
    scaleNum.oninput = () => { f.scale = scaleNum.value; scaleRng.value = scaleNum.value; sync(); };
    scaleRng.oninput = () => { f.scale = scaleRng.value; scaleNum.value = scaleRng.value; sync(); };

    function slot(key, label, hint) {
      const input = bindInput(f, key, { type: "url", placeholder: "https://…/" + (up.base || "nama") + "_" + R.FILE_SUFFIX[key] + ".webp" }, sync);
      urlInputs[key] = input;
      const file = h("input", { type: "file", accept: "image/webp,.webp", class: "file" });
      const btn = h("button", { class: "btn sm", type: "button" }, "Unggah ke R2");
      const msg = h("span", { class: "fld-h" });
      btn.onclick = () => {
        const base = String(up.base || f.slug).trim();
        if (!R.FILE_BASE_RE.test(base)) return toast("Nama dasar berkas: huruf kecil/angka/_/-.", "err");
        const bad = R.checkUploadFile(file.files[0]); if (bad) return toast(bad, "err");
        const filename = R.uploadFileName(base, key);
        busy(btn, "Mengunggah…", async () => {
          try {
            const r = await uploadR2({ folder: up.folder, filename, file: file.files[0] });
            f[key] = r.url; input.value = r.url; sync(); msg.textContent = "Terunggah: " + r.key; toast("Berhasil diunggah: " + filename);
          } catch (e) { toast(R.friendlyError(e), "err"); }
        });
      };
      return h("div", { class: "slot" }, field(label, input, hint), h("div", { class: "row gap wrap" }, file, btn), msg);
    }

    // warna latar nameplate: template + pemilih bebas; kosong = otomatis dari warna gambar (aplikasi menghitungnya sendiri)
    const bgHex = h("input", { type: "text", maxlength: "7", placeholder: "otomatis", value: f.bg_color || "", style: { width: "110px" } });
    const bgPick = h("input", { type: "color", value: /^#[0-9a-f]{6}$/i.test(f.bg_color || "") ? f.bg_color : "#8B5CF6" });
    const bgSw = h("div", { class: "row gap wrap" });
    const bgSet = (v) => { f.bg_color = v; bgHex.value = v; if (/^#[0-9a-f]{6}$/i.test(v)) bgPick.value = v; drawSw(); sync(); };
    function drawSw() {
      bgSw.replaceChildren(
        h("button", { class: "btn sm" + (f.bg_color ? "" : " primary"), type: "button", onclick: () => bgSet("") }, "Otomatis"),
        ...R.NAMEPLATE_COLORS.map(([n, c]) => h("button", { type: "button", title: n + " " + c, "aria-label": n, onclick: () => bgSet(c),
          style: { width: "28px", height: "28px", borderRadius: "8px", background: c, cursor: "pointer", border: (f.bg_color || "").toUpperCase() === c ? "2px solid #fff" : "1px solid #3a4558" } })));
    }
    bgHex.oninput = () => { f.bg_color = bgHex.value.trim(); if (/^#[0-9a-f]{6}$/i.test(f.bg_color)) bgPick.value = f.bg_color; drawSw(); sync(); };
    bgPick.oninput = () => bgSet(bgPick.value.toUpperCase());
    drawSw();
    const bgBox = h("div", null, field("Warna latar nameplate (opsional)", h("div", { class: "col gap" }, bgSw, h("div", { class: "row gap" }, bgPick, bgHex)),
      "Otomatis = aplikasi memakai warna dominan gambar. Pilih template atau warna sendiri untuk menimpanya. Butuh kolom bg_color (supabase/nn-cosmetics-bgcolor.sql)."));
    bgBox.hidden = f.type !== "nameplate";

    const introBox = h("div", null, slot("intro_url", "URL intro (opsional, *_intro_anim.webp)", "Hanya efek profil: diputar sekali saat profil dibuka."));
    introBox.hidden = f.type !== "profile_effect";

    // Urutan: nomor baru otomatis = nomor terbesar di tipe ini + 1; petunjuk nomor yang sudah terpakai
    const nextOrder = (type) => Math.max(0, ...usedOrders(type, item?.id)) + 1;
    if (!item) f.sort_order = nextOrder(f.type);
    const ordHint = h("span");
    const ordIn = bindInput(f, "sort_order", { type: "number", step: "1" }, () => drawOrd());
    function drawOrd() {
      const used = [...new Set(usedOrders(f.type, item?.id))].sort((a, b) => a - b);
      const clash = used.includes(Number(f.sort_order));
      ordHint.textContent = (clash ? "⚠ Nomor " + f.sort_order + " sudah dipakai. " : "") +
        "Terpakai di " + (R.TYPE_LABEL[f.type] || f.type) + ": " + (used.length ? used.join(", ") : "belum ada") + " · berikutnya: " + nextOrder(f.type);
      ordHint.style.color = clash ? "#ff8a8a" : "";
    }
    drawOrd();

    let baseIn;
    const body = h("div", { class: "formgrid" },
      h("div", { class: "col gap" },
        h("div", { class: "grid2" },
          field("Slug", bindInput(f, "slug", { placeholder: "gold-frame", disabled: !!item }, () => { if (!item && !up.touched) { up.base = f.slug; baseIn.value = f.slug; } }), item ? "Slug tidak bisa diubah." : "Unik; dipakai sebagai nama dasar berkas."),
          field("Nama", bindInput(f, "name", { maxlength: 60 }))),
        field("Deskripsi", bindTextarea(f, "description", { rows: 2, maxlength: 400 })),
        h("div", { class: "grid3" }, field("Tipe", typeSel), field("Rarity", bindSelect(f, "rarity", opt(R.RARITIES))),
          field("Cara mendapatkan", bindSelect(f, "obtain_method", opt(R.OBTAIN, R.OBTAIN_LABEL)))),
        h("div", { class: "grid3" },
          field("Role yang dibutuhkan", bindSelect(f, "required_role", [["", "(tidak ada)"], ...opt(R.ROLES)]), "Wajib bila eksklusif role."),
          field("Harga (koin)", bindInput(f, "price_coins", { type: "number", min: "0", step: "1" }), "Wajib bila dijual di toko."),
          field("Tag", bindInput(f, "tag", { maxlength: 24, placeholder: "mis. Natal" }))),
        h("div", { class: "grid3" }, field("Urutan", ordIn, ordHint),
          field("Scale", h("div", { class: "row gap" }, scaleNum, scaleRng), "Default 1,22."), h("div")),
        bgBox,
        h("div", { class: "row gap wrap" }, bindCheck(f, "is_new", "Baru"), bindCheck(f, "is_limited", "Terbatas"), bindCheck(f, "is_active", "Aktif")),
        h("fieldset", null, h("legend", null, "Aset di Cloudflare R2"),
          h("div", { class: "grid2" },
            field("Folder", bindSelect(up, "folder", [["regular", "regular"], ["special", "special"]])),
            field("Nama dasar berkas", (baseIn = bindInput(up, "base", { placeholder: "mis. gold-frame" }, () => { up.touched = true; })), "Hasil: <dasar>_anim.webp, _static.webp, _intro_anim.webp")),
          slot("animated_url", "URL animasi (*_anim.webp)"), slot("static_url", "URL statis (*_static.webp)"), introBox)),
      pv.el);
    const save = h("button", { class: "btn primary", type: "button" }, item ? "Simpan perubahan" : "Buat item");
    save.onclick = () => {
      const r = R.validateItem(f);
      errHost.replaceChildren(r.errors.length ? errorBox(r.errors) : "");
      if (r.errors.length) return errHost.scrollIntoView({ behavior: "smooth", block: "center" });
      busy(save, "Menyimpan…", async () => {
        const q = item ? sb.from("cosmetic_items").update(r.value).eq("id", item.id) : sb.from("cosmetic_items").insert(r.value);
        const { error } = await q;
        if (error) return toast(R.friendlyError(error), "err");
        toast("Item tersimpan."); load();
      });
    };
    root.replaceChildren(
      h("div", { class: "row between" }, h("h2", null, item ? "Edit item: " + item.name : "Item baru"),
        h("button", { class: "btn ghost", type: "button", onclick: load }, "← Kembali")),
      body, errHost, h("div", { class: "row end" }, save));
    sync();
  }

  load();
  return root;
}
