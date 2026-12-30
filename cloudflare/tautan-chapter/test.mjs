import assert from "node:assert/strict";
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
console.log("lulus");
