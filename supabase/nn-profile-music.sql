-- =====================================================================
-- NinoNime · Musik Profil: lagu pilihan di profil (iTunes preview 30 dtk atau unggahan sendiri di R2).
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-profil.sql (tabel nn_profiles).
-- Berkas lagu unggahan ada di Cloudflare R2 (cloudflare/music-worker): https://musik.ninokuu.site/m/<user-id>/<uuid>.<ext>
-- =====================================================================

alter table public.nn_profiles add column if not exists profile_music_url text;
alter table public.nn_profiles add column if not exists profile_music_title text;
alter table public.nn_profiles add column if not exists profile_music_artist text;
alter table public.nn_profiles add column if not exists profile_music_artwork text;
alter table public.nn_profiles add column if not exists profile_music_start_ms integer not null default 0;

-- Simpan / hapus lagu profil milik sendiri. p_url null atau kosong = hapus lagu.
-- Alamat yang diizinkan:
--   1) lagu R2 MILIK SENDIRI: https://musik.ninokuu.site/m/<user-id-sendiri>/<uuid>.(mp3|m4a|ogg|wav)
--   2) preview resmi iTunes: https://audio-ssl.itunes.apple.com/... (juga *.phobos.apple.com / *.mzstatic.com)
-- p_start_ms = detik mulai (ms) untuk lagu unggahan yang lebih panjang dari 30 dtk (diputar 30 dtk dari titik itu).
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
  if art is not null and (length(art) > 300 or art !~ '^https://[a-z0-9-]+\.mzstatic\.com/[^[:space:]]+$') then art := null; end if;

  update public.nn_profiles
     set profile_music_url = u, profile_music_title = t, profile_music_artist = a,
         profile_music_artwork = art, profile_music_start_ms = st
   where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

revoke all on function public.nn_profile_music_set(text, text, text, text, integer) from public, anon;
grant execute on function public.nn_profile_music_set(text, text, text, text, integer) to authenticated;
