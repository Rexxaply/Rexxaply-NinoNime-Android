/**
 * NinoNime Music Worker — perantara unggah "Musik Profil" ke Cloudflare R2 (pola sama dengan sticker-worker).
 *
 * Kunci R2 tidak pernah ada di APK: aplikasi mengirim audio ke Worker ini bersama token login Supabase,
 * Worker memastikan tokennya sah (bertanya ke Supabase /auth/v1/user), memeriksa tipe & ukuran, lalu menyimpan ke R2.
 * Tiap pengguna menyimpan paling banyak 2 lagu & 2 video banner terbaru: yang aktif di profil + yang baru diunggah.
 * Aplikasi menghapus berkas lama sendiri setelah profil tersimpan; sisa 2 ini hanya jaring pengaman bila penyimpanan ke database gagal.
 *
 * Endpoint
 *   PUT    /upload          badan = audio (mp3 / m4a / ogg / wav). Header Content-Type wajib salah satu dari ALLOWED.
 *                           Balasan 201: {"key","url","bytes"}.  Kunci: m/<user-id>/<uuid>.<ext>
 *   PUT    /banner          badan = video MP4 pendek untuk banner profil (maks BANNER_MAX_BYTES, bawaan 15000000). Kunci: b/<user-id>/<uuid>.mp4
 *                           Hanya 2 video terbaru milik pengguna yang disimpan. Balasan 201: {"key","url","bytes"}.
 *   DELETE /banner          hapus video banner milik sendiri
 *   DELETE /mine            hapus SEMUA lagu milik pengguna (tombol "Hapus Lagu" / ganti ke iTunes). Balasan {"ok":true,"removed":n}
 *   DELETE /object/<key>    hapus satu berkas milik sendiri
 *   GET    /s/<key>         baca berkas (cadangan bila bucket belum punya domain publik), mendukung Range, di-cache 1 tahun
 *   GET    /admin/orphans   (admin) laporan berkas yatim; POST ?apply=1 menghapus (maks 500)
 *   GET    /                cek hidup
 *
 * Header untuk PUT/DELETE:  Authorization: Bearer <access_token Supabase>
 * Unggahan dibatasi 20 per menit per akun. Metadata MP4/M4A (termasuk lokasi GPS dari kamera atau perekam suara) dikosongkan sebelum disimpan.
 *
 * Variabel:
 *   SUPABASE_URL       mis. https://ocersqyrztzegwzjvvoh.supabase.co
 *   SUPABASE_ANON_KEY  kunci publishable (publik, sama dengan di aplikasi)
 *   PUBLIC_BASE        alamat publik bucket, mis. https://musik.ninokuu.id (kosong = pakai /s/ dari Worker ini)
 *   MAX_BYTES          batas ukuran satu lagu (byte), bawaan 8000000
 *   BANNER_MAX_BYTES   batas ukuran video banner (byte), bawaan 15000000
 * Binding R2: MUSIC
 * Binding Rate Limiting (opsional, hanya lewat wrangler): UPLOAD_LIMIT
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

/**
 * Batas laju unggah per akun: 20 per menit. true = tolak.
 * UPLOAD_LIMIT (binding Rate Limiting) hanya bisa dipasang lewat wrangler. Tanpa binding, hitungannya di memori proses Worker ini:
 * tetap menahan banjir dari satu akun, tetapi lebih longgar karena tiap proses menghitung sendiri.
 */
const PER_MINUTE = 20;
const recent = new Map();
async function tooFast(env, uid) {
  if (env.UPLOAD_LIMIT) return !(await env.UPLOAD_LIMIT.limit({ key: uid })).success;
  const now = Date.now();
  if (recent.size > 5000) for (const [id, times] of recent) if (now - times[times.length - 1] >= 60_000) recent.delete(id);
  const times = (recent.get(uid) || []).filter((t) => now - t < 60_000);
  if (times.length >= PER_MINUTE) return true;
  times.push(now);
  recent.set(uid, times);
  return false;
}
const slowDown = () => fail(429, "Terlalu banyak unggahan. Tunggu sebentar, lalu coba lagi");

const TYPES = {
  mp3: { ext: "mp3", ct: "audio/mpeg" },
  m4a: { ext: "m4a", ct: "audio/mp4" },
  ogg: { ext: "ogg", ct: "audio/ogg" },
  wav: { ext: "wav", ct: "audio/wav" },
};
/** Content-Type yang diterima → jenis berkas. */
const ALLOWED = {
  "audio/mpeg": "mp3", "audio/mp3": "mp3",
  "audio/mp4": "m4a", "audio/m4a": "m4a", "audio/x-m4a": "m4a",
  "audio/ogg": "ogg",
  "audio/wav": "wav", "audio/x-wav": "wav", "audio/wave": "wav",
};
const MP4_BRANDS = ["M4A ", "M4B ", "mp42", "isom", "iso2"];

