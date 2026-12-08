-- NinoNime · @NinoBot di Chat Publik (Edge Function `nn-chat-bot`). DRAF: BELUM DIJALANKAN.
-- Jalankan di Supabase SQL Editor SETELAH nn-chat2.sql, nn-media-guard.sql, dan nn-media.sql. Aman diulang.
-- Semua tabel & fungsi bot TERTUTUP untuk klien (RLS tanpa kebijakan + revoke). Hanya service_role (Edge Function) yang bisa memanggilnya.
--
-- LANGKAH MANUAL SEBELUM MENGHIDUPKAN BOT
--   1. Dashboard → Authentication → Users → "Add user" (email bebas, password acak panjang; jangan dipakai login).
--   2. Salin UUID-nya, lalu di tabel `profiles` isi name = 'NinoBot' (dan avatar bila mau).
--   3. Ganti nilai `bot_user_id` di nn_bot_config (kueri contoh ada di akhir berkas).
--   4. supabase secrets set BOT_AI_BASE_URL=... BOT_AI_API_KEY=... BOT_AI_MODEL=...
--      supabase functions deploy nn-chat-bot --no-verify-jwt   (token login diperiksa DI DALAM fungsi)
-- Selama bot_user_id masih UUID nol, bot otomatis MATI.
--
-- Tombol mati: update public.nn_bot_config set value = 'false' where key = 'enabled';   (berlaku seketika, tanpa rilis aplikasi)
-- (Tabel app_remote_config tidak dipakai: kolomnya wajib berisi alamat https. Sakelar bot punya tabel sendiri dengan pola yang sama.)

-- =====================================================================
-- 1. Konfigurasi (hanya service_role / panel Supabase)
-- =====================================================================
create table if not exists public.nn_bot_config (
  key         text primary key,
  value       text not null,
  description text,
  updated_at  timestamptz not null default now()
);
alter table public.nn_bot_config enable row level security;
revoke all on table public.nn_bot_config from anon, authenticated;

insert into public.nn_bot_config (key, value, description) values
  ('enabled',         'true',                                  'Tombol mati: false = bot berhenti seketika'),
  ('bot_user_id',     '00000000-0000-0000-0000-000000000000',  'GANTI dengan UUID akun NinoBot (auth.users). UUID nol = bot mati'),
  ('daily_cap',       '300',                                   'Plafon panggilan API AI per hari (WIB, global). Jawaban dari cache tidak dihitung'),
  ('cooldown_sec',    '45',                                    'Jeda antar pemanggilan bot per pengguna (dipaksa 30–120 dtk)'),
  ('cache_ttl_hours', '18',                                    'Umur cache jawaban (dipaksa 12–24 jam)')
on conflict (key) do nothing;

create or replace function public.nn_bot_cfg(p_key text) returns text
language sql stable security definer set search_path = public as $$
  select value from public.nn_bot_config where key = p_key;
$$;

-- angka dari konfigurasi, dijepit ke [lo, hi]; nilai rusak → bawaan
create or replace function public.nn_bot_int(p_key text, p_def int, p_lo int, p_hi int) returns int
language sql stable security definer set search_path = public as $$
  select greatest(p_lo, least(p_hi, coalesce((select case when value ~ '^[0-9]{1,6}$' then value::int end from public.nn_bot_config where key = p_key), p_def)));
$$;

-- UUID akun bot; null bila belum diisi / bukan UUID / masih nol
create or replace function public.nn_bot_id() returns uuid
language plpgsql stable security definer set search_path = public as $$
declare v text := (select value from public.nn_bot_config where key = 'bot_user_id'); u uuid;
begin
  if v is null or v !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' then return null; end if;
  u := v::uuid;
  if u = '00000000-0000-0000-0000-000000000000'::uuid then return null; end if;
  return u;
end;
$$;

-- =====================================================================
-- 2. Chat: penanda pesan bot (panjang bot boleh 500, pengguna tetap 300)
-- =====================================================================
alter table public.nn_chat add column if not exists is_bot boolean not null default false;
alter table public.nn_chat drop constraint if exists nn_chat_len;
alter table public.nn_chat add constraint nn_chat_len check (
  char_length(body) <= case when is_bot then 500 else 300 end
  and (btrim(body) <> '' or sticker_key is not null or image_key is not null));

