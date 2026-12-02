-- =====================================================================
-- NinoNime · Profil: ganti username, koin & bingkai avatar (rank / toko / pendukung Trakteer)
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh schema.sql web NinoNime, nn-chat.sql, nn-social.sql, nn-dev.sql.
-- =====================================================================

-- ---------- 1. Ganti username (dipakai untuk masuk) ----------
alter table public.nn_profiles add column if not exists username_changed_at timestamptz;

create or replace function public.nn_change_username(p_username text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); u text := lower(btrim(coalesce(p_username, ''))); cur text; ch timestamptz;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if u !~ '^[a-z][a-z0-9_.]{2,19}$' then
    return json_build_object('ok', false, 'error', 'Username 3–20 karakter: huruf kecil, angka, titik, atau garis bawah; diawali huruf.');
  end if;
  select username, username_changed_at into cur, ch from public.nn_profiles where user_id = uid;
  if cur is null then return json_build_object('ok', false, 'error', 'Username belum terhubung ke akunmu. Keluar lalu masuk lagi.'); end if;
  if lower(cur) = u then return json_build_object('ok', true, 'username', cur); end if;
  if ch is not null and ch > now() - interval '7 days' and not public.nn_is_admin() then
    return json_build_object('ok', false, 'error', 'Username hanya bisa diganti sekali tiap 7 hari.');
  end if;
  if exists (select 1 from public.nn_profiles p where lower(p.username) = u and p.user_id is distinct from uid and (p.user_id is not null or p.reserved_until > now())) then
    return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
  end if;
  delete from public.nn_profiles where user_id is null and lower(username) = u;
  begin
    update public.nn_profiles set username = u, username_changed_at = now() where user_id = uid;
  exception when unique_violation then
    return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
  end;
  return json_build_object('ok', true, 'username', u);
end;
$$;

-- ---------- 2. Koin & bingkai ----------
create table if not exists public.nn_wallet (
  user_id uuid primary key references auth.users (id) on delete cascade,
  coins int not null default 0 check (coins >= 0),
  daily_at date,
  frame text not null default 'rank'
);
create table if not exists public.nn_coin_log (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  kind text not null,
  amount int not null,
  day date not null default ((now() at time zone 'Asia/Jakarta')::date),
  created_at timestamptz not null default now()
);
create index if not exists nn_coin_log_idx on public.nn_coin_log (user_id, day, kind);
create table if not exists public.nn_frame_shop (
  id text primary key,
  name text not null,
  price int,
  premium boolean not null default false,
  sort int not null default 0
);
create table if not exists public.nn_frame_owned (
  user_id uuid not null references auth.users (id) on delete cascade,
  frame_id text not null references public.nn_frame_shop (id) on delete cascade,
  source text not null default 'coin',
  created_at timestamptz not null default now(),
  primary key (user_id, frame_id)
);
alter table public.nn_wallet enable row level security;
alter table public.nn_coin_log enable row level security;
alter table public.nn_frame_shop enable row level security;
alter table public.nn_frame_owned enable row level security;
revoke all on table public.nn_wallet, public.nn_coin_log, public.nn_frame_shop, public.nn_frame_owned from anon, authenticated;

-- katalog bingkai: bisa diubah harganya di sini; gambar bingkai ada di aplikasi (kunci = id)
insert into public.nn_frame_shop (id, name, price, premium, sort) values
  ('aurora', 'Aurora', 150, false, 1),
  ('sakura', 'Sakura', 250, false, 2),
  ('api', 'Api Biru', 400, false, 3),
  ('kristal', 'Kristal', 600, false, 4),
  ('emas', 'Emas Kerajaan', null, true, 5),
  ('galaksi', 'Galaksi', null, true, 6)
on conflict (id) do update set name = excluded.name, price = excluded.price, premium = excluded.premium, sort = excluded.sort;

