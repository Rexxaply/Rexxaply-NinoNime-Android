-- NinoNime · Perbaikan: fitur profil (lagu, bio, banner, riwayat) untuk akun yang belum punya username.
-- Penyebab: akun tanpa baris di nn_profiles (belum membuat username) membuat UPDATE tidak mengubah apa pun. Kini galat jelas.
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang).

create or replace function public.nn_set_bio(p_bio text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); b text := nullif(btrim(coalesce(p_bio, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if b is not null and char_length(b) > 160 then return json_build_object('ok', false, 'error', 'Bio maksimal 160 karakter.'); end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.'); end if;
  update public.nn_profiles set bio = b where user_id = uid;
  return json_build_object('ok', true, 'bio', b);
end;
$$;

create or replace function public.nn_set_banner(p_path text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); p text := nullif(btrim(coalesce(p_path, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if p is not null and p !~ ('^' || uid::text || '/banner_[0-9]+\.jpg$') then
    return json_build_object('ok', false, 'error', 'Jalur banner tidak valid.');
  end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.'); end if;
  update public.nn_profiles set banner_path = p where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

create or replace function public.nn_set_banner_video(p_url text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); u text := nullif(btrim(coalesce(p_url, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if u is not null and u !~ ('^https://musik\.ninokuu\.site/b/' || uid::text || '/[0-9a-f-]{36}\.mp4$') then
    return json_build_object('ok', false, 'error', 'Alamat video tidak valid.');
  end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.'); end if;
  update public.nn_profiles set banner_video = u where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

create or replace function public.nn_set_history_public(p_public boolean)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid();
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.'); end if;
  update public.nn_profiles set history_public = coalesce(p_public, true) where user_id = uid;
  return json_build_object('ok', true, 'history_public', coalesce(p_public, true));
end;
$$;

create or replace function public.nn_profile_music_set(
  p_url text, p_title text default null, p_artist text default null, p_artwork text default null, p_start_ms integer default 0)
returns json language plpgsql security definer set search_path = public as $$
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
    return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.');
  end if;

  if u is null then
    update public.nn_profiles
       set profile_music_url = null, profile_music_title = null, profile_music_artist = null,
           profile_music_artwork = null, profile_music_start_ms = 0
     where user_id = uid;
    return json_build_object('ok', true);
  end if;

  if length(u) > 400 or not (
       u ~ ('^https://musik\.ninokuu\.site/m/' || uid::text || '/[0-9a-f-]{36}\.(mp3|m4a|ogg|wav)$')
    or u ~ '^https://(audio-ssl\.itunes\.apple\.com|a[0-9]+\.phobos\.apple\.com|[a-z0-9-]+\.mzstatic\.com)/[^[:space:]]+$'
  ) then
    return json_build_object('ok', false, 'error', 'Alamat lagu tidak diizinkan.');
  end if;
  if art is not null and (length(art) > 300 or art !~ '^https://[a-z0-9-]+\.mzstatic\.com/[^[:space:]]+$') then art := null; end if;

  update public.nn_profiles
     set profile_music_url = u, profile_music_title = t, profile_music_artist = a,
         profile_music_artwork = art, profile_music_start_ms = st
   where user_id = uid;
  return json_build_object('ok', true);
end;
$$;
