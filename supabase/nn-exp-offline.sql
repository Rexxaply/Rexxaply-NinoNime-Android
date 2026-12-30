-- NinoNime · EXP menonton offline (dari Unduhan) yang dikirim belakangan. Kiriman tertunda dibatasi per 7 hari supaya tanggalnya tidak bisa dimundurkan untuk menambah EXP.
-- Jalankan setelah nn-exp.sql dan nn-exp-tier.sql. Aman diulang. Menambah 3 kolom di nn_watch_state dan satu fungsi.
--
-- Aturannya sama dengan menonton online:
--   +5 EXP per menit putar nyata · maks 90 menit per hari (WIB), dihitung pada HARI MENONTONNYA dan digabung dengan menit online hari itu
--   jeda minimal 50 detik antar menit, juga terhadap menit online terakhir (menit yang sebenarnya sudah sampai tidak dihitung dua kali)
--   "Selesai menonton" tetap lewat nn_episode_done (sekali per episode, plafon harian, syarat 85% dan 70%)
-- Tambahan untuk kiriman tertunda:
--   satu paket (id) hanya dihitung sekali, jadi kirim ulang aman · paling lama 7 hari ke belakang · tidak lebih tua dari akunnya
--   jam HP yang meleset dibetulkan dengan selisih p_now terhadap jam server
--
-- p_items = [{ id, a: anime, e: episode, t: judul, c: sampul, g: genre, at: [detik epoch jam HP, ...] }], p_now = detik epoch jam HP

alter table public.nn_watch_state
  add column if not exists off_at timestamptz not null default 'epoch',
  add column if not exists off_min int not null default 0,
  add column if not exists off_exp int not null default 0;

create or replace function public.nn_watch_offline(p_items jsonb, p_now bigint)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); s_now bigint := extract(epoch from now())::bigint; shift bigint; lo bigint; last bigint;
  fresh int[] := '{}'; it record; r record; w public.nn_watch_log; used int; mins int; n int; give int; tot int; v_note text; v_log bigint;
  gained int := 0; counted int := 0; newest bigint := 0; b_min int; b_exp int;
