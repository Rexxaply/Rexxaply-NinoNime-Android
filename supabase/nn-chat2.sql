-- NinoNime: chat publik v2
--   level & peran pengirim, penanda belum dibaca (titik merah + "pesan belum dibaca"), jumlah online,
--   tag @username (notifikasi ke orang itu) dan #judul anime, stiker (gambar di Cloudflare R2), favorit stiker.
-- Jalankan di SQL Editor Supabase SETELAH nn-social.sql dan nn-chat.sql. Aman dijalankan ulang.
-- Aplikasi hanya memanggil fungsi (RPC); semua tabel tertutup untuk akses langsung.
--
-- Gambar stiker TIDAK disimpan di database/Storage Supabase. Gambarnya ada di bucket R2 "ninonime-stickers"
-- (diunggah lewat Worker ninonime-stickers). Di sini hanya katalognya: nama berkas, watermark, pembuat, favorit.

-- =====================================================================
-- 1. Notifikasi: jenis + rujukan (kind = 'chat', ref_id = id pesan → ketuk membuka chat di pesan itu)
-- =====================================================================
alter table public.nn_notifications add column if not exists kind text;
alter table public.nn_notifications add column if not exists ref_id bigint;

create or replace function public.nn_notifs()
returns json language sql stable security definer set search_path = public as $$
  select json_build_object(
    'unread', (select count(*) from public.nn_notifications n where n.user_id = auth.uid() and not n.read and n.created_at > now() - interval '7 days'),
    'items', coalesce((select json_agg(x order by x.created_at desc) from (
      select n.id, n.title, n.body, n.anime_id, n.episode, n.cover, n.kind, n.ref_id, n.read, n.created_at
      from public.nn_notifications n
      where n.user_id = auth.uid() and n.created_at > now() - interval '7 days'
      order by n.created_at desc limit 30) x), '[]'::json));
$$;

-- =====================================================================
-- 2. Stiker: katalog (berkas di R2) + favorit
-- =====================================================================
create table if not exists public.nn_stickers (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  key text not null unique,                        -- u/<id-pengguna>/<uuid>.webp (nama berkas di R2)
  wm text not null default '',                     -- watermark: tampil di lembar opsi, BUKAN di gambar
  created_at timestamptz not null default now(),
  constraint nn_stickers_key check (key ~ '^u/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' and split_part(key, '/', 2) = user_id::text),
  constraint nn_stickers_wm check (char_length(wm) <= 40)
);
create index if not exists nn_stickers_user_idx on public.nn_stickers (user_id, id desc);
alter table public.nn_stickers enable row level security;
revoke all on table public.nn_stickers from anon, authenticated;

create table if not exists public.nn_sticker_fav (
  user_id uuid not null references auth.users (id) on delete cascade,
  key text not null references public.nn_stickers (key) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, key)
);
create index if not exists nn_sticker_fav_user_idx on public.nn_sticker_fav (user_id, created_at desc);
alter table public.nn_sticker_fav enable row level security;
revoke all on table public.nn_sticker_fav from anon, authenticated;

-- username NinoNime seseorang (null bila belum punya)
create or replace function public.nn_uusername(p uuid)
returns text language sql stable security definer set search_path = public as $$
  select np.username from public.nn_profiles np where np.user_id = p;
$$;
revoke all on function public.nn_uusername(uuid) from public, anon, authenticated;

-- satu baris stiker untuk aplikasi: {id, key, wm, uid, owner, mine, fav}
create or replace function public.nn_sticker_json(s public.nn_stickers)
returns json language sql stable security definer set search_path = public as $$
  select json_build_object('id', s.id, 'key', s.key, 'wm', s.wm, 'uid', s.user_id, 'owner', public.nn_uname(s.user_id),
    'mine', s.user_id = auth.uid(),
    'fav', exists (select 1 from public.nn_sticker_fav f where f.user_id = auth.uid() and f.key = s.key));
$$;
revoke all on function public.nn_sticker_json(public.nn_stickers) from public, anon, authenticated;

