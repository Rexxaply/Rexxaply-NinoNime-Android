// node test.mjs
import assert from "node:assert/strict";
import { pcLogin } from "./flow.ts";
const code = "ABCD2345", secret = "a".repeat(64);
const calls = [];
const deps = (o = {}) => ({ claim: async () => "a@b.co", ticket: async (e) => (calls.push(e), "tiket"), session: async () => ({ access_token: "x", refresh_token: "y", user: { id: "1" } }), record: async () => true, revoke: async () => {}, ...o });

const ok = await pcLogin({ code, secret }, deps());
assert.equal(ok.status, 200); assert.equal(ok.body.access_token, "x"); assert.deepEqual(calls, ["a@b.co"]);
// bentuk salah: tidak menyentuh database sama sekali
for (const bad of [null, {}, { code: "abcd2345", secret }, { code: "ABCD0145", secret }, { code, secret: "zz" }, { code: code + "A", secret }])
  assert.equal((await pcLogin(bad, deps({ claim: () => assert.fail("tidak boleh dipanggil") }))).status, 400);
// belum disetujui / sudah dipakai: tidak ada tiket yang dibuat
calls.length = 0;
assert.equal((await pcLogin({ code, secret }, deps({ claim: async () => null }))).status, 400); assert.equal(calls.length, 0);
// galat server tidak membocorkan rincian
for (const o of [{ claim: async () => { throw new Error("rahasia") } }, { ticket: async () => { throw new Error("rahasia") } }, { session: async () => ({}) }]) {
  const r = await pcLogin({ code, secret }, deps(o)); assert.equal(r.status, 503); assert.ok(!JSON.stringify(r).includes("rahasia"));
}
// sesi yang tidak tercatat langsung diakhiri dan tidak diserahkan ke PC
for (const record of [async () => false, async () => { throw new Error("rahasia") }]) {
  const ended = []; const r = await pcLogin({ code, secret }, deps({ record, revoke: async (t) => { ended.push(t); } }));
  assert.equal(r.status, 503); assert.deepEqual(ended, ["x"]); assert.ok(!("access_token" in r.body));
}
console.log("pc-login: lulus");
