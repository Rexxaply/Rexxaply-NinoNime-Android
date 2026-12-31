/**
 * Halaman tautan yang dibagikan dari aplikasi, dengan status 200:
 *   https://ninokuu.id/c/<kode>       chapter komik
 *   https://ninokuu.id/i/<kode>       halaman Info (Komik, Anime, Donghua, Drama & Film), lengkap dengan judul dan posternya
 *   https://ninokuu.id/i/<kode>.jpg   poster halaman Info itu
 *
 * GitHub Pages tidak punya berkas untuk tiap kode, jadi ia menjawab 404 lewat 404.html. Browser tetap terbuka benar, tetapi pembuat pratinjau (WhatsApp,
 * Telegram, Discord) biasanya mengabaikan halaman 404. Worker ini menjawab isi /c/index.html atau /i/index.html; kodenya dibaca halaman itu dari alamatnya.
 *
 * Poster dilewatkan Worker ini supaya halamannya tetap ber-CSP "img-src 'self'": pengunjung tidak pernah menghubungi situs sumber. Judul ditulis orang yang
 * membagikan, jadi selalu di-escape. Tanpa variabel di bawah, atau saat Supabase tidak menjawab, halamannya tetap terbuka dengan tulisan umum.
 *
 * Variabel:
 *   SUPABASE_URL       mis. https://ocersqyrztzegwzjvvoh.supabase.co
 *   SUPABASE_ANON_KEY  kunci publishable (publik, sama dengan di aplikasi)
 */
const CHAPTER = /^\/c\/(?:[A-Za-z0-9]{8,10}|[A-Za-z0-9_-]{16,1800})\/?$/;
const TITLE = /^\/i\/([A-Za-z0-9]{8,10})(\/|\.jpg)?$/;
const KIND = { comic: ["Komik", "Baca"], anime: ["Anime", "Tonton"], donghua: ["Donghua", "Tonton"], drama: ["Drama & Film", "Tonton"] };
const MAX_IMAGE = 4 * 1024 * 1024;
const IMAGE = /^image\/(?:jpeg|png|webp|gif|avif)$/;

const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

/** Isi kode dari Supabase (supabase/nn-title-share.sql). null = kodenya tidak ada; undefined = belum diatur atau tidak menjawab. */
async function lookup(code, env) {
  if (!env?.SUPABASE_URL || !env?.SUPABASE_ANON_KEY) return undefined;
  try {
    const r = await fetch(env.SUPABASE_URL.replace(/\/+$/, "") + "/rest/v1/rpc/get_title_share", {
      method: "POST", signal: AbortSignal.timeout(4000),
      headers: { apikey: env.SUPABASE_ANON_KEY, "content-type": "application/json" }, body: JSON.stringify({ p_code: code }),
    });
    if (!r.ok) return undefined;
    const o = await r.json();
    return o && typeof o === "object" && KIND[o.kind] ? o : null;
  } catch { return undefined; }
}

function posterUrl(t) {
  try { const u = new URL(t?.cover ?? ""); return u.protocol === "https:" && !u.port && !u.username && u.hostname.includes(".") ? u : null; } catch { return null; }
}

async function poster(code, env, origin) {
  const plain = Response.redirect(origin + "/img/ninonime.png", 302);
  const u = posterUrl(await lookup(code, env));
  if (!u) return plain;
  try {
    const r = await fetch(u.href, { redirect: "manual", signal: AbortSignal.timeout(8000), headers: { accept: "image/*", referer: u.origin + "/" } });
    const type = (r.headers.get("content-type") ?? "").split(";")[0].trim().toLowerCase();
    if (r.status !== 200 || !IMAGE.test(type) || Number(r.headers.get("content-length") ?? 0) > MAX_IMAGE) return plain;
    const body = await r.arrayBuffer();
    if (body.byteLength > MAX_IMAGE) return plain;
    return new Response(body, { headers: { "content-type": type, "cache-control": "public, max-age=86400", "x-content-type-options": "nosniff", "content-security-policy": "default-src 'none'" } });
  } catch { return plain; }
}

/** Mengganti isi di antara <!--nama--> dan <!--/nama--> di halamannya. */
const put = (html, name, text) => html.replace(new RegExp(`<!--${name}-->[\\s\\S]*?<!--/${name}-->`), () => text);

function fill(html, code, t, origin) {
  if (!t || !t.title) return html;                          // tanpa judul (dibagikan akun tanpa keypass, atau server tidak menjawab): tulisan umum
  const [kind, verb] = KIND[t.kind]; const title = esc(t.title); const about = `${kind} · ${verb} di aplikasi NinoNime`;
  const img = posterUrl(t) ? `${origin}/i/${code}.jpg` : "";
  html = put(html, "og", [
    `<title>${title} · NinoNime</title>`, `<meta name="description" content="${esc(about)}">`,
    `<meta property="og:type" content="website">`, `<meta property="og:site_name" content="NinoNime">`, `<meta property="og:url" content="${origin}/i/${code}">`,
    `<meta property="og:title" content="${title}">`, `<meta property="og:description" content="${esc(about)}">`,
    `<meta property="og:image" content="${img || origin + "/img/ninonime.png"}">`, `<meta name="twitter:card" content="${img ? "summary_large_image" : "summary"}">`,
  ].join("\n"));
  if (img) html = put(html, "gambar", `<img class="poster" src="/i/${code}.jpg" alt="Poster ${title}" width="168" height="252">`);
  return put(html, "judul", `<p class="kind">${esc(kind)}</p>\n  <h1 id="h">${title}</h1>`);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const title = url.pathname.match(TITLE);
    if ((request.method !== "GET" && request.method !== "HEAD") || (!title && !CHAPTER.test(url.pathname))) return fetch(request);
    if (title?.[2] === ".jpg") return poster(title[1], env, url.origin);
    const page = await fetch(new URL(title ? "/i/" : "/c/", url).href, { method: title ? "GET" : request.method, redirect: "manual" });
    if (page.status !== 200) return fetch(request);          // halamannya belum terpasang: jawaban semula
    const headers = new Headers(page.headers);
    headers.set("cache-control", "public, max-age=600");
    if (!title) return new Response(page.body, { status: 200, headers });
    const t = await lookup(title[1], env);
    if (t === undefined) headers.set("cache-control", "no-store");      // gangguan sesaat tidak boleh tersimpan
    for (const h of ["content-length", "content-encoding", "etag", "last-modified"]) headers.delete(h);
    const html = fill(await page.text(), title[1], t, url.origin);
    return new Response(request.method === "HEAD" ? null : html, { status: 200, headers });
  },
};
