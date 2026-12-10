-- NinoNime · EXP & koin menonton berjenjang + anti-curang. Satu EXP dengan Ninokuu (profiles.exp, exp_log).
-- Jalankan sekali di Supabase SQL editor (aman diulang). Tidak mengubah fungsi Ninokuu.
-- JANGAN dijalankan sebelum disetujui pemilik. Level tidak disimpan di database (dihitung dari profiles.exp di aplikasi), jadi tidak ada recalculate.
--
-- Aturan (batas harian sejak 00.00 WIB, dicek di server):
--   Menonton video   +5 EXP per menit putar nyata · maks 90 menit/hari (450 EXP) · jeda minimal 50 detik antar menit
--                    Setelah menit ke-90, menit tetap DICATAT di nn_watch_log.minutes (EXP 0) supaya syarat 70% durasi untuk "Selesai" tetap bisa terpenuhi.
--   Selesai menonton berjenjang menurut DURASI video:
--       < 35 menit        +10 EXP  +5 koin   (Anime/Donghua)
--       35–75 menit       +25 EXP  +12 koin  (Drama/Spesial)
--       > 75 menit        +50 EXP  +25 koin  (Film/Movie)
--     Plafon harian hadiah selesai: 200 EXP & 100 koin. Sekali per episode/film.
--     Anti-curang: durasi 5 menit–6 jam · posisi ≥ 85% durasi · menit aktif (semua hari) ≥ 70% durasi.
--   Like episode, login harian: tidak berubah.

-- ---------- 1. Pembantu: beri EXP dengan plafon JUMLAH EXP per hari (bukan jumlah baris) ----------
create or replace function public.nn_exp_give_sum(p_uid uuid, p_kind text, p_amount int, p_cap_sum int, p_once text, p_note text)
returns int language plpgsql security definer set search_path = public as $$
declare used int; give int; day_start timestamptz := (public.wib_today()::timestamp) at time zone 'Asia/Jakarta';
begin
  perform pg_advisory_xact_lock(hashtext('exp:' || p_uid::text));
  select coalesce(sum(amount), 0) into used from public.exp_log where user_id = p_uid and kind = p_kind and created_at >= day_start;
  give := least(p_amount, p_cap_sum - used);
  if give <= 0 then return 0; end if;                      -- plafon penuh: kunci "sekali per episode" TIDAK dipakai, bisa diklaim hari lain
  if p_once is not null then
    insert into public.exp_once (user_id, k) values (p_uid, left(p_once, 400)) on conflict do nothing;
    if not found then return 0; end if;
  end if;
  return public.add_exp(p_uid, p_kind, give, p_note);
end;
$$;
revoke all on function public.nn_exp_give_sum(uuid, text, int, int, text, text) from public, anon, authenticated;

-- ---------- 2. Menonton: batas 60 → 90 menit/hari. Menit selalu dicatat, EXP berhenti di menit ke-90 ----------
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
  -- menit SELALU bertambah (dipakai syarat 70% di nn_episode_done), walau batas EXP harian sudah tercapai
  insert into public.nn_watch_log as t (user_id, anime_id, episode, day, title, cover, genres, minutes)
  values (uid, p_anime, p_episode, today, left(coalesce(p_title, ''), 200), left(coalesce(p_cover, ''), 500), left(coalesce(p_genres, ''), 200), 1)
  on conflict (user_id, anime_id, episode, day) do update
    set minutes = t.minutes + 1, updated_at = now(),
        title = case when excluded.title <> '' then excluded.title else t.title end,
        cover = case when excluded.cover <> '' then excluded.cover else t.cover end,
        genres = case when excluded.genres <> '' then excluded.genres else t.genres end
  returning * into w;
  if used < 90 then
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
  return json_build_object('ok', true, 'gained', gained, 'used', least(used + (gained / 5), 90), 'cap', 90);
end;
$$;

