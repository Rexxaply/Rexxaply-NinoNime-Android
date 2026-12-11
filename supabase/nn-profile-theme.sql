-- Tema profil kustom (warna primary & accent) NinoNime. Idempotent; dijalankan manual di Supabase SQL Editor.
--
-- Letak data: nn_profiles (tabel profil). Tabel ini tertutup untuk klien (RLS aktif tanpa policy), semua tulis lewat RPC security definer,
-- jadi aturan "hanya boleh mengubah milik sendiri" ditegakkan di RPC (auth.uid()), bukan lewat policy.
-- Baca oleh siapa pun yang membuka profil: lewat nn_public_profile (diperluas di bawah, isinya sama dengan versi live + 2 kunci baru).
--
-- Kolom: format #RRGGBB (6 digit hex). NULL = pakai tema bawaan aplikasi.

alter table public.nn_profiles add column if not exists profile_primary_color text;
alter table public.nn_profiles add column if not exists profile_accent_color text;

alter table public.nn_profiles drop constraint if exists nn_profiles_primary_color_fmt;
alter table public.nn_profiles add constraint nn_profiles_primary_color_fmt
  check (profile_primary_color is null or profile_primary_color ~ '^#[0-9A-Fa-f]{6}$');
alter table public.nn_profiles drop constraint if exists nn_profiles_accent_color_fmt;
alter table public.nn_profiles add constraint nn_profiles_accent_color_fmt
  check (profile_accent_color is null or profile_accent_color ~ '^#[0-9A-Fa-f]{6}$');

-- Simpan tema profil milik sendiri. Kosong/NULL pada keduanya = reset ke bawaan.
-- Nilai disimpan dalam huruf besar (#RRGGBB); format salah ditolak dengan pesan, bukan error.
create or replace function public.nn_profile_theme_set(p_primary text default null, p_accent text default null)
returns json language plpgsql security definer set search_path = public as $$
declare
  uid uuid := auth.uid();
  pc text := nullif(btrim(coalesce(p_primary, '')), '');
  ac text := nullif(btrim(coalesce(p_accent, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if pc is not null and pc !~ '^#[0-9A-Fa-f]{6}$' then
    return json_build_object('ok', false, 'error', 'Warna primary harus berformat #RRGGBB.');
  end if;
  if ac is not null and ac !~ '^#[0-9A-Fa-f]{6}$' then
    return json_build_object('ok', false, 'error', 'Warna accent harus berformat #RRGGBB.');
  end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then
    return json_build_object('ok', false, 'error', 'Profil belum terhubung. Keluar lalu masuk lagi.');
  end if;
  update public.nn_profiles set profile_primary_color = upper(pc), profile_accent_color = upper(ac) where user_id = uid;
  return json_build_object('ok', true, 'primary_color', upper(pc), 'accent_color', upper(ac));
end;
$$;
revoke all on function public.nn_profile_theme_set(text, text) from public, anon;
grant execute on function public.nn_profile_theme_set(text, text) to authenticated;

-- Profil publik: sama dengan versi live (termasuk musik profil) + primary_color & accent_color.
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
  if not found and not exists (select 1 from public.profiles where id = uid) then
    return json_build_object('ok', false, 'error', 'Pengguna tidak ditemukan.');
  end if;
  select coalesce(p.exp, 0) as exp, coalesce(p.role, 'user') as role into pr from public.profiles p where p.id = uid;
  begin
    select coalesce((to_jsonb(s) ->> 'streak')::integer, (to_jsonb(s) ->> 'current')::integer) into v_streak
    from public.streaks s where s.user_id = uid limit 1;
  exception when others then v_streak := null;
  end;
  select u.created_at into v_joined from auth.users u where u.id = uid;
  if uid = auth.uid() or coalesce(np.history_public, true) then
  select row_to_json(x) into v_last from (
    select r.anime_id, r.category, r.source_id, r.source_key, r.title, r.cover, r.episode, r.pos_ms, r.dur_ms, r.at_ms
    from public.nn_resume r where r.user_id = uid and not r.deleted order by r.at_ms desc limit 1) x;
  end if;
  return json_build_object(
    'ok', true, 'uid', uid, 'mine', (uid = auth.uid()),
    'name', public.nn_show_name(uid), 'username', public.nn_uusername(uid), 'bio', np.bio,
    'avatar', public.nn_uavatar(uid), 'banner', np.banner_path, 'banner_video', np.banner_video, 'verified', public.nn_uverified(uid),
    'exp', coalesce(pr.exp, 0), 'role', coalesce(pr.role, 'user'),
    'frame', coalesce((select w.frame from public.nn_wallet w where w.user_id = uid), 'rank'),
    'streak', v_streak, 'joined', v_joined, 'last', v_last, 'history_public', coalesce(np.history_public, true),
    'music_url', np.profile_music_url, 'music_title', np.profile_music_title, 'music_artist', np.profile_music_artist,
    'music_artwork', np.profile_music_artwork, 'music_start_ms', np.profile_music_start_ms,
    'primary_color', np.profile_primary_color, 'accent_color', np.profile_accent_color);
end;
$$;
revoke all on function public.nn_public_profile(uuid) from public, anon;
grant execute on function public.nn_public_profile(uuid) to authenticated;
