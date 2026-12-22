// Aturan murni panel (tanpa DOM / jaringan): validasi form = cermin batasan di nn-cosmetics-v2.sql. Diuji di test/rules.test.mjs.

/** Template warna latar nameplate (kosong = otomatis dari gambar). */
export const NAMEPLATE_COLORS = [
  ["Merah", "#E0242B"], ["Oranye", "#F08A2B"], ["Emas", "#E0A526"], ["Hijau", "#2FBF71"], ["Toska", "#18B8C9"], ["Biru", "#3B82F6"],
  ["Indigo", "#5B5BD6"], ["Ungu", "#8B5CF6"], ["Pink", "#EC4899"], ["Merah muda", "#F472B6"], ["Abu", "#8A94A6"], ["Hitam", "#2A2F3A"],
];
export const HEX_RE = /^#[0-9A-Fa-f]{6}$/;
export const TYPES = ["avatar_frame", "nameplate", "profile_effect"];
export const TYPE_LABEL = { avatar_frame: "Bingkai avatar", nameplate: "Nameplate", profile_effect: "Efek profil" };
export const RARITIES = ["common", "rare", "epic", "legendary", "special"];
export const OBTAIN = ["shop", "bundle_only", "event", "role_exclusive"];
export const OBTAIN_LABEL = { shop: "Toko", bundle_only: "Khusus bundle", event: "Event", role_exclusive: "Eksklusif role" };
export const ROLES = ["user", "vip", "moderator", "admin", "developer"];
export const EVENT_TYPES = ["topup_bonus", "shop_discount", "announcement"];
export const EVENT_LABEL = { topup_bonus: "Bonus top-up", shop_discount: "Diskon toko", announcement: "Pengumuman" };
export const GRANT_SOURCES = ["compensation", "event", "role_grant"];
export const GRANT_LABEL = { compensation: "Kompensasi", event: "Event", role_grant: "Role" };

export const SLUG_RE = /^[a-z0-9][a-z0-9_-]{1,63}$/;
export const FILE_BASE_RE = /^[a-z0-9][a-z0-9_-]{0,80}$/;
export const MAX_UPLOAD = 8 * 1024 * 1024;
export const FILE_SUFFIX = { animated_url: "anim", static_url: "static", intro_url: "intro_anim" };

const blank = (v) => v == null || String(v).trim() === "";
const isInt = (v) => /^-?\d+$/.test(String(v).trim());
const isUrl = (v) => /^https:\/\/\S+$/.test(String(v).trim()) && String(v).trim().length <= 500;

/** Nama berkas upload: <dasar>_<anim|static|intro_anim>.webp (cocok dengan aturan Edge Function r2-presign-upload). */
export function uploadFileName(base, field) {
  return `${String(base).trim()}_${FILE_SUFFIX[field]}.webp`;
}

export function checkUploadFile(file) {
  if (!file) return "Pilih berkas dulu.";
  const okType = file.type === "image/webp" || /\.webp$/i.test(file.name || "");
  if (!okType) return "Berkas harus WebP (.webp).";
  if (!file.size || file.size > MAX_UPLOAD) return "Ukuran berkas harus 1 byte sampai 8 MB.";
  return null;
}

