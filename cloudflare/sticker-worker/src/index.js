/**
 * NinoNime Sticker Worker — perantara unggah stiker & foto ke Cloudflare R2.
 *
 * Kunci R2 tidak pernah ada di APK. Aplikasi mengirim gambar ke Worker ini bersama token login Supabase,
 * Worker memastikan tokennya sah (bertanya ke Supabase /auth/v1/user), memeriksa format & ukuran, lalu menyimpan ke R2.
 *
 * Endpoint
 *   PUT    /upload            badan = gambar WebP. Balasan: {"key","url"}
 *            ?kind=sticker     (bawaan) stiker  → u/<user-id>/<uuid>.webp   maks MAX_BYTES, MAX_PER_USER buah
 *            ?kind=chat        foto chat publik → c/<user-id>/<uuid>.webp   maks MAX_PHOTO_BYTES, MAX_CHAT_PHOTOS buah
 *            ?kind=comment     foto komentar    → k/<user-id>/<uuid>.webp   maks MAX_PHOTO_BYTES, MAX_COMMENT_PHOTOS buah
 *            ?kind=avatar      avatar GIF       → a/<user-id>/<uuid>.gif    badan = GIF, maks MAX_AVATAR_GIF_BYTES; hanya 2 terbaru disimpan
 *            ?kind=banner      banner GIF       → g/<user-id>/<uuid>.gif    badan = GIF, maks MAX_BANNER_GIF_BYTES; hanya 2 terbaru disimpan
 *            ?kind=cover       sampul single lagu unggahan → p/<user-id>/<uuid>.webp  badan = WebP, maks MAX_COVER_BYTES; hanya 2 terbaru disimpan
 *   DELETE /object/<key>      hapus berkas milik sendiri (u/, c/, k/, p/, a/ atau g/ dengan id pengguna sendiri)
 *   GET    /s/<key>           baca berkas (cadangan bila bucket belum punya domain publik), di-cache 1 tahun
 *
 * Foto chat (c/) sebaiknya dihapus otomatis setelah 30 hari, sama dengan pesan chat:
 *   R2 → bucket → Settings → Object lifecycle rules → Add rule: prefix "c/", hapus setelah 30 hari.
 *   GET    /admin/orphans     (admin) laporan berkas yatim; ?apply=1 menghapus (maks 500)
 *   GET    /                  cek hidup
 *
 * Header untuk PUT/DELETE:  Authorization: Bearer <access_token Supabase>
 *
 * Variabel (wrangler.toml [vars]):
 *   SUPABASE_URL       mis. https://panel.ninokuu.site   (ganti saat pindah ke cloud)
 *   SUPABASE_ANON_KEY  kunci anon/publishable (publik, sama dengan di aplikasi)
 *   PUBLIC_BASE        alamat publik bucket, mis. https://stiker.ninokuu.site  (kosong = pakai /s/ dari Worker ini)
 *   MAX_BYTES          batas ukuran satu stiker (byte), bawaan 150000
 *   MAX_ANIM_BYTES     batas ukuran stiker WebP animasi (kanvas maks 512 px), bawaan 500000
 *   MAX_PER_USER       batas jumlah stiker per pengguna, bawaan 300
 *   MAX_PHOTO_BYTES    batas ukuran satu foto (byte), bawaan 600000
 *   MAX_CHAT_PHOTOS    batas foto chat tersimpan per pengguna, bawaan 300 (foto lama terhapus oleh lifecycle 30 hari)
 *   MAX_COMMENT_PHOTOS batas foto komentar per pengguna, bawaan 500
 *   MAX_AVATAR_GIF_BYTES batas avatar GIF, bawaan 3000000
 *   MAX_BANNER_GIF_BYTES batas banner GIF, bawaan 15000000
 *   MAX_GIF_PER_USER   batas avatar GIF / banner GIF tersimpan per pengguna (masing-masing), bawaan 5
 *   MAX_COVER_BYTES    batas sampul single (byte), bawaan 150000
 *   MAX_COVERS         batas sampul tersimpan per pengguna, bawaan 5
 * Binding R2: STICKERS
 */

const json = (data, status = 200) =>
  new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8" } });
const fail = (status, message) => json({ error: message }, status);