-- daftarkan stiker yang SUDAH diunggah ke R2. Watermark kosong → "Ninokuu • username".
create or replace function public.nn_sticker_add(p_key text, p_wm text default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_wm text; v_row public.nn_stickers;
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then
    return json_build_object('error', 'Butuh keypass untuk membuat stiker');
  end if;
  if p_key is null or p_key !~ '^u/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' or split_part(p_key, '/', 2) <> auth.uid()::text then
    return json_build_object('error', 'Stiker tidak sah');
  end if;
  if (select count(*) from public.nn_stickers where user_id = auth.uid()) >= 300 then
    return json_build_object('error', 'Batas 300 stiker tercapai, hapus beberapa dulu');
  end if;
  v_wm := left(btrim(regexp_replace(coalesce(p_wm, ''), '\s+', ' ', 'g')), 40);
  if v_wm = '' then
    v_wm := left('Ninokuu • ' || coalesce(public.nn_uusername(auth.uid()), public.nn_uname(auth.uid())), 40);
  end if;
  insert into public.nn_stickers (user_id, key, wm) values (auth.uid(), p_key, v_wm)
  on conflict (key) do nothing
  returning * into v_row;
  if v_row.id is null then select * into v_row from public.nn_stickers where key = p_key; end if;
  return public.nn_sticker_json(v_row);
end;
$$;

-- tab "Semua": stiker terbaru dari semua pengguna (60 per halaman)
create or replace function public.nn_sticker_recent(p_before bigint default null)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(public.nn_sticker_json(x.st) order by (x.st).id desc), '[]'::json) from (
    select st from public.nn_stickers st where p_before is null or st.id < p_before order by st.id desc limit 60) x;
$$;

-- tab "Buatanku" (p_user kosong) atau "Lihat stiker dari …" (p_user = pembuat)
create or replace function public.nn_sticker_by_user(p_user uuid default null, p_before bigint default null)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(public.nn_sticker_json(x.st) order by (x.st).id desc), '[]'::json) from (
    select st from public.nn_stickers st
    where st.user_id = coalesce(p_user, auth.uid()) and (p_before is null or st.id < p_before)
    order by st.id desc limit 60) x;
$$;

-- tab "Favorit": terakhir difavoritkan dulu (maks 200)
create or replace function public.nn_sticker_favs()
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(public.nn_sticker_json(x.st) order by x.at desc), '[]'::json) from (
    select st, f.created_at as at from public.nn_sticker_fav f join public.nn_stickers st on st.key = f.key
    where f.user_id = auth.uid() order by f.created_at desc limit 200) x;
$$;

create or replace function public.nn_sticker_fav_set(p_key text, p_on boolean)
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if p_on then
    if not exists (select 1 from public.nn_stickers where key = p_key) then
      return json_build_object('error', 'Stiker sudah dihapus pembuatnya');
    end if;
    if (select count(*) from public.nn_sticker_fav where user_id = auth.uid()) >= 200 then
      return json_build_object('error', 'Favorit penuh (maks 200), hapus beberapa dulu');
    end if;
    insert into public.nn_sticker_fav (user_id, key) values (auth.uid(), p_key) on conflict do nothing;
  else
    delete from public.nn_sticker_fav where user_id = auth.uid() and key = p_key;
  end if;
  return json_build_object('fav', p_on);
end;
$$;

-- untuk lembar opsi saat stiker diketuk: {id, key, wm, uid, owner, mine, fav}, atau {} bila sudah dihapus
create or replace function public.nn_sticker_info(p_key text)
returns json language sql stable security definer set search_path = public as $$
  select coalesce((select public.nn_sticker_json(s) from public.nn_stickers s where s.key = p_key), '{}'::json);
$$;

-- hapus stiker milik sendiri dari katalog (berkasnya dihapus aplikasi lewat Worker R2)
create or replace function public.nn_sticker_delete(p_key text)
returns void language sql security definer set search_path = public as $$
  delete from public.nn_stickers where key = p_key and (user_id = auth.uid() or public.nn_is_admin());
