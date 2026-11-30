-- NinoNime: chat publik (ikon di samping lonceng) + komentar terbaru di Beranda + balasan komentar.
-- Jalankan di SQL Editor Supabase SETELAH supabase/nn-social.sql. Aman dijalankan ulang.
-- Aplikasi hanya memanggil fungsi (RPC); tabel tertutup untuk akses langsung.

-- =====================================================================
-- 1. Komentar: simpan judul & sampul anime (untuk daftar "Komentar" di Beranda) + balasan
-- =====================================================================
alter table public.nn_comments add column if not exists anime_title text;
alter table public.nn_comments add column if not exists anime_cover text;
alter table public.nn_comments add column if not exists reply_to bigint references public.nn_comments (id) on delete set null;
create index if not exists nn_comments_recent_idx on public.nn_comments (id desc) where not hidden;

-- daftar komentar satu ruang (sama seperti sebelumnya, ditambah info balasan)
create or replace function public.nn_comment_list(p_anime bigint, p_episode int default 0, p_before bigint default null, p_limit int default 30)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.episode, coalesce(p.username, 'pengguna') as name,
           (c.user_id = auth.uid()) as mine,
           c.reply_to, coalesce(rp.username, 'pengguna') as reply_name, r.body as reply_body
    from public.nn_comments c
    left join public.nn_profiles p on p.user_id = c.user_id
    left join public.nn_comments r on r.id = c.reply_to and not r.hidden
    left join public.nn_profiles rp on rp.user_id = r.user_id
    where c.anime_id = p_anime and c.episode = p_episode and not c.hidden and (p_before is null or c.id < p_before)
    order by c.id desc limit least(greatest(p_limit, 1), 50)) x;
$$;

-- komentar terbaru dari semua anime & episode (bagian "Komentar" di paling bawah Beranda)
create or replace function public.nn_comment_recent(p_limit int default 10)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.anime_id, c.episode, coalesce(c.anime_title, '') as title, coalesce(c.anime_cover, '') as cover,
           coalesce(p.username, 'pengguna') as name,
           (select count(*) from public.nn_comments k where k.anime_id = c.anime_id and k.episode = c.episode and not k.hidden) as total
    from public.nn_comments c left join public.nn_profiles p on p.user_id = c.user_id
    where not c.hidden and c.created_at > now() - interval '60 days'
    order by c.id desc limit least(greatest(p_limit, 1), 30)) x;
$$;

-- kirim komentar (versi baru: judul, sampul, balasan). Versi lama 3 argumen dihapus.
drop function if exists public.nn_comment_add(bigint, int, text);
create or replace function public.nn_comment_add(
  p_anime bigint, p_episode int, p_body text, p_title text default null, p_cover text default null, p_reply bigint default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_id bigint; v_last timestamptz; v_hour int; v_owner uuid; v_name text;
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then
    return json_build_object('error', 'Butuh keypass untuk berkomentar');
  end if;
  perform pg_advisory_xact_lock(hashtextextended('nncmt:' || auth.uid()::text, 0));
  select max(created_at), count(*) filter (where created_at > now() - interval '1 hour') into v_last, v_hour
  from public.nn_comments where user_id = auth.uid();
  if v_last > now() - interval '5 seconds' then return json_build_object('error', 'Tunggu sebentar sebelum berkomentar lagi'); end if;
  if v_hour >= 20 then return json_build_object('error', 'Terlalu banyak komentar, coba lagi nanti'); end if;
  if btrim(coalesce(p_body, '')) = '' then return json_build_object('error', 'Komentar kosong'); end if;
  -- balasan harus ke komentar di ruang yang sama
  if p_reply is not null then
    select user_id into v_owner from public.nn_comments
    where id = p_reply and anime_id = p_anime and episode = coalesce(p_episode, 0) and not hidden;
    if not found then p_reply := null; end if;
  end if;
  insert into public.nn_comments (user_id, anime_id, episode, body, anime_title, anime_cover, reply_to)
  values (auth.uid(), p_anime, coalesce(p_episode, 0), left(btrim(p_body), 300), left(p_title, 300), left(p_cover, 1000), p_reply)
  returning id into v_id;
  -- judul & sampul terbaru dipakai semua komentar ruang itu (komentar lama ikut tampil rapi di Beranda)
  if p_title is not null then
    update public.nn_comments set anime_title = left(p_title, 300), anime_cover = coalesce(left(p_cover, 1000), anime_cover)
    where anime_id = p_anime and anime_title is distinct from left(p_title, 300);
  end if;
  -- beri tahu pemilik komentar yang dibalas
  if p_reply is not null and v_owner is not null and v_owner <> auth.uid() then
    select coalesce(username, 'Seseorang') into v_name from public.nn_profiles where user_id = auth.uid();
    insert into public.nn_notifications (user_id, title, body, anime_id, cover)
    values (v_owner, left(coalesce(v_name, 'Seseorang') || ' membalas komentarmu', 200),
            left(coalesce(p_title, 'Anime') || case when coalesce(p_episode, 0) > 0 then ' · Eps ' || p_episode else '' end || ': ' || btrim(p_body), 500),
            p_anime, left(p_cover, 1000));
  end if;
  return json_build_object('id', v_id);
end;
$$;

-- =====================================================================
-- 2. Chat publik: satu ruang untuk semua pengguna NinoNime, pesan disimpan 30 hari
-- =====================================================================
create table if not exists public.nn_chat (
  id bigint generated always as identity primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  body text not null,
  reply_to bigint references public.nn_chat (id) on delete set null,
  hidden boolean not null default false,
  created_at timestamptz not null default now(),
  constraint nn_chat_len check (char_length(btrim(body)) between 1 and 300)
);
create index if not exists nn_chat_recent_idx on public.nn_chat (id desc);
create index if not exists nn_chat_user_idx on public.nn_chat (user_id, created_at desc);
alter table public.nn_chat enable row level security;
revoke all on table public.nn_chat from anon, authenticated;

-- pesan chat: p_after = id terbesar yang sudah dimuat (ambil yang baru), p_before = id terkecil (pesan lama).
-- Tanpa keduanya: 50 pesan terakhir. Hasil urut lama → baru.
create or replace function public.nn_chat_list(p_after bigint default null, p_before bigint default null, p_limit int default 50)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select m.id, m.body, m.created_at, coalesce(p.username, 'pengguna') as name, (m.user_id = auth.uid()) as mine,
           m.reply_to, coalesce(rp.username, 'pengguna') as reply_name, r.body as reply_body
    from public.nn_chat m
    left join public.nn_profiles p on p.user_id = m.user_id
    left join public.nn_chat r on r.id = m.reply_to and not r.hidden
    left join public.nn_profiles rp on rp.user_id = r.user_id
    where not m.hidden and m.created_at > now() - interval '30 days'
      and (p_after is null or m.id > p_after) and (p_before is null or m.id < p_before)
    order by m.id desc limit least(greatest(p_limit, 1), 100)) x;
