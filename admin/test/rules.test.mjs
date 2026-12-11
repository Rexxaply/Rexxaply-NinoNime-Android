// Uji aturan murni:  TZ=America/New_York node admin/test/rules.test.mjs   (Node 22+; zona waktu perangkat sengaja diacak: panel selalu WIB)
import assert from "node:assert/strict";
import * as R from "../js/rules.js";

const item = { slug: "gold-frame", name: "Gold", description: "", type: "avatar_frame", rarity: "epic", obtain_method: "shop", required_role: "",
  animated_url: "https://cdn.x/a_anim.webp", static_url: "https://cdn.x/a_static.webp", intro_url: "", scale: "1.22", price_coins: "300", tag: "", is_active: true, sort_order: "0" };
let r = R.validateItem(item);
assert.deepEqual(r.errors, []); assert.equal(r.value.price_coins, 300); assert.equal(r.value.scale, 1.22); assert.equal(r.value.intro_url, null);
const bad = (patch, re) => { const x = R.validateItem({ ...item, ...patch }); assert.ok(x.errors.some((e) => re.test(e)), JSON.stringify(patch) + " → " + x.errors.join("|")); };
bad({ slug: "A b" }, /Slug/); bad({ slug: "x" }, /Slug/); bad({ name: "" }, /Nama/); bad({ price_coins: "" }, /harga/i);
bad({ price_coins: "-1" }, /Harga/); bad({ price_coins: "1.5" }, /Harga/); bad({ animated_url: "http://x/a.webp" }, /animasi/); bad({ static_url: "" }, /statis/);
bad({ intro_url: "https://x/i.webp" }, /Intro/); bad({ scale: "3.5" }, /Scale/); bad({ scale: "abc" }, /Scale/);
bad({ obtain_method: "role_exclusive" }, /role/i); bad({ type: "x" }, /tipe/i); bad({ tag: "x".repeat(25) }, /Tag/);
r = R.validateItem({ ...item, type: "profile_effect", intro_url: "https://x/i_intro_anim.webp", obtain_method: "bundle_only", price_coins: "" });
assert.deepEqual(r.errors, []); assert.equal(r.value.price_coins, null); assert.equal(r.value.intro_url, "https://x/i_intro_anim.webp");
r = R.validateItem({ ...item, type: "nameplate", intro_url: "" }); assert.equal(r.value.intro_url, null);

// nama berkas upload cocok dengan regex server (supabase/functions/r2-presign-upload/rules.ts)
const SERVER = /^[a-z0-9][a-z0-9_-]{0,80}?_(intro_anim|anim|static)\.webp$/;
for (const k of ["animated_url", "static_url", "intro_url"]) assert.ok(SERVER.test(R.uploadFileName("gold-frame_2", k)), k);
assert.equal(R.uploadFileName("gold", "intro_url"), "gold_intro_anim.webp");
assert.ok(R.FILE_BASE_RE.test("gold-frame") && !R.FILE_BASE_RE.test("Gold") && !R.FILE_BASE_RE.test("../x") && !R.FILE_BASE_RE.test("a b"));
assert.equal(R.checkUploadFile({ name: "a.webp", type: "image/webp", size: 10 }), null);
assert.match(R.checkUploadFile({ name: "a.png", type: "image/png", size: 10 }), /WebP/);
assert.match(R.checkUploadFile({ name: "a.webp", type: "image/webp", size: 9e6 }), /8 MB/);
assert.match(R.checkUploadFile(undefined), /Pilih/);

// waktu: input/tampilan selalu WIB, tak tergantung zona perangkat
assert.equal(R.wibToIso("2026-12-12T20:00"), "2026-12-12T13:00:00.000Z");
assert.equal(R.isoToWib("2026-12-12T13:00:00.000Z"), "2026-12-12T20:00");
assert.equal(R.isoToWib(R.wibToIso("2026-01-01T00:30")), "2026-01-01T00:30");
assert.equal(R.wibToIso(""), null); assert.equal(R.wibToIso("kemarin"), null); assert.equal(R.isoToWib(null), "");
assert.match(R.fmtWib("2026-12-12T13:00:00.000Z"), /20\.00 WIB/);