begin
  if uid is null then raise exception 'login'; end if;
  if p_now is null or jsonb_typeof(p_items) is distinct from 'array' or jsonb_array_length(p_items) > 50 then raise exception 'isi tidak valid'; end if;
  shift := s_now - p_now;
  perform pg_advisory_xact_lock(hashtext('exp:' || uid::text));
  insert into public.nn_watch_state (user_id) values (uid) on conflict do nothing;
  select extract(epoch from last_tick)::bigint into last from public.nn_watch_state where user_id = uid for update;
  select greatest(s_now - 7 * 86400, extract(epoch from u.created_at)::bigint) into lo from auth.users u where u.id = uid;
  lo := coalesce(lo, s_now - 7 * 86400);
  -- jatah kiriman tertunda per 7 hari: 900 menit tercatat, 270 menit ber-EXP untuk hari yang sudah lewat, 500 paket
  update public.nn_watch_state set off_at = now(), off_min = 0, off_exp = 0 where user_id = uid and off_at <= now() - interval '7 days';
  select off_min, off_exp into b_min, b_exp from public.nn_watch_state where user_id = uid;
  delete from public.exp_once where user_id = uid and k like 'nnoff:%' and created_at < now() - interval '8 days';
  if b_min >= 900 or (select count(*) from public.exp_once where user_id = uid and k like 'nnoff:%') >= 500 then
    return json_build_object('ok', false, 'gained', 0, 'minutes', 0, 'error', 'jatah kiriman offline habis');
  end if;

  -- 1. Paket yang id-nya sudah pernah diterima dilewati
  for it in select t.ord::int as ord, t.v from jsonb_array_elements(p_items) with ordinality t(v, ord) loop
    continue when coalesce(length(it.v ->> 'id'), 0) not between 8 and 64
      or jsonb_typeof(it.v -> 'at') is distinct from 'array' or jsonb_array_length(it.v -> 'at') not between 1 and 400
      or coalesce((it.v ->> 'a')::bigint, 0) <= 0 or coalesce((it.v ->> 'e')::int, -1) < 0;
    insert into public.exp_once (user_id, k) values (uid, 'nnoff:' || (it.v ->> 'id')) on conflict do nothing;
    if found then fresh := fresh || it.ord; end if;
  end loop;

  -- 2. Menit yang sah, dikelompokkan per paket dan hari menontonnya
  for r in
    with raw as (
      select i.ord::int as ord, m.x::bigint + shift as t
      from jsonb_array_elements(p_items) with ordinality i(v, ord), jsonb_array_elements_text(i.v -> 'at') m(x)
      where i.ord = any(fresh)
    ), gaps as (
      select ord, t, t - lag(t) over (order by t) as gap from raw where t between lo and s_now and abs(t - last) >= 50
    )
    select g.ord, (to_timestamp(g.t) at time zone 'Asia/Jakarta')::date as day, count(*)::int as c, max(g.t) as t from gaps g
    where g.gap is null or g.gap >= 50 group by 1, 2 order by 2, 1
  loop
    select v into it from jsonb_array_elements(p_items) with ordinality t(v, ord) where t.ord = r.ord;
    select coalesce(sum(exp_min), 0), coalesce(sum(minutes), 0) into used, mins from public.nn_watch_log where user_id = uid and day = r.day;
    n := least(r.c, 1440 - mins, 900 - b_min);
    continue when n <= 0;
    insert into public.nn_watch_log as t (user_id, anime_id, episode, day, title, cover, genres, minutes)
    values (uid, (it.v ->> 'a')::bigint, (it.v ->> 'e')::int, r.day, left(coalesce(it.v ->> 't', ''), 200), left(coalesce(it.v ->> 'c', ''), 500), left(coalesce(it.v ->> 'g', ''), 200), n)
    on conflict (user_id, anime_id, episode, day) do update
      set minutes = t.minutes + n, updated_at = now(),
          title = case when excluded.title <> '' then excluded.title else t.title end,
          cover = case when excluded.cover <> '' then excluded.cover else t.cover end,
          genres = case when excluded.genres <> '' then excluded.genres else t.genres end
    returning * into w;
    counted := counted + n; b_min := b_min + n;
    newest := greatest(newest, r.t);
    give := least(n, 90 - used, case when r.day < public.wib_today() then 270 - b_exp else 90 end);
    continue when give <= 0;
    update public.profiles set exp = least(exp + give * 5, 1000000) where id = uid returning exp into tot;
    continue when tot is null;
    gained := gained + give * 5;
    if r.day < public.wib_today() then b_exp := b_exp + give; end if;
    v_note := concat_ws(' · ', nullif(w.title, ''), 'Eps ' || w.episode, 'menonton ' || (w.exp_min + give) || ' menit');
    v_log := w.log_id;
    if v_log is not null and exists (select 1 from public.exp_log l where l.id = v_log and l.user_id = uid) then
      update public.exp_log l set amount = l.amount + give * 5, total_after = tot, note = v_note, created_at = now() where l.id = v_log;
    else
      insert into public.exp_log (user_id, kind, amount, total_after, note) values (uid, 'nn_watch', give * 5, tot, v_note) returning id into v_log;
    end if;
    update public.nn_watch_log set exp_min = exp_min + give, log_id = v_log
      where user_id = uid and anime_id = w.anime_id and episode = w.episode and day = r.day;
  end loop;
  update public.nn_watch_state set last_tick = greatest(last_tick, to_timestamp(newest)), off_min = b_min, off_exp = b_exp where user_id = uid;
  return json_build_object('ok', true, 'gained', gained, 'minutes', counted);
end;
$$;
revoke all on function public.nn_watch_offline(jsonb, bigint) from public, anon;
grant execute on function public.nn_watch_offline(jsonb, bigint) to authenticated;

-- supaya fungsi barunya langsung dikenali API
notify pgrst, 'reload schema';