-- =====================================================================
-- 3. Pembatas, cache, dan catatan jawaban
-- =====================================================================
-- cooldown per pengguna
create table if not exists public.nn_bot_usage (
  user_id   uuid primary key references auth.users (id) on delete cascade,
  last_call timestamptz not null
);
-- plafon harian global (hanya panggilan yang benar-benar ke API AI)
create table if not exists public.nn_bot_daily (
  day       date primary key,
  api_calls int not null default 0
);
-- cache jawaban: kunci = sha256(mode | pertanyaan ternormalisasi); tanpa id pengguna
create table if not exists public.nn_bot_cache (
  hash       text primary key check (hash ~ '^[0-9a-f]{64}$'),
  mode       text not null check (mode in ('tanya', 'rek')),
  reply      text not null check (char_length(reply) between 1 and 500),
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  hits       int not null default 0
);
create index if not exists nn_bot_cache_exp_idx on public.nn_bot_cache (expires_at);
-- satu pesan pemicu = satu jawaban (mencegah ganda / ulang)
create table if not exists public.nn_bot_reply (
  msg_id     bigint primary key references public.nn_chat (id) on delete cascade,
  user_id    uuid not null,
  posted     boolean not null default false,
  created_at timestamptz not null default now()
);
alter table public.nn_bot_usage enable row level security;
alter table public.nn_bot_daily enable row level security;
alter table public.nn_bot_cache enable row level security;
alter table public.nn_bot_reply enable row level security;
revoke all on table public.nn_bot_usage, public.nn_bot_daily, public.nn_bot_cache, public.nn_bot_reply from anon, authenticated;

-- =====================================================================
-- 4. RPC khusus Edge Function (service_role)
-- =====================================================================
-- Pesan pemicu + 5 pesan teks sebelumnya. HANYA teks: tanpa id/nama pengguna (zero PII ke pihak ketiga).
create or replace function public.nn_bot_fetch(p_uid uuid, p_msg bigint) returns json
language plpgsql security definer set search_path = public as $$
declare v_bot uuid := public.nn_bot_id(); m record; v_ctx json;
begin
  if v_bot is null or p_uid is null or p_uid = v_bot then return json_build_object('ok', false); end if;
  select c.id, c.body into m from public.nn_chat c
  where c.id = p_msg and c.user_id = p_uid and not c.hidden and not c.is_bot
    and c.sticker_key is null and c.image_key is null and c.created_at > now() - interval '2 minutes';
  if not found then return json_build_object('ok', false); end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = p_uid and not k.revoked) then return json_build_object('ok', false); end if;
  if exists (select 1 from public.nn_bot_reply r where r.msg_id = p_msg) then return json_build_object('ok', false, 'dup', true); end if;
  select coalesce(json_agg(t.body order by t.id), '[]'::json) into v_ctx from (
    select c.id, left(c.body, 300) as body from public.nn_chat c
    where c.id < p_msg and not c.hidden and not c.is_bot and c.sticker_key is null and btrim(c.body) <> ''
      and c.created_at > now() - interval '1 hour'
    order by c.id desc limit 5) t;
  return json_build_object('ok', true, 'body', m.body, 'context', v_ctx);
end;
$$;

-- Gerbang satu pintu: tombol mati → cooldown pengguna → satu jawaban per pesan → cache → plafon harian (hanya bila harus ke API).
-- status: off | bad | cooldown(wait) | duplicate | cached(reply) | cap | go
create or replace function public.nn_bot_begin(p_uid uuid, p_msg bigint, p_hash text) returns json
language plpgsql security definer set search_path = public as $$
declare
  v_cd int := public.nn_bot_int('cooldown_sec', 45, 30, 120);
  v_cap int := public.nn_bot_int('daily_cap', 300, 1, 100000);
  v_day date := (now() at time zone 'Asia/Jakarta')::date;
  v_last timestamptz; v_reply text; v_n int;
begin
  if public.nn_bot_id() is null or coalesce(public.nn_bot_cfg('enabled'), 'false') <> 'true' then return json_build_object('status', 'off'); end if;
  if p_uid is null or p_hash is null or p_hash !~ '^[0-9a-f]{64}$' then return json_build_object('status', 'bad'); end if;
  perform pg_advisory_xact_lock(hashtextextended('nnbot:' || p_uid::text, 0));

  select last_call into v_last from public.nn_bot_usage where user_id = p_uid;
  if v_last is not null and v_last > now() - make_interval(secs => v_cd) then
    return json_build_object('status', 'cooldown', 'wait', ceil(extract(epoch from (v_last + make_interval(secs => v_cd) - now())))::int);
  end if;

  insert into public.nn_bot_reply (msg_id, user_id) values (p_msg, p_uid) on conflict do nothing;
  get diagnostics v_n = row_count;
  if v_n = 0 then return json_build_object('status', 'duplicate'); end if;
  insert into public.nn_bot_usage (user_id, last_call) values (p_uid, now())
  on conflict (user_id) do update set last_call = excluded.last_call;

  select reply into v_reply from public.nn_bot_cache where hash = p_hash and expires_at > now();
  if found then
    update public.nn_bot_cache set hits = hits + 1 where hash = p_hash;
    return json_build_object('status', 'cached', 'reply', v_reply);
  end if;

  insert into public.nn_bot_daily (day, api_calls) values (v_day, 1)
  on conflict (day) do update set api_calls = public.nn_bot_daily.api_calls + 1 where public.nn_bot_daily.api_calls < v_cap;
  get diagnostics v_n = row_count;
  if v_n = 0 then
    delete from public.nn_bot_reply where msg_id = p_msg;        -- plafon habis: pesan boleh dicoba lagi besok
    return json_build_object('status', 'cap');
  end if;
  return json_build_object('status', 'go');
