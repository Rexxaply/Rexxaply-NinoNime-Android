-- NinoNime: Simpan (♡) + lonceng per anime, kotak notifikasi, komentar anime & episode.
-- Jalankan SEKALI di SQL Editor Supabase (panel.ninokuu.site), setelah schema.sql versi web NinoNime (butuh nn_keypass, nn_profiles, nn_admins).
-- Aman dijalankan ulang. Aplikasi hanya memanggil fungsi (RPC) di bawah; tabel tertutup untuk akses langsung.

-- =====================================================================
-- 1. Simpan (♡) + lonceng per anime
-- =====================================================================
create table if not exists public.nn_saved (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  anime_id bigint not null,
  title text not null,
  cover text,
  notify boolean not null default false,
  added_at timestamptz not null default now(),
  primary key (user_id, anime_id),
  constraint nn_saved_len check (char_length(title) <= 300 and char_length(coalesce(cover, '')) <= 1000)
);
create index if not exists nn_saved_notify_idx on public.nn_saved (anime_id) where notify;
alter table public.nn_saved enable row level security;
revoke all on table public.nn_saved from anon, authenticated;

-- status satu anime: { saved, notify }
create or replace function public.nn_saved_state(p_anime bigint)
returns json language sql stable security definer set search_path = public as $$
  select json_build_object('saved', s.anime_id is not null, 'notify', coalesce(s.notify, false))
  from (select 1) d left join public.nn_saved s on s.user_id = auth.uid() and s.anime_id = p_anime;
$$;

-- simpan / ubah lonceng (satu fungsi; p_notify null = biarkan nilai lama)
create or replace function public.nn_save_anime(p_anime bigint, p_title text, p_cover text default null, p_notify boolean default null)
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
  insert into public.nn_saved (user_id, anime_id, title, cover, notify)
  values (auth.uid(), p_anime, left(coalesce(p_title, ''), 300), left(p_cover, 1000), coalesce(p_notify, false))
  on conflict (user_id, anime_id) do update
    set title = excluded.title, cover = coalesce(excluded.cover, public.nn_saved.cover),
        notify = coalesce(p_notify, public.nn_saved.notify);
  return public.nn_saved_state(p_anime);
end;
$$;

create or replace function public.nn_unsave_anime(p_anime bigint)
returns json language plpgsql security definer set search_path = public as $$
begin
  delete from public.nn_saved where user_id = auth.uid() and anime_id = p_anime;
  return json_build_object('saved', false, 'notify', false);
end;
$$;

-- daftar simpanan milik sendiri (untuk tab Favorit nanti)
create or replace function public.nn_saved_list()
returns table (anime_id bigint, title text, cover text, notify boolean, added_at timestamptz)
language sql stable security definer set search_path = public as $$
  select s.anime_id, s.title, s.cover, s.notify, s.added_at from public.nn_saved s
  where s.user_id = auth.uid() order by s.added_at desc limit 500;
$$;

-- =====================================================================
-- 2. Kotak notifikasi (lonceng di dekat logo): maks. 30 per pengguna, umur maks. 7 hari
-- =====================================================================
create table if not exists public.nn_notifications (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  title text not null,
  body text not null default '',
  anime_id bigint,
  episode int,
  cover text,
  read boolean not null default false,
  created_at timestamptz not null default now(),
  constraint nn_notif_len check (char_length(title) <= 200 and char_length(body) <= 500)
);
create index if not exists nn_notif_user_idx on public.nn_notifications (user_id, created_at desc);
create unique index if not exists nn_notif_once_idx on public.nn_notifications (user_id, anime_id, episode) where episode is not null;
alter table public.nn_notifications enable row level security;
revoke all on table public.nn_notifications from anon, authenticated;

-- isi kotak: { unread, items:[{id,title,body,anime_id,episode,cover,read,created_at}] }
create or replace function public.nn_notifs()
returns json language sql stable security definer set search_path = public as $$
  select json_build_object(
    'unread', (select count(*) from public.nn_notifications n where n.user_id = auth.uid() and not n.read and n.created_at > now() - interval '7 days'),
    'items', coalesce((select json_agg(x order by x.created_at desc) from (
      select n.id, n.title, n.body, n.anime_id, n.episode, n.cover, n.read, n.created_at
      from public.nn_notifications n
      where n.user_id = auth.uid() and n.created_at > now() - interval '7 days'
      order by n.created_at desc limit 30) x), '[]'::json));
$$;

create or replace function public.nn_notifs_read()
returns void language sql security definer set search_path = public as $$
  update public.nn_notifications set read = true where user_id = auth.uid() and not read;
$$;

create or replace function public.nn_notif_delete(p_id bigint default null)
returns void language sql security definer set search_path = public as $$
  delete from public.nn_notifications where user_id = auth.uid() and (p_id is null or id = p_id);
$$;