$$;

-- =====================================================================
-- 3. Chat: kolom stiker & tag anime, penanda baca, kehadiran (online)
-- =====================================================================
alter table public.nn_chat add column if not exists sticker_key text;
alter table public.nn_chat add column if not exists tags jsonb;   -- [{"id":123,"t":"Judul anime"}], maks 3
alter table public.nn_chat drop constraint if exists nn_chat_len;
alter table public.nn_chat add constraint nn_chat_len check (char_length(body) <= 300 and (btrim(body) <> '' or sticker_key is not null));

-- pesan terakhir yang sudah dibaca tiap pengguna
create table if not exists public.nn_chat_read (
  user_id uuid primary key references auth.users (id) on delete cascade,
  last_id bigint not null default 0,
  updated_at timestamptz not null default now()
);
alter table public.nn_chat_read enable row level security;
revoke all on table public.nn_chat_read from anon, authenticated;

-- terakhir terlihat di chat (online = dalam 2 menit terakhir)
create table if not exists public.nn_presence (
  user_id uuid primary key references auth.users (id) on delete cascade,
  seen_at timestamptz not null default now()
);
create index if not exists nn_presence_seen_idx on public.nn_presence (seen_at desc);
alter table public.nn_presence enable row level security;
revoke all on table public.nn_presence from anon, authenticated;

-- id terakhir yang sudah dibaca. Pengguna yang baru pertama kali: semua pesan lama dianggap sudah dibaca.
create or replace function public.nn_chat_last_read()
returns bigint language plpgsql security definer set search_path = public as $$
declare v bigint;
begin
  select last_id into v from public.nn_chat_read where user_id = auth.uid();
  if not found then
    select coalesce(max(id), 0) into v from public.nn_chat;
    insert into public.nn_chat_read (user_id, last_id) values (auth.uid(), v) on conflict (user_id) do nothing;
  end if;
  return v;
end;
$$;
revoke all on function public.nn_chat_last_read() from public, anon, authenticated;

create or replace function public.nn_chat_unread_after(p_last bigint)
returns int language sql stable security definer set search_path = public as $$
  select count(*)::int from public.nn_chat
  where id > p_last and user_id <> auth.uid() and not hidden and created_at > now() - interval '30 days';
$$;
revoke all on function public.nn_chat_unread_after(bigint) from public, anon, authenticated;

-- titik merah di Beranda: {notif, chat}
create or replace function public.nn_badges()
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then return json_build_object('notif', 0, 'chat', 0); end if;
  return json_build_object(
    'notif', (select count(*) from public.nn_notifications n where n.user_id = auth.uid() and not n.read and n.created_at > now() - interval '7 days'),
    'chat', public.nn_chat_unread_after(public.nn_chat_last_read()));
end;
$$;

-- kehadiran: dipanggil saat chat dibuka lalu tiap ±1 menit. Mengembalikan jumlah online.
create or replace function public.nn_chat_ping()
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is not null then
    insert into public.nn_presence (user_id, seen_at) values (auth.uid(), now())
    on conflict (user_id) do update set seen_at = now();
  end if;
  return json_build_object('online', (select count(*) from public.nn_presence where seen_at > now() - interval '2 minutes'));
end;
$$;

-- saat chat dibuka: {last_read, unread, online}
create or replace function public.nn_chat_open()
returns json language plpgsql security definer set search_path = public as $$
declare v bigint;
begin
  if auth.uid() is null then raise exception 'login'; end if;
  v := public.nn_chat_last_read();
  return json_build_object('last_read', v, 'unread', public.nn_chat_unread_after(v),
                           'online', (public.nn_chat_ping() ->> 'online')::int);
end;
$$;

-- tandai sudah dibaca sampai pesan p_id (tidak pernah mundur)
create or replace function public.nn_chat_mark(p_id bigint)
returns void language sql security definer set search_path = public as $$
  insert into public.nn_chat_read (user_id, last_id, updated_at) values (auth.uid(), greatest(coalesce(p_id, 0), 0), now())
  on conflict (user_id) do update set last_id = greatest(public.nn_chat_read.last_id, excluded.last_id), updated_at = now();