/** Jenis berkas sebenarnya dari byte awal (header Content-Type bisa dipalsukan klien). */
function sniff(b) {
  if (b.length < 12) return null;
  const s = (a, e) => String.fromCharCode(...b.slice(a, e));
  if (s(0, 4) === "RIFF" && s(8, 12) === "WAVE") return "wav";
  if (s(0, 4) === "OggS") return "ogg";
  if (s(4, 8) === "ftyp" && MP4_BRANDS.includes(s(8, 12))) return "m4a";
  if (s(0, 3) === "ID3" || (b[0] === 0xff && (b[1] & 0xe0) === 0xe0)) return "mp3";
  return null;
}

const KEY_OK = /^(m\/[0-9a-f-]{36}\/[0-9a-f-]{36}\.(mp3|m4a|ogg|wav)|b\/[0-9a-f-]{36}\/[0-9a-f-]{36}\.mp4)$/;
/** MP4 video: byte 4-8 = "ftyp" (merek apa pun yang umum untuk video). */
function isMp4(b) { return b.length >= 12 && String.fromCharCode(...b.slice(4, 8)) === "ftyp"; }

/**
 * Kosongkan metadata MP4/M4A di tempat: lokasi GPS, judul, sampul tertanam, dan catatan perangkat. Kotaknya diganti nama menjadi "free"
 * dan isinya dinolkan; ukuran dan letak data lain tidak berubah, jadi video dan audionya tetap utuh.
 * Mengembalikan false bila susunan berkas tidak terbaca. Berkas seperti itu harus ditolak, karena metadatanya tidak bisa dipastikan hilang.
 */
const FREE = [0x66, 0x72, 0x65, 0x65];
const DROP = new Set(["udta", "meta", "uuid"]);
const OPEN = new Set(["moov", "trak"]);

function stripMp4Metadata(bytes) {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  let moov = false;
  const walk = (start, end, top) => {
    let p = start;
    while (p + 8 <= end) {
      let size = view.getUint32(p);
      let head = 8;
      const type = String.fromCharCode(...bytes.subarray(p + 4, p + 8));
      if (size === 1) {
        if (p + 16 > end) return top && moov;
        size = Number(view.getBigUint64(p + 8));
        head = 16;
      } else if (size === 0) size = end - p;
      if (size < head || p + size > end) return top && moov;      // sisa rusak di ekor berkas tidak apa-apa bila moov sudah dibersihkan
      if (DROP.has(type)) {
        bytes.set(FREE, p + 4);
        bytes.fill(0, p + head, p + size);
      } else if (OPEN.has(type)) {
        if (!walk(p + head, p + size, false)) return false;
        if (type === "moov") moov = true;
      }
      p += size;
    }
    return top ? moov : true;
  };
  return walk(0, bytes.length, true);
}
const CACHE = "public, max-age=31536000, immutable";   // kunci selalu baru (uuid), jadi aman di-cache selamanya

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

