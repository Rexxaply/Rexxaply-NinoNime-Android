// Edge Function: mirror SATU ARAH Chat Publik NinoNime → Discord Webhook (fire-and-forget).
// Dipicu trigger DB (supabase/nn-chat-mirror.sql) lewat pg_net SETIAP ada pesan baru di nn_chat (pesan pengguna & balasan NinoBot).
// Aplikasi tidak menunggu apa pun: kegagalan Discord TIDAK PERNAH memengaruhi pengiriman chat.
//
// Deploy:  supabase functions deploy nn-chat-mirror --no-verify-jwt     (yang memanggil adalah database; dijaga header rahasia)
// Rahasia: supabase secrets set DISCORD_CHAT_WEBHOOK_URL=<URL webhook Discord> MIRROR_SECRET=<teks acak panjang buatanmu>
//          (MIRROR_SECRET yang sama dimasukkan ke nn_mirror_config.shared_secret; lihat nn-chat-mirror.sql). Jangan taruh di repo.
// Kosong/tidak valid → pesan dilewati tanpa galat. Isi pesan hanya nama tampilan + avatar publik + teks chat; tanpa id/email.
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
import { buildPayload, validWebhook } from "./discord.ts";

const SB_URL = Deno.env.get("SUPABASE_URL")!;
const sb = createClient(SB_URL, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });
const HOOK = (Deno.env.get("DISCORD_CHAT_WEBHOOK_URL") ?? "").trim();
const SECRET = Deno.env.get("MIRROR_SECRET") ?? "";
const TIMEOUT_MS = 5_000;

const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json", "cache-control": "no-store" } });

function same(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method" }, 405);
  if (!SECRET || !same(req.headers.get("x-mirror-secret") ?? "", SECRET)) return json({ error: "auth" }, 401);
  if (!validWebhook(HOOK)) return json({ status: "skip", why: "hook" });                      // secret kosong / bukan webhook Discord

  let id = 0;
  try {
    const raw = await req.text();
    if (raw.length > 1024) return json({ status: "skip", why: "body" });
    id = Number(JSON.parse(raw)?.id);
  } catch { /* id tetap 0 */ }
  if (!Number.isSafeInteger(id) || id <= 0) return json({ status: "skip", why: "id" });

  try {
    const f = await sb.rpc("nn_mirror_fetch", { p_id: id });          // ok:false bila sakelar nonaktif / pesan disembunyikan / terlalu lama
    const m = f.data as Record<string, unknown> | null;
    if (f.error || !m || m.ok !== true) return json({ status: "skip", why: f.error ? "rpc" : "fetch" });
    const payload = buildPayload({
      name: m.name as string, avatar: m.avatar as string, body: m.body as string, is_bot: m.is_bot === true,
      sticker: m.sticker === true, image: m.image === true, reply_name: m.reply_name as string, reply_body: m.reply_body as string,
    }, SB_URL);
    if (!payload) return json({ status: "skip", why: "payload" });

    const ac = new AbortController();
    const timer = setTimeout(() => ac.abort(), TIMEOUT_MS);
    try {
      const r = await fetch(HOOK, { method: "POST", signal: ac.signal, headers: { "content-type": "application/json" }, body: JSON.stringify(payload) });
      if (!r.ok) console.error("discord_http", r.status);          // 429/5xx: pesan itu dilewati (tanpa retry); URL tidak pernah dicatat
      return json({ status: r.ok ? "sent" : "failed" });
    } finally { clearTimeout(timer); }
  } catch (e) {
    console.error("mirror_fail", (e as Error)?.name ?? "error");
    return json({ status: "failed" });
  }
});
