// Edge Function: penerima webhook Trakteer → top up koin (kelipatan Rp1.000, Rp1.000 = 200 koin; kurs ada di SQL nn_topup_credit). Akun dikenali dari ID TOP UP tetap per akun (TU-XXXXXXXX) di pesan hadiah.
// Deploy:  supabase functions deploy trakteer-webhook --no-verify-jwt
// Rahasia: supabase secrets set TRAKTEER_WEBHOOK_TOKEN=<token acak buatanmu>
// Trakteer: Dashboard → Integrasi → Webhook → URL = https://<project>.supabase.co/functions/v1/trakteer-webhook
//           (token yang sama dimasukkan di kolom token bila tersedia), lalu "Send Webhook Test" & aktifkan.
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });
const TOKEN = Deno.env.get("TRAKTEER_WEBHOOK_TOKEN") ?? "";

const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json" } });

function same(a: string, b: string) {
  if (a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

/** "Rp 5.000" / "5000" / 5000 → 5000 */
function rupiah(v: unknown): number {
  if (typeof v === "number") return v;
  const s = String(v ?? "").replace(/[^\d,.-]/g, "").replace(/\.(?=\d{3}(\D|$))/g, "").replace(",", ".");
  const n = parseFloat(s);
  return Number.isFinite(n) ? n : 0;
}

/** ID top up dari pesan: TU- + 8 hex. Huruf kecil, spasi, atau tanda hubung lain tetap dikenali. */
const KP = /(?<![0-9A-Za-z])TU\s?[-\u2010-\u2015\u2212_]?\s?([0-9A-F]{8})(?![0-9])/i;
function keypass(msg: unknown): string {
  const m = String(msg ?? "").match(KP);
  return m ? "TU-" + m[1].toUpperCase() : "";
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ ok: false, error: "POST saja" }, 405);
  const got = req.headers.get("x-webhook-token") ?? req.headers.get("x-trakteer-token") ?? "";
  if (!TOKEN || !same(got, TOKEN)) return json({ ok: false, error: "token salah" }, 401);

  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return json({ ok: false, error: "JSON tidak valid" }, 400); }
  if (String(b.type ?? "tip") !== "tip") return json({ ok: true, skipped: "bukan tip" });

  const tx = String(b.transaction_id ?? b.order_id ?? "").trim();
  // tanpa id transaksi tidak bisa dicegah dobel → tolak (bukan 200), supaya kelihatan di log Trakteer & Supabase
  if (!tx) return json({ ok: false, error: "transaction_id kosong" }, 400);
  // Trakteer menjual per satuan (Cendol = Rp5.000/unit) tetapi pendukung boleh mengetik nominal bebas (jumlah jadi pecahan, mis. 0.2 = Rp1.000).
  // Belum pasti apakah `price` itu total atau harga satuan; bila persis sama dengan harga satuan, total = satuan × jumlah, selain itu `price` dianggap total.
  // Satuan bisa diubah lewat secret TRAKTEER_UNIT_PRICE.
  const UNIT = Number(Deno.env.get("TRAKTEER_UNIT_PRICE") ?? "5000") || 5000;
  const qty = rupiah(b.quantity) || 1;
  const raw = rupiah(b.price);
  const price = Math.round(raw === UNIT ? UNIT * qty : raw);
  const code = keypass(b.supporter_message);
  // kode utuh tidak disimpan di log: pesan disamarkan dulu
  const safeMsg = code ? String(b.supporter_message).replace(KP, "TU-••••" + code.slice(-4)) : b.supporter_message;
  const { data, error } = await sb.rpc("nn_topup_credit", {
    p_tx: tx, p_code: code, p_price: price,
    p_raw: { ...b, supporter_message: safeMsg, supporter_avatar: undefined, media: undefined },
  });
  if (error) return json({ ok: false, error: error.message }, 500);   // 500 → Trakteer mencoba lagi
  return json(data);
});
