-- NinoNime · EXP, koin, like episode & rekap tontonan. Satu EXP dengan Ninokuu (profiles.exp, exp_log, streaks).
-- Jalankan sekali di Supabase SQL editor (aman dijalankan ulang). Tidak mengubah fungsi Ninokuu.
--
-- Aturan (batas harian dihitung sejak 00.00 WIB, dicek di server sehingga tidak bisa dicurangi dari aplikasi):
--   Menonton       +5 EXP per menit putar nyata   · maks 60 menit/hari (300 EXP) · minimal jeda 50 detik antar menit
--   Selesai episode +10 EXP + 2 koin              · sekali per episode, maks 20 episode/hari · wajib sudah ditonton ≥ 3 menit
--   Like episode   +3 EXP                         · sekali per episode, maks 30/hari
--   Login harian   claim_daily() milik Ninokuu    · streak & klaim dipakai bersama: sudah klaim di Ninokuu = sudah klaim di NinoNime
-- Menonton dicatat satu baris exp_log per episode per hari (jumlahnya bertambah tiap menit), supaya Riwayat EXP tidak banjir.

-- ---------- 1. Tabel ----------
create table if not exists public.nn_watch_log (
  user_id uuid not null references auth.users (id) on delete cascade,
  anime_id bigint not null,
  episode integer not null,
  day date not null,
  title text not null default '',
  cover text not null default '',
  genres text not null default '',         -- genre dipisah koma, untuk "Genre favorit" di rekap
  minutes integer not null default 0,      -- menit putar nyata
  exp_min integer not null default 0,      -- menit yang sudah diberi EXP
  finished boolean not null default false,
  log_id bigint,                            -- baris exp_log 'nn_watch' untuk episode ini hari ini
  updated_at timestamptz not null default now(),
  primary key (user_id, anime_id, episode, day)
);
alter table public.nn_watch_log add column if not exists genres text not null default '';
create index if not exists nn_watch_log_user_day on public.nn_watch_log (user_id, day);
alter table public.nn_watch_log enable row level security;
drop policy if exists "tontonan milik sendiri" on public.nn_watch_log;
create policy "tontonan milik sendiri" on public.nn_watch_log for select using ((select auth.uid()) = user_id);

create table if not exists public.nn_watch_state (
  user_id uuid primary key references auth.users (id) on delete cascade,
  last_tick timestamptz not null default 'epoch'
);
alter table public.nn_watch_state enable row level security;   -- tanpa policy: hanya lewat fungsi

create table if not exists public.nn_ep_likes (
  user_id uuid not null references auth.users (id) on delete cascade,
  anime_id bigint not null,
  episode integer not null,
  title text not null default '',
  created_at timestamptz not null default now(),
  primary key (user_id, anime_id, episode)
);
create index if not exists nn_ep_likes_ep on public.nn_ep_likes (anime_id, episode);
alter table public.nn_ep_likes enable row level security;     -- tanpa policy: hanya lewat fungsi

-- ---------- 2. Pembantu (tidak bisa dipanggil aplikasi) ----------
create or replace function public.nn_exp_give(p_uid uuid, p_kind text, p_amount int, p_cap int, p_once text, p_note text)
returns int language plpgsql security definer set search_path = public as $$
declare n int; day_start timestamptz := (public.wib_today()::timestamp) at time zone 'Asia/Jakarta';
begin
  perform pg_advisory_xact_lock(hashtext('exp:' || p_uid::text));
  select count(*) into n from public.exp_log where user_id = p_uid and kind = p_kind and created_at >= day_start;
  if n >= p_cap then return 0; end if;
  if p_once is not null then
    insert into public.exp_once (user_id, k) values (p_uid, left(p_once, 400)) on conflict do nothing;
    if not found then return 0; end if;
  end if;
  return public.add_exp(p_uid, p_kind, p_amount, p_note);
end;
$$;

-- ---------- 3. Menonton: dipanggil aplikasi tiap 1 menit putar nyata ----------
create or replace function public.nn_watch_tick(p_anime bigint, p_episode int, p_title text, p_cover text, p_genres text default '')
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); today date := public.wib_today(); st public.nn_watch_state; used int; w public.nn_watch_log;
  tot int; v_note text; v_log bigint; gained int := 0;