end;
$$;

-- Simpan jawaban SUKSES ke cache (jangan pernah dipanggil untuk fallback/galat). TTL dijepit 12–24 jam.
create or replace function public.nn_bot_cache_put(p_hash text, p_mode text, p_reply text) returns void
language plpgsql security definer set search_path = public as $$
declare v_ttl int := public.nn_bot_int('cache_ttl_hours', 18, 12, 24); v_r text := btrim(coalesce(p_reply, ''));
begin
  if p_hash is null or p_hash !~ '^[0-9a-f]{64}$' or p_mode not in ('tanya', 'rek') or v_r = '' or char_length(v_r) > 500 then return; end if;
  insert into public.nn_bot_cache (hash, mode, reply, expires_at) values (p_hash, p_mode, v_r, now() + make_interval(hours => v_ttl))
  on conflict (hash) do update set reply = excluded.reply, expires_at = excluded.expires_at, created_at = now();
  if random() < 0.05 then
    delete from public.nn_bot_cache where expires_at < now() - interval '1 day';
    delete from public.nn_bot_daily where day < (now() at time zone 'Asia/Jakarta')::date - 30;
  end if;
end;
$$;

-- Tulis jawaban ke chat sebagai akun bot. Menolak: bot belum diatur, pesan pemicu tak terdaftar/sudah dijawab,
-- teks kosong / >500, memuat tautan, '@' (tidak memicu notifikasi sebutan), atau pemicu bot (anti-loop).
create or replace function public.nn_bot_post(p_reply_to bigint, p_body text) returns json
language plpgsql security definer set search_path = public as $$
declare v_bot uuid := public.nn_bot_id(); v_user uuid; v_id bigint; v_body text := btrim(coalesce(p_body, ''));
begin
  if v_bot is null then return json_build_object('error', 'bot'); end if;
  if v_body = '' or char_length(v_body) > 500 or v_body ~* '(https?:|www\.|://)' or position('@' in v_body) > 0
     or v_body ~* '(/tanya|/rek)' then
    return json_build_object('error', 'body');
  end if;
  select user_id into v_user from public.nn_bot_reply where msg_id = p_reply_to and not posted for update;
  if not found then return json_build_object('error', 'reply'); end if;
  insert into public.nn_chat (user_id, body, reply_to, is_bot) values (v_bot, v_body, p_reply_to, true) returning id into v_id;
  update public.nn_bot_reply set posted = true where msg_id = p_reply_to;
  insert into public.nn_notifications (user_id, title, body, kind, ref_id)
  values (v_user, 'NinoBot membalas pesanmu di chat publik', left(v_body, 200), 'chat', v_id);
  return json_build_object('id', v_id);
end;
$$;

revoke all on function public.nn_bot_cfg(text), public.nn_bot_int(text, int, int, int), public.nn_bot_id(),
  public.nn_bot_fetch(uuid, bigint), public.nn_bot_begin(uuid, bigint, text), public.nn_bot_cache_put(text, text, text),
  public.nn_bot_post(bigint, text) from public, anon, authenticated;
grant execute on function public.nn_bot_cfg(text), public.nn_bot_int(text, int, int, int), public.nn_bot_id(),
  public.nn_bot_fetch(uuid, bigint), public.nn_bot_begin(uuid, bigint, text), public.nn_bot_cache_put(text, text, text),
  public.nn_bot_post(bigint, text) to service_role;

-- =====================================================================
-- Contoh perintah manual (jalankan sendiri setelah akun bot dibuat):
--   update public.nn_bot_config set value = '<UUID-akun-NinoBot>' where key = 'bot_user_id';
--   update public.nn_bot_config set value = 'false' where key = 'enabled';      -- matikan seketika
--   update public.nn_bot_config set value = '300'   where key = 'daily_cap';
-- Pantau: select * from public.nn_bot_daily order by day desc limit 7;
--         select count(*), sum(hits) from public.nn_bot_cache;
-- =====================================================================
