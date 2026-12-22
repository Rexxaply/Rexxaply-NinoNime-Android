// Edge Function: kirim push FCM untuk sebuah promo event (sekali saja). Khusus staf (admin / developer).
// Body (JSON):  { "promo_event_id": "<uuid>" }
// Alur: JWT staf → baca promo (RLS) → tolak bila sudah terkirim/nonaktif/berakhir → KLAIM atomik `push_sent_at = now()` (hanya bila masih null,
//       jadi dua klik / dua staf bersamaan tidak bisa mengirim ganda) → kirim ke tiap topic → bila SEMUA topic gagal, klaim dikembalikan agar bisa dicoba lagi.
// Topic: bawaan ninonime_promo (global) + ninonime_dev_promo (build dev); ubah lewat secret FCM_PROMO_TOPICS (dipisah koma).
//        CATATAN: aplikasi harus berlangganan topic ini (Push.kt, seperti ninonime_updates) dan menampilkan data.kind == "promo" — tahap UI/aplikasi berikutnya.
//
// Deploy:  supabase functions deploy promo-broadcast          (verifikasi JWT gerbang TETAP aktif)
// Rahasia: FCM_SERVICE_ACCOUNT_JSON (atau nama lama FCM_SERVICE_ACCOUNT yang sudah ada di proyek) = seluruh isi JSON akun layanan Firebase; jangan di repo.
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
import { accessToken, parseServiceAccount, sendToTopic } from "./fcm.ts";
import { blocker, buildData, parseRequest, topics, type PromoRow } from "./rules.ts";

const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-headers": "authorization, apikey, content-type, x-client-info",
  "access-control-allow-methods": "POST, OPTIONS",
};
const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { ...CORS, "content-type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
  if (req.method !== "POST") return json({ ok: false, error: "POST saja" }, 405);

  const auth = req.headers.get("authorization") ?? "";
  if (!auth.toLowerCase().startsWith("bearer ")) return json({ ok: false, error: "Perlu login." }, 401);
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
  const pr = parseRequest(body);
  if (!pr.ok) return json({ ok: false, error: pr.error }, 400);

  const sa = parseServiceAccount(Deno.env.get("FCM_SERVICE_ACCOUNT_JSON") ?? Deno.env.get("FCM_SERVICE_ACCOUNT"));
  if (!sa) return json({ ok: false, error: "Akun layanan FCM di server belum diatur." }, 500);
  const list = topics(Deno.env.get("FCM_PROMO_TOPICS"));
  if (list.length === 0) return json({ ok: false, error: "Topic FCM tidak valid." }, 500);

  const { data: promo, error: pe } = await sb.from("promo_events").select("*").eq("id", pr.id).maybeSingle();
  if (pe) return json({ ok: false, error: "Gagal membaca promo." }, 500);
  const bl = blocker(promo as PromoRow | null);
  if (bl) return json({ ok: false, error: bl.error }, bl.status);

  // klaim atomik: hanya satu pemanggil yang lolos
  const { data: claimed, error: ce } = await sb.from("promo_events").update({ push_sent_at: new Date().toISOString() })
    .eq("id", pr.id).is("push_sent_at", null).select("id");
  if (ce) return json({ ok: false, error: "Gagal mengunci pengiriman." }, 500);
  if (!claimed || claimed.length === 0) return json({ ok: false, error: "Push untuk promo ini sudah pernah dikirim." }, 409);

  const release = () => sb.from("promo_events").update({ push_sent_at: null }).eq("id", pr.id);
  let sent: string[] = [], failed: string[] = [];
  try {
    const token = await accessToken(sa);
    if (!token) { await release(); return json({ ok: false, error: "Login FCM gagal." }, 502); }
    const data = buildData(promo as PromoRow);
    for (const t of list) (await sendToTopic(sa, token, t, data) ? sent : failed).push(t);
  } catch {
    failed = list; sent = [];
  }
  if (sent.length === 0) { await release(); return json({ ok: false, error: "Pengiriman FCM gagal.", failed }, 502); }

  await sb.from("admin_audit_logs").insert({
    actor_id: u.user.id, actor_role: (await sb.rpc("nn_actor_role")).data ?? "admin",
    action: "promo_broadcast", target_table: "promo_events", target_id: pr.id, payload: { sent, failed },
  });
  return json({ ok: true, sent, failed });
});
