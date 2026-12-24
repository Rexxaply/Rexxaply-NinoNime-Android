-- NinoNime · Notifikasi episode "siapa cepat" lintas sumber (Rexxa Bot).
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang) SETELAH nn-episode-dedupe.sql.
--
-- Lonceng tersimpan per sumber (mis. Samehadaku), tetapi episodenya bisa lebih dulu rilis di sumber lain (mis. Kuronime). Fungsi ini:
--   1. memberi tahu PENGIKUT judul p_anime, dengan notifikasi yang membuka p_open: judul yang sama di sumber yang merilis. Ketukan
--      jadi selalu mendarat di halaman yang sudah memuat episode itu, bukan di sumber asal yang masih tertinggal;
--   2. menyebut sumbernya di teks ("Episode 12 sudah tayang di Kuronime");
--   3. menjamin satu orang hanya diberi tahu sekali per rilis (nn_ep_sent), dari sumber mana pun dan walau notifikasinya sudah dihapus.
-- Catatan "sudah diberi tahu" dan notifikasinya dibuat dalam SATU transaksi: gagal di tengah = keduanya batal, jadi bot aman mengulang.
--
-- p_release_key (judul ternormalisasi + musim + BD + tanda "!!" + nomor episode) dibentuk bot; server hanya membandingkannya apa adanya.
-- Fungsi lama (nn_ep_release_claim, nn_bot_ep_notify, nn_notify_episode) tidak diubah dan tetap dipakai bot versi lama.

create table if not exists public.nn_ep_sent (
  user_id uuid not null references auth.users (id) on delete cascade,
  release_key text not null,
  anime_id bigint,
  created_at timestamptz not null default now(),
  primary key (user_id, release_key)
);
alter table public.nn_ep_sent enable row level security;
-- Sengaja TANPA policy: hanya fungsi security definer di bawah yang menyentuhnya.
revoke all on table public.nn_ep_sent from public, anon, authenticated;

create or replace function public.nn_bot_ep_release(
  p_key text, p_anime bigint, p_release_key text, p_episode int, p_title text, p_cover text, p_open bigint, p_source text
)
returns json language plpgsql security definer set search_path = public as $$
declare
  v_key text := left(trim(coalesce(p_release_key, '')), 300);
  v_open bigint := coalesce(nullif(p_open, 0), p_anime);
  v_src text := left(trim(coalesce(p_source, '')), 40);
  n int := 0;
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  if v_key = '' or p_anime is null or p_episode is null then return json_build_object('ok', false, 'error', 'Data rilis tidak lengkap.'); end if;

  with baru as (
    insert into public.nn_ep_sent (user_id, release_key, anime_id)
    select distinct s.user_id, v_key, v_open from public.nn_saved s where s.anime_id = p_anime and s.notify
    on conflict (user_id, release_key) do nothing
    returning user_id
  )
  insert into public.nn_notifications (user_id, title, body, anime_id, episode, cover)
  select b.user_id, left(p_title, 200),
         'Episode ' || p_episode || ' sudah tayang' || case when v_src <> '' then ' di ' || v_src else '' end,
         v_open, p_episode, left(p_cover, 1000)
  from baru b
  on conflict do nothing;
  get diagnostics n = row_count;

  -- pembersihan yang sama dengan nn_notify_episode; catatan rilis disimpan setahun
  delete from public.nn_notifications x
  where x.created_at < now() - interval '7 days'
     or x.id in (select y.id from (select id, row_number() over (partition by user_id order by created_at desc, id desc) rn
                                   from public.nn_notifications) y where y.rn > 30);
  delete from public.nn_ep_sent where created_at < now() - interval '1 year';
  return json_build_object('ok', true, 'sent', n);
end;
$$;

revoke all on function public.nn_bot_ep_release(text, bigint, text, int, text, text, bigint, text) from public;
grant execute on function public.nn_bot_ep_release(text, bigint, text, int, text, text, bigint, text) to anon, authenticated;
