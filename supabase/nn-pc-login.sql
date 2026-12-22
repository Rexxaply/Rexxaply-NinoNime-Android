-- =====================================================================
-- NinoNime · Masuk di PC dengan memindai QR dari HP. Dipakai Edge Function `pc-login`.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang), SEBELUM men-deploy fungsi `pc-login`.
--
-- Alur:
--   1) PC (belum masuk)  nn_pc_login_start  → kode 8 huruf untuk QR, berlaku 2 menit. PC memegang rahasia acak; server hanya menyimpan hash-nya.
--   2) HP (sudah masuk)  nn_pc_login_look   → nama PC untuk ditampilkan di layar konfirmasi
--   3) HP                nn_pc_login_answer → setuju / tolak
--   4) PC                nn_pc_login_state  → menunggu jawaban; setelah disetujui memanggil fungsi `pc-login`
--   5) Edge Function     nn_pc_login_claim  → sekali pakai; membuat sesi BARU untuk PC
-- Yang hanya melihat QR tidak bisa mengambil sesinya (butuh rahasia PC). Token login HP tidak pernah dikirim.
-- =====================================================================
create table if not exists public.nn_pc_login (
  code text primary key,
  secret_hash text not null,                                          -- sha256 (hex) dari rahasia milik PC
  device text not null,
  ip text not null,                                                   -- hash, BUKAN IP asli; hanya untuk pembatas
  state text not null default 'wait' check (state in ('wait', 'seen', 'ok', 'no', 'used')),
  user_id uuid references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '2 minutes'
);
create index if not exists nn_pc_login_ip_idx on public.nn_pc_login (ip, created_at desc);
create index if not exists nn_pc_login_time_idx on public.nn_pc_login (created_at);
alter table public.nn_pc_login enable row level security;             -- tanpa policy: hanya lewat fungsi di bawah
revoke all on table public.nn_pc_login from anon, authenticated;

create or replace function public.nn_pc_login_hash(p text)
returns text language sql immutable set search_path = pg_catalog as $$ select encode(sha256(convert_to(coalesce(p, ''), 'utf8')), 'hex') $$;

-- PC meminta kode. p_hash = sha256 hex dari rahasia PC. → {ok, code, expires_in} / {ok:false, error}
create or replace function public.nn_pc_login_start(p_hash text, p_device text)
returns json language plpgsql security definer set search_path = public as $$
declare
  abc constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';           -- tanpa I, O, 0, 1 supaya tidak salah baca
  v_dev text := left(regexp_replace(btrim(coalesce(p_device, '')), '[^[:alnum:] ._-]', '', 'g'), 40);
  v_head json := nullif(current_setting('request.headers', true), '')::json;
  v_ip text := public.nn_pc_login_hash('nn-pc|' || coalesce(v_head ->> 'cf-connecting-ip', v_head ->> 'x-real-ip', 'unknown'));
  h bytea; c text;
begin
  if coalesce(p_hash, '') !~ '^[0-9a-f]{64}$' then return json_build_object('ok', false, 'error', 'Permintaan tidak sah.'); end if;
  delete from public.nn_pc_login where created_at < now() - interval '1 hour';
  if (select count(*) from public.nn_pc_login where ip = v_ip and created_at > now() - interval '10 minutes') >= 40
     or (select count(*) from public.nn_pc_login) >= 5000 then
    return json_build_object('ok', false, 'error', 'Terlalu banyak permintaan. Coba lagi beberapa menit lagi.');
  end if;
  for i in 1..5 loop
    h := sha256(convert_to(gen_random_uuid()::text || gen_random_uuid()::text, 'utf8'));
    c := '';
    for k in 0..7 loop c := c || substr(abc, get_byte(h, k) % 32 + 1, 1); end loop;
    insert into public.nn_pc_login (code, secret_hash, device, ip) values (c, p_hash, coalesce(nullif(v_dev, ''), 'PC Windows'), v_ip) on conflict (code) do nothing;
    if found then return json_build_object('ok', true, 'code', c, 'expires_in', 120); end if;
  end loop;
  return json_build_object('ok', false, 'error', 'Coba lagi.');
end;
$$;

-- PC menunggu jawaban → {state: wait|seen|ok|no|used|old, expires_in}
create or replace function public.nn_pc_login_state(p_code text, p_secret text)
returns json language plpgsql stable security definer set search_path = public as $$
declare r public.nn_pc_login;
begin
  select * into r from public.nn_pc_login where code = p_code and secret_hash = public.nn_pc_login_hash(p_secret);
  if not found or (r.expires_at <= now() and r.state <> 'used') then return json_build_object('state', 'old', 'expires_in', 0); end if;
  return json_build_object('state', r.state, 'expires_in', greatest(0, ceil(extract(epoch from r.expires_at - now())))::int);
end;
$$;

-- HP memindai → {ok, device} / {ok:false, error}. Kode langsung terikat ke akun pertama yang memindainya.
create or replace function public.nn_pc_login_look(p_code text)
returns json language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); v_dev text;
begin
  if me is null then return json_build_object('ok', false, 'error', 'Masuk dulu di HP.'); end if;
  update public.nn_pc_login set state = 'seen', user_id = me
    where code = p_code and expires_at > now() and (state = 'wait' or (state = 'seen' and user_id = me))
    returning device into v_dev;
  if v_dev is null then return json_build_object('ok', false, 'error', 'Kode ini sudah tidak berlaku. Pindai kode baru di layar PC.'); end if;
  return json_build_object('ok', true, 'device', v_dev);
end;
$$;

-- HP menjawab. Hanya akun yang memindai yang bisa menjawab, dan hanya sekali.
create or replace function public.nn_pc_login_answer(p_code text, p_ok boolean)
returns json language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid();
begin
  if me is null then return json_build_object('ok', false, 'error', 'Masuk dulu di HP.'); end if;
  update public.nn_pc_login set state = case when coalesce(p_ok, false) then 'ok' else 'no' end
    where code = p_code and expires_at > now() and state = 'seen' and user_id = me;
  if not found then return json_build_object('ok', false, 'error', 'Kode ini sudah tidak berlaku. Pindai kode baru di layar PC.'); end if;
  return json_build_object('ok', true);
end;
$$;

-- Edge Function mengambil akun yang menyetujui, sekali saja → {email} / {email: null}
create or replace function public.nn_pc_login_claim(p_code text, p_secret text)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid;
begin
  update public.nn_pc_login set state = 'used'
    where code = p_code and secret_hash = public.nn_pc_login_hash(p_secret) and state = 'ok' and expires_at > now()
    returning user_id into v_uid;
  return json_build_object('email', (select u.email from auth.users u where u.id = v_uid));
end;
$$;

revoke all on function public.nn_pc_login_hash(text) from public, anon, authenticated;
revoke all on function public.nn_pc_login_start(text, text) from public;
revoke all on function public.nn_pc_login_state(text, text) from public;
revoke all on function public.nn_pc_login_look(text) from public, anon;
revoke all on function public.nn_pc_login_answer(text, boolean) from public, anon;
revoke all on function public.nn_pc_login_claim(text, text) from public, anon, authenticated;
grant execute on function public.nn_pc_login_start(text, text), public.nn_pc_login_state(text, text) to anon, authenticated;
grant execute on function public.nn_pc_login_look(text), public.nn_pc_login_answer(text, boolean) to authenticated;
grant execute on function public.nn_pc_login_claim(text, text) to service_role;
