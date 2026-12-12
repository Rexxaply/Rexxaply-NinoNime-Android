-- Tab "Bacaan" di profil NinoNime: bacaan terakhir Ninokuu milik pengguna lain.
-- Mengikuti pengaturan "riwayat publik" yang sama dengan tontonan (nn_profiles.history_public).
-- Dijalankan manual oleh pemilik proyek; aman dijalankan ulang.
create or replace function public.nn_user_recent_read(p_user uuid, p_limit integer default 12)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.read_at desc), '[]'::json) from (
    select h.source, h.comic_id, h.title, h.cover, h.chapter, h.page, h.read_at
    from public.history h
    where h.user_id = p_user and auth.uid() is not null
      and (p_user = auth.uid() or coalesce((select np.history_public from public.nn_profiles np where np.user_id = p_user), true))
    order by h.read_at desc limit least(greatest(coalesce(p_limit, 12), 1), 30)) x;
$$;
grant execute on function public.nn_user_recent_read(uuid, integer) to authenticated;
