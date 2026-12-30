// Uji Worker stiker dan musik tanpa Cloudflare: node cloudflare/test/workers.test.mjs
import assert from "node:assert/strict";
import music from "../music-worker/src/index.js";
import sticker from "../sticker-worker/src/index.js";

const uuid = (n) => `00000000-0000-0000-0000-${String(n).padStart(12, "0")}`;
const users = {};                         // token → { id, access, admin }
let calls = [];
let cacheOn = false;
const cacheMap = new Map();
globalThis.caches = { default: { match: async (r) => (cacheOn ? cacheMap.get(r.url)?.clone() : undefined), put: async (r, v) => void cacheMap.set(r.url, v) } };
let used = [];
let accessReply = null;
globalThis.fetch = async (u, o = {}) => {
  const path = new URL(u).pathname; calls.push(path);
  const me = users[(o.headers.authorization || "").slice(7)];
  if (path === "/auth/v1/user") return me ? Response.json({ id: me.id }) : new Response("", { status: 401 });
  if (path.endsWith("/nn_access")) return accessReply ? accessReply() : Response.json({ access: me.access, code: me.access ? "RAHASIA" : null });
  if (path.endsWith("/nn_media_used")) return me?.admin ? Response.json(used) : new Response("", { status: 400 });
  throw new Error("alamat tak terduga " + u);
};
const bucket = () => {
  const m = new Map();
  return {
    m,
    put: async (key, v, o) => { const e = { key, size: v.length, uploaded: new Date(), body: v, httpMetadata: o?.httpMetadata, httpEtag: "x" }; m.set(key, e); return e; },
    list: async ({ prefix, limit = 1000 }) => ({ objects: [...m.values()].filter((o) => o.key.startsWith(prefix)).slice(0, limit), truncated: false }),
    delete: async (k) => { for (const x of [].concat(k)) m.delete(x); },
    get: async (k) => m.get(k) || null, head: async (k) => m.get(k) || null,
  };
};
const waits = [];
const ctx = { waitUntil: (p) => waits.push(p) };
let seq = 0;
const user = (access = true, admin = false) => { const t = "token-" + ++seq; users[t] = { id: uuid(seq), access, admin }; return t; };
const setup = (extra = {}) => ({ SUPABASE_URL: "https://x.test", SUPABASE_ANON_KEY: "k", STICKERS: bucket(), MUSIC: bucket(), ...extra });
const go = (w, env, method, path, token, body, type) =>
  w.fetch(new Request("https://w.test" + path, { method, body, headers: { ...(token && { authorization: "Bearer " + token }), ...(type && { "content-type": type }) } }), env, ctx);

const text = (s) => new TextEncoder().encode(s);
const join = (...a) => { const o = new Uint8Array(a.reduce((n, x) => n + x.length, 0)); let p = 0; for (const x of a) { o.set(x, p); p += x.length; } return o; };
const box = (type, ...kids) => { const body = join(...kids); const h = new Uint8Array(8); new DataView(h.buffer).setUint32(0, body.length + 8); h.set([...type].map((c) => c.charCodeAt(0)), 4); return join(h, body); };
const box64 = (type, ...kids) => { const body = join(...kids); const h = new Uint8Array(16); const v = new DataView(h.buffer); v.setUint32(0, 1); h.set(text(type), 4); v.setBigUint64(8, BigInt(body.length + 16)); return join(h, body); };
const GPS = "-02.2100+113.9200/";
const has = (b, s) => Buffer.from(b).includes(s);
const ftyp = box("ftyp", text("isom\0\0\0\0"));
const frames = box("mdat", text("meta udta BINGKAI-VIDEO moov"));
const u16 = (n) => [n & 255, n >> 8], u24 = (n) => [n & 255, (n >> 8) & 255, n >> 16];
const riff = (type, ...b) => join(text("RIFF\0\0\0\0WEBP" + type), new Uint8Array(b), new Uint8Array(40));
const vp8 = (w, h) => riff("VP8 ", 0, 0, 0, 0, 0, 0, 0, 0x9d, 1, 0x2a, ...u16(w), ...u16(h));
const vp8l = (w, h) => riff("VP8L", 0, 0, 0, 0, 0x2f, (w - 1) & 255, ((w - 1) >> 8) | (((h - 1) & 3) << 6), ((h - 1) >> 2) & 255, (h - 1) >> 10);
const vp8x = (w, h) => riff("VP8X", 10, 0, 0, 0, 2, 0, 0, 0, ...u24(w - 1), ...u24(h - 1));
/** Tiap bingkai = [x, y, w, h]. Ada tabel warna, ekstensi, dan potongan data di antaranya, seperti GIF sungguhan. */
const gifOf = (w, h, ...frames) => join(text("GIF89a"), new Uint8Array([...u16(w), ...u16(h), 0x80, 0, 0, 0, 0, 0, 9, 9, 9, 0x21, 0xff, 2, 0x2c, 0x3b, 1, 7, 0]),
  ...frames.map(([x, y, fw, fh]) => new Uint8Array([0x21, 0xf9, 4, 0, 0, 0, 0, 0, 0x2c, ...u16(x), ...u16(y), ...u16(fw), ...u16(fh), 0x81, ...Array(12).fill(5), 2, 3, 0x2c, 0x2c, 0x2c, 1, 1, 0])), new Uint8Array([0x3b]));
