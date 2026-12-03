// Edge Function: penerima webhook Saweria → top up koin (per Rp1: Rp5 = 1 koin). Akun dikenali dari ID TOP UP tetap per akun (TU-XXXXXXXX) di kolom Pesan.
// Deploy:  supabase functions deploy saweria-webhook --no-verify-jwt   (Verify JWT = off)
// Rahasia: SAWERIA_STREAM_KEY = stream key akun Saweria (dipakai memeriksa tanda tangan; JANGAN ditaruh di repo/chat)
// Saweria: Dashboard → Integrasi → Webhook → URL = https://<project>.supabase.co/functions/v1/saweria-webhook
// Tanda tangan: header Saweria-Callback-Signature = HMAC-SHA256 hex (kunci = stream key) atas gabungan tanpa pemisah:
//   version + id + amount_raw + donator_name + donator_email   (sumber: paket komunitas saweria-webhook-express; pesan TIDAK ikut ditandatangani)
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });
const KEY = Deno.env.get("SAWERIA_STREAM_KEY") ?? "";

const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json" } });

function same(a: string, b: string) {
  if (a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

async function hmacHex(key: string, data: string) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(data)));
  return [...sig].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** Kode top up sekali pakai dari pesan: TU- + 8 hex. */
const KP = /\bTU-[0-9A-Fa-f]{8}\b/;
function keypass(msg: unknown): string {
  return (String(msg ?? "").match(KP)?.[0] ?? "").toUpperCase();
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ ok: false, error: "POST saja" }, 405);
  if (!KEY) return json({ ok: false, error: "SAWERIA_STREAM_KEY belum diatur" }, 500);
  const got = (req.headers.get("saweria-callback-signature") ?? "").toLowerCase();
  if (!got) return json({ ok: false, error: "tanda tangan tidak ada" }, 403);

  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return json({ ok: false, error: "JSON tidak valid" }, 400); }

  const data = [b.version, b.id, b.amount_raw, b.donator_name, b.donator_email].map((v) => String(v ?? "")).join("");
  if (!same(got, await hmacHex(KEY, data))) return json({ ok: false, error: "tanda tangan salah" }, 401);
  if (String(b.type ?? "donation") !== "donation") return json({ ok: true, skipped: "bukan donasi" });

  const id = String(b.id ?? "");
  const price = Math.round(Number(b.amount_raw) || 0);
  const code = keypass(b.message);
  const safeMsg = code ? String(b.message).replace(KP, "TU-••••" + code.slice(-4)) : b.message;
  const { data: r, error } = await sb.rpc("nn_topup_credit", {
    p_tx: id ? "saweria:" + id : "", p_code: code, p_price: price, p_provider: "saweria",
    p_raw: { ...b, message: safeMsg, donator_email: undefined },
  });
  if (error) return json({ ok: false, error: error.message }, 500);
  return json(r);
});