$$;

create or replace function public.nn_chat_add(p_body text, p_reply bigint default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_id bigint; v_last timestamptz; v_min int; v_owner uuid; v_name text;
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then
    return json_build_object('error', 'Butuh keypass untuk mengobrol');
  end if;
  perform pg_advisory_xact_lock(hashtextextended('nnchat:' || auth.uid()::text, 0));
  select max(created_at), count(*) filter (where created_at > now() - interval '1 minute') into v_last, v_min
  from public.nn_chat where user_id = auth.uid();
  if v_last > now() - interval '3 seconds' then return json_build_object('error', 'Pelan-pelan ya, tunggu beberapa detik'); end if;
  if v_min >= 12 then return json_build_object('error', 'Terlalu banyak pesan, tunggu sebentar'); end if;
  if btrim(coalesce(p_body, '')) = '' then return json_build_object('error', 'Pesan kosong'); end if;
  if p_reply is not null then
    select user_id into v_owner from public.nn_chat where id = p_reply and not hidden;
    if not found then p_reply := null; end if;
  end if;
  insert into public.nn_chat (user_id, body, reply_to) values (auth.uid(), left(btrim(p_body), 300), p_reply) returning id into v_id;
  if p_reply is not null and v_owner is not null and v_owner <> auth.uid() then
    select coalesce(username, 'Seseorang') into v_name from public.nn_profiles where user_id = auth.uid();
    insert into public.nn_notifications (user_id, title, body)
    values (v_owner, left(coalesce(v_name, 'Seseorang') || ' membalas pesanmu di chat publik', 200), left(btrim(p_body), 500));
  end if;
  -- bersihkan pesan lebih dari 30 hari sesekali
  if v_id % 50 = 0 then delete from public.nn_chat where created_at < now() - interval '30 days'; end if;
  return json_build_object('id', v_id);
end;
$$;

create or replace function public.nn_chat_delete(p_id bigint)
returns void language sql security definer set search_path = public as $$
  delete from public.nn_chat where id = p_id and (user_id = auth.uid() or public.nn_is_admin());
$$;

-- =====================================================================
-- 3. Hak panggil: pengguna yang masuk saja
-- =====================================================================
do $$
declare f text;
begin
  foreach f in array array[
    'nn_comment_list(bigint,int,bigint,int)', 'nn_comment_recent(int)', 'nn_comment_add(bigint,int,text,text,text,bigint)',
    'nn_chat_list(bigint,bigint,int)', 'nn_chat_add(text,bigint)', 'nn_chat_delete(bigint)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
