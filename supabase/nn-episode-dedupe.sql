-- NinoNime · Dedupe rilis episode lintas sumber & judul (Rexxa Bot).
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang) SETELAH nn-bot-notif.sql dan nn-audit-2026-12.sql.
--
-- Masalah: aplikasi kini menggabungkan episode dari Samehadaku, Kuronime, NinoNime 3 (AnimeIndo) & NinoNime 4 (MyNimeku),
-- dan anime berlonceng bisa tersimpan dari judul/sumber berbeda. Bot dapat melihat episode yang sama dari beberapa
-- sumber/judul; tanpa kunci global, pengguna menerima notifikasi ganda untuk episode yang sama.
--
-- Solusi: kunci rilis = (judul anime ternormalisasi + penanda Movie, nomor episode ternormalisasi), BUKAN URL sumber.
-- Bot memanggil nn_ep_release_claim sebelum nn_bot_ep_notify. Klaim dicatat per (rilis, judul tersimpan), dan penyaringnya per ORANG:
-- nn_notify_episode melewati pengguna yang sudah diberi tahu rilis yang sama lewat judul/sumber lain. Klaim tidak boleh global per rilis,
-- karena notifikasi hanya sampai ke penyimpan anime_id itu: penyimpan judul yang sama dari sumber lain jadi tidak pernah diberi tahu.
-- Tabel tidak berisi data rahasia tetapi dikunci rapat: RLS aktif tanpa policy + hak akses dicabut; hanya fungsi security definer yang menyentuhnya.

create table if not exists public.nn_ep_releases (
  release_key text not null,
  anime_id bigint not null,
  episode int,
  source_id text,
  source_key text,
  title text,
  created_at timestamptz not null default now(),
  primary key (release_key, anime_id)
);
create index if not exists nn_ep_releases_anime on public.nn_ep_releases (anime_id, episode);

alter table public.nn_ep_releases enable row level security;
-- Sengaja TANPA policy: anon/authenticated tidak bisa membaca/menulis langsung, hanya lewat RPC di bawah.
revoke all on table public.nn_ep_releases from public, anon, authenticated;

-- Klaim satu rilis episode untuk bot.
-- Mengembalikan { ok, claimed }: claimed = true untuk klaim pertama judul tersimpan itu pada rilis ini, false bila sudah pernah.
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
  if coalesce(trim(p_release_key), '') = '' or p_anime is null then
    return json_build_object('ok', false, 'error', 'release_key kosong.');
  end if;
  insert into public.nn_ep_releases (release_key, anime_id, episode, source_id, source_key, title)
  values (left(trim(p_release_key), 300), p_anime, p_episode, left(coalesce(p_source_id, ''), 40),
          left(coalesce(p_source_key, ''), 300), left(coalesce(p_title, ''), 300))
  on conflict (release_key, anime_id) do nothing;
  get diagnostics n = row_count;
  return json_build_object('ok', true, 'claimed', n > 0);
end;
$$;

revoke all on function public.nn_ep_release_claim(text, text, bigint, int, text, text, text) from public;
grant execute on function public.nn_ep_release_claim(text, text, bigint, int, text, text, text) to anon, authenticated;

-- Isi fungsi sama dengan yang terpasang (nn-social.sql), ditambah syarat `not exists`: satu orang, satu notifikasi per rilis.
create or replace function public.nn_notify_episode(p_anime bigint, p_episode int, p_title text, p_cover text default null)
returns int language plpgsql security definer set search_path = public as $$
declare n int;
begin
  insert into public.nn_notifications (user_id, title, body, anime_id, episode, cover)
  select s.user_id, left(p_title, 200), 'Episode ' || p_episode || ' sudah tayang', p_anime, p_episode, left(p_cover, 1000)
  from public.nn_saved s where s.anime_id = p_anime and s.notify
    and not exists (
      select 1 from public.nn_ep_releases a
      join public.nn_ep_releases b on b.release_key = a.release_key and b.anime_id <> a.anime_id
      join public.nn_notifications x on x.user_id = s.user_id and x.anime_id = b.anime_id and x.episode = b.episode
      where a.anime_id = p_anime and a.episode = p_episode)
  on conflict do nothing;
  get diagnostics n = row_count;
  delete from public.nn_notifications x
  where x.created_at < now() - interval '7 days'
     or x.id in (select y.id from (select id, row_number() over (partition by user_id order by created_at desc, id desc) rn
                                   from public.nn_notifications) y where y.rn > 30);
  return n;
end;
$$;
