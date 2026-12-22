-- Foto single untuk lagu unggahan: disimpan di R2 (Worker stiker, kind=cover), bukan Supabase Storage.
-- nn_profile_music_set kini menerima, selain sampul iTunes (mzstatic), alamat sampul milik sendiri di R2.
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
       u ~ ('^https://musik\.ninokuu\.site/m/' || uid::text || '/[0-9a-f-]{36}\.(mp3|m4a|ogg|wav)$')
    or u ~ '^https://(audio-ssl\.itunes\.apple\.com|a[0-9]+\.phobos\.apple\.com|[a-z0-9-]+\.mzstatic\.com)/[^[:space:]]+$'
  ) then
    return json_build_object('ok', false, 'error', 'Alamat lagu tidak diizinkan.');
  end if;
  if art is not null and (length(art) > 300 or not (
       art ~ '^https://[a-z0-9-]+\.mzstatic\.com/[^[:space:]]+$'
    or art ~ ('^https://stiker\.ninokuu\.site/p/' || uid::text || '/[0-9a-f-]{36}\.webp$')
  )) then art := null; end if;

  update public.nn_profiles
     set profile_music_url = u, profile_music_title = t, profile_music_artist = a,
         profile_music_artwork = art, profile_music_start_ms = st
   where user_id = uid;
  return json_build_object('ok', true);
end;
$$;
