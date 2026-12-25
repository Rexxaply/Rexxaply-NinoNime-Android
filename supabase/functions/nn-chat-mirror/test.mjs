import assert from "node:assert/strict";
import { buildPayload, formatUsername, formatContent, escapeText, avatarUrl, validWebhook, MAX_CONTENT, MAX_NAME } from "./discord.ts";
const SB = "https://abc.supabase.co";

// payload dasar: wajib allowed_mentions kosong, embed dimatikan
const p = buildPayload({ name: "Budi", body: "halo semua", avatar: "u1/a.jpg" }, SB);
assert.deepEqual(p.allowed_mentions, { parse: [] }); assert.equal(p.flags, 4);
assert.equal(p.username, "Budi"); assert.equal(p.content, "halo semua");
assert.equal(p.avatar_url, "https://abc.supabase.co/storage/v1/object/public/avatars/u1/a.jpg");

// bot: imbuhan [BOT]
assert.equal(formatUsername("NinoBot", true), "[BOT] NinoBot"); assert.equal(formatUsername("Budi", false), "Budi");
assert.ok(formatUsername("x".repeat(300), true).length <= MAX_NAME); assert.ok(formatUsername("y".repeat(300), false).length <= MAX_NAME);

// nama: kata ditolak Discord, @/#/:, kosong
for (const bad of ["Discord Fan", "clyde", "xDISCORDx", "@everyone", "here"]) {
  const n = formatUsername(bad, false);
  assert.ok(!/discord|clyde|everyone/i.test(n) && !/@/.test(n), n);
}
assert.equal(formatUsername("   ", false), "pengguna"); assert.equal(formatUsername(null, true), "[BOT] pengguna");

// mention massal & rujukan dinetralkan (di samping allowed_mentions)
for (const t of ["@everyone", "@here", "<@123456789>", "<@&987654321>", "<#555>"]) {
  const c = formatContent({ body: "tes " + t });
  assert.ok(!/@everyone|@here|(?<!\\)<[@#]/.test(c), c);
}
// markdown dinetralkan: tebal, spoiler, kode, kutipan, tautan bertopeng, heading
const e = escapeText("**tebal** ||spoiler|| `kode` > kutip [klik](http://x.y) # judul ~~coret~~ _miring_");
assert.ok(!/(^|[^\\])\*\*|(^|[^\\])\|\||(^|[^\\])`|(^|[^\\])\]\(/.test(e), e);
// pesan teks panjang dipotong ≤ 1900
const long = formatContent({ body: "a".repeat(5000) });
assert.ok(Array.from(long).length <= MAX_CONTENT && long.endsWith("…"), long.length);
assert.ok(Array.from(formatContent({ body: "😀".repeat(5000), reply_name: "x", reply_body: "y".repeat(500) })).length <= MAX_CONTENT);
// balasan, stiker, foto, kosong
assert.match(formatContent({ body: "setuju", reply_name: "Ani", reply_body: "yang tadi bagus" }), /^↪ membalas Ani: yang tadi bagus\nsetuju$/);
assert.equal(formatContent({ body: "", sticker: true }), "*[stiker]*");
assert.equal(formatContent({ body: "lucu", image: true }), "*[foto]* lucu");
assert.equal(buildPayload({ body: "   " }, SB), null);
// avatar mencurigakan ditolak
assert.equal(avatarUrl(SB, "../etc/passwd"), null); assert.equal(avatarUrl(SB, "a b.jpg"), null); assert.equal(avatarUrl("http://x", "a.jpg"), null);
assert.equal(buildPayload({ body: "x", avatar: "../x" }, SB).avatar_url, undefined);
// avatar GIF R2 resmi diteruskan apa adanya; domain/bentuk lain ditolak
const R2A = "https://stiker.ninokuu.site/a/11111111-2222-3333-4444-555555555555/66666666-7777-8888-9999-000000000000.gif";
assert.equal(avatarUrl(SB, R2A), R2A);
assert.equal(avatarUrl(SB, R2A.replace(".site", ".id")), R2A.replace(".site", ".id")); // domain baru
assert.equal(avatarUrl(SB, R2A.replace(".site", ".idx")), null);
assert.equal(avatarUrl(SB, "https://evil.example/a/11111111-2222-3333-4444-555555555555/x.gif"), null);
assert.equal(avatarUrl(SB, R2A + "?x=1"), null);
assert.equal(avatarUrl(SB, R2A.replace("/a/", "/g/")), null);
// webhook valid
assert.ok(validWebhook("https://discord.com/api/webhooks/123456789012345678/abcdefghijklmnopqrstuvwxyzABCDEFGHIJ_-0123"));
assert.ok(!validWebhook("")); assert.ok(!validWebhook("https://evil.com/api/webhooks/1/xxxx")); assert.ok(!validWebhook("http://discord.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz"));
console.log("OK discord.ts");
