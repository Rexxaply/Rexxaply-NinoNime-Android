-- NinoNime · Domain baru ninokuu.id. Jalankan SEKALI di Supabase SQL Editor (aman diulang), SEBELUM aplikasi yang memakai ninokuu.id dirilis.
-- Sesudah ini server menerima alamat berkas di ninokuu.id DAN ninokuu.site. Tidak ada data yang diubah.
-- Yang diperbarui: host sampul, avatar GIF, banner, video banner, lagu profil, dan daftar berkas terpakai (dipakai pembersih berkas yatim,
-- jadi berkas beralamat baru tidak dianggap sampah).
-- Banner GIF ikut diperbaiki: nn-profile-need-username.sql sempat menimpa aturannya dengan versi yang hanya menerima JPG.
-- JANGAN menjalankan ulang nn-avatar-gif, nn-banner-gif, nn-media-hardening, nn-media-used-chat, nn-music-cover, nn-profile-music,
-- nn-profile-need-username, nn-profile-page, atau nn-health sesudah file ini: semuanya masih menulis aturan domain lama.
begin;

insert into public.nn_cover_hosts (host) values ('ninokuu.id') on conflict do nothing;

-- ---------- avatar GIF ----------
create or replace function public.profile_avatar_guard()
returns trigger language plpgsql set search_path to '' as $$
begin
  if new.avatar_path is not null and new.avatar_path is distinct from old.avatar_path
     and pg_catalog.split_part(new.avatar_path, '/', 1) <> new.id::text
     and new.avatar_path !~ ('^https://stiker\.ninokuu\.(id|site)/a/' || new.id::text || '/[0-9a-f-]{36}\.gif$') then
    raise exception 'Foto profil harus berada di folder milik sendiri' using errcode = '42501';
  end if;
  return new;
end;
$$;

alter table public.profiles drop constraint if exists profiles_avatar_path;
alter table public.profiles add constraint profiles_avatar_path check (
  avatar_path is null or (
    char_length(avatar_path) <= 200 and (
      (avatar_path ~ '^[0-9a-f-]{36}/[A-Za-z0-9._-]+$' and split_part(avatar_path, '/', 1) = id::text and split_part(avatar_path, '/', 2) <> all (array['.', '..']))
      or avatar_path ~ ('^https://stiker\.ninokuu\.(id|site)/a/' || id::text || '/[0-9a-f-]{36}\.gif$')
    )
  )
);

-- ---------- banner (JPG di bucket avatars, atau GIF milik sendiri di R2) ----------
create or replace function public.nn_set_banner(p_path text)
returns json language plpgsql security definer set search_path to 'public' as $$
declare uid uuid := auth.uid(); p text := nullif(btrim(coalesce(p_path, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if p is not null
     and p !~ ('^' || uid::text || '/banner_[0-9]+\.jpg$')
     and p !~ ('^https://stiker\.ninokuu\.(id|site)/g/' || uid::text || '/[0-9a-f-]{36}\.gif$') then
    return json_build_object('ok', false, 'error', 'Jalur banner tidak valid.');
  end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.'); end if;
  update public.nn_profiles set banner_path = p where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

-- ---------- video banner ----------
create or replace function public.nn_set_banner_video(p_url text)
returns json language plpgsql security definer set search_path to 'public' as $$
declare uid uuid := auth.uid(); u text := nullif(btrim(coalesce(p_url, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if u is not null and u !~ ('^https://musik\.ninokuu\.(id|site)/b/' || uid::text || '/[0-9a-f-]{36}\.mp4$') then
    return json_build_object('ok', false, 'error', 'Alamat video tidak valid.');
  end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.'); end if;
  update public.nn_profiles set banner_video = u where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

-- ---------- lagu profil ----------
create or replace function public.nn_profile_music_set(p_url text, p_title text default null, p_artist text default null, p_artwork text default null, p_start_ms integer default 0)
returns json language plpgsql security definer set search_path to 'public' as $$
declare
  uid uuid := auth.uid();
  u text := nullif(btrim(coalesce(p_url, '')), '');
  t text := left(nullif(btrim(coalesce(p_title, '')), ''), 80);
  a text := left(nullif(btrim(coalesce(p_artist, '')), ''), 80);
  art text := nullif(btrim(coalesce(p_artwork, '')), '');
  st integer := greatest(0, least(coalesce(p_start_ms, 0), 3600000));
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then
    return json_build_object('ok', false, 'error', 'Profil belum terhubung. Keluar lalu masuk lagi.');
  end if;

  if u is null then
    update public.nn_profiles
       set profile_music_url = null, profile_music_title = null, profile_music_artist = null,
           profile_music_artwork = null, profile_music_start_ms = 0
     where user_id = uid;
    return json_build_object('ok', true);
  end if;

  if length(u) > 400 or not (
       u ~ ('^https://musik\.ninokuu\.(id|site)/m/' || uid::text || '/[0-9a-f-]{36}\.(mp3|m4a|ogg|wav)$')
    or u ~ '^https://(audio-ssl\.itunes\.apple\.com|a[0-9]+\.phobos\.apple\.com|[a-z0-9-]+\.mzstatic\.com)/[^[:space:]]+$'
  ) then
    return json_build_object('ok', false, 'error', 'Alamat lagu tidak diizinkan.');
  end if;
  if art is not null and (length(art) > 300 or not (
       art ~ '^https://[a-z0-9-]+\.mzstatic\.com/[^[:space:]]+$'
    or art ~ ('^https://stiker\.ninokuu\.(id|site)/p/' || uid::text || '/[0-9a-f-]{36}\.webp$')
  )) then art := null; end if;

  update public.nn_profiles
     set profile_music_url = u, profile_music_title = t, profile_music_artist = a,
         profile_music_artwork = art, profile_music_start_ms = st
   where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

-- ---------- berkas R2 yang masih dipakai ----------
create or replace function public.nn_media_used()
returns text[] language plpgsql stable security definer set search_path to 'public' as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((
    select array_agg(distinct k) from (
      select s.key as k from public.nn_stickers s
      union all select c.sticker_key from public.nn_chat c where c.sticker_key is not null
      union all select c.image_key from public.nn_comments c where c.image_key is not null
      union all select c.image_key from public.nn_chapter_comments c where c.image_key is not null
      union all select substring(x.u from '^https://(?:stiker|musik)\.ninokuu\.(?:id|site)/(.+)$') from (
        select avatar_path as u from public.profiles
        union all select unnest(array[np.banner_path, np.banner_video, np.profile_music_url, np.profile_music_artwork]) from public.nn_profiles np
      ) x where x.u like 'https://%'
    ) q where k is not null), '{}');
end;
$$;

commit;

-- Periksa: kolom "baru" harus 6 dan "sisa_lama" harus 0.
select count(*) filter (where d ~ 'ninokuu\\\.\((\?:)?id\|site\)') as baru, count(*) filter (where d ~ 'ninokuu\\\.site') as sisa_lama
from (
  select prosrc as d from pg_proc where pronamespace = 'public'::regnamespace
  union all select pg_get_constraintdef(oid) from pg_constraint where conname = 'profiles_avatar_path'
) s;