$$;

-- pesan chat (urut lama → baru): p_after = ambil yang lebih baru, p_before = pesan lama.
-- Membawa level (exp) & peran pengirim, username, stiker, tag anime, dan ringkasan pesan yang dibalas.
create or replace function public.nn_chat_list(p_after bigint default null, p_before bigint default null, p_limit int default 50)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select m.id, m.body, m.created_at, public.nn_uname(m.user_id) as name, public.nn_uusername(m.user_id) as username,
           public.nn_uavatar(m.user_id) as avatar, public.nn_uverified(m.user_id) as verified,
           coalesce(pr.exp, 0) as exp, coalesce(pr.role, 'user') as role, (m.user_id = auth.uid()) as mine,
           m.sticker_key, m.tags,
           m.reply_to, case when r.id is not null then public.nn_uname(r.user_id) end as reply_name, r.body as reply_body, r.sticker_key as reply_sticker
    from public.nn_chat m
    left join public.profiles pr on pr.id = m.user_id
    left join public.nn_chat r on r.id = m.reply_to and not r.hidden
    where not m.hidden and m.created_at > now() - interval '30 days'
      and (p_after is null or m.id > p_after) and (p_before is null or m.id < p_before)
    order by m.id desc limit least(greatest(p_limit, 1), 100)) x;
$$;

-- kirim pesan: teks dan/atau stiker, balasan, tag anime. "@username" di teks → notifikasi ke orang itu (maks 5 orang).
drop function if exists public.nn_chat_add(text, bigint);
create or replace function public.nn_chat_add(p_body text, p_reply bigint default null, p_sticker text default null, p_tags json default null)
returns json language plpgsql security definer set search_path = public as $$
declare
  v_id bigint; v_last timestamptz; v_min int; v_owner uuid; v_name text; v_tags jsonb; v_u text; v_t uuid;
  v_body text := left(btrim(coalesce(p_body, '')), 300);
  v_sent uuid[] := array[auth.uid()];
  v_preview text;
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then
    return json_build_object('error', 'Butuh keypass untuk mengobrol');
  end if;
  perform pg_advisory_xact_lock(hashtextextended('nnchat:' || auth.uid()::text, 0));
  select max(created_at), count(*) filter (where created_at > now() - interval '1 minute') into v_last, v_min
  from public.nn_chat where user_id = auth.uid();
  if v_last > now() - interval '2 seconds' then return json_build_object('error', 'Pelan-pelan ya, tunggu sebentar'); end if;
  if v_min >= 15 then return json_build_object('error', 'Terlalu banyak pesan, tunggu sebentar'); end if;

  if p_sticker is not null then
    if not exists (select 1 from public.nn_stickers where key = p_sticker) then
      return json_build_object('error', 'Stiker sudah dihapus pembuatnya');
    end if;
    v_body := '';                                   -- stiker dikirim tanpa teks (seperti WhatsApp)
  elsif v_body = '' then
    return json_build_object('error', 'Pesan kosong');
  end if;

  -- tag anime: hanya yang "#judul"-nya benar-benar ada di teks, maks 3
  if p_tags is not null and json_typeof(p_tags) = 'array' and v_body <> '' then
    select jsonb_agg(jsonb_build_object('id', (e ->> 'id')::bigint, 't', left(e ->> 't', 100)))
    into v_tags
    from (select e from json_array_elements(p_tags) e
          where coalesce(e ->> 'id', '') ~ '^[0-9]{1,9}$' and coalesce(e ->> 't', '') <> ''
            and position('#' || left(e ->> 't', 100) in v_body) > 0
          limit 3) s;
  end if;

  if p_reply is not null then
    select user_id into v_owner from public.nn_chat where id = p_reply and not hidden;
    if not found then p_reply := null; end if;
  end if;

  insert into public.nn_chat (user_id, body, reply_to, sticker_key, tags)
  values (auth.uid(), v_body, p_reply, p_sticker, v_tags) returning id into v_id;

  v_name := coalesce(public.nn_uname(auth.uid()), 'Seseorang');
  v_preview := case when v_body = '' then 'Mengirim stiker' else v_body end;

  -- 1) @username → "X menyebutmu di chat publik"
  for v_u in
    select distinct lower(m[2]) from regexp_matches(v_body, '(^|[^A-Za-z0-9_.@])@([A-Za-z][A-Za-z0-9_.]{2,19})', 'g') as m limit 8
  loop
    select np.user_id into v_t from public.nn_profiles np
    where np.user_id is not null and lower(np.username) in (v_u, rtrim(v_u, '.'))
    order by (lower(np.username) = v_u) desc limit 1;
    if v_t is not null and not (v_t = any (v_sent)) and cardinality(v_sent) <= 5 then
      insert into public.nn_notifications (user_id, title, body, kind, ref_id)
      values (v_t, left(v_name || ' menyebutmu di chat publik', 200), left(v_preview, 500), 'chat', v_id);
      v_sent := v_sent || v_t;
    end if;
    v_t := null;
  end loop;

  -- 2) balasan → "X membalas pesanmu di chat publik" (kalau belum dapat notifikasi sebutan)
  if p_reply is not null and v_owner is not null and not (v_owner = any (v_sent)) then
    insert into public.nn_notifications (user_id, title, body, kind, ref_id)
    values (v_owner, left(v_name || ' membalas pesanmu di chat publik', 200), left(v_preview, 500), 'chat', v_id);
  end if;

  -- pesan sendiri otomatis terbaca
  perform public.nn_chat_mark(v_id);

  -- bersih-bersih sesekali: pesan > 30 hari, notifikasi > 30 hari
  if v_id % 50 = 0 then
    delete from public.nn_chat where created_at < now() - interval '30 days';
    delete from public.nn_notifications where created_at < now() - interval '30 days';
  end if;
  return json_build_object('id', v_id);
