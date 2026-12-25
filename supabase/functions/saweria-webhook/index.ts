// Edge Function: penerima webhook Saweria → top up koin (per Rp1: Rp5 = 1 koin). Akun dikenali dari ID TOP UP tetap per akun (TU-XXXXXXXX) di kolom Pesan.
// Deploy:  supabase functions deploy saweria-webhook --no-verify-jwt   (Verify JWT = off)
// Rahasia: SAWERIA_STREAM_KEY = stream key akun Saweria (dipakai memeriksa tanda tangan; JANGAN ditaruh di repo/chat)
//          SAWERIA_URL_TOKEN  = token acak buatanmu (lapisan kedua, dicocokkan dengan ?token= di URL webhook; kosong = semua ditolak)
//          supabase secrets set SAWERIA_URL_TOKEN=$(openssl rand -hex 32)
// Saweria: Dashboard → Integrasi → Webhook → URL = https://<project>.supabase.co/functions/v1/saweria-webhook?token=<SAWERIA_URL_TOKEN>
// Tanda tangan: header Saweria-Callback-Signature = HMAC-SHA256 hex (kunci = stream key) atas gabungan tanpa pemisah:
//   version + id + amount_raw + donator_name + donator_email   (sumber: paket komunitas saweria-webhook-express; pesan TIDAK ikut ditandatangani)
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });
const KEY = Deno.env.get("SAWERIA_STREAM_KEY") ?? "";
const URL_TOKEN = Deno.env.get("SAWERIA_URL_TOKEN") ?? "";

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

async function sha256Hex(s: string) {
  const h = new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)));
  return [...h].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** Token URL dibandingkan lewat hash SHA-256 (panjang selalu sama), jadi waktu cek tidak membocorkan isi maupun panjang token. */
async function urlTokenOk(req: Request) {
  if (!URL_TOKEN) return false;
  const got = new URL(req.url).searchParams.get("token") ?? "";
  return same(await sha256Hex(got), await sha256Hex(URL_TOKEN));
}

/** ID top up dari pesan: TU- + 8 hex. Huruf kecil, spasi, atau tanda hubung lain tetap dikenali. */
const KP = /(?<![0-9A-Za-z])TU\s?[-\u2010-\u2015\u2212_]?\s?([0-9A-F]{8})(?![0-9])/i;
function keypass(msg: unknown): string {
  const m = String(msg ?? "").match(KP);
  return m ? "TU-" + m[1].toUpperCase() : "";
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ ok: false, error: "POST saja" }, 405);
  // lapisan 1: token di URL (env belum diatur atau tidak cocok → tolak)
  if (!(await urlTokenOk(req))) return json({ ok: false, error: "token salah" }, 401);
  // lapisan 2: tanda tangan Saweria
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
