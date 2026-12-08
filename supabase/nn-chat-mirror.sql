-- NinoNime · Mirror SATU ARAH Chat Publik (nn_chat) → Discord Webhook. DRAF: BELUM DIJALANKAN.
-- Jalankan di Supabase SQL Editor SETELAH nn-chat2.sql dan nn-media.sql (bila memakai @NinoBot: setelah nn-chat-bot.sql). Aman diulang.
--
-- Alur: INSERT di nn_chat → trigger memanggil Edge Function `nn-chat-mirror` lewat pg_net (ASINKRON: tidak menunggu, tidak bisa
-- menggagalkan atau memperlambat pengiriman chat) → fungsi memformat pesan → Discord Webhook. Pesan pengguna DAN balasan NinoBot ikut.
-- Kegagalan apa pun (pg_net belum aktif, URL kosong, Discord lambat/error) diam-diam dilewati.
--
-- LANGKAH MANUAL
--   1. Discord: Pengaturan Channel → Integrasi → Webhook → salin URL.
--   2. supabase secrets set DISCORD_CHAT_WEBHOOK_URL=<URL webhook> MIRROR_SECRET=<teks acak panjang buatanmu>
--      supabase functions deploy nn-chat-mirror --no-verify-jwt
--   3. Di bawah ini (setelah SQL dijalankan): isi function_url dan shared_secret (SAMA dengan MIRROR_SECRET), lalu enabled = 'true'.
-- Sakelar mati seketika: update public.nn_mirror_config set value = 'false' where key = 'enabled';
-- Secret kosong / sakelar false / URL belum diisi → tidak ada yang dikirim, tanpa galat.
-- Catatan: webhook Discord dibatasi ±30 pesan/menit; pesan di atas batas itu dilewati (tanpa antrean ulang).

-- pg_net (HTTP asinkron dari database). Di Supabase tersedia; bila gagal dibuat, mirror cukup tidak aktif.
do $$ begin
  create extension if not exists pg_net;
exception when others then raise notice 'pg_net tidak bisa dibuat: mirror Discord tidak aktif';
end $$;

-- penanda pesan bot (sama dengan nn-chat-bot.sql; aman diulang)
alter table public.nn_chat add column if not exists is_bot boolean not null default false;

-- =====================================================================
-- 1. Konfigurasi (tertutup untuk klien; hanya service_role / panel Supabase)
-- =====================================================================
create table if not exists public.nn_mirror_config (
  key         text primary key,
  value       text not null,
  description text,
  updated_at  timestamptz not null default now()
);
alter table public.nn_mirror_config enable row level security;
revoke all on table public.nn_mirror_config from anon, authenticated;

insert into public.nn_mirror_config (key, value, description) values
  ('enabled',       'false', 'true = pesan chat diteruskan ke Discord; false = berhenti seketika'),
  ('function_url',  '',      'https://<ref-proyek>.supabase.co/functions/v1/nn-chat-mirror'),
  ('shared_secret', '',      'SAMA dengan secret MIRROR_SECRET di Edge Function (dikirim sebagai header x-mirror-secret)')
on conflict (key) do nothing;

-- =====================================================================
-- 2. Trigger: kirim id pesan baru ke Edge Function (async, tidak pernah mengganggu INSERT)
-- =====================================================================
create or replace function public.nn_chat_mirror_trg() returns trigger
language plpgsql security definer set search_path = public as $$
declare v_on text; v_url text; v_sec text;
begin
  select value into v_on  from public.nn_mirror_config where key = 'enabled';
  select value into v_url from public.nn_mirror_config where key = 'function_url';
  select value into v_sec from public.nn_mirror_config where key = 'shared_secret';
  if coalesce(v_on, 'false') = 'true' and v_url ~* '^https://[a-z0-9.-]+/functions/v1/nn-chat-mirror$' and coalesce(v_sec, '') <> '' then
    perform net.http_post(
      url := v_url,
      body := jsonb_build_object('id', new.id),               -- hanya id pesan; isi diambil fungsi lewat nn_mirror_fetch
      headers := jsonb_build_object('content-type', 'application/json', 'x-mirror-secret', v_sec),
      timeout_milliseconds := 3000);
  end if;
  return new;
exception when others then
  return new;                                                  -- apa pun yang gagal: chat tetap tersimpan
end;
$$;
revoke all on function public.nn_chat_mirror_trg() from public, anon, authenticated;

drop trigger if exists nn_chat_mirror on public.nn_chat;
create trigger nn_chat_mirror after insert on public.nn_chat
  for each row when (not new.hidden) execute function public.nn_chat_mirror_trg();

-- =====================================================================
-- 3. Data yang boleh keluar ke Discord (dipanggil Edge Function / service_role)
-- =====================================================================
-- Hanya: nama tampilan, path avatar publik, teks, penanda bot/stiker/foto, dan kutipan balasan. TANPA id pengguna, email, atau username.
create or replace function public.nn_mirror_fetch(p_id bigint) returns json
language plpgsql security definer set search_path = public as $$
declare m record; v_rn text; v_rb text; v_on text;
begin
  select value into v_on from public.nn_mirror_config where key = 'enabled';
  if coalesce(v_on, 'false') <> 'true' then return json_build_object('ok', false); end if;
  select c.user_id, c.body, c.reply_to, c.is_bot, (c.sticker_key is not null) as sticker, (c.image_key is not null) as image
  into m from public.nn_chat c
  where c.id = p_id and not c.hidden and c.created_at > now() - interval '5 minutes';
  if not found then return json_build_object('ok', false); end if;
  if m.reply_to is not null then
    select public.nn_uname(r.user_id), r.body into v_rn, v_rb from public.nn_chat r where r.id = m.reply_to and not r.hidden;
  end if;
  return json_build_object('ok', true, 'name', public.nn_uname(m.user_id), 'avatar', public.nn_uavatar(m.user_id),
    'body', left(coalesce(m.body, ''), 300), 'is_bot', m.is_bot, 'sticker', m.sticker, 'image', m.image,
    'reply_name', v_rn, 'reply_body', left(coalesce(v_rb, ''), 300));
end;
$$;
revoke all on function public.nn_mirror_fetch(bigint) from public, anon, authenticated;
grant execute on function public.nn_mirror_fetch(bigint) to service_role;

-- =====================================================================
-- Contoh perintah manual (jalankan sendiri):
--   update public.nn_mirror_config set value = 'https://ocersqyrztzegwzjvvoh.supabase.co/functions/v1/nn-chat-mirror' where key = 'function_url';
--   update public.nn_mirror_config set value = '<sama dengan MIRROR_SECRET>' where key = 'shared_secret';
--   update public.nn_mirror_config set value = 'true'  where key = 'enabled';
--   update public.nn_mirror_config set value = 'false' where key = 'enabled';     -- matikan
-- Pantau pengiriman pg_net: select id, status_code, error_msg from net._http_response order by id desc limit 20;
-- =====================================================================
