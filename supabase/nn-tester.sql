-- Lencana tester hanya diberikan developer lewat Panel developer, tab Tester. Jalankan sekali di SQL Editor (setelah nn-paket-2.sql). Aman dijalankan ulang.
create table if not exists public.nn_tester_badges (
  user_id uuid primary key references auth.users(id) on delete cascade,
  given_at timestamptz not null default now()
);
-- tanpa policy: isinya hanya lewat fungsi di bawah
alter table public.nn_tester_badges enable row level security;
revoke all on public.nn_tester_badges from public, anon, authenticated;

-- Username pemilik lencana, untuk semua pengguna yang masuk.
create or replace function public.nn_testers() returns json language sql stable security definer set search_path = public as $$
  select case when auth.uid() is null then '[]'::json else coalesce((
    select json_agg(lower(np.username) order by t.given_at) from public.nn_tester_badges t join public.nn_profiles np on np.user_id = t.user_id
    where np.username is not null), '[]'::json) end;
$$;

-- Daftar pengguna untuk panelnya: yang sudah punya lencana di atas, lalu yang terbaru bergabung. p_q = sebagian username atau nama.
create or replace function public.nn_tester_list(p_q text default '') returns json language plpgsql stable security definer set search_path = public as $$
declare q text := lower(btrim(coalesce(p_q, '')));
begin
  if not public.is_dev() then raise exception 'Hanya untuk developer.' using errcode = '42501'; end if;
  return coalesce((select json_agg(json_build_object('username', x.username, 'name', x.name, 'avatar', x.avatar, 'on', x.given_at is not null) order by x.given_at nulls last, x.created_at desc) from (
    select np.username, public.nn_uname(np.user_id) as name, public.nn_uavatar(np.user_id) as avatar, t.given_at, np.created_at
    from public.nn_profiles np left join public.nn_tester_badges t on t.user_id = np.user_id
    where np.user_id is not null and np.username is not null and (q = '' or strpos(lower(np.username), q) > 0 or strpos(lower(public.nn_uname(np.user_id)), q) > 0)
    order by t.given_at nulls last, np.created_at desc limit 60) x), '[]'::json);
end $$;

create or replace function public.nn_tester_set(p_name text, p_on boolean) returns json language plpgsql security definer set search_path = public as $$
declare who uuid;
begin
  if not public.is_dev() then return json_build_object('ok', false, 'error', 'Hanya untuk developer.'); end if;
  select np.user_id into who from public.nn_profiles np where np.user_id is not null and lower(np.username) = lower(btrim(coalesce(p_name, ''))) limit 1;
  if who is null then return json_build_object('ok', false, 'error', 'Username itu tidak ditemukan.'); end if;
  if p_on then insert into public.nn_tester_badges(user_id) values (who) on conflict do nothing; else delete from public.nn_tester_badges where user_id = who; end if;
  return json_build_object('ok', true);
end $$;

do $$ declare f text; begin
  foreach f in array array['nn_testers()', 'nn_tester_list(text)', 'nn_tester_set(text,boolean)'] loop
    execute format('revoke all on function public.%s from public, anon', f); execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
notify pgrst, 'reload schema';