begin
  if uid is null then raise exception 'login'; end if;
  perform pg_advisory_xact_lock(hashtext('exp:' || uid::text));
  insert into public.nn_watch_state (user_id) values (uid) on conflict do nothing;
  select * into st from public.nn_watch_state where user_id = uid for update;
  if st.last_tick > now() - interval '50 seconds' then
    return json_build_object('ok', false, 'gained', 0, 'error', 'terlalu cepat');
  end if;
  update public.nn_watch_state set last_tick = now() where user_id = uid;
  select coalesce(sum(exp_min), 0) into used from public.nn_watch_log where user_id = uid and day = today;
  insert into public.nn_watch_log as t (user_id, anime_id, episode, day, title, cover, genres, minutes)
  values (uid, p_anime, p_episode, today, left(coalesce(p_title, ''), 200), left(coalesce(p_cover, ''), 500), left(coalesce(p_genres, ''), 200), 1)
  on conflict (user_id, anime_id, episode, day) do update
    set minutes = t.minutes + 1, updated_at = now(),
        title = case when excluded.title <> '' then excluded.title else t.title end,
        cover = case when excluded.cover <> '' then excluded.cover else t.cover end,
        genres = case when excluded.genres <> '' then excluded.genres else t.genres end
  returning * into w;
  if used < 60 then
    update public.profiles set exp = least(exp + 5, 1000000) where id = uid returning exp into tot;
    if tot is not null then
      gained := 5;
      v_note := concat_ws(' · ', nullif(w.title, ''), 'Eps ' || p_episode, 'menonton ' || (w.exp_min + 1) || ' menit');
      v_log := w.log_id;
      if v_log is not null and exists (select 1 from public.exp_log l where l.id = v_log and l.user_id = uid) then
        update public.exp_log l set amount = l.amount + 5, total_after = tot, note = v_note, created_at = now() where l.id = v_log;
      else
        insert into public.exp_log (user_id, kind, amount, total_after, note) values (uid, 'nn_watch', 5, tot, v_note) returning id into v_log;
      end if;
      update public.nn_watch_log set exp_min = exp_min + 1, log_id = v_log
        where user_id = uid and anime_id = p_anime and episode = p_episode and day = today;
    end if;
  end if;
  return json_build_object('ok', true, 'gained', gained, 'used', least(used + (gained / 5), 60), 'cap', 60);
end;
$$;

-- ---------- 4. Selesai satu episode ----------
create or replace function public.nn_episode_done(p_anime bigint, p_episode int, p_title text, p_cover text, p_genres text default '')
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); today date := public.wib_today(); m int; gained int; coin boolean := false;
begin
  if uid is null then raise exception 'login'; end if;
  select coalesce(sum(minutes), 0) into m from public.nn_watch_log where user_id = uid and anime_id = p_anime and episode = p_episode;
  if m < 3 then return json_build_object('ok', false, 'gained', 0, 'error', 'belum cukup ditonton'); end if;
  insert into public.nn_watch_log as t (user_id, anime_id, episode, day, title, cover, genres, finished)
  values (uid, p_anime, p_episode, today, left(coalesce(p_title, ''), 200), left(coalesce(p_cover, ''), 500), left(coalesce(p_genres, ''), 200), true)
  on conflict (user_id, anime_id, episode, day) do update set finished = true, updated_at = now(),
    genres = case when excluded.genres <> '' then excluded.genres else t.genres end;
  gained := public.nn_exp_give(uid, 'nn_episode', 10, 20, 'nnep:' || p_anime || ':' || p_episode,
    concat_ws(' · ', nullif(left(coalesce(p_title, ''), 200), ''), 'Eps ' || p_episode, 'selesai ditonton'));
  if gained > 0 then coin := public.nn_coin_add(uid, 'episode', 2, 40); end if;
  return json_build_object('ok', true, 'gained', gained, 'coins', case when coin then 2 else 0 end);
end;
$$;

-- ---------- 5. Like episode ----------
create or replace function public.nn_ep_like(p_anime bigint, p_episode int, p_title text, p_on boolean)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); gained int := 0; n int;
begin
  if uid is null then raise exception 'login'; end if;
  if p_on then
    insert into public.nn_ep_likes (user_id, anime_id, episode, title) values (uid, p_anime, p_episode, left(coalesce(p_title, ''), 200))
    on conflict do nothing;
    if found then
      gained := public.nn_exp_give(uid, 'nn_like_ep', 3, 30, 'nnlike:' || p_anime || ':' || p_episode,
        concat_ws(' · ', nullif(left(coalesce(p_title, ''), 200), ''), 'Eps ' || p_episode, 'like episode'));
    end if;
  else
    delete from public.nn_ep_likes where user_id = uid and anime_id = p_anime and episode = p_episode;
  end if;
  select count(*) into n from public.nn_ep_likes where anime_id = p_anime and episode = p_episode;
  return json_build_object('liked', p_on, 'count', n, 'gained', gained);
