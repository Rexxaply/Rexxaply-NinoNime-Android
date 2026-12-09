-- =====================================================================
-- NinoNime · Halaman Profil: bio, banner sampul, profil publik, komentar & riwayat tonton milik satu pengguna.
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-profil.sql, nn-display-name.sql, nn-resume.sql, nn-social.sql,
-- dan nn-profile-music.sql (kolom musik dibaca oleh nn_public_profile).
-- Banner disimpan di bucket "avatars" (jalur <user-id>/banner_<waktu>.jpg), sama dengan foto profil.
-- =====================================================================

alter table public.nn_profiles add column if not exists bio text;
alter table public.nn_profiles add column if not exists banner_path text;

create or replace function public.nn_set_bio(p_bio text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); b text := nullif(btrim(coalesce(p_bio, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if b is not null and char_length(b) > 160 then return json_build_object('ok', false, 'error', 'Bio maksimal 160 karakter.'); end if;
  update public.nn_profiles set bio = b where user_id = uid;
  return json_build_object('ok', true, 'bio', b);
end;
$$;

-- p_path null = hapus banner. Jalur wajib <user-id-sendiri>/banner_<angka>.jpg.
create or replace function public.nn_set_banner(p_path text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); p text := nullif(btrim(coalesce(p_path, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if p is not null and p !~ ('^' || uid::text || '/banner_[0-9]+\.jpg$') then
    return json_build_object('ok', false, 'error', 'Jalur banner tidak valid.');
  end if;
  update public.nn_profiles set banner_path = p where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

-- Profil publik satu pengguna (p_user null = diri sendiri). Hanya kolom yang aman dilihat orang lain.
create or replace function public.nn_public_profile(p_user uuid default null)
returns json language plpgsql stable security definer set search_path = public as $$
declare
  uid uuid := coalesce(p_user, auth.uid());
  np public.nn_profiles%rowtype;
  pr record;
  v_streak integer;
  v_joined timestamptz;
  v_last json;
begin
  if auth.uid() is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  select * into np from public.nn_profiles where user_id = uid;
  if not found then return json_build_object('ok', false, 'error', 'Pengguna tidak ditemukan.'); end if;
  select coalesce(p.exp, 0) as exp, coalesce(p.role, 'user') as role into pr from public.profiles p where p.id = uid;
  begin
    select coalesce((to_jsonb(s) ->> 'streak')::integer, (to_jsonb(s) ->> 'current')::integer) into v_streak
    from public.streaks s where s.user_id = uid limit 1;
  exception when others then v_streak := null;
  end;
  select u.created_at into v_joined from auth.users u where u.id = uid;
  select row_to_json(x) into v_last from (
    select r.anime_id, r.category, r.source_id, r.source_key, r.title, r.cover, r.episode, r.pos_ms, r.dur_ms, r.at_ms
    from public.nn_resume r where r.user_id = uid and not r.deleted order by r.at_ms desc limit 1) x;
  return json_build_object(
    'ok', true, 'uid', uid, 'mine', (uid = auth.uid()),
    'name', public.nn_uname(uid), 'username', public.nn_uusername(uid), 'bio', np.bio,
    'avatar', public.nn_uavatar(uid), 'banner', np.banner_path, 'verified', public.nn_uverified(uid),
    'exp', coalesce(pr.exp, 0), 'role', coalesce(pr.role, 'user'),
    'frame', coalesce((select w.frame from public.nn_wallet w where w.user_id = uid), 'rank'),
    'streak', v_streak, 'joined', v_joined, 'last', v_last,
    'music_url', np.profile_music_url, 'music_title', np.profile_music_title, 'music_artist', np.profile_music_artist,
    'music_artwork', np.profile_music_artwork, 'music_start_ms', np.profile_music_start_ms);
end;
$$;

-- Komentar terbaru satu pengguna (tab Komentar).
create or replace function public.nn_user_comments(p_user uuid, p_limit integer default 20)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.anime_id, c.episode
    from public.nn_comments c
    where c.user_id = p_user and not c.hidden and auth.uid() is not null
    order by c.id desc limit least(greatest(coalesce(p_limit, 20), 1), 50)) x;
$$;

-- Riwayat tonton terbaru satu pengguna (tab Riwayat); konten 18+ tidak pernah ada di nn_resume.
create or replace function public.nn_user_recent_watch(p_user uuid, p_limit integer default 12)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.at_ms desc), '[]'::json) from (
    select r.anime_id, r.category, r.source_id, r.source_key, r.title, r.cover, r.episode, r.pos_ms, r.dur_ms, r.at_ms
    from public.nn_resume r
    where r.user_id = p_user and not r.deleted and auth.uid() is not null
    order by r.at_ms desc limit least(greatest(coalesce(p_limit, 12), 1), 30)) x;
$$;

revoke all on function public.nn_set_bio(text) from public, anon;
revoke all on function public.nn_set_banner(text) from public, anon;
revoke all on function public.nn_public_profile(uuid) from public, anon;
revoke all on function public.nn_user_comments(uuid, integer) from public, anon;
revoke all on function public.nn_user_recent_watch(uuid, integer) from public, anon;
grant execute on function public.nn_set_bio(text) to authenticated;
grant execute on function public.nn_set_banner(text) to authenticated;
grant execute on function public.nn_public_profile(uuid) to authenticated;
grant execute on function public.nn_user_comments(uuid, integer) to authenticated;
grant execute on function public.nn_user_recent_watch(uuid, integer) to authenticated;