-- ---------- 3. Selesai menonton: hadiah menurut durasi + validasi server ----------
-- Fungsi lama (5 parameter) dibiarkan agar APK lama tidak error; setelah sebagian besar pengguna memperbarui, matikan dengan:
--   drop function if exists public.nn_episode_done(bigint, int, text, text, text);
create or replace function public.nn_episode_done(
  p_anime bigint, p_episode int, p_title text, p_cover text, p_genres text, p_duration_sec int, p_pos_sec int)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); today date := public.wib_today(); m int; gained int; r_exp int; r_coin int; tier text;
  c_used int; c_give int; coin_ok boolean := false;
begin
  if uid is null then raise exception 'login'; end if;
  if p_duration_sec is null or p_pos_sec is null or p_duration_sec < 300 or p_duration_sec > 21600 then
    return json_build_object('ok', false, 'gained', 0, 'error', 'durasi tidak valid');
  end if;
  if p_pos_sec < p_duration_sec * 0.85 or p_pos_sec > p_duration_sec * 1.05 then
    return json_build_object('ok', false, 'gained', 0, 'error', 'belum sampai akhir');
  end if;
  select coalesce(sum(minutes), 0) into m from public.nn_watch_log where user_id = uid and anime_id = p_anime and episode = p_episode;
  if m * 60 < p_duration_sec * 0.7 then
    return json_build_object('ok', false, 'gained', 0, 'error', 'belum cukup ditonton');
  end if;
  if p_duration_sec < 35 * 60 then r_exp := 10; r_coin := 5; tier := 'pendek';
  elsif p_duration_sec <= 75 * 60 then r_exp := 25; r_coin := 12; tier := 'sedang';
  else r_exp := 50; r_coin := 25; tier := 'panjang';
  end if;
  insert into public.nn_watch_log as t (user_id, anime_id, episode, day, title, cover, genres, finished)
  values (uid, p_anime, p_episode, today, left(coalesce(p_title, ''), 200), left(coalesce(p_cover, ''), 500), left(coalesce(p_genres, ''), 200), true)
  on conflict (user_id, anime_id, episode, day) do update set finished = true, updated_at = now(),
    genres = case when excluded.genres <> '' then excluded.genres else t.genres end;
  gained := public.nn_exp_give_sum(uid, 'nn_episode', r_exp, 200, 'nnep:' || p_anime || ':' || p_episode,
    concat_ws(' · ', nullif(left(coalesce(p_title, ''), 200), ''), 'Eps ' || p_episode, 'selesai ditonton'));
  if gained > 0 then
    select coalesce(sum(amount), 0) into c_used from public.nn_coin_log where user_id = uid and day = (now() at time zone 'Asia/Jakarta')::date and kind = 'episode';
    c_give := least(r_coin, 100 - c_used);
    if c_give > 0 then coin_ok := public.nn_coin_add(uid, 'episode', c_give, 100); end if;
  end if;
  return json_build_object('ok', true, 'gained', gained, 'coins', case when coin_ok then c_give else 0 end, 'tier', tier);
end;
$$;
revoke all on function public.nn_episode_done(bigint, int, text, text, text, int, int) from public, anon;
grant execute on function public.nn_episode_done(bigint, int, text, text, text, int, int) to authenticated;

-- ---------- 4. Progres hari ini: menonton 90 menit; "episode" kini = EXP hadiah selesai (plafon 200), tambah koin (plafon 100) ----------
create or replace function public.nn_exp_today()
returns json language plpgsql stable security definer set search_path = public as $$
declare uid uuid := auth.uid(); today date := public.wib_today(); day_start timestamptz := (public.wib_today()::timestamp) at time zone 'Asia/Jakarta';
begin
  if uid is null then return null; end if;
  return json_build_object(
    'watch', (select coalesce(sum(exp_min), 0) from public.nn_watch_log where user_id = uid and day = today), 'watch_cap', 90,
    'episode', (select coalesce(sum(amount), 0) from public.exp_log where user_id = uid and kind = 'nn_episode' and created_at >= day_start), 'episode_cap', 200,
    'coin', (select coalesce(sum(amount), 0) from public.nn_coin_log where user_id = uid and day = (now() at time zone 'Asia/Jakarta')::date and kind = 'episode'), 'coin_cap', 100,
    'like', (select count(*) from public.exp_log where user_id = uid and kind = 'nn_like_ep' and created_at >= day_start), 'like_cap', 30,
    'daily', public.daily_status());
end;
$$;