-- tambah koin dengan batas harian per jenis (khusus server; tidak bisa dipanggil pengguna)
create or replace function public.nn_coin_add(p_user uuid, p_kind text, p_amount int, p_cap int)
returns boolean language plpgsql security definer set search_path = public as $$
declare v_today date := (now() at time zone 'Asia/Jakarta')::date; v_sum int;
begin
  insert into public.nn_wallet (user_id) values (p_user) on conflict do nothing;
  select coalesce(sum(amount), 0) into v_sum from public.nn_coin_log where user_id = p_user and day = v_today and kind = p_kind;
  if v_sum + p_amount > p_cap then return false; end if;
  update public.nn_wallet set coins = coins + p_amount where user_id = p_user;
  insert into public.nn_coin_log (user_id, kind, amount) values (p_user, p_kind, p_amount);
  return true;
end;
$$;
revoke all on function public.nn_coin_add(uuid, text, int, int) from public, anon, authenticated;

-- koin dari aktivitas: chat +1 (maks 10/hari), komentar +3 (maks 30/hari)
create or replace function public.nn_coin_on_chat() returns trigger language plpgsql security definer set search_path = public as $$
begin perform public.nn_coin_add(new.user_id, 'chat', 1, 10); return new; end;
$$;
create or replace function public.nn_coin_on_comment() returns trigger language plpgsql security definer set search_path = public as $$
begin perform public.nn_coin_add(new.user_id, 'comment', 3, 30); return new; end;
$$;
revoke all on function public.nn_coin_on_chat(), public.nn_coin_on_comment() from public, anon, authenticated;
drop trigger if exists nn_coin_chat on public.nn_chat;
create trigger nn_coin_chat after insert on public.nn_chat for each row execute function public.nn_coin_on_chat();
drop trigger if exists nn_coin_comment on public.nn_comments;
create trigger nn_coin_comment after insert on public.nn_comments for each row execute function public.nn_coin_on_comment();

-- isi dompet: { coins, frame, daily_ready, owned:[id], shop:[{id,name,price,premium}] }
create or replace function public.nn_wallet_get()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); w public.nn_wallet;
begin
  if uid is null then raise exception 'login'; end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select * into w from public.nn_wallet where user_id = uid;
  -- bingkai yang tidak dimiliki lagi (dicabut) kembali ke bingkai rank
  if w.frame <> 'rank' and not exists (select 1 from public.nn_frame_owned o where o.user_id = uid and o.frame_id = w.frame) then
    update public.nn_wallet set frame = 'rank' where user_id = uid; w.frame := 'rank';
  end if;
  return json_build_object(
    'coins', w.coins, 'frame', w.frame,
    'daily_ready', coalesce(w.daily_at, date '2000-01-01') < (now() at time zone 'Asia/Jakarta')::date,
    'owned', coalesce((select json_agg(o.frame_id) from public.nn_frame_owned o where o.user_id = uid), '[]'::json),
    'shop', coalesce((select json_agg(json_build_object('id', s.id, 'name', s.name, 'price', s.price, 'premium', s.premium) order by s.sort) from public.nn_frame_shop s), '[]'::json));
end;
$$;

-- bonus harian +20 koin
create or replace function public.nn_coin_daily()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v_today date := (now() at time zone 'Asia/Jakarta')::date; w public.nn_wallet;
begin
  if uid is null then raise exception 'login'; end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select * into w from public.nn_wallet where user_id = uid for update;
  if w.daily_at = v_today then return json_build_object('ok', false, 'error', 'Bonus hari ini sudah diambil.', 'coins', w.coins); end if;
  update public.nn_wallet set coins = coins + 20, daily_at = v_today where user_id = uid returning coins into w.coins;
  insert into public.nn_coin_log (user_id, kind, amount) values (uid, 'daily', 20);
  return json_build_object('ok', true, 'coins', w.coins);
end;
$$;

