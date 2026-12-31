import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createHash } from "node:crypto";
import worker from "./src/index.js";

let asked = [], up = true;
globalThis.fetch = async (r, init) => {
  const u = typeof r === "string" ? r : r.url; asked.push(u);
  const ok = up && new URL(u).pathname === "/c/";
  return new Response(init?.method === "HEAD" ? null : ok ? "halaman chapter" : "404", { status: ok ? 200 : 404, headers: { "content-type": "text/html" } });
};
const get = (p, method = "GET") => { asked = []; return worker.fetch(new Request("https://ninokuu.id" + p, { method })); };

for (const p of ["/c/a7K9mP2x", "/c/a7K9mP2x/", "/c/a7K9mP2x?fbclid=1", "/c/4xxxjUUXzzvAUYZ2llRdBaa1hZwvtH4y4nNkfVw9dVde"]) {
  const r = await get(p); assert.equal(r.status, 200, p); assert.equal(await r.text(), "halaman chapter"); assert.deepEqual(asked, ["https://ninokuu.id/c/"]);
}
assert.equal((await get("/c/a7K9mP2x", "HEAD")).status, 200);
for (const p of ["/c/pendek", "/c/a7K9mP2x123", "/c/../x", "/c/a7K9mP2x/lain", "/ninonime/u/0123456789ab", "/"]) { await get(p); assert.deepEqual(asked, [new URL(p, "https://ninokuu.id").href], p); }
await get("/c/a7K9mP2x", "POST"); assert.deepEqual(asked, ["https://ninokuu.id/c/a7K9mP2x"]);
up = false; assert.equal((await get("/c/a7K9mP2x")).status, 404);

// ---- halaman Info: /i/<kode>
const HTML = readFileSync(new URL("../../docs/ninokuu-id/i/index.html", import.meta.url), "utf8");
const env = { SUPABASE_URL: "https://db.contoh/", SUPABASE_ANON_KEY: "kunci" };
let row, db = 200, img = {}, calls;
globalThis.fetch = async (r, init = {}) => {
  const u = typeof r === "string" ? r : r.url; calls.push([u, init]);
  if (u.startsWith("https://db.contoh/")) { if (db === 0) throw new Error("putus"); return new Response(JSON.stringify(row), { status: db }); }
  if (u === "https://ninokuu.id/i/") return new Response(HTML, { status: up ? 200 : 404, headers: { "content-type": "text/html; charset=utf-8", etag: "x", "content-length": "1" } });
  if (u.startsWith("https://ninokuu.id/")) return new Response("404", { status: 404 });
  return new Response(img.body ?? new Uint8Array([1, 2, 3]), { status: img.status ?? 200, headers: { "content-type": img.type ?? "image/jpeg", ...(img.headers ?? {}) } });
};
const info = async (p, e = env, method = "GET") => { calls = []; const r = await worker.fetch(new Request("https://ninokuu.id" + p, { method }), e); return [r, method === "HEAD" ? "" : await r.text()]; };
up = true; row = { kind: "anime", source: "samehadaku", item: "1800000005", key: "k", title: `Frieren <script>alert(1)</script> "S2" & 'x' $& $1`, cover: "https://v2.samehadaku.how/a.jpg" };
let [r, t] = await info("/i/a7K9mP2x");
assert.equal(r.status, 200); assert.equal(JSON.parse(calls.find(([u]) => u.includes("rpc"))[1].body).p_code, "a7K9mP2x");
assert.ok(!t.includes("<script>alert")); assert.ok(t.includes("<title>Frieren &lt;script&gt;alert(1)&lt;/script&gt; &quot;S2&quot; &amp; &#39;x&#39; $&amp; $1 · NinoNime</title>"));
assert.ok(t.includes('property="og:image" content="https://ninokuu.id/i/a7K9mP2x.jpg"') && t.includes('class="poster" src="/i/a7K9mP2x.jpg"') && t.includes(">Anime</p>"));
assert.ok(!t.includes("samehadaku"), "sumbernya tidak ikut tertulis"); assert.equal(r.headers.get("etag"), null); assert.equal(r.headers.get("content-length"), null);
// CSP halaman tetap cocok dengan skripnya, dan tidak ada gambar dari luar
const sha = "sha256-" + createHash("sha256").update(t.match(/\n<script>([\s\S]*?)<\/script>\n<\/body>/)[1]).digest("base64");
assert.ok(t.includes(`script-src '${sha}'`)); assert.ok(t.includes("img-src 'self' data:")); assert.equal((t.match(/<script/g) ?? []).length, 1 + (t.match(/Isi <script>/g) ?? []).length);
for (const s of t.matchAll(/<img[^>]*src="([^"]*)"/g)) assert.match(s[1], /^(\/i\/|data:)/);
assert.equal((await info("/i/a7K9mP2x", env, "HEAD"))[0].status, 200);
// tanpa judul, kode tidak ada, server mati, atau variabel belum diisi: halaman umum tetap terbuka
for (const [w, e, cache] of [[{ ...row, title: "" }, env, /max-age/], [null, env, /max-age/], [row, {}, /no-store/], [row, null, /no-store/]]) {
  const keep = row; row = w; const [a, b] = await info("/i/a7K9mP2x", e); row = keep; assert.equal(a.status, 200); assert.ok(b.includes("Ada yang dibagikan untukmu")); assert.match(a.headers.get("cache-control"), cache);
}
db = 0; assert.ok((await info("/i/a7K9mP2x"))[1].includes("Ada yang dibagikan")); db = 500; assert.equal((await info("/i/a7K9mP2x"))[0].headers.get("cache-control"), "no-store"); db = 200;
// poster
[r] = await info("/i/a7K9mP2x.jpg"); assert.equal(r.status, 200); assert.equal(r.headers.get("content-type"), "image/jpeg"); assert.equal(calls.at(-1)[1].redirect, "manual"); assert.equal(calls.at(-1)[1].headers.referer, "https://v2.samehadaku.how/");
for (const x of [{ type: "text/html" }, { type: "image/svg+xml" }, { status: 302 }, { headers: { "content-length": "99999999" } }, { body: new Uint8Array(4 * 1024 * 1024 + 1) }]) { img = x; [r] = await info("/i/a7K9mP2x.jpg"); assert.equal(r.status, 302); assert.equal(r.headers.get("location"), "https://ninokuu.id/img/ninonime.png"); }
img = {}; for (const c of ["", "http://x.com/a.jpg", "https://localhost/a", "https://u:p@x.com/a", "https://x.com:8443/a", "javascript:1"]) { row = { ...row, cover: c }; [r] = await info("/i/a7K9mP2x.jpg"); assert.equal(r.status, 302, c); assert.ok((await info("/i/a7K9mP2x"))[1].includes('content="https://ninokuu.id/img/ninonime.png"'), c); }
for (const p of ["/i/pendek", "/i/a7K9mP2x123", "/i/a7K9mP2x.png", "/i/a7K9mP2x/lain", "/i/"]) { await info(p); assert.equal(calls.length, 1, p); assert.ok(!calls[0][0].includes("rpc")); }
up = false; assert.equal((await info("/i/a7K9mP2x"))[0].status, 404);
console.log("lulus");