-- DIPANGGIL SERVER (Edge Function / cron, service_role), bukan aplikasi: buat notifikasi episode baru
-- untuk semua pengguna yang menyalakan lonceng anime itu. Sekali per (pengguna, anime, episode).
create or replace function public.nn_notify_episode(p_anime bigint, p_episode int, p_title text, p_cover text default null)
returns int language plpgsql security definer set search_path = public as $$
declare n int;
begin
  insert into public.nn_notifications (user_id, title, body, anime_id, episode, cover)
  select s.user_id, left(p_title, 200), 'Episode ' || p_episode || ' sudah tayang', p_anime, p_episode, left(p_cover, 1000)
  from public.nn_saved s where s.anime_id = p_anime and s.notify
  on conflict do nothing;
  get diagnostics n = row_count;
  delete from public.nn_notifications x
  where x.created_at < now() - interval '7 days'
     or x.id in (select y.id from (select id, row_number() over (partition by user_id order by created_at desc, id desc) rn
                                   from public.nn_notifications) y where y.rn > 30);
  return n;
end;
$$;

-- =====================================================================
-- 3. Komentar: per anime (episode = 0) dan per episode (episode >= 1)
-- =====================================================================
create table if not exists public.nn_comments (
  id bigint generated always as identity primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  anime_id bigint not null,
  episode int not null default 0,
  body text not null,
  hidden boolean not null default false,
  created_at timestamptz not null default now(),
  constraint nn_comments_len check (char_length(btrim(body)) between 1 and 300),
  constraint nn_comments_ep check (episode between 0 and 5000)
);
create index if not exists nn_comments_room_idx on public.nn_comments (anime_id, episode, id desc);
create index if not exists nn_comments_user_idx on public.nn_comments (user_id, created_at desc);
alter table public.nn_comments enable row level security;
revoke all on table public.nn_comments from anon, authenticated;

-- daftar komentar satu "ruang" (terbaru dulu); p_before = id terkecil yang sudah dimuat (halaman berikutnya)
create or replace function public.nn_comment_list(p_anime bigint, p_episode int default 0, p_before bigint default null, p_limit int default 30)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.episode, coalesce(p.username, 'pengguna') as name,
           (c.user_id = auth.uid()) as mine
    from public.nn_comments c left join public.nn_profiles p on p.user_id = c.user_id
    where c.anime_id = p_anime and c.episode = p_episode and not c.hidden and (p_before is null or c.id < p_before)
    order by c.id desc limit least(greatest(p_limit, 1), 50)) x;
$$;

-- jumlah komentar per ruang untuk satu anime: { "0": n, "1": n, ... } (dipakai lencana di daftar episode)
create or replace function public.nn_comment_counts(p_anime bigint)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_object_agg(t.episode::text, t.n), '{}'::json)
  from (select episode, count(*) n from public.nn_comments where anime_id = p_anime and not hidden group by episode) t;
$$;

-- kirim komentar: harus punya akses keypass, jeda 5 detik antar komentar, maks. 20 per jam
create or replace function public.nn_comment_add(p_anime bigint, p_episode int, p_body text)
returns json language plpgsql security definer set search_path = public as $$
declare v_id bigint; v_last timestamptz; v_hour int;
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then
    return json_build_object('error', 'Butuh keypass untuk berkomentar');
  end if;
  select max(created_at), count(*) filter (where created_at > now() - interval '1 hour') into v_last, v_hour
  from public.nn_comments where user_id = auth.uid();
  if v_last > now() - interval '5 seconds' then return json_build_object('error', 'Tunggu sebentar sebelum berkomentar lagi'); end if;
  if v_hour >= 20 then return json_build_object('error', 'Terlalu banyak komentar, coba lagi nanti'); end if;
  if btrim(coalesce(p_body, '')) = '' then return json_build_object('error', 'Komentar kosong'); end if;
  insert into public.nn_comments (user_id, anime_id, episode, body)
  values (auth.uid(), p_anime, coalesce(p_episode, 0), left(btrim(p_body), 300)) returning id into v_id;
  return json_build_object('id', v_id);
end;
$$;

-- hapus komentar: milik sendiri, atau admin NinoNime
create or replace function public.nn_comment_delete(p_id bigint)
returns void language sql security definer set search_path = public as $$
  delete from public.nn_comments where id = p_id and (user_id = auth.uid() or public.nn_is_admin());
$$;

-- hak panggil: pengguna masuk saja; nn_notify_episode hanya server
do $$
declare f text;
begin
  foreach f in array array[
    'nn_saved_state(bigint)', 'nn_save_anime(bigint,text,text,boolean)', 'nn_unsave_anime(bigint)', 'nn_saved_list()',
    'nn_notifs()', 'nn_notifs_read()', 'nn_notif_delete(bigint)',
    'nn_comment_list(bigint,int,bigint,int)', 'nn_comment_counts(bigint)', 'nn_comment_add(bigint,int,text)', 'nn_comment_delete(bigint)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
revoke all on function public.nn_notify_episode(bigint, int, text, text) from public, anon, authenticated;
grant execute on function public.nn_notify_episode(bigint, int, text, text) to service_role;
