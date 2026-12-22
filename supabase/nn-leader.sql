-- =====================================================================
-- NinoNime · Top Leader: peringkat pengguna berdasarkan EXP (akun developer TIDAK ikut).
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-exp.sql (profiles.exp, exp_log), nn-profil.sql (nn_wallet),
-- nn-display-name.sql (nn_uname) dan fungsi nn_uavatar / nn_uverified / nn_uusername dari nn-chat.sql & nn-social.sql.
-- =====================================================================

-- Nama yang ditampilkan di peringkat/profil: nama tampilan NinoNime → nama Ninokuu (kecuali bawaan "Pembaca") → username → 'pengguna'.
create or replace function public.nn_show_name(p uuid)
returns text language sql stable security definer set search_path = public as $$
  select coalesce(
    nullif(btrim((select np.display_name from public.nn_profiles np where np.user_id = p)), ''),
    (select nullif(btrim(x.name), '') from public.profiles x where x.id = p and lower(btrim(coalesce(x.name, ''))) <> 'pembaca'),
    (select np.username from public.nn_profiles np where np.user_id = p),
    (select nullif(btrim(x.name), '') from public.profiles x where x.id = p),
    'pengguna');
$$;
revoke all on function public.nn_show_name(uuid) from public, anon, authenticated;

-- p_period: 'day' (hari ini) | 'week' (minggu ini, mulai Senin) | 'month' (bulan ini) | 'all' (semua waktu).
-- Hari/minggu/bulan memakai zona Asia/Jakarta dan menjumlah EXP masuk (exp_log.amount > 0) pada rentang itu; 'all' memakai profiles.exp.
-- Hasil: { items: [{rank, uid, name, username, avatar, verified, role, frame, exp (periode ini), total (semua waktu)}], me: {…rank…} | null }
-- Akun dengan peran 'developer' disaring di sini: tidak pernah terhitung maupun tampil.
create or replace function public.nn_leaderboard(p_period text default 'all', p_limit integer default 50)
returns json language plpgsql stable security definer set search_path = public as $$
declare
  per text := lower(coalesce(p_period, 'all'));
  since timestamptz;
  lim integer := least(greatest(coalesce(p_limit, 50), 1), 100);
  res json;
begin
  if auth.uid() is null then return json_build_object('items', '[]'::json, 'me', null); end if;
  since := case per
    when 'day'   then date_trunc('day',   now() at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta'
    when 'week'  then date_trunc('week',  now() at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta'
    when 'month' then date_trunc('month', now() at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta'
    else null end;

  with win as (
    select l.user_id, sum(l.amount)::bigint as s
    from public.exp_log l
    where since is not null and l.created_at >= since and l.amount > 0
    group by l.user_id
  ), base as (
    select p.id as uid,
           case when since is null then coalesce(p.exp, 0)::bigint else coalesce(w.s, 0) end as score,
           coalesce(p.exp, 0)::bigint as total,
           coalesce(p.role, 'user') as role
    from public.profiles p
    left join win w on w.user_id = p.id
    where coalesce(p.role, 'user') <> 'developer'
  ), ranked as (
    select row_number() over (order by b.score desc, b.total desc, b.uid) as rank, b.*
    from base b where b.score > 0
  ), shown as (
    select r.rank, r.uid, public.nn_show_name(r.uid) as name, coalesce(public.nn_uusername(r.uid), '') as username, public.nn_uavatar(r.uid) as avatar,
           public.nn_uverified(r.uid) as verified, r.role,
           coalesce((select w2.frame from public.nn_wallet w2 where w2.user_id = r.uid), 'rank') as frame,
           r.score as exp, r.total
    from ranked r where r.rank <= lim or r.uid = auth.uid()
  )
  select json_build_object(
    'items', coalesce((select json_agg(s order by s.rank) from shown s where s.rank <= lim), '[]'::json),
    'me', (select row_to_json(s) from shown s where s.uid = auth.uid())
  ) into res;
  return res;
end;
$$;

revoke all on function public.nn_leaderboard(text, integer) from public, anon;
grant execute on function public.nn_leaderboard(text, integer) to authenticated;
