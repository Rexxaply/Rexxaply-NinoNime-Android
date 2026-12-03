-- Koin lebih mudah didapat: target ±700 koin dalam 14 hari untuk pemakai ringan-sedang (menonton rutin).
--   bonus harian   20 → 30 koin, ditambah +50 koin tiap login beruntun hari ke-7 (streak koin sendiri, terpisah dari EXP)
--   selesai episode 2 → 5 koin, batas harian 40 → 75 (15 episode)
--   chat (+1, maks 10/hari) & komentar (+3, maks 30/hari) tidak diubah
-- Perkiraan 14 hari: ringan (login + 2 episode/hari) ±660 · sedang (login + 4 episode + chat) ±870 · batas atas harian 145.
-- Jalankan sekali di SQL Editor Supabase. Aman diulang.

alter table public.nn_wallet add column if not exists daily_streak int not null default 0;

create or replace function public.nn_coin_daily()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v_today date := (now() at time zone 'Asia/Jakarta')::date; w public.nn_wallet; v_streak int; v_add int;
begin
  if uid is null then raise exception 'login'; end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select * into w from public.nn_wallet where user_id = uid for update;
  if w.daily_at = v_today then return json_build_object('ok', false, 'error', 'Bonus hari ini sudah diambil.', 'coins', w.coins); end if;
  v_streak := case when w.daily_at = v_today - 1 then w.daily_streak + 1 else 1 end;
  v_add := 30 + case when v_streak % 7 = 0 then 50 else 0 end;
  update public.nn_wallet set coins = coins + v_add, daily_at = v_today, daily_streak = v_streak where user_id = uid returning coins into w.coins;
  insert into public.nn_coin_log (user_id, kind, amount) values (uid, 'daily', v_add);
  return json_build_object('ok', true, 'coins', w.coins, 'added', v_add, 'streak', v_streak);
end;
$$;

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
  if gained > 0 then coin := public.nn_coin_add(uid, 'episode', 5, 75); end if;
  return json_build_object('ok', true, 'gained', gained, 'coins', case when coin then 5 else 0 end);
end;
$$;
