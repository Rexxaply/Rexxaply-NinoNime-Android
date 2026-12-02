-- NinoNime: cari stiker di tab "Populer" lewat kata kunci (mis. "marc marquez").
-- Jalankan SETELAH nn-sticker-use.sql. Aman dijalankan ulang.
-- Yang dicari: kata kunci stiker (diisi pembuat), watermark, dan nama pembuat. Semua kata yang diketik harus cocok (huruf besar/kecil tidak berpengaruh).

alter table public.nn_stickers add column if not exists tags text not null default '';
do $$ begin
  alter table public.nn_stickers add constraint nn_stickers_tags check (char_length(tags) <= 80);
exception when duplicate_object then null; end $$;

-- baris stiker untuk aplikasi: sekarang ada 'tags' juga
create or replace function public.nn_sticker_json(s public.nn_stickers)
returns json language sql stable security definer set search_path = public as $$
  select json_build_object('id', s.id, 'key', s.key, 'wm', s.wm, 'tags', s.tags, 'uid', s.user_id, 'owner', public.nn_uname(s.user_id),
    'mine', s.user_id = auth.uid(),
    'fav', exists (select 1 from public.nn_sticker_fav f where f.user_id = auth.uid() and f.key = s.key));
$$;
revoke all on function public.nn_sticker_json(public.nn_stickers) from public, anon, authenticated;

-- membuat stiker: sekarang menerima kata kunci (opsional, maks 80 huruf)
drop function if exists public.nn_sticker_add(text, text);
create or replace function public.nn_sticker_add(p_key text, p_wm text default null, p_tags text default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_wm text; v_tags text; v_row public.nn_stickers;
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
  v_tags := left(btrim(regexp_replace(coalesce(p_tags, ''), '\s+', ' ', 'g')), 80);
  insert into public.nn_stickers (user_id, key, wm, tags) values (auth.uid(), p_key, v_wm, v_tags)
  on conflict (key) do nothing
  returning * into v_row;
  if v_row.id is null then select * into v_row from public.nn_stickers where key = p_key; end if;
  return public.nn_sticker_json(v_row);
end;
$$;

-- ubah kata kunci stiker milik sendiri (agar stiker lama pun bisa dicari)
create or replace function public.nn_sticker_set_tags(p_key text, p_tags text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
  update public.nn_stickers set tags = left(btrim(regexp_replace(coalesce(p_tags, ''), '\s+', ' ', 'g')), 80)
  where key = p_key and user_id = auth.uid();
  if not found then return json_build_object('error', 'Stiker tidak ditemukan'); end if;
  return json_build_object('ok', true);
end;
$$;

-- tab "Populer" dengan pencarian: p_q kosong = semua
drop function if exists public.nn_sticker_popular(int);
create or replace function public.nn_sticker_popular(p_offset int default 0, p_q text default null)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(public.nn_sticker_json(x.st) order by x.total desc, (x.st).id desc), '[]'::json) from (
    select st, coalesce((select sum(u.n) from public.nn_sticker_use u where u.key = st.key), 0) as total
    from public.nn_stickers st
    where coalesce(btrim(p_q), '') = '' or not exists (
      select 1 from unnest(string_to_array(lower(btrim(p_q)), ' ')) t
      where t <> '' and position(t in lower(st.tags || ' ' || st.wm || ' ' || coalesce(public.nn_uname(st.user_id), ''))) = 0)
    order by total desc, st.id desc
    limit 60 offset greatest(p_offset, 0)) x;
$$;

do $$
declare f text;
begin
  foreach f in array array['nn_sticker_add(text,text,text)', 'nn_sticker_set_tags(text,text)', 'nn_sticker_popular(int,text)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
