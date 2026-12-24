-- NinoNime · Dedupe rilis episode lintas sumber & judul (Rexxa Bot).
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang) SETELAH nn-bot-notif.sql dan nn-audit-2026-12.sql.
--
-- Masalah: aplikasi kini menggabungkan episode dari Samehadaku, Kuronime, NinoNime 3 (AnimeIndo) & NinoNime 4 (MyNimeku),
-- dan anime berlonceng bisa tersimpan dari judul/sumber berbeda. Bot dapat melihat episode yang sama dari beberapa
-- sumber/judul; tanpa kunci global, pengguna menerima notifikasi ganda untuk episode yang sama.
--
-- Solusi: kunci rilis = (judul anime ternormalisasi + penanda Movie, nomor episode ternormalisasi), BUKAN URL sumber.
-- Bot memanggil nn_ep_release_claim sebelum nn_bot_ep_notify; klaim pertama menang, klaim berikutnya `claimed = false`.
-- Tabel tidak berisi data rahasia tetapi dikunci rapat: RLS aktif tanpa policy + hak akses dicabut; hanya fungsi security definer yang menyentuhnya.

create table if not exists public.nn_ep_releases (
  release_key text primary key,
  anime_id bigint,
  episode int,
  source_id text,
  source_key text,
  title text,
  created_at timestamptz not null default now()
);

alter table public.nn_ep_releases enable row level security;
-- Sengaja TANPA policy: anon/authenticated tidak bisa membaca/menulis langsung, hanya lewat RPC di bawah.
revoke all on table public.nn_ep_releases from public, anon, authenticated;

-- Klaim satu rilis episode untuk bot.
-- Mengembalikan { ok, claimed }: claimed = true hanya untuk pemanggil pertama (klaim baru), false bila sudah pernah diklaim.
create or replace function public.nn_ep_release_claim(
  p_key text,
  p_release_key text,
  p_anime bigint,
  p_episode int,
  p_source_id text,
  p_source_key text,
  p_title text
)
returns json language plpgsql security definer set search_path = public as $$
declare
  n int := 0;
begin
  if not public.nn_bot_ok(p_key) then
    return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.');
  end if;
  if coalesce(trim(p_release_key), '') = '' then
    return json_build_object('ok', false, 'error', 'release_key kosong.');
  end if;
  insert into public.nn_ep_releases (release_key, anime_id, episode, source_id, source_key, title)
  values (left(trim(p_release_key), 300), p_anime, p_episode, left(coalesce(p_source_id, ''), 40),
          left(coalesce(p_source_key, ''), 300), left(coalesce(p_title, ''), 300))
  on conflict (release_key) do nothing;
  get diagnostics n = row_count;
  return json_build_object('ok', true, 'claimed', n > 0);
end;
$$;

revoke all on function public.nn_ep_release_claim(text, text, bigint, int, text, text, text) from public;
grant execute on function public.nn_ep_release_claim(text, text, bigint, int, text, text, text) to anon, authenticated;
