-- =====================================================================
-- NinoNime · Overview Aktivitas di profil: jumlah anime disukai, komentar, balasan chat, dan pesan Chat Publik satu pengguna.
-- Sampul anime disukai diambil dari data tontonan (nn_resume) bila ada; aplikasi mengambil sendiri bila kosong.
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-social.sql (nn_comments), nn-exp.sql (nn_ep_likes), nn-chat.sql (nn_chat).
-- Catatan: pesan chat dihapus otomatis setelah 30 hari, jadi "Balasan" dan "Obrolan Publik" menghitung 30 hari terakhir.
-- =====================================================================
create or replace function public.nn_profile_activity(p_user uuid default null)
returns json language plpgsql stable security definer set search_path = public as $$
declare uid uuid := coalesce(p_user, auth.uid());
begin
  if auth.uid() is null or uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  return json_build_object(
    'ok', true,
    'liked',    (select count(distinct anime_id) from public.nn_ep_likes where user_id = uid),
    'comments', (select count(*) from public.nn_comments where user_id = uid and not hidden),
    'replies',  (select count(*) from public.nn_chat where user_id = uid and reply_to is not null and not hidden),
    'chats',    (select count(*) from public.nn_chat where user_id = uid and not hidden),
    'liked_list', (select coalesce(json_agg(x), '[]'::json) from (
        select l.anime_id, max(l.title) as title, count(*) as eps,
               (select r.cover from public.nn_resume r where r.anime_id = l.anime_id and coalesce(r.cover, '') <> '' limit 1) as cover
        from public.nn_ep_likes l where l.user_id = uid
        group by l.anime_id order by max(l.created_at) desc limit 20) x)
  );
end;
$$;
revoke all on function public.nn_profile_activity(uuid) from public, anon;
grant execute on function public.nn_profile_activity(uuid) to authenticated;
