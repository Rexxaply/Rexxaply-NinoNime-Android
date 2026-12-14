-- NinoNime · Sinkronisasi RPC nn_recap agar EXP periodik & Hari aktif di server selaras dengan gabungan NinoNime + Ninokuu.
-- Opsional: klien Android sudah menyinkronkan EXP & Hari aktif langsung dari exp_log + read_log + nn_watch_log,
-- namun menjalankan SQL ini menyelaraskan output RPC nn_recap di server (berguna terutama untuk rekap tahunan).
-- Jalankan di Supabase SQL Editor setelah nn-exp.sql (aman dijalankan ulang).

create or replace function public.nn_recap(p_period text)
returns json language plpgsql stable security definer set search_path = public as $$
declare
  uid uuid := auth.uid();
  today date := public.wib_today();
  d0 date;
  since timestamptz;
  v_active int := 0;
  r json;
begin
  if uid is null then return null; end if;
  d0 := case p_period when 'year' then date_trunc('year', today::timestamp)::date
                      when 'month' then date_trunc('month', today::timestamp)::date
                      else date_trunc('week', today::timestamp)::date end;
  since := (d0::timestamp) at time zone 'Asia/Jakarta';

  if to_regclass('public.read_log') is not null then
    select count(distinct d) into v_active from (
      select (l.created_at at time zone 'Asia/Jakarta')::date as d
        from public.exp_log l where l.user_id = uid and l.created_at >= since and l.amount > 0
      union
      select w.day as d
        from public.nn_watch_log w where w.user_id = uid and w.day >= d0 and w.day <= today
      union
      select (rl.read_at at time zone 'Asia/Jakarta')::date as d
        from public.read_log rl where rl.user_id = uid and rl.read_at >= since
    ) days where d >= d0 and d <= today;
  else
    select count(distinct d) into v_active from (
      select (l.created_at at time zone 'Asia/Jakarta')::date as d
        from public.exp_log l where l.user_id = uid and l.created_at >= since and l.amount > 0
      union
      select w.day as d
        from public.nn_watch_log w where w.user_id = uid and w.day >= d0 and w.day <= today
    ) days where d >= d0 and d <= today;
  end if;

  select json_build_object(
    'period', p_period, 'from', d0, 'to', today,
    'minutes', (select coalesce(sum(minutes), 0) from public.nn_watch_log where user_id = uid and day >= d0),
    'episodes', (select count(*) from public.nn_watch_log where user_id = uid and day >= d0 and finished),
    'anime', (select count(distinct anime_id) from public.nn_watch_log where user_id = uid and day >= d0),
    'active', v_active,
    'likes', (select count(*) from public.nn_ep_likes where user_id = uid and created_at >= since),
    'comments', (select count(*) from public.nn_comments where user_id = uid and created_at >= since),
    'exp', (select coalesce(sum(amount), 0) from public.exp_log where user_id = uid and created_at >= since and amount > 0),
    'chats', (select count(*) from public.nn_chat where user_id = uid and created_at >= since),
    'genres', (select coalesce(json_agg(json_build_object('name', g.name, 'n', g.n) order by g.n desc), '[]'::json)
      from (select btrim(x) as name, count(*) as n from public.nn_watch_log w, unnest(string_to_array(w.genres, ',')) x
            where w.user_id = uid and w.day >= d0 and btrim(x) <> '' group by btrim(x) order by n desc limit 3) g),
    -- grafik: menit per hari (minggu/bulan) atau per bulan (tahun), khusus tontonan
    'series', case when p_period = 'year' then
        (select coalesce(json_agg(json_build_object('label', to_char(g, 'MM'), 'v',
            (select coalesce(sum(minutes), 0) from public.nn_watch_log where user_id = uid and date_trunc('month', day::timestamp) = g)) order by g), '[]'::json)
         from generate_series(d0::timestamp, today::timestamp, interval '1 month') g)
      else
        (select coalesce(json_agg(json_build_object('label', to_char(g, 'DD'), 'v',
            (select coalesce(sum(minutes), 0) from public.nn_watch_log where user_id = uid and day = g::date)) order by g), '[]'::json)
         from generate_series(d0::timestamp, today::timestamp, interval '1 day') g)
      end,
    'top', (select coalesce(json_agg(json_build_object('anime_id', t.anime_id, 'title', t.title, 'cover', t.cover, 'minutes', t.m, 'eps', t.e) order by t.m desc), '[]'::json)
      from (select anime_id, max(title) as title, max(cover) as cover, sum(minutes) as m, count(distinct episode) as e
            from public.nn_watch_log where user_id = uid and day >= d0 group by anime_id order by m desc limit 5) t)
  ) into r;
  return r;
end;
$$;

revoke all on function public.nn_recap(text) from public, anon;
grant execute on function public.nn_recap(text) to authenticated;
