// Edge Function: masuk di NinoNime PC setelah kodenya disetujui dari HP. SQL: supabase/nn-pc-login.sql lalu nn-audit-2026-12-tahap4-2-sesi-pc.sql (jalankan dulu).
// PC mendapat sesinya sendiri; keluar di PC tidak mengeluarkan HP, dan sebaliknya.
//
// Deploy:  supabase functions deploy pc-login --no-verify-jwt
//          (--no-verify-jwt: PC belum punya token; keamanan ada di rahasia PC + persetujuan dari HP yang sudah masuk)
// Rahasia: SUPABASE_URL, SUPABASE_ANON_KEY, SUPABASE_SERVICE_ROLE_KEY sudah tersedia otomatis di Edge Function.
//
// Permintaan : POST { "code": "8 huruf", "secret": "64 hex" }
// Sukses 200 : jawaban GoTrue apa adanya (access_token, refresh_token, expires_in, expires_at, user{id,email,...})
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
import { pcLogin } from "./flow.ts";

const URL_ = Deno.env.get("SUPABASE_URL")!;
const ANON = Deno.env.get("SUPABASE_ANON_KEY")!;
const sb = createClient(URL_, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });

const deps = {
  async claim(code: string, secret: string) {
    const r = await sb.rpc("nn_pc_login_claim", { p_code: code, p_secret: secret });
    if (r.error) throw new Error("claim");
    return (r.data as { email?: string | null } | null)?.email ?? null;
  },
  async ticket(email: string) {
    const r = await sb.auth.admin.generateLink({ type: "magiclink", email });
    const t = r.data?.properties?.hashed_token;
    if (r.error || !t) throw new Error("ticket");
    return t;
  },
  async session(ticket: string) {
    const r = await fetch(`${URL_}/auth/v1/verify`, {
      method: "POST", headers: { apikey: ANON, "content-type": "application/json" },
      body: JSON.stringify({ type: "magiclink", token_hash: ticket }), signal: AbortSignal.timeout(15000),
    });
    if (!r.ok) throw new Error("verify");
    return await r.json();
  },
  async record(code: string, secret: string, at: string) {
    const sid = JSON.parse(atob(at.split(".")[1].replace(/-/g, "+").replace(/_/g, "/"))).session_id;
    const r = await sb.rpc("nn_pc_login_note", { p_code: code, p_secret: secret, p_session: sid });
    return !r.error && r.data === true;
  },
  async revoke(at: string) {
    await fetch(`${URL_}/auth/v1/logout?scope=local`, {
      method: "POST", headers: { apikey: ANON, authorization: `Bearer ${at}` }, signal: AbortSignal.timeout(15000),
    });
  },
};

Deno.serve(async (req) => {
  const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
  if (req.method !== "POST") return reply(405, { error: "method", error_description: "POST saja" });
  const a = await pcLogin(await req.json().catch(() => null), deps);
  return reply(a.status, a.body);
});
