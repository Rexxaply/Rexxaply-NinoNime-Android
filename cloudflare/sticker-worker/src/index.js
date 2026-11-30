/**
 * NinoNime Sticker Worker — perantara unggah stiker ke Cloudflare R2.
 *
 * Kunci R2 tidak pernah ada di APK. Aplikasi mengirim gambar ke Worker ini bersama token login Supabase,
 * Worker memastikan tokennya sah (bertanya ke Supabase /auth/v1/user), memeriksa format & ukuran, lalu menyimpan ke R2.
 *
 * Endpoint
 *   PUT    /upload            badan = gambar WebP (maks MAX_BYTES). Balasan: {"key","url"}
 *   DELETE /object/<key>      hapus stiker milik sendiri (key harus berawalan u/<user-id>/)
 *   GET    /s/<key>           baca stiker (cadangan bila bucket belum punya domain publik), di-cache 1 tahun
 *   GET    /                  cek hidup
 *
 * Header untuk PUT/DELETE:  Authorization: Bearer <access_token Supabase>
 *
 * Variabel (wrangler.toml [vars]):
 *   SUPABASE_URL       mis. https://panel.ninokuu.site   (ganti saat pindah ke cloud)
 *   SUPABASE_ANON_KEY  kunci anon/publishable (publik, sama dengan di aplikasi)
 *   PUBLIC_BASE        alamat publik bucket, mis. https://stiker.ninokuu.site  (kosong = pakai /s/ dari Worker ini)
 *   MAX_BYTES          batas ukuran satu stiker (byte), bawaan 150000
 *   MAX_PER_USER       batas jumlah stiker per pengguna, bawaan 300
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

function publicUrl(env, url, key) {
  const base = (env.PUBLIC_BASE || "").replace(/\/+$/, "");
  return base ? `${base}/${key}` : `${url.origin}/s/${key}`;
}

const KEY_OK = /^u\/[0-9a-f-]{36}\/[0-9a-f-]{36}\.webp$/;

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname;
    const maxBytes = Number(env.MAX_BYTES || 150000);
    const maxPerUser = Number(env.MAX_PER_USER || 300);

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
            "content-type": "image/webp",
            "cache-control": "public, max-age=31536000, immutable",
            etag: obj.httpEtag,
          },
        });
      }

      // ---- unggah ----
      if (request.method === "PUT" && path === "/upload") {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");

        const len = Number(request.headers.get("content-length") || 0);
        if (len > maxBytes) return fail(413, "Stiker terlalu besar");
        const bytes = new Uint8Array(await request.arrayBuffer());
        if (bytes.length === 0) return fail(400, "Gambar kosong");
        if (bytes.length > maxBytes) return fail(413, "Stiker terlalu besar");
        if (!isWebp(bytes)) return fail(415, "Format harus WebP");

        const listed = await env.STICKERS.list({ prefix: `u/${uid}/`, limit: maxPerUser + 1 });
        if (listed.objects.length >= maxPerUser) return fail(429, `Batas ${maxPerUser} stiker tercapai, hapus beberapa dulu`);

        const key = `u/${uid}/${crypto.randomUUID()}.webp`;
        await env.STICKERS.put(key, bytes, {
          httpMetadata: { contentType: "image/webp", cacheControl: "public, max-age=31536000, immutable" },
          customMetadata: { owner: uid },
        });
        return json({ key, url: publicUrl(env, url, key) }, 201);
      }

      // ---- hapus milik sendiri ----
      if (request.method === "DELETE" && path.startsWith("/object/")) {
        const uid = await userIdFrom(request, env, ctx);
        if (!uid) return fail(401, "Sesi tidak sah, masuk ulang");
        const key = decodeURIComponent(path.slice(8));
        if (!KEY_OK.test(key) || !key.startsWith(`u/${uid}/`)) return fail(403, "Bukan stiker milikmu");
        await env.STICKERS.delete(key);
        return json({ ok: true });
      }

      return fail(404, "Tidak ada");
    } catch (e) {
      return fail(500, "Galat server stiker");
    }
  },
};