end;
$$;

create or replace function public.nn_ep_like_state(p_anime bigint, p_episode int)
returns json language sql stable security definer set search_path = public as $$
  select json_build_object(
    'liked', exists (select 1 from public.nn_ep_likes where user_id = auth.uid() and anime_id = p_anime and episode = p_episode),
    'count', (select count(*) from public.nn_ep_likes where anime_id = p_anime and episode = p_episode));
$$;

-- ---------- 6. Progres hari ini (untuk daftar "Cara dapat EXP") ----------
create or replace function public.nn_exp_today()
returns json language plpgsql stable security definer set search_path = public as $$
declare uid uuid := auth.uid(); today date := public.wib_today(); day_start timestamptz := (public.wib_today()::timestamp) at time zone 'Asia/Jakarta';
begin
  if uid is null then return null; end if;
  return json_build_object(
    'watch', (select coalesce(sum(exp_min), 0) from public.nn_watch_log where user_id = uid and day = today), 'watch_cap', 60,
    'episode', (select count(*) from public.exp_log where user_id = uid and kind = 'nn_episode' and created_at >= day_start), 'episode_cap', 20,
    'like', (select count(*) from public.exp_log where user_id = uid and kind = 'nn_like_ep' and created_at >= day_start), 'like_cap', 30,
    'daily', public.daily_status());
end;
$$;

-- ---------- 7. Rekap tontonan menurut kalender WIB: 'week' (Senin sampai hari ini), 'month' (tanggal 1 sampai hari ini), 'year' (Januari sampai hari ini) ----------
create or replace function public.nn_recap(p_period text)
returns json language plpgsql stable security definer set search_path = public as $$
declare uid uuid := auth.uid(); today date := public.wib_today(); d0 date; since timestamptz; r json;
begin
  if uid is null then return null; end if;
  d0 := case p_period when 'year' then date_trunc('year', today::timestamp)::date
                      when 'month' then date_trunc('month', today::timestamp)::date else date_trunc('week', today::timestamp)::date end;
  since := (d0::timestamp) at time zone 'Asia/Jakarta';
  select json_build_object(
    'period', p_period, 'from', d0, 'to', today,
    'minutes', (select coalesce(sum(minutes), 0) from public.nn_watch_log where user_id = uid and day >= d0),
    'episodes', (select count(*) from public.nn_watch_log where user_id = uid and day >= d0 and finished),
    'anime', (select count(distinct anime_id) from public.nn_watch_log where user_id = uid and day >= d0),
    'active', (select count(distinct day) from public.nn_watch_log where user_id = uid and day >= d0),
    'likes', (select count(*) from public.nn_ep_likes where user_id = uid and created_at >= since),
    'comments', (select count(*) from public.nn_comments where user_id = uid and created_at >= since),
    'exp', (select coalesce(sum(amount), 0) from public.exp_log where user_id = uid and created_at >= since),
    'chats', (select count(*) from public.nn_chat where user_id = uid and created_at >= since),
    'genres', (select coalesce(json_agg(json_build_object('name', g.name, 'n', g.n) order by g.n desc), '[]'::json)
      from (select btrim(x) as name, count(*) as n from public.nn_watch_log w, unnest(string_to_array(w.genres, ',')) x
            where w.user_id = uid and w.day >= d0 and btrim(x) <> '' group by btrim(x) order by n desc limit 3) g),
    -- grafik: menit per hari (minggu/bulan) atau per bulan (tahun)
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

-- ---------- 8. Hak panggil ----------
revoke all on function public.nn_exp_give(uuid, text, int, int, text, text) from public, anon, authenticated;
do $$
declare f text;
begin
  foreach f in array array[
    'nn_watch_tick(bigint,int,text,text,text)', 'nn_episode_done(bigint,int,text,text,text)', 'nn_ep_like(bigint,int,text,boolean)',
    'nn_ep_like_state(bigint,int)', 'nn_exp_today()', 'nn_recap(text)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
