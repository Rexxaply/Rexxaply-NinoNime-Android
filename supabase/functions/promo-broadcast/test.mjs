// Uji lokal tanpa Deno:  node --experimental-strip-types supabase/functions/promo-broadcast/test.mjs   (Node 22+)
import assert from "node:assert/strict";
import { generateKeyPairSync, createVerify } from "node:crypto";
import { parseRequest, topics, blocker, buildData } from "./rules.ts";
import { makeJwt, parseServiceAccount, pemToDer } from "./fcm.ts";

assert.equal(parseRequest({ promo_event_id: "3F2504E0-4F89-41D3-9A0C-0305E82C3301" }).id, "3f2504e0-4f89-41d3-9a0c-0305e82c3301");
for (const bad of [null, {}, { promo_event_id: "x" }, { promo_event_id: 5 }, "a"]) assert.equal(parseRequest(bad).ok, false);

assert.deepEqual(topics(undefined), ["ninonime_promo", "ninonime_dev_promo"]);
assert.deepEqual(topics("a_b, a_b ,bad topic!,c-d"), ["a_b", "c-d"]);

const now = new Date("2026-12-11T10:00:00Z");
const base = { id: "i", title: "Top-Up 2x", message: "", event_type: "topup_bonus", multiplier: 2, discount_percent: 0, banner_url: null,
  starts_at: "2026-12-11T00:00:00Z", ends_at: "2026-12-12T00:00:00Z", is_active: true, push_sent_at: null };
assert.equal(blocker(base, now), null);
assert.equal(blocker(null, now).status, 404);
assert.equal(blocker({ ...base, push_sent_at: "2026-12-11T09:00:00Z" }, now).status, 409);
assert.equal(blocker({ ...base, is_active: false }, now).status, 409);
assert.equal(blocker({ ...base, ends_at: "2026-12-11T09:59:00Z" }, now).status, 409);

const d = buildData(base);
assert.equal(d.kind, "promo"); assert.equal(d.body, "Top-Up 2x koin sedang berlangsung!");
assert.ok(Object.values(d).every((v) => typeof v === "string"));
assert.equal(buildData({ ...base, event_type: "shop_discount", discount_percent: 30 }).body, "Diskon 30% di toko kosmetik!");
assert.equal(buildData({ ...base, message: "x".repeat(500), banner_url: "https://a/b.webp" }).body.length, 200);
assert.equal(buildData({ ...base, banner_url: "https://a/b.webp" }).banner_url, "https://a/b.webp");

// JWT RS256 akun layanan: tanda tangan harus bisa diverifikasi dengan kunci publiknya
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const pem = privateKey.export({ type: "pkcs8", format: "pem" });
const sa = parseServiceAccount(JSON.stringify({ client_email: "x@y.iam.gserviceaccount.com", private_key: pem, project_id: "p" }));
assert.ok(sa); assert.equal(parseServiceAccount("bukan json"), null); assert.equal(parseServiceAccount('{"a":1}'), null);
assert.ok(pemToDer(pem).length > 1000);
const jwt = await makeJwt(sa, 1_800_000_000);
const [h, c, s] = jwt.split(".");
assert.equal(JSON.parse(Buffer.from(h, "base64url")).alg, "RS256");
const cl = JSON.parse(Buffer.from(c, "base64url"));
assert.equal(cl.iss, sa.client_email); assert.equal(cl.exp - cl.iat, 3300); assert.equal(cl.aud, "https://oauth2.googleapis.com/token");
assert.ok(createVerify("RSA-SHA256").update(`${h}.${c}`).verify(publicKey, Buffer.from(s, "base64url")));
console.log("promo-broadcast: semua uji lulus");
