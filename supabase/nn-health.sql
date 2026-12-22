-- =====================================================================
-- NinoNime · Kesehatan aplikasi: log galat ringan, ringkasan beban harian, daftar berkas R2 yang masih dipakai, riwayat Top Leader.
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-dev.sql (nn_is_admin), nn-exp.sql, nn-leader.sql.
-- Aplikasi mencatat galat sangat hemat (maks 30/hari/akun, pesan dipotong) dan tidak membaca balik apa pun kecuali panel developer.
-- =====================================================================

create table if not exists public.nn_error_log (
  id bigint generated always as identity primary key,
  created_at timestamptz not null default now(),
  user_id uuid references auth.users (id) on delete set null,
  kind text not null,          -- crash | source | player | net
  ctx text not null default '',  -- mis. id sumber (samehadaku) atau nama layar
  msg text not null default '',
  ver text not null default '',
  constraint nn_error_kind check (kind in ('crash', 'source', 'player', 'net'))
);
create index if not exists nn_error_log_time_idx on public.nn_error_log (created_at desc);
alter table public.nn_error_log enable row level security;
revoke all on table public.nn_error_log from anon, authenticated;

create or replace function public.nn_log_error(p_kind text, p_ctx text, p_msg text, p_ver text)
returns void language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid();
begin
  if uid is null then return; end if;
  if p_kind not in ('crash', 'source', 'player', 'net') then return; end if;
  if (select count(*) from public.nn_error_log e where e.user_id = uid and e.created_at > now() - interval '1 day') >= 30 then return; end if;
  insert into public.nn_error_log (user_id, kind, ctx, msg, ver)
  values (uid, p_kind, left(coalesce(p_ctx, ''), 60), left(coalesce(p_msg, ''), 300), left(coalesce(p_ver, ''), 20));
  -- bersih-bersih otomatis: log lebih tua dari 14 hari dibuang (sesekali saja)
  if random() < 0.02 then delete from public.nn_error_log where created_at < now() - interval '14 days'; end if;
end;
$$;
revoke all on function public.nn_log_error(text, text, text, text) from public, anon;
grant execute on function public.nn_log_error(text, text, text, text) to authenticated;

-- Ringkasan untuk panel developer: galat dikelompokkan (7 hari) + beban harian 7 hari.
create or replace function public.nn_dev_health()
returns json language plpgsql stable security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return json_build_object(
    'errors', coalesce((
      select json_agg(x order by x.n desc) from (
        select e.kind, e.ctx, count(*) as n, count(distinct e.user_id) as users, max(e.created_at) as last,
               (array_agg(e.msg order by e.created_at desc))[1] as msg,
               count(*) filter (where e.created_at > now() - interval '1 day') as n24
        from public.nn_error_log e where e.created_at > now() - interval '7 days'
        group by e.kind, e.ctx order by count(*) desc limit 30) x), '[]'::json),
    'daily', coalesce((
      select json_agg(d order by d.day) from (
        select to_char(g.day, 'YYYY-MM-DD') as day,
               (select count(distinct l.user_id) from public.exp_log l where l.created_at >= g.day and l.created_at < g.day + interval '1 day') as users,
               (select count(*) from public.nn_chat c where c.created_at >= g.day and c.created_at < g.day + interval '1 day') as chat,
               (select count(*) from public.nn_comments c where c.created_at >= g.day and c.created_at < g.day + interval '1 day') as comments,
               (select count(*) from public.nn_error_log e where e.created_at >= g.day and e.created_at < g.day + interval '1 day') as errors
        from (select (date_trunc('day', now() at time zone 'Asia/Jakarta') - (i || ' days')::interval) at time zone 'Asia/Jakarta' as day
              from generate_series(6, 0, -1) i) g) d), '[]'::json));
end;
$$;
revoke all on function public.nn_dev_health() from public, anon;
grant execute on function public.nn_dev_health() to authenticated;

create or replace function public.nn_dev_errors_clear()
returns bigint language plpgsql security definer set search_path = public as $$
declare n bigint;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  delete from public.nn_error_log; get diagnostics n = row_count; return n;
end;
$$;
revoke all on function public.nn_dev_errors_clear() from public, anon;
grant execute on function public.nn_dev_errors_clear() to authenticated;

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
