-- GABUNGAN nn-topup-2.sql + nn-topup-id.sql: jalankan SATU KALI di SQL Editor (setelah nn-trakteer-frame.sql).
-- Isi: kurs baru (Rp5.000 = 1.000 koin), 2 penyedia (saweria/trakteer), ID top up tetap per akun.
drop function if exists public.nn_topup_credit(text, text, numeric, jsonb);
drop function if exists public.nn_topup_credit(text, text, numeric, jsonb, text);

-- ID top up tetap per akun (satu akun = satu email = satu ID). Ditempel di kolom Pesan Saweria/Trakteer tiap top up; tidak habis dan boleh dipakai berulang.
-- Jalankan SETELAH nn-topup-2.sql.
create table if not exists public.nn_topup_id (
  user_id uuid primary key references auth.users (id) on delete cascade,
  code text not null unique,
  created_at timestamptz not null default now()
);
alter table public.nn_topup_id enable row level security;
revoke all on table public.nn_topup_id from anon, authenticated;

create or replace function public.nn_topup_my_id()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v_code text; v_try int := 0;
begin
  if uid is null then raise exception 'login'; end if;
  select code into v_code from public.nn_topup_id where user_id = uid;
  if v_code is not null then return json_build_object('ok', true, 'code', v_code); end if;
  loop
    v_code := 'TU-' || upper(substr(md5(random()::text || clock_timestamp()::text || uid::text), 1, 8));
    begin
      insert into public.nn_topup_id (user_id, code) values (uid, v_code);
      return json_build_object('ok', true, 'code', v_code);
    exception when unique_violation then
      select code into v_code from public.nn_topup_id where user_id = uid;
      if v_code is not null then return json_build_object('ok', true, 'code', v_code); end if;
      v_try := v_try + 1; if v_try > 5 then raise; end if;
    end;
  end loop;
end;
$$;
revoke all on function public.nn_topup_my_id() from public, anon;
grant execute on function public.nn_topup_my_id() to authenticated;

-- Kredit koin: kenali akun dari ID tetap (cadangan: kode sekali pakai lama). Kurs sama dengan nn-topup-2.sql.
create or replace function public.nn_topup_credit(p_tx text, p_code text, p_price numeric, p_raw jsonb default null, p_provider text default 'trakteer')
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_coins int; v_total int; v_pro boolean := false; v_legacy boolean := false; v_tail text := nullif(right(btrim(coalesce(p_code, '')), 4), '');
begin
  if coalesce(btrim(p_tx), '') = '' then return json_build_object('ok', false, 'error', 'tx kosong'); end if;
  if exists (select 1 from public.nn_topup where tx = p_tx) then return json_build_object('ok', true, 'dup', true); end if;
  if p_provider = 'saweria' then
    v_coins := floor(coalesce(p_price, 0) / 5)::int;
  else
    v_coins := floor(coalesce(p_price, 0) / 1000)::int * 200;
  end if;
  if coalesce(btrim(p_code), '') <> '' then
    select user_id into v_uid from public.nn_topup_id where code = upper(btrim(p_code));          -- ID tetap per akun
    if v_uid is null then                                                                        -- kode sekali pakai lama (masih berlaku 3 hari)
      select user_id into v_uid from public.nn_topup_code
        where code = upper(btrim(p_code)) and used_at is null and expires_at > now() for update;
      v_legacy := v_uid is not null;
    end if;
  end if;
  if v_uid is null then
    insert into public.nn_topup (tx, code_tail, price, coins, status, raw) values (p_tx, v_tail, coalesce(p_price, 0), v_coins, 'unmatched', p_raw);
    return json_build_object('ok', true, 'status', 'unmatched');
  end if;
  if v_coins <= 0 then
    insert into public.nn_topup (tx, user_id, code_tail, price, coins, status, raw) values (p_tx, v_uid, v_tail, coalesce(p_price, 0), 0, 'toosmall', p_raw);
    return json_build_object('ok', true, 'status', 'toosmall');
  end if;
  if v_legacy then update public.nn_topup_code set used_at = now() where code = upper(btrim(p_code)); end if;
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
revoke all on function public.nn_topup_credit(text, text, numeric, jsonb, text) from public, anon, authenticated;
grant execute on function public.nn_topup_credit(text, text, numeric, jsonb, text) to service_role;
