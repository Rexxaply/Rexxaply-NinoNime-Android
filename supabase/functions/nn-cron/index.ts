// Edge Function `nn-cron`: dipanggil Supabase Cron tiap 15 menit (*/15 * * * *), header `x-hook-secret` = PUSH_HOOK_SECRET.
// Memeriksa anime yang loncengnya menyala (nn_saved.notify), menghitung episode terbaru dari jadwal siaran Jikan
// (rumus sama dengan aplikasi: minggu sejak tayang perdana + 1, dibatasi total episode), lalu memanggil nn_notify_episode().
import { createClient } from "npm:@supabase/supabase-js@2";

const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
const WEEK = 7 * 24 * 3600 * 1000;
const DAYS = ["sundays", "mondays", "tuesdays", "wednesdays", "thursdays", "fridays", "saturdays"];
const MAX_PER_RUN = 60;          // batas anime diperiksa per jalan (Jikan: ±3 req/detik, 60/menit)
const DETAIL_TTL = 12 * 3600e3;  // jadwal dari Jikan di-cache 12 jam
const FRESH = 48 * 3600e3;       // hanya episode yang tayang dalam 48 jam terakhir yang dinotifikasikan

// waktu tayang episode 1: hari siaran pertama pada/sesudah tanggal mulai tayang, jam siaran JST (UTC+9)
function firstAir(from: string, day: string, time: string): number | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(from ?? ""); const di = DAYS.indexOf((day ?? "").toLowerCase());
  const t = /^(\d{1,2}):(\d{2})/.exec(time ?? "");
  if (!m || di < 0 || !t) return null;
  const d = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3]));
  while (d.getUTCDay() !== di) d.setUTCDate(d.getUTCDate() + 1);
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate(), +t[1] - 9, +t[2]);
}
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

Deno.serve(async (req) => {
  if (req.headers.get("x-hook-secret") !== Deno.env.get("PUSH_HOOK_SECRET")) return new Response("forbidden", { status: 403 });

  // anime berlonceng (hanya yang bersumber Jikan/MAL = kategori ANIME)
  const { data: saved } = await sb.from("nn_saved").select("anime_id,title,cover,category").eq("notify", true).limit(5000);
  const byId = new Map<number, { title: string; cover: string | null }>();
  for (const s of saved ?? []) {
    if (s.category && s.category !== "ANIME") continue;
    if (!byId.has(s.anime_id)) byId.set(s.anime_id, { title: s.title, cover: s.cover });
  }
  const ids = [...byId.keys()];
  if (!ids.length) return new Response("tidak ada lonceng");

  const { data: st } = await sb.from("nn_ep_notified").select("*").in("anime_id", ids);
  const state = new Map<number, any>((st ?? []).map((r: any) => [Number(r.anime_id), r]));
  // yang paling lama diperiksa dulu
  ids.sort((a, b) => Date.parse(state.get(a)?.checked_at ?? "1970-01-01") - Date.parse(state.get(b)?.checked_at ?? "1970-01-01"));

  const now = Date.now();
  let sent = 0, checked = 0;
  for (const id of ids.slice(0, MAX_PER_RUN)) {
    checked++;
    let r = state.get(id) ?? { anime_id: id, episode: 0 };
    const first = !state.has(id);
    try {
      if (!r.detail_at || now - Date.parse(r.detail_at) > DETAIL_TTL) {
        const res = await fetch(`https://api.jikan.moe/v4/anime/${id}`);
        await sleep(400);
        if (res.ok) {
          const d = (await res.json()).data;
          r = { ...r, first_from: d?.aired?.from ?? null, bday: d?.broadcast?.day ?? null, btime: d?.broadcast?.time ?? null, total: d?.episodes ?? null, detail_at: new Date().toISOString() };
        }
      }
      const f = firstAir(r.first_from, r.bday, r.btime);
      let ep = r.episode ?? 0;
      if (f != null && now >= f) {
        let n = Math.floor((now - f) / WEEK) + 1;
        if (r.total && n > r.total) n = r.total;
        const airedAt = f + (n - 1) * WEEK;
        // pertama kali dilihat → hanya catat sebagai patokan (tanpa notifikasi); sesudah itu, notifikasi bila episode baru & masih segar
        if (n > ep) {
          if (!first && now - airedAt <= FRESH) {
            const meta = byId.get(id)!;
            await sb.rpc("nn_notify_episode", { p_anime: id, p_episode: n, p_title: meta.title, p_cover: meta.cover });
            sent++;
          }
          ep = n;
        }
      }
      await sb.from("nn_ep_notified").upsert({ ...r, anime_id: id, episode: ep, checked_at: new Date().toISOString() });
    } catch (_) { /* satu anime gagal tidak menghentikan yang lain */ }
  }
  return new Response(`diperiksa ${checked}, notifikasi ${sent}`);
});
