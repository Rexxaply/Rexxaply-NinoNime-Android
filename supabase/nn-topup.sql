-- Top up koin lewat Trakteer: Rp1.000 = 100 koin (hanya kelipatan Rp1.000; sisa di bawahnya dibulatkan ke bawah).
-- Alur: di aplikasi pengguna membuat KODE TOP UP sekali pakai (TU-XXXXXXXX), menyalinnya, lalu menempelnya di pesan hadiah Trakteer
-- → Trakteer memanggil Edge Function `trakteer-webhook` → nn_topup_credit (hanya service_role) mencari akun dari kode → koin masuk,
-- kode ditandai terpakai. Kode berlaku 3 hari; satu transaksi hanya dihitung sekali.
-- Jalankan sekali di SQL Editor Supabase. Aman diulang.

create table if not exists public.nn_topup (
  tx text primary key,                 -- transaction_id Trakteer (mencegah dobel)
  user_id uuid references auth.users (id) on delete set null,
  price numeric not null default 0,
  coins int not null default 0,
  status text not null,                -- ok | unmatched | toosmall
  raw jsonb,
  created_at timestamptz not null default now()
);
alter table public.nn_topup add column if not exists code_tail text;     -- 4 karakter terakhir kode (kode utuh tidak disimpan di log)
alter table public.nn_topup enable row level security;

create table if not exists public.nn_topup_code (
  code text primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default (now() + interval '3 days'),
  used_at timestamptz
);
create index if not exists nn_topup_code_user on public.nn_topup_code (user_id, created_at desc);
alter table public.nn_topup_code enable row level security;
revoke all on table public.nn_topup_code from anon, authenticated;

-- Pengguna meminta kode: memakai kode lama yang belum terpakai & belum kedaluwarsa; maks. 10 kode baru per hari.
create or replace function public.nn_topup_new_code()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v_code text; v_try int := 0;
begin
  if uid is null then raise exception 'login'; end if;
  select code into v_code from public.nn_topup_code where user_id = uid and used_at is null and expires_at > now() order by created_at desc limit 1;
  if v_code is not null then return json_build_object('ok', true, 'code', v_code); end if;
  if (select count(*) from public.nn_topup_code where user_id = uid and created_at > now() - interval '1 day') >= 10 then
    return json_build_object('ok', false, 'error', 'Terlalu banyak kode hari ini. Coba lagi besok.');
  end if;
  loop
    v_code := 'TU-' || upper(substr(md5(random()::text || clock_timestamp()::text || uid::text), 1, 8));
    begin
      insert into public.nn_topup_code (code, user_id) values (v_code, uid);
      return json_build_object('ok', true, 'code', v_code);
    exception when unique_violation then
      v_try := v_try + 1; if v_try > 5 then raise; end if;
    end;
  end loop;
end;
$$;
revoke all on function public.nn_topup_new_code() from public, anon;
grant execute on function public.nn_topup_new_code() to authenticated;
revoke all on table public.nn_topup from anon, authenticated;

create or replace function public.nn_topup_credit(p_tx text, p_code text, p_price numeric, p_raw jsonb default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_coins int; v_total int; v_tail text := nullif(right(btrim(coalesce(p_code, '')), 4), '');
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
  insert into public.nn_topup (tx, user_id, code_tail, price, coins, status, raw) values (p_tx, v_uid, v_tail, p_price, v_coins, 'ok', p_raw);
  return json_build_object('ok', true, 'status', 'ok', 'coins_added', v_coins, 'coins', v_total);
end;
$$;
revoke all on function public.nn_topup_credit(text, text, numeric, jsonb) from public, anon, authenticated;
grant execute on function public.nn_topup_credit(text, text, numeric, jsonb) to service_role;

-- Memeriksa top up yang tidak cocok (kode salah/kosong/kedaluwarsa/sudah terpakai) lalu memberi koin manual dengan nn_coin_grant:
--   select tx, code_tail, price, coins, created_at, raw->>'supporter_name' as pengirim from public.nn_topup where status = 'unmatched' order by created_at desc;