/** Item kosmetik → { errors, value } (value siap dimasukkan ke tabel cosmetic_items). */
export function validateItem(f) {
  const e = [];
  const slug = String(f.slug ?? "").trim();
  if (!SLUG_RE.test(slug)) e.push("Slug: huruf kecil/angka/_/-, 2–64 karakter, diawali huruf atau angka.");
  const name = String(f.name ?? "").trim();
  if (name.length < 1 || name.length > 60) e.push("Nama wajib, maksimal 60 karakter.");
  const description = String(f.description ?? "").trim();
  if (description.length > 400) e.push("Deskripsi maksimal 400 karakter.");
  if (!TYPES.includes(f.type)) e.push("Pilih tipe item.");
  if (!RARITIES.includes(f.rarity)) e.push("Pilih rarity.");
  if (!OBTAIN.includes(f.obtain_method)) e.push("Pilih cara mendapatkan.");
  let required_role = blank(f.required_role) ? null : f.required_role;
  if (f.obtain_method === "role_exclusive" && !required_role) e.push("Eksklusif role: pilih role yang dibutuhkan.");
  if (required_role && !ROLES.includes(required_role)) e.push("Role tidak dikenal.");
  let price_coins = null;
  if (!blank(f.price_coins)) {
    if (!isInt(f.price_coins) || Number(f.price_coins) < 0) e.push("Harga harus bilangan bulat ≥ 0.");
    else price_coins = Number(f.price_coins);
  } else if (f.obtain_method === "shop") e.push("Item toko wajib punya harga koin.");
  const animated_url = String(f.animated_url ?? "").trim();
  const static_url = String(f.static_url ?? "").trim();
  if (!isUrl(animated_url)) e.push("URL animasi wajib (https, maks 500 karakter).");
  if (!isUrl(static_url)) e.push("URL statis wajib (https, maks 500 karakter).");
  let intro_url = blank(f.intro_url) ? null : String(f.intro_url).trim();
  if (intro_url) {
    if (f.type !== "profile_effect") e.push("Intro hanya untuk efek profil.");
    else if (!isUrl(intro_url)) e.push("URL intro harus https (maks 500 karakter).");
  }
  const scale = Number(f.scale);
  if (!Number.isFinite(scale) || scale < 0.5 || scale > 3) e.push("Scale harus 0,50–3,00.");
  const tag = blank(f.tag) ? null : String(f.tag).trim();
  if (tag && tag.length > 24) e.push("Tag maksimal 24 karakter.");
  const sort_order = blank(f.sort_order) ? 0 : Number(f.sort_order);
  if (!Number.isInteger(sort_order)) e.push("Urutan harus bilangan bulat.");
  // warna latar nameplate: hanya dikirim bila diisi, atau bila kolomnya sudah ada (supaya bisa dikosongkan lagi); tanpa kolom di DB, simpan biasa tetap jalan
  const bgRaw = blank(f.bg_color) ? "" : String(f.bg_color).trim();
  if (f.type === "nameplate" && bgRaw && !HEX_RE.test(bgRaw)) e.push("Warna latar harus format #RRGGBB.");
  const extra = {};
  if (f.type === "nameplate" ? (bgRaw || f.bg_col) : f.bg_col) extra.bg_color = f.type === "nameplate" && bgRaw ? bgRaw.toUpperCase() : null;
  return {
    errors: e,
    value: {
      slug, name, description, type: f.type, rarity: f.rarity, obtain_method: f.obtain_method, required_role,
      animated_url, static_url, intro_url: f.type === "profile_effect" ? intro_url : null,
      scale: Math.round(scale * 100) / 100, price_coins, tag,
      is_new: !!f.is_new, is_limited: !!f.is_limited, is_active: !!f.is_active, sort_order, ...extra,
    },
  };
}

export function validateBundle(f, itemIds) {
  const e = [];
  const slug = String(f.slug ?? "").trim();
  if (!SLUG_RE.test(slug)) e.push("Slug: huruf kecil/angka/_/-, 2–64 karakter, diawali huruf atau angka.");
  const name = String(f.name ?? "").trim();
  if (name.length < 1 || name.length > 60) e.push("Nama wajib, maksimal 60 karakter.");
  const description = String(f.description ?? "").trim();
  if (description.length > 400) e.push("Deskripsi maksimal 400 karakter.");
  let price_coins = 0;
  if (!isInt(f.price_coins) || Number(f.price_coins) < 0) e.push("Harga bundle harus bilangan bulat ≥ 0.");
  else price_coins = Number(f.price_coins);
  let original_price_coins = null;
  if (!blank(f.original_price_coins)) {
    if (!isInt(f.original_price_coins) || Number(f.original_price_coins) < 0) e.push("Harga normal harus bilangan bulat ≥ 0.");
    else original_price_coins = Number(f.original_price_coins);
  }
  if (!RARITIES.includes(f.rarity)) e.push("Pilih rarity.");
  const banner_url = blank(f.banner_url) ? null : String(f.banner_url).trim();
  if (banner_url && !isUrl(banner_url)) e.push("URL banner harus https (maks 500 karakter).");
  const available_from = blank(f.available_from) ? null : wibToIso(f.available_from);
  const available_until = blank(f.available_until) ? null : wibToIso(f.available_until);
  if (available_from && available_until && !(available_until > available_from)) e.push("Jadwal selesai harus setelah jadwal mulai.");
  const sort_order = blank(f.sort_order) ? 0 : Number(f.sort_order);
  if (!Number.isInteger(sort_order)) e.push("Urutan harus bilangan bulat.");
  if (!itemIds || itemIds.length < 1) e.push("Pilih minimal satu item untuk bundle.");
  return { errors: e, value: { slug, name, description, price_coins, original_price_coins, banner_url, rarity: f.rarity,
    is_limited: !!f.is_limited, available_from, available_until, is_active: !!f.is_active, sort_order } };
}