/** Token Supabase → id pengguna (null bila tidak sah). Hasil di-cache 60 detik per token. */
async function userIdFrom(request, env, ctx) {
  const auth = request.headers.get("authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  if (!token) return null;

  const cache = caches.default;
  const cacheKey = new Request("https://auth-cache.internal/" + (await sha256(token)));
  const hit = await cache.match(cacheKey);
  if (hit) return (await hit.text()) || null;

  const res = await fetch(env.SUPABASE_URL.replace(/\/+$/, "") + "/auth/v1/user", {
    headers: { apikey: env.SUPABASE_ANON_KEY, authorization: "Bearer " + token },
  });
  if (!res.ok) return null;
  const user = await res.json().catch(() => null);
  const id = user && typeof user.id === "string" ? user.id : null;
  if (id) ctx.waitUntil(cache.put(cacheKey, new Response(id, { headers: { "cache-control": "max-age=60" } })));
  return id;
}

async function sha256(text) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** WebP asli: "RIFF" .... "WEBP" di 12 byte pertama. */
function isWebp(bytes) {
  if (bytes.length < 12) return false;
  const s = (a, b) => String.fromCharCode(...bytes.slice(a, b));
  return s(0, 4) === "RIFF" && s(8, 12) === "WEBP";
}

/** WebP animasi: kontainer VP8X dengan bendera animasi; kanvas maksimal 512 px. */
function isAnimWebp(bytes) {
  if (bytes.length < 30) return false;
  const s = (a, b) => String.fromCharCode(...bytes.slice(a, b));
  if (s(12, 16) !== "VP8X" || (bytes[20] & 0x02) === 0) return false;
  const w = 1 + (bytes[24] | (bytes[25] << 8) | (bytes[26] << 16));
  const h = 1 + (bytes[27] | (bytes[28] << 8) | (bytes[29] << 16));
  return w <= 512 && h <= 512;
}

/**
 * Sisakan [keep] berkas terbaru di [prefix] (termasuk [key] yang baru disimpan), hapus sisanya.
 * Hanya menyentuh berkas yang diunggah SEBELUM/bersamaan dengan [key], jadi unggahan paralel yang lebih baru tidak ikut terhapus.
 * Dua berkas disisakan (yang aktif di profil + yang baru) supaya bila penyimpanan ke database gagal, profil tidak menunjuk berkas yang sudah hilang.
 */
async function keepNewest(bucket, prefix, keep, key, saved) {
  const listed = await bucket.list({ prefix });
  const t = saved.uploaded.getTime();
  const objs = listed.objects
    .filter((o) => o.key === key || o.uploaded.getTime() <= t)
    .sort((a, b) => (a.key === key ? -1 : b.key === key ? 1 : b.uploaded.getTime() - a.uploaded.getTime()));
  const drop = objs.slice(keep).map((o) => o.key);
  if (drop.length) await bucket.delete(drop);
}

function publicUrl(env, url, key) {
  const base = (env.PUBLIC_BASE || "").replace(/\/+$/, "");
  return base ? `${base}/${key}` : `${url.origin}/s/${key}`;
}

const KEY_OK = /^(?:[uckp]\/[0-9a-f-]{36}\/[0-9a-f-]{36}\.webp|[ag]\/[0-9a-f-]{36}\/[0-9a-f-]{36}\.gif)$/;

/** GIF asli: "GIF87a" atau "GIF89a". */
function isGif(bytes) {
  if (bytes.length < 6) return false;
  const h = String.fromCharCode(...bytes.slice(0, 6));
  return h === "GIF87a" || h === "GIF89a";
}

/** Jenis unggahan → awalan folder, batas ukuran, batas jumlah, nama untuk pesan galat. */
function kindOf(url, env) {
  const kind = url.searchParams.get("kind") || "sticker";
  const photoBytes = Number(env.MAX_PHOTO_BYTES || 600000);
  if (kind === "sticker") return { dir: "u", max: Number(env.MAX_BYTES || 150000), anim: Number(env.MAX_ANIM_BYTES || 500000), count: Number(env.MAX_PER_USER || 300), what: "Stiker" };
  if (kind === "chat") return { dir: "c", max: photoBytes, count: Number(env.MAX_CHAT_PHOTOS || 300), what: "Foto" };
  if (kind === "cover") return { dir: "p", keep: 2, max: Number(env.MAX_COVER_BYTES || 150000), count: Number(env.MAX_COVERS || 5), what: "Sampul" };
  if (kind === "avatar") return { dir: "a", keep: 2, ext: "gif", max: Number(env.MAX_AVATAR_GIF_BYTES || 3000000), count: Number(env.MAX_GIF_PER_USER || 5), what: "Avatar" };
  if (kind === "banner") return { dir: "g", keep: 2, ext: "gif", max: Number(env.MAX_BANNER_GIF_BYTES || 15000000), count: Number(env.MAX_GIF_PER_USER || 5), what: "Banner" };
  if (kind === "comment") return { dir: "k", max: photoBytes, count: Number(env.MAX_COMMENT_PHOTOS || 500), what: "Foto" };
  return null;
}

/**
 * Pemeriksa berkas yatim (hanya admin). Admin dipastikan lewat RPC nn_media_used() dengan token milik pemanggil (hanya admin yang lolos);
 * hasilnya daftar kunci yang masih dipakai database. Berkas di R2 yang TIDAK ada di daftar dan sudah lebih dari 3 hari dianggap yatim.
 * Bawaan hanya melaporkan (lihat-dulu); hapus sungguhan hanya bila ?apply=1, maks 500 berkas per panggilan.
 */
async function orphanReport(request, env, bucket, prefixes, apply) {
  const auth = request.headers.get("authorization") || "";
  if (!auth.startsWith("Bearer ")) return fail(401, "Sesi tidak sah, masuk ulang");
  const res = await fetch(env.SUPABASE_URL.replace(/\/+$/, "") + "/rest/v1/rpc/nn_media_used", {
    method: "POST",
    headers: { apikey: env.SUPABASE_ANON_KEY, authorization: auth, "content-type": "application/json" },
    body: "{}",
  });
  if (!res.ok) return fail(403, "Khusus admin");
  // Fail-closed: tanpa daftar "dipakai" yang sah, tidak ada yang boleh dianggap yatim (daftar kosong palsu = semua berkas dihapus).
  if (res.status !== 200) return fail(502, "Daftar media terpakai tidak valid (status " + res.status + "), tidak ada yang dihapus");
  const list = await res.json().catch(() => null);
  if (!Array.isArray(list) || list.some((k) => typeof k !== "string")) return fail(502, "Daftar media terpakai tidak valid (bukan array teks), tidak ada yang dihapus");
  if (apply && list.length === 0) return fail(409, "Daftar media terpakai kosong, penghapusan ditolak. Periksa dulu nn_media_used()");
  const used = new Set(list);
  const cutoff = Date.now() - 3 * 24 * 3600 * 1000;
  const orphans = [];
  let scanned = 0;
  for (const prefix of prefixes) {
    let cursor;
    for (let page = 0; page < 20; page++) {
      const l = await bucket.list({ prefix, cursor, limit: 1000 });
      for (const o of l.objects) {
        scanned++;
        if (!used.has(o.key) && o.uploaded.getTime() < cutoff) orphans.push({ key: o.key, size: o.size });
      }
      if (!l.truncated) break;
      cursor = l.cursor;
    }
  }
  const bytes = orphans.reduce((a, o) => a + o.size, 0);
  let deleted = 0;
  if (apply && orphans.length) {
    const drop = orphans.slice(0, 500).map((o) => o.key);
    await bucket.delete(drop);
    deleted = drop.length;
  }
  return json({ scanned, orphans: orphans.length, bytes, sample: orphans.slice(0, 5).map((o) => o.key), deleted });
}

const inner = {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname;

    try {
      if (request.method === "GET" && path === "/") return json({ ok: true, service: "ninonime-stickers" });

      // ---- baca stiker (cadangan tanpa domain publik) ----
      if (request.method === "GET" && path.startsWith("/s/")) {
        const key = decodeURIComponent(path.slice(3));
        if (!KEY_OK.test(key)) return fail(404, "Tidak ada");
        const obj = await env.STICKERS.get(key);
        if (!obj) return fail(404, "Tidak ada");
        return new Response(obj.body, {
          headers: {
            "content-type": key.endsWith(".gif") ? "image/gif" : "image/webp",
            "cache-control": "public, max-age=31536000, immutable",
            etag: obj.httpEtag,
          },
        });
      }

      // ---- unggah ----
      if (request.method === "PUT" && path === "/upload") {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");

        const k = kindOf(url, env);
        if (!k) return fail(400, "Jenis unggahan tidak dikenal");

        const len = Number(request.headers.get("content-length") || 0);
        if (len > (k.anim || k.max)) return fail(413, `${k.what} terlalu besar`);
        const bytes = new Uint8Array(await request.arrayBuffer());
        if (bytes.length === 0) return fail(400, "Gambar kosong");
        if (bytes.length > (k.anim || k.max)) return fail(413, `${k.what} terlalu besar`);
        if (k.ext === "gif") {
          if (!isGif(bytes)) return fail(415, "Format harus GIF");
        } else {
          if (!isWebp(bytes)) return fail(415, "Format harus WebP");
          // stiker animasi boleh sampai MAX_ANIM_BYTES; yang diam tetap dibatasi MAX_BYTES
          if (bytes.length > k.max && !isAnimWebp(bytes)) return fail(413, `${k.what} terlalu besar`);
        }

        // (pemeriksaan awal murah; kepastian kuota ada pada cek ulang setelah put di bawah)
        const listed = await env.STICKERS.list({ prefix: `${k.dir}/${uid}/`, limit: k.count + 1 });
        if (listed.objects.length >= k.count) return fail(429, `Batas ${k.count} ${k.what.toLowerCase()} tercapai, hapus beberapa dulu`);

        const ext = k.ext || "webp";
        const key = `${k.dir}/${uid}/${crypto.randomUUID()}.${ext}`;
        const saved = await env.STICKERS.put(key, bytes, {
          httpMetadata: { contentType: "image/" + ext, cacheControl: "public, max-age=31536000, immutable" },
          customMetadata: { owner: uid },
        });

        // avatar/banner GIF & sampul: hanya 2 berkas terbaru yang disimpan per pengguna (berlaku juga bila Worker ditembak langsung)
        if (k.keep) await keepNewest(env.STICKERS, `${k.dir}/${uid}/`, k.keep, key, saved);

        // Cek ULANG setelah simpan: pemeriksaan di atas (list lalu put) bisa dilewati unggahan paralel dari akun yang sama.
        // Bila jumlah sekarang melebihi batas, buang berkas yang baru ini dan tolak. Bila beberapa unggahan paralel saling
        // melihat kelebihan, semuanya ditolak (arah aman: tidak pernah melewati kuota); pengguna tinggal mengulang.
        const after = await env.STICKERS.list({ prefix: `${k.dir}/${uid}/`, limit: k.count + 1 });
        if (after.objects.length > k.count) {
          await env.STICKERS.delete(key);
          return fail(429, `Batas ${k.count} ${k.what.toLowerCase()} tercapai, hapus beberapa dulu`);
        }
        return json({ key, url: publicUrl(env, url, key) }, 201);
      }

      // ---- hapus milik sendiri ----
      if (request.method === "DELETE" && path.startsWith("/object/")) {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");
        const key = decodeURIComponent(path.slice(8));
        if (!KEY_OK.test(key) || key.split("/")[1] !== uid) return fail(403, "Bukan berkas milikmu");
        await env.STICKERS.delete(key);
        return json({ ok: true });
      }

      // ---- berkas yatim (admin): lihat dulu, hapus hanya dengan ?apply=1 ----
      if (request.method === "GET" && path === "/admin/orphans") return orphanReport(request, env, env.STICKERS, ["u/", "a/", "g/", "p/"], url.searchParams.get("apply") === "1");

      return fail(404, "Tidak ada");
    } catch (e) {
      return fail(500, "Galat server stiker");
    }
  },
};

// CORS: aplikasi web Ninokuu (bukan hanya app Android) mengunggah avatar GIF langsung ke Worker ini. Autentikasi memakai header
// Authorization (tanpa cookie), jadi asal mana pun boleh memanggil; tanpa token yang sah unggah/hapus tetap ditolak.
const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, PUT, DELETE, OPTIONS",
  "access-control-allow-headers": "authorization, content-type",
  "access-control-max-age": "86400",
};

export default {
  async fetch(request, env, ctx) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
    const res = await inner.fetch(request, env, ctx);
    const out = new Response(res.body, res);
    for (const [k, v] of Object.entries(CORS)) out.headers.set(k, v);
    return out;
  },
};
