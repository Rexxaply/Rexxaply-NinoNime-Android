-- Bingkai premium otomatis untuk pendukung Trakteer: SATU top up >= Rp20.000 membuka SEMUA bingkai premium selama 30 hari.
-- Top up berikutnya (>= Rp20.000) saat masih aktif menambah 30 hari lagi. Setelah habis, bingkai terkunci lagi dan bingkai yang dipakai
-- kembali ke bingkai rank. Bingkai premium yang diberikan manual (nn_frame_grant) tidak punya batas waktu dan tidak ikut terkunci.
-- Jalankan SESUDAH nn-profil.sql, nn-frame-pilih.sql, nn-frame-sovereign.sql, nn-frame-dev.sql, dan nn-topup.sql. Aman diulang.

alter table public.nn_frame_owned add column if not exists expires_at timestamptz;   -- null = permanen

-- Menghapus kepemilikan yang sudah habis dan mengembalikan bingkai terpasang ke rank.
create or replace function public.nn_frame_expire()
returns void language plpgsql security definer set search_path = public as $$
begin
  with d as (delete from public.nn_frame_owned where expires_at is not null and expires_at <= now() returning user_id, frame_id)
  update public.nn_wallet w set frame = 'rank' from d where w.user_id = d.user_id and w.frame = d.frame_id;
end;
$$;
revoke all on function public.nn_frame_expire() from public, anon, authenticated;

create or replace function public.nn_wallet_get()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); w public.nn_wallet; adm boolean;
begin
  if uid is null then raise exception 'login'; end if;
  adm := public.nn_is_admin();
  perform public.nn_frame_expire();
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select * into w from public.nn_wallet where user_id = uid;
  if not adm and w.frame <> 'rank' and w.frame !~ '^rank:[1-8]$' and not exists (select 1 from public.nn_frame_owned o where o.user_id = uid and o.frame_id = w.frame) then
    update public.nn_wallet set frame = 'rank' where user_id = uid; w.frame := 'rank';
  end if;
  return json_build_object(
    'coins', w.coins, 'frame', w.frame,
    'daily_ready', coalesce(w.daily_at, date '2000-01-01') < (now() at time zone 'Asia/Jakarta')::date,
    'premium_until', (select max(o.expires_at) from public.nn_frame_owned o where o.user_id = uid and o.expires_at is not null),
    'owned', case when adm then coalesce((select json_agg(s.id order by s.sort) from public.nn_frame_shop s), '[]'::json)
                  else coalesce((select json_agg(o.frame_id) from public.nn_frame_owned o where o.user_id = uid), '[]'::json) end,
    'shop', coalesce((select json_agg(json_build_object('id', s.id, 'name', s.name, 'price', s.price, 'premium', s.premium) order by s.sort) from public.nn_frame_shop s), '[]'::json));
end;
$$;

create or replace function public.nn_frame_set(p_id text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); adm boolean;
begin
  if uid is null then raise exception 'login'; end if;
  adm := public.nn_is_admin();
  perform public.nn_frame_expire();
  if p_id <> 'rank' and p_id !~ '^rank:[1-8]$' then
    if adm then
      if not exists (select 1 from public.nn_frame_shop where id = p_id) then return json_build_object('ok', false, 'error', 'Bingkai tidak ada.'); end if;
    elsif not exists (select 1 from public.nn_frame_owned where user_id = uid and frame_id = p_id) then
      return json_build_object('ok', false, 'error', 'Kamu belum punya bingkai ini.');
    end if;
  end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  update public.nn_wallet set frame = p_id where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

-- Top up: koin seperti biasa; bila satu transaksi >= Rp20.000, semua bingkai premium dibuka/diperpanjang 30 hari.
create or replace function public.nn_topup_credit(p_tx text, p_code text, p_price numeric, p_raw jsonb default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_coins int; v_total int; v_pro boolean := false; v_tail text := nullif(right(btrim(coalesce(p_code, '')), 4), '');
begin
  if coalesce(btrim(p_tx), '') = '' then return json_build_object('ok', false, 'error', 'tx kosong'); end if;
  if exists (select 1 from public.nn_topup where tx = p_tx) then return json_build_object('ok', true, 'dup', true); end if;
  v_coins := floor(coalesce(p_price, 0) / 1000)::int * 100;
  if coalesce(btrim(p_code), '') <> '' then
    select user_id into v_uid from public.nn_topup_code
      where code = upper(btrim(p_code)) and used_at is null and expires_at > now() for update;
  end if;
  if v_uid is null then
    insert into public.nn_topup (tx, code_tail, price, coins, status, raw) values (p_tx, v_tail, coalesce(p_price, 0), v_coins, 'unmatched', p_raw);
    return json_build_object('ok', true, 'status', 'unmatched');
  end if;
  if v_coins <= 0 then
    insert into public.nn_topup (tx, user_id, code_tail, price, coins, status, raw) values (p_tx, v_uid, v_tail, coalesce(p_price, 0), 0, 'toosmall', p_raw);
    return json_build_object('ok', true, 'status', 'toosmall');
  end if;
  update public.nn_topup_code set used_at = now() where code = upper(btrim(p_code));
  insert into public.nn_wallet (user_id) values (v_uid) on conflict do nothing;
  update public.nn_wallet set coins = coins + v_coins where user_id = v_uid returning coins into v_total;
  insert into public.nn_coin_log (user_id, kind, amount) values (v_uid, 'topup', v_coins);
  if p_price >= 20000 then
    insert into public.nn_frame_owned (user_id, frame_id, source, expires_at)
      select v_uid, s.id, 'trakteer', now() + interval '30 days' from public.nn_frame_shop s where s.premium
    on conflict (user_id, frame_id) do update set expires_at = case
      when public.nn_frame_owned.expires_at is null then null
      else greatest(public.nn_frame_owned.expires_at, now()) + interval '30 days' end;
    v_pro := true;
  end if;
  insert into public.nn_topup (tx, user_id, code_tail, price, coins, status, raw) values (p_tx, v_uid, v_tail, p_price, v_coins, 'ok', p_raw);
  return json_build_object('ok', true, 'status', 'ok', 'coins_added', v_coins, 'coins', v_total, 'premium', v_pro);
end;
$$;
revoke all on function public.nn_topup_credit(text, text, numeric, jsonb) from public, anon, authenticated;
grant execute on function public.nn_topup_credit(text, text, numeric, jsonb) to service_role;

-- Penguncian berkala tiap jam (agar bingkai orang lain juga kembali ke rank walau pemiliknya tidak membuka aplikasi).
-- Bila ekstensi pg_cron belum aktif, lewati saja: penguncian tetap terjadi saat pemilik membuka aplikasi.
do $$
begin
  create extension if not exists pg_cron;
  perform cron.unschedule(jobid) from cron.job where jobname = 'nn_frame_expire';
  perform cron.schedule('nn_frame_expire', '7 * * * *', 'select public.nn_frame_expire()');
exception when others then
  raise notice 'pg_cron tidak aktif, dilewati: %', sqlerrm;
end $$;
