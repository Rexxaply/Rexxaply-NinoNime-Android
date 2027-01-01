-- Koleksi anime buatan sendiri (Favorit, bagian "Koleksi buatanmu"). Jalankan SEKALI di SQL Editor, sesudah nn-title-share.sql. Aman dijalankan ulang.
-- Tabelnya tertutup; semua lewat fungsi di bawah yang hanya menyentuh koleksi milik akun yang memanggil. Koleksinya belum bisa dilihat orang lain.
begin;

create table if not exists public.nn_anime_lists (
  id         bigint generated always as identity primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  name       text not null check (char_length(btrim(name)) between 1 and 40),
  tint       int not null default 0 check (tint between 0 and 7),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists nn_anime_lists_user on public.nn_anime_lists (user_id, updated_at desc);

create table if not exists public.nn_anime_list_items (
  list_id    bigint not null references public.nn_anime_lists (id) on delete cascade,
  anime_id   int not null check (anime_id > 0),
  title      text not null check (char_length(title) between 1 and 200),
  cover      text not null default '' check (octet_length(cover) <= 1000),
  category   text not null check (category in ('ANIME', 'DONGHUA', 'DRAMA')),      -- 18+ sengaja tidak ada
  source_id  text not null default '' check (octet_length(source_id) <= 40),
  source_key text not null default '' check (octet_length(source_key) <= 1200),
  added_at   timestamptz not null default now(),
  primary key (list_id, anime_id)
);

alter table public.nn_anime_lists enable row level security;
alter table public.nn_anime_list_items enable row level security;
revoke all on public.nn_anime_lists, public.nn_anime_list_items from public, anon, authenticated;

-- Semua koleksiku: jumlah isinya, empat sampul terbaru, dan nomor judul di dalamnya (untuk tanda centang di halaman Info).
create or replace function public.nn_lists() returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.updated_at desc), '[]'::json) from (
    select l.id, l.name, l.tint, l.updated_at, (select count(*) from nn_anime_list_items i where i.list_id = l.id) as n,
      (select coalesce(json_agg(c.cover), '[]'::json) from (select i.cover from nn_anime_list_items i where i.list_id = l.id and i.cover <> '' order by i.added_at desc limit 4) c) as covers,
      (select coalesce(json_agg(i.anime_id), '[]'::json) from nn_anime_list_items i where i.list_id = l.id) as ids
    from nn_anime_lists l where l.user_id = auth.uid()) x;
$$;

create or replace function public.nn_list_items(p_id bigint) returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(json_build_object('anime_id', i.anime_id, 'title', i.title, 'cover', i.cover, 'category', i.category, 'source_id', i.source_id, 'source_key', i.source_key, 'added_at', i.added_at) order by i.added_at desc), '[]'::json)
  from nn_anime_list_items i join nn_anime_lists l on l.id = i.list_id where l.id = p_id and l.user_id = auth.uid();
$$;

-- p_id null = koleksi baru. Paling banyak 30 koleksi.
create or replace function public.nn_list_save(p_id bigint, p_name text, p_tint int) returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v_name text := btrim(left(regexp_replace(coalesce(p_name, ''), '[[:cntrl:]]', ' ', 'g'), 40)); v_tint int := least(greatest(coalesce(p_tint, 0), 0), 7); v_id bigint;
begin
  if uid is null then return json_build_object('error', 'Masuk dulu.'); end if;
  if v_name = '' then return json_build_object('error', 'Beri nama koleksinya dulu.'); end if;
  if p_id is null then
    perform pg_advisory_xact_lock(hashtextextended('nnlist:' || uid::text, 0));
    if (select count(*) from nn_anime_lists where user_id = uid) >= 30 then return json_build_object('error', 'Sudah 30 koleksi. Hapus salah satu dulu.'); end if;
    insert into nn_anime_lists (user_id, name, tint) values (uid, v_name, v_tint) returning id into v_id;
  else
    update nn_anime_lists set name = v_name, tint = v_tint where id = p_id and user_id = uid returning id into v_id;
    if v_id is null then return json_build_object('error', 'Koleksinya sudah tidak ada.'); end if;
  end if;
  return json_build_object('id', v_id);
end $$;

create or replace function public.nn_list_drop(p_id bigint) returns json language plpgsql security definer set search_path = public as $$
begin
  delete from nn_anime_lists where id = p_id and user_id = auth.uid();
  return json_build_object('ok', true);
end $$;

-- Memasukkan (p_on) atau mengeluarkan satu judul. Paling banyak 300 judul per koleksi.
create or replace function public.nn_list_put(p_id bigint, p_item json, p_on boolean) returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v_anime int; v_title text; v_cat text := upper(coalesce(p_item ->> 'category', '')); v_key text := coalesce(p_item ->> 'source_key', '');
begin
  perform 1 from nn_anime_lists where id = p_id and user_id = uid for update;
  if not found then return json_build_object('error', 'Koleksinya sudah tidak ada.'); end if;
  if coalesce(p_item ->> 'anime_id', '') !~ '^[1-9][0-9]{0,9}$' or (p_item ->> 'anime_id')::bigint > 2147483647 then return json_build_object('error', 'Judul ini tidak bisa dimasukkan.'); end if;
  v_anime := (p_item ->> 'anime_id')::int;
  if not p_on then delete from nn_anime_list_items where list_id = p_id and anime_id = v_anime; update nn_anime_lists set updated_at = now() where id = p_id; return json_build_object('ok', true); end if;
  v_title := btrim(left(regexp_replace(coalesce(p_item ->> 'title', ''), '[[:cntrl:]]', ' ', 'g'), 200));
  if v_title = '' or v_cat not in ('ANIME', 'DONGHUA', 'DRAMA') or octet_length(v_key) > 1200 or octet_length(coalesce(p_item ->> 'source_id', '')) > 40 then return json_build_object('error', 'Judul ini tidak bisa dimasukkan.'); end if;
  if not exists (select 1 from nn_anime_list_items where list_id = p_id and anime_id = v_anime) and (select count(*) from nn_anime_list_items where list_id = p_id) >= 300 then return json_build_object('error', 'Koleksi ini sudah berisi 300 judul.'); end if;
  insert into nn_anime_list_items (list_id, anime_id, title, cover, category, source_id, source_key)
  values (p_id, v_anime, v_title, public.title_share_cover(p_item ->> 'cover'), v_cat, coalesce(p_item ->> 'source_id', ''), v_key)
  on conflict (list_id, anime_id) do update set title = excluded.title, cover = coalesce(nullif(excluded.cover, ''), nn_anime_list_items.cover), source_id = excluded.source_id, source_key = excluded.source_key;
  update nn_anime_lists set updated_at = now() where id = p_id;
  return json_build_object('ok', true);
end $$;

revoke all on function public.nn_lists(), public.nn_list_items(bigint), public.nn_list_save(bigint, text, int), public.nn_list_drop(bigint), public.nn_list_put(bigint, json, boolean) from public, anon;
grant execute on function public.nn_lists(), public.nn_list_items(bigint), public.nn_list_save(bigint, text, int), public.nn_list_drop(bigint), public.nn_list_put(bigint, json, boolean) to authenticated;

commit;

notify pgrst, 'reload schema';