const webp = vp8(500, 400);
const gif = gifOf(300, 300, [0, 0, 300, 300]);

// ---- metadata: semua tempat lokasi biasa ditulis, juga kotak berukuran 64 bit ----
{
  const mp4 = join(ftyp, box("moov", box("mvhd", text("HEAD")), box("trak", box("tkhd", text("JALUR")), box("udta", text(GPS))), box("udta", box("\xa9xyz", text(GPS))), box("meta", text(GPS))), box64("uuid", text(GPS)), frames);
  for (const [path, type, dir] of [["/banner", "video/mp4", "b/"], ["/upload", "audio/mp4", "m/"]]) {
    const env = setup(); const r = await go(music, env, "PUT", path, user(false), mp4, type);
    assert.equal(r.status, 201, path); assert.equal(r.headers.get("x-content-type-options"), "nosniff");
    const [o] = env.MUSIC.m.values(); assert.ok(o.key.startsWith(dir));
    assert.equal(o.body.length, mp4.length); assert.ok(!has(o.body, GPS), "GPS masih ada " + path);
    for (const keep of ["HEAD", "JALUR", "meta udta BINGKAI-VIDEO moov"]) assert.ok(has(o.body, keep), keep);
    assert.deepEqual(Buffer.from(o.body.slice(-frames.length)), Buffer.from(frames));
  }
  const tail = join(ftyp, box("moov", box("udta", text(GPS))), new Uint8Array([0, 0, 0, 99, 65, 65, 65, 65]));
  const env = setup(); assert.equal((await go(music, env, "PUT", "/banner", user(), tail, "video/mp4")).status, 201);
  assert.ok(!has([...env.MUSIC.m.values()][0].body, GPS));
  const bad = [join(ftyp, frames), join(ftyp, box("moov", new Uint8Array([0, 0, 0, 200]), text("udta" + GPS))), join(ftyp, new Uint8Array([0, 0, 1, 0]), text("moov"), box("udta", text(GPS)))];
  for (const b of bad) { const e = setup(); assert.equal((await go(music, e, "PUT", "/banner", user(), b, "video/mp4")).status, 415); assert.equal(e.MUSIC.m.size, 0); }
  const mp3 = join(text("ID3"), new Uint8Array(30)); const e = setup();
  assert.equal((await go(music, e, "PUT", "/upload", user(), mp3, "audio/mpeg")).status, 201); assert.deepEqual([...e.MUSIC.m.values()][0].body, mp3);
}
// ---- keypass ----
for (const [kind, body, need] of [["sticker", webp, true], ["chat", webp, true], ["comment", webp, true], ["", webp, true], ["cover", webp, false], ["avatar", gif, false], ["banner", gif, false]]) {
  const path = "/upload" + (kind && "?kind=" + kind);
  const a = setup(); const no = await go(sticker, a, "PUT", path, user(false), body);
  assert.equal(no.status, need ? 403 : 201, kind); assert.equal(a.STICKERS.m.size, need ? 0 : 1);
  if (need) assert.match((await no.json()).error, /keypass/);
  assert.equal((await go(sticker, setup(), "PUT", path, user(true), body)).status, 201, kind);
}
assert.equal((await go(sticker, setup(), "PUT", "/upload?kind=chat", "palsu", webp)).status, 401);
for (const reply of [() => new Response("", { status: 500 }), () => new Response("rusak"), () => Response.json({}), () => { throw new Error("mati"); }]) {
  accessReply = reply; assert.equal((await go(sticker, setup(), "PUT", "/upload?kind=chat", user(true), webp)).status, 503); accessReply = null;
}
{ // jawaban "ya" diingat, "tidak" tidak; kode keypass tidak pernah ikut disimpan
  cacheOn = true; const env = setup(); const yes = user(true), later = user(false); calls = [];
  for (let i = 0; i < 3; i++) { assert.equal((await go(sticker, env, "PUT", "/upload?kind=chat", yes, webp)).status, 201); await Promise.all(waits); }
  assert.equal(calls.filter((c) => c.endsWith("nn_access")).length, 1);
  assert.equal((await go(sticker, env, "PUT", "/upload?kind=chat", later, webp)).status, 403);
  users[later].access = true; assert.equal((await go(sticker, env, "PUT", "/upload?kind=chat", later, webp)).status, 201);
  for (const v of cacheMap.values()) assert.ok(!(await v.clone().text()).includes("RAHASIA"));
  cacheOn = false;
}
// ---- kunci GIPHY ----
{
  const env = setup({ GIPHY_API_KEY: " kunci-uji\n" }); const ask = (e, t, m = "GET") => go(sticker, e, m, "/giphy/key", t);
  const ok = await ask(env, user(true)); assert.equal(ok.status, 200); assert.deepEqual(await ok.json(), { key: "kunci-uji" }); assert.equal(ok.headers.get("cache-control"), "no-store");
  for (const [token, status] of [[undefined, 401], ["palsu", 401], [user(false), 403]]) { const r = await ask(env, token); assert.equal(r.status, status); assert.ok(!(await r.text()).includes("kunci-uji")); }
  accessReply = () => new Response("", { status: 500 }); const down = await ask(env, user(true)); assert.equal(down.status, 503); assert.ok(!(await down.text()).includes("kunci-uji")); accessReply = null;
  assert.equal((await ask(setup(), user(true))).status, 404); assert.equal((await ask(env, user(true), "POST")).status, 404);
  calls = []; await ask(env, user(true)); assert.ok(calls.every((c) => c.startsWith("/auth/") || c.startsWith("/rest/")));      // Worker tidak pernah menghubungi GIPHY
}
// ---- batas laju ----
for (const [w, path, body, type] of [[sticker, "/upload?kind=chat", webp], [music, "/banner", join(ftyp, box("moov")), "video/mp4"]]) {
  const env = setup(); const t = user();
  const all = await Promise.all(Array.from({ length: 50 }, () => go(w, env, "PUT", path, t, body, type)));
  assert.equal(all.filter((r) => r.status === 201).length, 20); assert.equal(all.filter((r) => r.status === 429).length, 30);
  assert.equal((await go(w, env, "PUT", path, user(), body, type)).status, 201);      // akun lain tidak ikut tertahan
  const real = Date.now; Date.now = () => real() + 61_000;
  assert.equal((await go(w, env, "PUT", path, t, body, type)).status, 201); Date.now = real;
  const keys = []; const off = setup({ UPLOAD_LIMIT: { limit: async ({ key }) => (keys.push(key), { success: false }) } });
  assert.equal((await go(w, off, "PUT", path, t, body, type)).status, 429); assert.deepEqual(keys, [users[t].id]);
}
// ---- batas piksel ----
for (const [kind, px] of [["sticker", 512], ["chat", 2048], ["comment", 2048], ["cover", 1024]]) for (const make of [vp8, vp8l, vp8x]) {
  const send = async (b) => { const env = setup(); const r = await go(sticker, env, "PUT", "/upload?kind=" + kind, user(), b); return [r.status, env.STICKERS.m.size, r.status === 201 ? "" : (await r.json()).error]; };
  assert.deepEqual((await send(make(px, px))).slice(0, 2), [201, 1], kind);
  for (const [w, h] of [[px + 1, 10], [10, px + 1], [16383, 16383]]) { const [s, n, e] = await send(make(w, h)); assert.deepEqual([s, n], [413, 0]); assert.ok(e.includes(`${w} x ${h}`) && e.includes(`${px}`), e); }
}
for (const [kind, px] of [["avatar", 1024], ["banner", 2048]]) {
  const send = async (b) => (await go(sticker, setup(), "PUT", "/upload?kind=" + kind, user(), b)).status;
  assert.equal(await send(gifOf(px, px, [0, 0, px, px], [5, 5, 10, 10])), 201);
  assert.equal(await send(gifOf(20000, 20000, [0, 0, 1, 1])), 413);
  assert.equal(await send(gifOf(10, 10, [0, 0, 20000, 20000])), 413);                       // kepala berkas berbohong
  assert.equal(await send(gifOf(10, 10, [0, 0, 10, 10], [px, 0, 1, 10])), 413);             // bingkai kedua keluar dari batas
  assert.equal(await send(gifOf(10, 10)), 415); assert.equal(await send(join(text("GIF89a"), new Uint8Array(3))), 415);
}
for (const b of [riff("VP8 "), riff("VP8L"), riff("ABCD"), text("RIFF\0\0\0\0WEBP")]) assert.equal((await go(sticker, setup(), "PUT", "/upload?kind=chat", user(), b)).status, 415);
// ---- berkas yatim ----
for (const [w, bind, key, live] of [[sticker, "STICKERS", "u/lama", "u/dipakai"], [sticker, "STICKERS", "k/lama", "k/dipakai"], [music, "MUSIC", "m/lama", "m/dipakai"]]) {
  const env = setup(); const old = new Date(Date.now() - 9 * 864e5); used = [live];
  for (const k of [key, live]) env[bind].m.set(k, { key: k, size: 5, uploaded: old });
  const adm = user(true, true);
  const see = await (await go(w, env, "GET", "/admin/orphans", adm)).json(); assert.equal(see.orphans, 1); assert.equal(see.deleted, 0);
  assert.equal((await go(w, env, "GET", "/admin/orphans?apply=1", adm)).status, 405); assert.equal(env[bind].m.size, 2);
  assert.equal((await go(w, env, "POST", "/admin/orphans?apply=1", user())).status, 403); assert.equal(env[bind].m.size, 2);
  const del = await (await go(w, env, "POST", "/admin/orphans?apply=1", adm)).json(); assert.equal(del.deleted, 1); assert.deepEqual([...env[bind].m.keys()], [live]);
  used = []; assert.equal((await go(w, env, "POST", "/admin/orphans?apply=1", adm)).status, 409);
}
// ---- hal lama tetap jalan ----
{
  const env = setup({ PUBLIC_BASE: "https://stiker.ninokuu.id" }); const t = user();
  const { key, url } = await (await go(sticker, env, "PUT", "/upload?kind=chat", t, webp)).json(); assert.equal(url, "https://stiker.ninokuu.id/" + key);
  const read = await go(sticker, env, "GET", "/s/" + key); assert.equal(read.headers.get("x-content-type-options"), "nosniff"); assert.equal(read.headers.get("content-type"), "image/webp");
  assert.equal((await go(sticker, env, "DELETE", "/object/" + key, user())).status, 403); assert.equal((await go(sticker, env, "DELETE", "/object/" + key, t)).status, 200);
  assert.equal((await go(sticker, env, "OPTIONS", "/upload")).status, 204);
}
console.log("OK worker stiker dan musik");