export function validatePromo(f) {
  const e = [];
  const title = String(f.title ?? "").trim();
  if (title.length < 1 || title.length > 80) e.push("Judul wajib, maksimal 80 karakter.");
  const message = String(f.message ?? "").trim();
  if (message.length > 300) e.push("Pesan maksimal 300 karakter.");
  if (!EVENT_TYPES.includes(f.event_type)) e.push("Pilih tipe event.");
  let multiplier = 1, discount_percent = 0;
  if (f.event_type === "topup_bonus") {
    multiplier = Number(f.multiplier);
    if (!Number.isFinite(multiplier) || multiplier <= 1 || multiplier > 10) e.push("Pengganda top-up harus di atas 1 dan maksimal 10 (mis. 2).");
    else multiplier = Math.round(multiplier * 100) / 100;
  }
  if (f.event_type === "shop_discount") {
    if (!isInt(f.discount_percent) || Number(f.discount_percent) < 1 || Number(f.discount_percent) > 90) e.push("Diskon harus bilangan bulat 1–90 (%).");
    else discount_percent = Number(f.discount_percent);
  }
  const banner_url = blank(f.banner_url) ? null : String(f.banner_url).trim();
  if (banner_url && !isUrl(banner_url)) e.push("URL banner harus https (maks 500 karakter).");
  const starts_at = blank(f.starts_at) ? null : wibToIso(f.starts_at);
  const ends_at = blank(f.ends_at) ? null : wibToIso(f.ends_at);
  if (!starts_at || !ends_at) e.push("Waktu mulai dan selesai wajib diisi.");
  else if (!(ends_at > starts_at)) e.push("Waktu selesai harus setelah waktu mulai.");
  return { errors: e, value: { title, message, event_type: f.event_type, multiplier, discount_percent, banner_url, starts_at, ends_at, is_active: !!f.is_active } };
}

// ---- Waktu: semua input/tampilan panel memakai WIB (UTC+7), sama seperti aplikasi ----
/** "2026-12-12T20:00" (WIB) → ISO UTC; null bila tidak valid. */
export function wibToIso(s) {
  const m = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})$/.exec(String(s ?? "").trim());
  if (!m) return null;
  const d = new Date(`${m[1]}T${m[2]}:00+07:00`);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}
/** ISO UTC → "YYYY-MM-DDTHH:mm" dalam WIB untuk <input type="datetime-local">. */
export function isoToWib(iso) {
  if (!iso) return "";
  const d = new Date(new Date(iso).getTime() + 7 * 3600 * 1000);
  return Number.isNaN(d.getTime()) ? "" : d.toISOString().slice(0, 16);
}
export function fmtWib(iso) {
  if (!iso) return "-";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "-";
  return new Intl.DateTimeFormat("id-ID", { dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Jakarta" }).format(d) + " WIB";
}

/** Status promo untuk badge. */
export function promoStatus(p, now = new Date()) {
  if (!p.is_active) return "nonaktif";
  if (new Date(p.ends_at) <= now) return "berakhir";
  if (new Date(p.starts_at) > now) return "terjadwal";
  return "berlangsung";
}
/** Boleh kirim push? (alasan penolakan atau null) */
export function pushBlocker(p, now = new Date()) {
  if (p.push_sent_at) return "Push sudah pernah dikirim.";
  if (!p.is_active) return "Promo nonaktif.";
  if (new Date(p.ends_at) <= now) return "Promo sudah berakhir.";
  return null;
}

/** Pesan galat yang ramah dari galat Supabase/PostgREST. */
export function friendlyError(err) {
  const m = String(err?.message ?? err ?? "Terjadi kesalahan.");
  const c = err?.code;
  if (c === "23505") return "Data dengan slug/nilai itu sudah ada.";
  if (c === "23514") return "Ada isian yang melanggar batasan database. Periksa kombinasi tipe, harga, dan role.";
  if (c === "23503") return "Item masih dipakai data lain (bundle/kepemilikan), jadi tidak bisa dihapus.";
  if (c === "42501" || /row-level security|permission denied/i.test(m)) return "Akses ditolak (bukan staf, atau sesi habis). Coba masuk lagi.";
  if (/Failed to fetch|NetworkError|Load failed/i.test(m)) return "Tidak bisa terhubung. Periksa jaringan.";
  if (/Invalid login credentials/i.test(m)) return "Email atau password salah.";
  if (/Email not confirmed/i.test(m)) return "Email belum dikonfirmasi.";
  return m;
}

/** Ukuran bingkai pada pratinjau = ukuran avatar × scale. */
export function frameSize(avatarPx, scale) {
  const s = Number(scale);
  return Math.round(avatarPx * (Number.isFinite(s) ? Math.min(3, Math.max(0.5, s)) : 1.22));
}

/** Jumlah harga normal item toko dalam bundle (item non-toko / tanpa harga dihitung 0). */
export function sumPrices(items) {
  return items.reduce((a, it) => a + (it.obtain_method === "shop" && Number.isInteger(it.price_coins) ? it.price_coins : 0), 0);
}
