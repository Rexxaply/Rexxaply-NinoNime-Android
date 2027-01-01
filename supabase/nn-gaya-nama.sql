-- Gaya nama: huruf, efek, dan warna nama pengguna; terlihat oleh semua orang di chat, komentar, profil, dan Top Leaderboard (HP dan PC).
-- Bentuk isinya "huruf:efek:WARNA:WARNA", mis. "komik:api:FFE58A:FF9A22:F0401A" (2 sampai 5 warna). NULL = nama biasa.
-- Hanya menambah satu kolom dan fungsi baru; fungsi yang sudah ada tidak berubah. Aman dijalankan berulang.

alter table public.nn_profiles add column if not exists name_look text;
alter table public.nn_profiles drop constraint if exists nn_profiles_name_look_ok;
alter table public.nn_profiles add constraint nn_profiles_name_look_ok check (name_look is null or name_look ~ '^[a-z]{3,10}:[a-z]{3,10}(:[0-9A-F]{6}){2,5}$');

-- Level paling rendah untuk tiap efek. Mengubah angkanya di sini langsung berlaku di aplikasi, tanpa rilis baru.
create or replace function public.nn_name_fx() returns jsonb language sql immutable set search_path = public as $$
  select '{"polos":1,"gradasi":1,"neon":1,"toon":1,"pop":1,"mengalir":1,"kilau":1,"pelangi":1,
           "glitch":3,"sakura":3,"ombak":5,"beku":5,"api":8,"hantu":8,"hologram":10,"matrix":10,"petir":12,"emas":15,"galaksi":18,"iblis":20}'::jsonb;
$$;

-- Level dari EXP; kurvanya sama dengan aplikasi (data/Level.kt) dan Ninokuu.
create or replace function public.nn_level(p_exp bigint) returns int language plpgsql immutable set search_path = public as $$
declare lv int := 1; e bigint := greatest(coalesce(p_exp, 0), 0); n bigint;
begin
  while lv < 99 loop
    n := case when lv < 20 then 100 + 40 * lv when lv < 50 then 1000 + 125 * (lv - 20) when lv < 80 then 4765 + 140 * (lv - 50)
              when lv < 90 then 8985 + 160 * (lv - 80) when lv < 95 then 10645 + 220 * (lv - 90) when lv < 98 then 11825 + 300 * (lv - 95) else 13425 end;
    exit when e < n;
    e := e - n; lv := lv + 1;
  end loop;
  return lv;
end $$;

create or replace function public.nn_name_look_get() returns json language sql stable security definer set search_path = public as $$
  select json_build_object('look', (select name_look from public.nn_profiles where user_id = auth.uid()), 'min', public.nn_name_fx());
$$;

create or replace function public.nn_name_look_set(p_look text) returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v text := nullif(trim(coalesce(p_look, '')), ''); fx text; need int; lv int; n int;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Belum masuk.'); end if;
  if v is not null then
    if v !~ '^[a-z]{3,10}:[a-z]{3,10}(:[0-9A-F]{6}){2,5}$'
       or split_part(v, ':', 1) not in ('biasa', 'tempo', 'sakura', 'jelly', 'modern', 'medieval', 'pixel', 'vampir', 'monkey', 'mainframe', 'headbang', 'journal', 'tegas', 'komik', 'manis', 'santai', 'spidol', 'kode', 'klasik', 'poster') then
      return json_build_object('ok', false, 'error', 'Gaya nama ini tidak dikenal.');
    end if;
    fx := split_part(v, ':', 2); need := (public.nn_name_fx() ->> fx)::int;
    if need is null then return json_build_object('ok', false, 'error', 'Gaya nama ini tidak dikenal.'); end if;
    select case when p.role in ('developer', 'moderator') then 99 else public.nn_level(p.exp) end into lv from public.profiles p where p.id = uid;
    if coalesce(lv, 1) < need then return json_build_object('ok', false, 'error', 'Efek ini terbuka di level ' || need || '.'); end if;
  end if;
  update public.nn_profiles set name_look = v where user_id = uid;
  get diagnostics n = row_count;
  if n = 0 then return json_build_object('ok', false, 'error', 'Buat username dulu, lalu coba lagi.'); end if;
  return json_build_object('ok', true, 'look', v);
end $$;

-- Gaya nama banyak orang sekaligus: {"kunci": "gaya"}; yang memakai nama biasa tidak disebut. Kuncinya menurut p_kind:
-- 'user' = id akun, 'name' = username, 'comment' = nomor komentar atau diskusi, 'komik' = nomor komentar chapter.
create or replace function public.nn_name_looks(p_kind text, p_ids text[]) returns json language plpgsql stable security definer set search_path = public as $$
declare ids text[] := (select array_agg(x) from (select distinct x from unnest(p_ids) x where x is not null and length(x) <= 40 limit 100) q); r json;
begin
  if auth.uid() is null or ids is null then return '{}'::json; end if;
  if p_kind = 'user' then
    select json_object_agg(np.user_id, np.name_look) into r from public.nn_profiles np
      where np.name_look is not null and np.user_id = any (array(select x::uuid from unnest(ids) x where x ~ '^[0-9a-fA-F-]{36}$'));
  elsif p_kind = 'name' then
    select json_object_agg(lower(np.username), np.name_look) into r from public.nn_profiles np
      where np.name_look is not null and np.user_id is not null and lower(np.username) = any (array(select lower(x) from unnest(ids) x));
  elsif p_kind = 'comment' then
    select json_object_agg(c.id, np.name_look) into r from public.nn_comments c join public.nn_profiles np on np.user_id = c.user_id
      where np.name_look is not null and not c.hidden and c.id = any (array(select x::bigint from unnest(ids) x where x ~ '^[0-9]{1,18}$'));
  elsif p_kind = 'komik' then
    select json_object_agg(c.id, np.name_look) into r from public.nn_chapter_comments c join public.nn_profiles np on np.user_id = c.user_id
      where np.name_look is not null and not c.hidden and c.id = any (array(select x::bigint from unnest(ids) x where x ~ '^[0-9]{1,18}$'));
  end if;
  return coalesce(r, '{}'::json);
end $$;

do $$ declare f text; begin
  foreach f in array array['nn_name_look_get()', 'nn_name_look_set(text)', 'nn_name_looks(text,text[])'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
  foreach f in array array['nn_name_fx()', 'nn_level(bigint)'] loop execute format('revoke all on function public.%s from public, anon, authenticated', f); end loop;
end $$;