end;
$$;

-- saran @username saat mengetik: awal username cocok dulu, lalu nama tampilan yang memuat kata itu (maks 6)
create or replace function public.nn_user_suggest(p_q text)
returns json language sql stable security definer set search_path = public as $$
  with q as (select lower(btrim(coalesce(p_q, ''))) as s)
  select coalesce(json_agg(json_build_object('username', x.username, 'name', x.name, 'avatar', x.avatar, 'verified', x.verified,
                                             'exp', x.exp, 'role', x.role) order by x.pri, x.username), '[]'::json)
  from (
    select np.username, public.nn_uname(np.user_id) as name, public.nn_uavatar(np.user_id) as avatar,
           public.nn_uverified(np.user_id) as verified, coalesce(pr.exp, 0) as exp, coalesce(pr.role, 'user') as role,
           case when starts_with(lower(np.username), q.s) then 0 else 1 end as pri
    from public.nn_profiles np cross join q
    left join public.profiles pr on pr.id = np.user_id
    where np.user_id is not null and np.user_id <> auth.uid()
      and (starts_with(lower(np.username), q.s) or position(q.s in lower(public.nn_uname(np.user_id))) > 0)
    order by pri, np.username
    limit 6) x;
$$;

-- =====================================================================
-- 4. Hak panggil: pengguna yang masuk saja
-- =====================================================================
do $$
declare f text;
begin
  foreach f in array array[
    'nn_notifs()',
    'nn_sticker_add(text,text)', 'nn_sticker_recent(bigint)', 'nn_sticker_by_user(uuid,bigint)', 'nn_sticker_favs()',
    'nn_sticker_fav_set(text,boolean)', 'nn_sticker_info(text)', 'nn_sticker_delete(text)',
    'nn_badges()', 'nn_chat_ping()', 'nn_chat_open()', 'nn_chat_mark(bigint)',
    'nn_chat_list(bigint,bigint,int)', 'nn_chat_add(text,bigint,text,json)', 'nn_user_suggest(text)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
