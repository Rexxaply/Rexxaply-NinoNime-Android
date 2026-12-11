// Uji lokal tanpa Deno:  node --experimental-strip-types supabase/functions/r2-presign-upload/test.mjs   (Node 22+)
import assert from "node:assert/strict";
import { presignUrl, awsEncode, awsPath } from "./sigv4.ts";
import { validateUpload, publicUrlFor } from "./rules.ts";

// 1) contoh resmi AWS "Authenticating Requests: Using Query Parameters" (GET /test.txt, 86400 dtk)
const u = await presignUrl({
  method: "GET", host: "examplebucket.s3.amazonaws.com", path: "/test.txt", region: "us-east-1",
  accessKeyId: "AKIAIOSFODNN7EXAMPLE", secretAccessKey: "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
  expires: 86400, now: new Date("2013-05-24T00:00:00Z"),
});
assert.ok(u.endsWith("X-Amz-Signature=aeeed9bbccd4d02ee5c0109b86d86835f995330da4c265957d157751f604d404"), u);

// 2) pengodean
assert.equal(awsEncode("a b!'()*~"), "a%20b%21%27%28%29%2A~");
assert.equal(awsPath("/b/cosmetics/regular/x y.webp"), "/b/cosmetics/regular/x%20y.webp");

// 3) aturan unggahan
const ok = validateUpload({ folder: "regular", filename: "gold_frame_anim.webp", contentType: "image/webp", size: 120000 });
assert.deepEqual(ok, { ok: true, key: "cosmetics/regular/gold_frame_anim.webp", kind: "anim", size: 120000 });
assert.equal(validateUpload({ folder: "special", filename: "ember_intro_anim.webp", contentType: "image/webp", size: 5 }).kind, "intro_anim");
assert.equal(validateUpload({ folder: "special", filename: "ember_static.webp", contentType: "image/webp", size: 5 }).kind, "static");
for (const bad of [
  { folder: "other", filename: "a_anim.webp", contentType: "image/webp", size: 5 },
  { folder: "regular", filename: "../a_anim.webp", contentType: "image/webp", size: 5 },
  { folder: "regular", filename: "a/b_anim.webp", contentType: "image/webp", size: 5 },
  { folder: "regular", filename: "A_anim.webp", contentType: "image/webp", size: 5 },
  { folder: "regular", filename: "a.webp", contentType: "image/webp", size: 5 },
  { folder: "regular", filename: "a_anim.png", contentType: "image/webp", size: 5 },
  { folder: "regular", filename: "a_anim.webp", contentType: "image/png", size: 5 },
  { folder: "regular", filename: "a_anim.webp", contentType: "image/webp", size: 0 },
  { folder: "regular", filename: "a_anim.webp", contentType: "image/webp", size: 9 * 1024 * 1024 },
  { folder: "regular", filename: "a_anim.webp", contentType: "image/webp" },
  null, "x",
]) assert.equal(validateUpload(bad).ok, false, JSON.stringify(bad));
assert.equal(publicUrlFor("https://cdn.example.com/", "cosmetics/regular/a_static.webp"), "https://cdn.example.com/cosmetics/regular/a_static.webp");
console.log("r2-presign-upload: semua uji lulus");