/**
 * Pemeriksa berkas yatim (hanya admin). Admin dipastikan lewat RPC nn_media_used() dengan token milik pemanggil (hanya admin yang lolos);
 * hasilnya daftar kunci yang masih dipakai database. Berkas di R2 yang TIDAK ada di daftar dan sudah lebih dari 3 hari dianggap yatim.
 * GET hanya melaporkan (lihat-dulu); hapus sungguhan hanya lewat POST ?apply=1, maks 500 berkas per panggilan.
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
      if (request.method === "GET" && path === "/") return json({ ok: true, service: "ninonime-music" });

      // ---- baca lagu (cadangan tanpa domain publik); mendukung Range supaya pemutar bisa memuat sebagian ----
      if (request.method === "GET" && path.startsWith("/s/")) {
        const key = decodeURIComponent(path.slice(3));
        if (!KEY_OK.test(key)) return fail(404, "Tidak ada");
        const head = await env.MUSIC.head(key);
        if (!head) return fail(404, "Tidak ada");
        const headers = new Headers({
          "content-type": head.httpMetadata?.contentType || (key.startsWith("b/") ? "video/mp4" : "audio/mpeg"),
          "cache-control": CACHE, "accept-ranges": "bytes", etag: head.httpEtag,
        });
        const m = /^bytes=(\d*)-(\d*)$/.exec(request.headers.get("range") || "");
        if (m && (m[1] || m[2])) {
          let start, end;
          if (m[1] === "") { start = Math.max(0, head.size - Number(m[2])); end = head.size - 1; }
          else { start = Number(m[1]); end = m[2] === "" ? head.size - 1 : Math.min(Number(m[2]), head.size - 1); }
          if (start > end || start >= head.size) return new Response(null, { status: 416, headers: { "content-range": `bytes */${head.size}` } });
          const part = await env.MUSIC.get(key, { range: { offset: start, length: end - start + 1 } });
          if (!part) return fail(404, "Tidak ada");
          headers.set("content-range", `bytes ${start}-${end}/${head.size}`);
          headers.set("content-length", String(end - start + 1));
          return new Response(part.body, { status: 206, headers });
        }
        const obj = await env.MUSIC.get(key);
        if (!obj) return fail(404, "Tidak ada");
        headers.set("content-length", String(head.size));
        return new Response(obj.body, { headers });
      }

      // ---- unggah lagu ----
      if (request.method === "PUT" && path === "/upload") {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");
        if (await tooFast(env, uid)) return slowDown();

        const max = Number(env.MAX_BYTES || 8000000);
        const declared = ALLOWED[(request.headers.get("content-type") || "").split(";")[0].trim().toLowerCase()];
        if (!declared) return fail(415, "Format harus MP3, M4A, OGG atau WAV");
        if (Number(request.headers.get("content-length") || 0) > max) return fail(413, "Lagu terlalu besar");

        const bytes = new Uint8Array(await request.arrayBuffer());
        if (bytes.length === 0) return fail(400, "Berkas kosong");
        if (bytes.length > max) return fail(413, "Lagu terlalu besar");
        const real = sniff(bytes);
        if (!real || real !== declared) return fail(415, "Isi berkas bukan audio yang valid");
        if (real === "m4a" && !stripMp4Metadata(bytes)) return fail(415, "Isi berkas bukan audio yang valid");

        const t = TYPES[real];
        const key = `m/${uid}/${crypto.randomUUID()}.${t.ext}`;
        const saved = await env.MUSIC.put(key, bytes, {
          httpMetadata: { contentType: t.ct, cacheControl: CACHE },
          customMetadata: { owner: uid },
        });

        // Sisakan 2 lagu terbaru (aktif + baru); unggahan paralel yang lebih baru tidak ikut terhapus.
        await keepNewest(env.MUSIC, `m/${uid}/`, 2, key, saved);

        return json({ key, url: publicUrl(env, url, key), bytes: bytes.length }, 201);
      }

      // ---- unggah video banner ----
      if (request.method === "PUT" && path === "/banner") {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");
        if (await tooFast(env, uid)) return slowDown();
        const max = Number(env.BANNER_MAX_BYTES || 15000000);
        if ((request.headers.get("content-type") || "").split(";")[0].trim().toLowerCase() !== "video/mp4") return fail(415, "Banner video harus MP4");
        if (Number(request.headers.get("content-length") || 0) > max) return fail(413, "Video terlalu besar");
        const bytes = new Uint8Array(await request.arrayBuffer());
        if (bytes.length === 0) return fail(400, "Berkas kosong");
        if (bytes.length > max) return fail(413, "Video terlalu besar");
        if (!isMp4(bytes) || !stripMp4Metadata(bytes)) return fail(415, "Isi berkas bukan MP4 yang valid");
        const key = `b/${uid}/${crypto.randomUUID()}.mp4`;
        const saved = await env.MUSIC.put(key, bytes, { httpMetadata: { contentType: "video/mp4", cacheControl: CACHE }, customMetadata: { owner: uid } });
        await keepNewest(env.MUSIC, `b/${uid}/`, 2, key, saved);
        return json({ key, url: publicUrl(env, url, key), bytes: bytes.length }, 201);
      }

      // ---- hapus video banner milik sendiri ----
      if (request.method === "DELETE" && path === "/banner") {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");
        const listed = await env.MUSIC.list({ prefix: `b/${uid}/` });
        const keys = listed.objects.map((o) => o.key);
        if (keys.length) await env.MUSIC.delete(keys);
        return json({ ok: true, removed: keys.length });
      }

      // ---- hapus semua lagu milik sendiri ----
      if (request.method === "DELETE" && path === "/mine") {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");
        const listed = await env.MUSIC.list({ prefix: `m/${uid}/` });
        const keys = listed.objects.map((o) => o.key);
        if (keys.length) await env.MUSIC.delete(keys);
        return json({ ok: true, removed: keys.length });
      }

      // ---- hapus satu berkas milik sendiri ----
      if (request.method === "DELETE" && path.startsWith("/object/")) {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");
        const key = decodeURIComponent(path.slice(8));
        if (!KEY_OK.test(key) || key.split("/")[1] !== uid) return fail(403, "Bukan berkas milikmu");
        await env.MUSIC.delete(key);
        return json({ ok: true });
      }

      // ---- berkas yatim (admin): GET = lihat dulu, POST ?apply=1 = hapus ----
      if (path === "/admin/orphans" && (request.method === "GET" || request.method === "POST")) {
        const apply = url.searchParams.get("apply") === "1";
        if (apply && request.method !== "POST") return fail(405, "Penghapusan harus lewat POST. Perbarui aplikasinya dulu");
        return orphanReport(request, env, env.MUSIC, ["m/", "b/"], apply);
      }

      return fail(404, "Tidak ada");
    } catch (e) {
      return fail(500, "Galat server musik");
    }
  },
};

export default {
  async fetch(request, env, ctx) {
    const res = await inner.fetch(request, env, ctx);
    const out = new Response(res.body, res);
    out.headers.set("x-content-type-options", "nosniff");      // peramban tidak boleh menebak jenis berkas selain yang tertulis
    return out;
  },
};