-- =====================================================================
-- NinoNime · nn_media_used() sekarang ikut memuat nn_chat.sticker_key (stiker yang masih tampil di riwayat chat tidak dianggap yatim).
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Hanya menggantikan fungsi; tabel tidak disentuh. Butuh nn-health.sql.
-- =====================================================================
-- Semua kunci berkas R2 yang MASIH dipakai (dibaca Worker dengan token admin untuk mencari berkas yatim). Hanya admin.
create or replace function public.nn_media_used()
returns text[] language plpgsql stable security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((
    select array_agg(distinct k) from (
      select s.key as k from public.nn_stickers s
      union all select substring(p.avatar_path from '^https://(?:stiker|musik)\.ninokuu\.site/(.+)$') from public.profiles p where p.avatar_path is not null
      union all select substring(np.banner_path from '^https://(?:stiker|musik)\.ninokuu\.site/(.+)$') from public.nn_profiles np where np.banner_path is not null
      union all select substring(np.banner_video from '^https://(?:stiker|musik)\.ninokuu\.site/(.+)$') from public.nn_profiles np where np.banner_video is not null
      union all select substring(np.banner_video from '^https://musik\.ninokuu\.site/(.+)$') from public.nn_profiles np where np.banner_video is not null
      union all select substring(np.profile_music_url from '^https://musik\.ninokuu\.site/(.+)$') from public.nn_profiles np where np.profile_music_url is not null
      union all select substring(np.profile_music_artwork from '^https://stiker\.ninokuu\.site/(.+)$') from public.nn_profiles np where np.profile_music_artwork is not null
      union all select c.sticker_key from public.nn_chat c where c.sticker_key is not null
    ) q where k is not null), '{}');
end;
$$;
revoke all on function public.nn_media_used() from public, anon;
grant execute on function public.nn_media_used() to authenticated;
