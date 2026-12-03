// Edge Function `nn-push`: dipanggil Database Webhook (INSERT pada public.nn_notifications) → kirim push FCM ke semua perangkat pemilik notifikasi.
// Rahasia yang dibutuhkan (Supabase → Edge Functions → Secrets):
//   FCM_SERVICE_ACCOUNT = isi JSON service account Firebase (Project settings → Service accounts → Generate new private key)
//   PUSH_HOOK_SECRET    = teks acak; isi yang sama di header `x-hook-secret` pada Database Webhook
// SUPABASE_URL & SUPABASE_SERVICE_ROLE_KEY sudah tersedia otomatis.
import { createClient } from "npm:@supabase/supabase-js@2";

const sa = JSON.parse(Deno.env.get("FCM_SERVICE_ACCOUNT") ?? "{}");
const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);

const b64 = (b: ArrayBuffer | string) =>
  btoa(typeof b === "string" ? b : String.fromCharCode(...new Uint8Array(b))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

async function accessToken(): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const head = b64(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = b64(JSON.stringify({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  }));
  const pem = String(sa.private_key).replace(/-----[^-]+-----|\s/g, "");
  const key = await crypto.subtle.importKey(
    "pkcs8", Uint8Array.from(atob(pem), (c) => c.charCodeAt(0)), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"],
  );
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${head}.${claim}`));
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${head}.${claim}.${b64(sig)}` }),
  });
  return (await r.json()).access_token;
}

Deno.serve(async (req) => {
  if (req.headers.get("x-hook-secret") !== Deno.env.get("PUSH_HOOK_SECRET")) return new Response("forbidden", { status: 403 });
  const rec = (await req.json())?.record;
  if (!rec?.user_id) return new Response("skip");

  const { data: toks } = await sb.from("nn_push_tokens").select("token").eq("user_id", rec.user_id);
  if (!toks?.length) return new Response("no tokens");

  const at = await accessToken();
  const dead: string[] = [];
  await Promise.all(toks.map(async ({ token }) => {
    const r = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST", headers: { authorization: `Bearer ${at}`, "content-type": "application/json" },
      body: JSON.stringify({
        message: {
          token, android: { priority: "HIGH" },
          data: {
            title: String(rec.title ?? "NinoNime"), body: String(rec.body ?? ""), kind: String(rec.kind ?? ""),
            anime_id: String(rec.anime_id ?? ""), episode: String(rec.episode ?? ""),
          },
        },
      }),
    });
    if (r.status === 404 || r.status === 400) dead.push(token);   // token sudah tidak berlaku
  }));
  if (dead.length) await sb.from("nn_push_tokens").delete().in("token", dead);
  return new Response("ok");
});