// promo
const p = { title: "Top-Up 2x", message: "", event_type: "topup_bonus", multiplier: "2", discount_percent: "", banner_url: "", starts_at: "2026-12-12T08:00", ends_at: "2026-12-13T08:00", is_active: true };
r = R.validatePromo(p); assert.deepEqual(r.errors, []); assert.equal(r.value.multiplier, 2); assert.equal(r.value.discount_percent, 0);
assert.equal(r.value.starts_at, "2026-12-12T01:00:00.000Z");
assert.ok(R.validatePromo({ ...p, multiplier: "1" }).errors.length); assert.ok(R.validatePromo({ ...p, multiplier: "11" }).errors.length);
assert.ok(R.validatePromo({ ...p, ends_at: p.starts_at }).errors.length); assert.ok(R.validatePromo({ ...p, starts_at: "" }).errors.length);
r = R.validatePromo({ ...p, event_type: "shop_discount", discount_percent: "30" }); assert.deepEqual(r.errors, []); assert.equal(r.value.multiplier, 1); assert.equal(r.value.discount_percent, 30);
assert.ok(R.validatePromo({ ...p, event_type: "shop_discount", discount_percent: "95" }).errors.length);
assert.deepEqual(R.validatePromo({ ...p, event_type: "announcement" }).errors, []);
const now = new Date("2026-12-12T10:00:00Z");
const row = { is_active: true, starts_at: "2026-12-12T00:00:00Z", ends_at: "2026-12-13T00:00:00Z", push_sent_at: null };
assert.equal(R.promoStatus(row, now), "berlangsung"); assert.equal(R.promoStatus({ ...row, starts_at: "2026-12-12T11:00:00Z" }, now), "terjadwal");
assert.equal(R.promoStatus({ ...row, ends_at: "2026-12-12T09:00:00Z" }, now), "berakhir"); assert.equal(R.promoStatus({ ...row, is_active: false }, now), "nonaktif");
assert.equal(R.pushBlocker(row, now), null); assert.match(R.pushBlocker({ ...row, push_sent_at: "x" }, now), /sudah/);
assert.match(R.pushBlocker({ ...row, is_active: false }, now), /nonaktif/); assert.match(R.pushBlocker({ ...row, ends_at: "2026-12-12T09:00:00Z" }, now), /berakhir/);

// warna latar nameplate
r = R.validateItem({ ...item, type: "nameplate", bg_color: "#e0242b" }); assert.deepEqual(r.errors, []); assert.equal(r.value.bg_color, "#E0242B");
r = R.validateItem({ ...item, type: "nameplate", bg_color: "" }); assert.ok(!("bg_color" in r.value));                       // tanpa kolom di DB: tidak dikirim
r = R.validateItem({ ...item, type: "nameplate", bg_color: "", bg_col: true }); assert.equal(r.value.bg_color, null);        // kolom ada: bisa dikosongkan
r = R.validateItem({ ...item, type: "avatar_frame", bg_color: "#E0242B", bg_col: true }); assert.equal(r.value.bg_color, null); // tipe lain: dibersihkan
bad({ type: "nameplate", bg_color: "merah" }, /#RRGGBB/);
assert.equal(R.NAMEPLATE_COLORS.length, 12); assert.ok(R.NAMEPLATE_COLORS.every(([, c]) => R.HEX_RE.test(c)));

// bundle
const b = { slug: "paket-natal", name: "Natal", description: "", price_coins: "500", original_price_coins: "900", banner_url: "", rarity: "epic", available_from: "", available_until: "", sort_order: 0, is_active: true };
assert.deepEqual(R.validateBundle(b, ["a", "b"]).errors, []);
assert.ok(R.validateBundle(b, []).errors.some((e) => /item/.test(e)));
assert.ok(R.validateBundle({ ...b, available_from: "2026-12-12T10:00", available_until: "2026-12-12T09:00" }, ["a"]).errors.length);
assert.ok(R.validateBundle({ ...b, price_coins: "" }, ["a"]).errors.length);
assert.equal(R.sumPrices([{ obtain_method: "shop", price_coins: 300 }, { obtain_method: "bundle_only", price_coins: null }, { obtain_method: "shop", price_coins: 100 }]), 400);

// pratinjau & galat
assert.equal(R.frameSize(112, 1.22), 137); assert.equal(R.frameSize(100, "x"), 122); assert.equal(R.frameSize(100, 9), 300);
assert.match(R.friendlyError({ code: "23505", message: "dup" }), /sudah ada/); assert.match(R.friendlyError({ message: "new row violates row-level security policy" }), /ditolak/);
assert.match(R.friendlyError(new Error("Invalid login credentials")), /salah/);
console.log("admin rules: semua uji lulus");
