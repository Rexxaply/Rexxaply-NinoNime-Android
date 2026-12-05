// Edge Function: login memakai USERNAME (Batch 3 · H-1).
// Username → email dipetakan DI SERVER, lalu langsung masuk ke Supabase Auth. Alamat email TIDAK dikirim ke klien
// sebelum password terbukti benar (jawaban sukses memuat email pemilik akun sendiri, sama seperti login email biasa).
// Percobaan dibatasi lewat SQL nn_login_allowed / nn_login_record (supabase/nn-login-guard.sql).
//
// Deploy:  supabase functions deploy username-login --no-verify-jwt
//          (--no-verify-jwt: pemanggil belum punya token login; keamanan ada di password + pembatas percobaan)
// Rahasia: SUPABASE_URL, SUPABASE_ANON_KEY, SUPABASE_SERVICE_ROLE_KEY sudah tersedia otomatis di Edge Function.
// Opsional: supabase secrets set NN_LOGIN_PEPPER=<teks acak buatanmu>   (garam untuk hash IP; tanpa ini pakai garam bawaan)
// Jangan menaruh nilai rahasia di repo.
//
// Permintaan : POST { "username": "...", "password": "..." }
// Sukses 200 : jawaban GoTrue apa adanya (access_token, refresh_token, expires_in, expires_at, user{id,email,...})
// Gagal      : 400 {error, error_description}  — SAMA untuk username tak ada & password salah (tidak membocorkan keberadaan akun)
//              429 {error, error_description, retry_after} — terlalu banyak percobaan
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const URL_ = Deno.env.get("SUPABASE_URL")!;
const ANON = Deno.env.get("SUPABASE_ANON_KEY")!;
const sb = createClient(URL_, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });
const PEPPER = Deno.env.get("NN_LOGIN_PEPPER") ?? "nn-login-v1";

const USER_RE = /^[a-z][a-z0-9_.]{2,19}$/;
const BAD = { error: "invalid_credentials", error_description: "Invalid login credentials" };

const json = (o: unknown, status = 200, extra: Record<string, string> = {}) =>
  new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json", "cache-control": "no-store", ...extra } });

async function sha256Hex(s: string) {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** IP klien dari header proxy Supabase/Cloudflare; yang dicatat hanya hash-nya. */
function clientIp(req: Request): string {
  const h = req.headers;
  const raw = h.get("cf-connecting-ip") ?? (h.get("x-forwarded-for") ?? "").split(",")[0] ?? h.get("x-real-ip") ?? "";
  return raw.trim() || "unknown";
}

/** Masuk ke GoTrue dengan email + password. */
async function gotrue(email: string, password: string) {
  const r = await fetch(`${URL_}/auth/v1/token?grant_type=password`, {
    method: "POST",
    headers: { apikey: ANON, "content-type": "application/json" },
    body: JSON.stringify({ email, password }),
    signal: AbortSignal.timeout(15000),
  });
  const text = await r.text();
  let body: Record<string, unknown> = {};
  try { body = JSON.parse(text); } catch { /* biarkan kosong */ }
  return { status: r.status, body };
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method", error_description: "POST saja" }, 405);

  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return json(BAD, 400); }
  const username = String(b.username ?? "").trim().toLowerCase();
  const password = String(b.password ?? "");
  // bentuk tidak sah → jawaban sama dengan salah login (tanpa menyentuh database)
  if (!USER_RE.test(username) || password.length < 1 || password.length > 200) return json(BAD, 400);

  const ip = await sha256Hex(`${PEPPER}|${clientIp(req)}`);

  // 1) pembatas percobaan
  const gate = await sb.rpc("nn_login_allowed", { p_ip: ip, p_name: username });
  if (gate.error) return json({ error: "server", error_description: "Layanan login sedang bermasalah. Coba lagi." }, 503);
  const g = gate.data as { allowed?: boolean; retry_after?: number } | null;
  if (!g?.allowed) {
    const wait = Math.max(1, Number(g?.retry_after ?? 60));
    const menit = Math.ceil(wait / 60);
    return json(
      { error: "too_many_attempts", error_description: `Terlalu banyak percobaan masuk. Coba lagi ${menit} menit lagi, atau masuk memakai email.`, retry_after: wait },
      429, { "retry-after": String(wait) },
    );
  }

  // 2) username → email (hanya di server)
  const m = await sb.rpc("nn_login_email", { p_username: username });
  if (m.error) return json({ error: "server", error_description: "Layanan login sedang bermasalah. Coba lagi." }, 503);
  const email = String((m.data as { email?: string | null } | null)?.email ?? "");

  // 3) username tak ada: tetap panggil GoTrue dengan email palsu supaya waktu jawab mirip (tidak membocorkan keberadaan akun)
  const res = await gotrue(email || "tidak-ada@invalid.invalid", password);
  const ok = !!email && res.status === 200 && typeof res.body.access_token === "string";

  await sb.rpc("nn_login_record", { p_ip: ip, p_name: username, p_ok: ok });

  if (ok) return json(res.body, 200);
  // "email belum dikonfirmasi" hanya muncul bila password BENAR → aman diteruskan agar pengguna tahu harus cek kotak masuk
  if (email && res.status === 400 && String(res.body.error_code ?? "") === "email_not_confirmed") {
    return json({ error: "email_not_confirmed", error_description: "Email not confirmed" }, 400);
  }
  if (res.status >= 500) return json({ error: "server", error_description: "Layanan login sedang bermasalah. Coba lagi." }, 503);
  return json(BAD, 400);
});
