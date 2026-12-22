-- =====================================================================
-- NinoNime · Laporan "video rusak" dari pemutar.
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-dev.sql (nn_is_admin).
-- Laporan yang sama (judul, episode, server, alasan) digabung; yang dihitung = jumlah akun berbeda.
-- Maksimal 10 laporan per akun per hari. Judul 18+ ditolak. Tabel tidak bisa dibaca/ditulis langsung dari aplikasi.
-- =====================================================================

create table if not exists public.nn_player_report (
  id bigint generated always as identity primary key,
  anime_id bigint not null,
  source_id text not null default '',
  title text not null default '',
  category text not null,
  episode int not null,
  server text not null default '',
  reason text not null,
  ver text not null default '',
  last_at timestamptz not null default now(),
  constraint nn_report_category check (category in ('ANIME', 'DONGHUA', 'DRAMA')),
  constraint nn_report_reason check (reason in ('gagal', 'av', 'subtitle', 'salah', 'lain')),
  unique (anime_id, source_id, episode, server, reason)
);
create table if not exists public.nn_player_report_user (
  report_id bigint not null references public.nn_player_report (id) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (report_id, user_id)
);
create index if not exists nn_player_report_user_day_idx on public.nn_player_report_user (user_id, created_at desc);
alter table public.nn_player_report enable row level security;
alter table public.nn_player_report_user enable row level security;
revoke all on table public.nn_player_report, public.nn_player_report_user from anon, authenticated;

create or replace function public.nn_report_player(
  p_anime bigint, p_source text, p_title text, p_cat text, p_ep int, p_server text, p_reason text, p_ver text)
returns text language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); rid bigint; n int;
begin
  if uid is null then return 'tolak'; end if;
  if p_anime is null or p_ep is null or p_ep < 0 then return 'tolak'; end if;
  if p_cat is null or p_cat not in ('ANIME', 'DONGHUA', 'DRAMA') then return 'tolak'; end if;
  if p_reason is null or p_reason not in ('gagal', 'av', 'subtitle', 'salah', 'lain') then return 'tolak'; end if;
  -- kunci per akun supaya batas harian tidak bisa ditembus dengan panggilan serentak
  perform pg_advisory_xact_lock(hashtext('nn_report:' || uid::text));
  if (select count(*) from public.nn_player_report_user u where u.user_id = uid and u.created_at > now() - interval '1 day') >= 10 then
    return 'batas';
  end if;
  insert into public.nn_player_report (anime_id, source_id, title, category, episode, server, reason, ver)
  values (p_anime, left(coalesce(p_source, ''), 40), left(coalesce(p_title, ''), 160), p_cat, p_ep,
          left(coalesce(p_server, ''), 60), p_reason, left(coalesce(p_ver, ''), 20))
  on conflict (anime_id, source_id, episode, server, reason) do update set last_at = now(), ver = excluded.ver
  returning id into rid;
  insert into public.nn_player_report_user (report_id, user_id) values (rid, uid) on conflict do nothing;
  get diagnostics n = row_count;
  -- bersih-bersih sesekali: laporan yang 30 hari tidak muncul lagi dibuang
  if random() < 0.02 then delete from public.nn_player_report where last_at < now() - interval '30 days'; end if;
  return case when n = 0 then 'sudah' else 'ok' end;
end;
$$;
revoke all on function public.nn_report_player(bigint, text, text, text, int, text, text, text) from public, anon;
grant execute on function public.nn_report_player(bigint, text, text, text, int, text, text, text) to authenticated;

create or replace function public.nn_dev_reports()
returns json language plpgsql stable security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((
    select json_agg(x order by x.users desc, x.last desc) from (
      select r.id, r.source_id as source, r.title, r.category, r.episode, r.server, r.reason, r.ver, r.last_at as last,
             (select count(*) from public.nn_player_report_user u where u.report_id = r.id) as users
      from public.nn_player_report r order by users desc, r.last_at desc limit 50) x), '[]'::json);
end;
$$;
revoke all on function public.nn_dev_reports() from public, anon;
grant execute on function public.nn_dev_reports() to authenticated;

create or replace function public.nn_dev_report_done(p_id bigint)
returns void language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  delete from public.nn_player_report where id = p_id;
end;
$$;
revoke all on function public.nn_dev_report_done(bigint) from public, anon;
grant execute on function public.nn_dev_report_done(bigint) to authenticated;
