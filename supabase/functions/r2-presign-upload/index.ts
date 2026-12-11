// Edge Function: URL unggah bertanda tangan (presigned PUT) ke Cloudflare R2 untuk aset kosmetik. Khusus staf (admin / developer).
// Alur: panel staf memanggil fungsi ini dengan JWT-nya → fungsi memeriksa nn_is_staff() lewat RLS pemanggil → mengembalikan URL PUT sementara (5 menit)
//       + URL publik akhir. Berkas diunggah LANGSUNG dari perangkat ke R2 (tidak lewat Supabase → nol egress).
// Body (JSON):  { "folder": "regular" | "special", "filename": "gold_frame_anim.webp", "contentType": "image/webp", "size": 123456 }
//   - filename wajib berakhiran _anim.webp | _static.webp | _intro_anim.webp (huruf kecil/angka/_/-). Jalur akhir: cosmetics/{folder}/{filename}
//   - size (byte, maks 8 MB) ikut ditandatangani: PUT harus mengirim Content-Length & Content-Type yang sama persis.
//   - Nama yang sama = menimpa berkas lama; pakai nama baru bila aset diganti (cache CDN).
// Respons:      { ok, uploadUrl, method: "PUT", headers: { "content-type": "image/webp" }, key, publicUrl, expiresIn }
//
// Deploy:  supabase functions deploy r2-presign-upload          (verifikasi JWT gerbang TETAP aktif; pemeriksaan staf ada di dalam)
// Rahasia (hanya di server, JANGAN di repo):
//   supabase secrets set R2_ACCOUNT_ID=... R2_ACCESS_KEY_ID=... R2_SECRET_ACCESS_KEY=... R2_BUCKET=... R2_PUBLIC_BASE_URL=https://<domain-publik-r2>
//   (kunci R2: Cloudflare → R2 → Manage API Tokens, izin "Object Read & Write" HANYA untuk bucket ini)
// R2 bucket: aktifkan domain publik/custom domain, dan CORS yang mengizinkan PUT + header Content-Type dari asal panel bila unggah dari browser.
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
import { presignUrl } from "./sigv4.ts";
import { publicUrlFor, validateUpload } from "./rules.ts";

const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-headers": "authorization, apikey, content-type, x-client-info",
  "access-control-allow-methods": "POST, OPTIONS",
};
const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { ...CORS, "content-type": "application/json" } });
const EXPIRES = 300;

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
  if (req.method !== "POST") return json({ ok: false, error: "POST saja" }, 405);

  const auth = req.headers.get("authorization") ?? "";
  if (!auth.toLowerCase().startsWith("bearer ")) return json({ ok: false, error: "Perlu login." }, 401);

  // klien atas nama PEMANGGIL: semua pemeriksaan & penulisan audit tunduk pada RLS-nya (tanpa service role)
  const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: auth } }, auth: { persistSession: false },
  });
  const { data: u, error: ue } = await sb.auth.getUser();
  if (ue || !u?.user) return json({ ok: false, error: "Sesi tidak valid." }, 401);
  const { data: staff, error: se } = await sb.rpc("nn_is_staff");
  if (se) return json({ ok: false, error: "Gagal memeriksa peran." }, 500);
  if (staff !== true) return json({ ok: false, error: "Khusus staf." }, 403);

  let body: unknown;
  try { body = await req.json(); } catch { return json({ ok: false, error: "JSON tidak valid." }, 400); }
  const v = validateUpload(body);
  if (!v.ok) return json({ ok: false, error: v.error }, 400);

  const acc = Deno.env.get("R2_ACCOUNT_ID"), ak = Deno.env.get("R2_ACCESS_KEY_ID"), sk = Deno.env.get("R2_SECRET_ACCESS_KEY");
  const bucket = Deno.env.get("R2_BUCKET"), base = Deno.env.get("R2_PUBLIC_BASE_URL");
  if (!acc || !ak || !sk || !bucket || !base) return json({ ok: false, error: "Konfigurasi R2 di server belum lengkap." }, 500);

  // jejak audit DULU: bila gagal dicatat, URL tidak diberikan
  const { error: ae } = await sb.from("admin_audit_logs").insert({
    actor_id: u.user.id, actor_role: (await sb.rpc("nn_actor_role")).data ?? "admin",
    action: "r2_presign_upload", target_table: "r2", target_id: v.key, payload: { kind: v.kind, size: v.size },
  });
  if (ae) return json({ ok: false, error: "Gagal mencatat audit." }, 500);

  const uploadUrl = await presignUrl({
    method: "PUT", host: `${acc}.r2.cloudflarestorage.com`, path: `/${bucket}/${v.key}`, region: "auto",
    accessKeyId: ak, secretAccessKey: sk, expires: EXPIRES,
    headers: { "content-type": "image/webp", "content-length": String(v.size) },
  });
  return json({ ok: true, uploadUrl, method: "PUT", headers: { "content-type": "image/webp" }, key: v.key, publicUrl: publicUrlFor(base, v.key), expiresIn: EXPIRES });
});