create or replace function public.nn_frame_buy(p_id text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); s public.nn_frame_shop; w public.nn_wallet;
begin
  if uid is null then raise exception 'login'; end if;
  select * into s from public.nn_frame_shop where id = p_id;
  if not found then return json_build_object('ok', false, 'error', 'Bingkai tidak ditemukan.'); end if;
  if s.premium or s.price is null then return json_build_object('ok', false, 'error', 'Bingkai ini khusus pendukung lewat Trakteer.'); end if;
  if exists (select 1 from public.nn_frame_owned where user_id = uid and frame_id = p_id) then return json_build_object('ok', false, 'error', 'Kamu sudah punya bingkai ini.'); end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select * into w from public.nn_wallet where user_id = uid for update;
  if w.coins < s.price then return json_build_object('ok', false, 'error', 'Koinmu belum cukup.', 'coins', w.coins); end if;
  update public.nn_wallet set coins = coins - s.price where user_id = uid returning coins into w.coins;
  insert into public.nn_frame_owned (user_id, frame_id, source) values (uid, p_id, 'coin');
  insert into public.nn_coin_log (user_id, kind, amount) values (uid, 'buy:' || p_id, -s.price);
  return json_build_object('ok', true, 'coins', w.coins);
end;
$$;

-- pakai bingkai: 'rank' (otomatis dari rank) atau bingkai yang dimiliki
create or replace function public.nn_frame_set(p_id text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid();
begin
  if uid is null then raise exception 'login'; end if;
  if p_id <> 'rank' and not exists (select 1 from public.nn_frame_owned where user_id = uid and frame_id = p_id) then
    return json_build_object('ok', false, 'error', 'Kamu belum punya bingkai ini.');
  end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  update public.nn_wallet set frame = p_id where user_id = uid;
  return json_build_object('ok', true);
end;
$$;

-- ---------- 3. Khusus admin: pendukung Trakteer ----------
create or replace function public.nn_frame_grant(p_username text, p_frame text, p_on boolean default true)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  select user_id into v_uid from public.nn_profiles where lower(username) = lower(btrim(p_username)) and user_id is not null;
  if v_uid is null then return json_build_object('ok', false, 'error', 'Username tidak ditemukan.'); end if;
  if not exists (select 1 from public.nn_frame_shop where id = p_frame) then return json_build_object('ok', false, 'error', 'Bingkai tidak ada.'); end if;
  if p_on then
    insert into public.nn_frame_owned (user_id, frame_id, source) values (v_uid, p_frame, 'trakteer') on conflict do nothing;
  else
    delete from public.nn_frame_owned where user_id = v_uid and frame_id = p_frame;
  end if;
  return json_build_object('ok', true);
end;
$$;

create or replace function public.nn_coin_grant(p_username text, p_amount int)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_coins int;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_amount is null or p_amount = 0 or abs(p_amount) > 100000 then return json_build_object('ok', false, 'error', 'Jumlah koin tidak valid.'); end if;
  select user_id into v_uid from public.nn_profiles where lower(username) = lower(btrim(p_username)) and user_id is not null;
  if v_uid is null then return json_build_object('ok', false, 'error', 'Username tidak ditemukan.'); end if;
  insert into public.nn_wallet (user_id) values (v_uid) on conflict do nothing;
  update public.nn_wallet set coins = greatest(coins + p_amount, 0) where user_id = v_uid returning coins into v_coins;
  insert into public.nn_coin_log (user_id, kind, amount) values (v_uid, 'grant', p_amount);
  return json_build_object('ok', true, 'coins', v_coins);
end;
$$;

-- pemberian terbaru dari Trakteer (untuk daftar di panel)
create or replace function public.nn_frame_grants()
returns json language plpgsql stable security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((select json_agg(x order by x.created_at desc) from (
    select (select p.username from public.nn_profiles p where p.user_id = o.user_id) as username, o.frame_id, o.created_at
    from public.nn_frame_owned o where o.source = 'trakteer' order by o.created_at desc limit 30) x), '[]'::json);
end;
$$;

-- ---------- 4. Hak panggil ----------
do $$
declare f text;
begin
  foreach f in array array[
    'nn_change_username(text)', 'nn_wallet_get()', 'nn_coin_daily()', 'nn_frame_buy(text)', 'nn_frame_set(text)',
    'nn_frame_grant(text,text,boolean)', 'nn_coin_grant(text,int)', 'nn_frame_grants()']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
