-- Top Leader: tambah periode 'lastweek' (minggu lalu, Senin–Minggu WIB). Menggantikan nn_leaderboard dari nn-leader.sql; aman diulang.
create or replace function public.nn_leaderboard(p_period text default 'all', p_limit integer default 50)
returns json language plpgsql stable security definer set search_path = public as $$
declare
  per text := lower(coalesce(p_period, 'all'));
  since timestamptz;
  until_at timestamptz;
  lim integer := least(greatest(coalesce(p_limit, 50), 1), 100);
  res json;
begin
  if auth.uid() is null then return json_build_object('items', '[]'::json, 'me', null); end if;
  since := case per
    when 'day'      then date_trunc('day',   now() at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta'
    when 'week'     then date_trunc('week',  now() at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta'
    when 'lastweek' then (date_trunc('week', now() at time zone 'Asia/Jakarta') - interval '7 days') at time zone 'Asia/Jakarta'
    when 'month'    then date_trunc('month', now() at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta'
    else null end;
  until_at := case per when 'lastweek' then date_trunc('week', now() at time zone 'Asia/Jakarta') at time zone 'Asia/Jakarta' else null end;

  with win as (
    select l.user_id, sum(l.amount)::bigint as s
    from public.exp_log l
    where since is not null and l.created_at >= since and (until_at is null or l.created_at < until_at) and l.amount > 0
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
