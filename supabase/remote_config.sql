-- NinoNime · Remote Config domain (lapis datar): satu baris per alamat sumber.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang). SUDAH DIJALANKAN di proyek ninokuu pada 2026-12-07.
-- Dibaca semua klien (anon & login); TIDAK ada kebijakan tulis untuk klien. Ubah nilai lewat panel Supabase / service_role.
-- Pelengkap tabel app_config (nn-remote-config.sql, panel developer): bila keduanya mengisi sumber anime yang sama,
-- panel (app_config.domains) menang, lalu kunci di sini, lalu bawaan di kode aplikasi.

create table if not exists public.app_remote_config (
  key         text primary key,
  value       text not null,
  description text,
  updated_at  timestamptz not null default now()
);

-- seed bawaan (tidak menimpa nilai yang sudah diubah lewat panel)
insert into public.app_remote_config (key, value, description) values
  ('idlix_base_url',      'https://z3.idlixku.com',                        'Drama & Film: situs IDLIX (daftar, detail, pencarian, filter genre/negara)'),
  ('moviebox_base_url',   'https://officialmoviebox.com',                  'Drama & Film: situs web MovieBox (Referer/Origin & host)'),
  ('moviebox_api_url',    'https://h5-api.aoneroom.com/wefeed-h5api-bff',  'Drama & Film: API MovieBox'),
  ('samehadaku_base_url', 'https://v2.samehadaku.how',                     'Anime: Samehadaku'),
  ('kuronime_base_url',   'https://kuronime.sbs',                          'Anime: Kuronime'),
  ('anichin_base_url',    'https://anichin.moe',                           'Donghua: Anichin'),
  ('animasu_base_url',    'https://animasu.love',                          'Anime: Animasu'),
  ('kusonime_base_url',   'https://kusonime.com',                          'Batch Offline: Kusonime (pendamping NinoNime 5)'),
  ('nekopoi_base_url',    'https://nekopoi.care',                          'Sumber 18+ (hanya dipakai bila Mode Dewasa aktif)'),
  ('doujindesu_base_url', 'https://doujin.desu.xxx',                       'Sumber 18+ Ninokuu Manga (hanya dipakai bila Mode Dewasa aktif)'),
  ('tap2play_base_url',   'https://tap2play.st',                           'Drama & Film: Tap2Play (sumber utama)')
on conflict (key) do nothing;

-- Nilai harus https:// tanpa garis miring akhir (aplikasi juga memvalidasi dan memakai bawaan bila tidak valid).
alter table public.app_remote_config drop constraint if exists app_remote_config_value_https;
alter table public.app_remote_config add constraint app_remote_config_value_https
  check (value ~* '^https://[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+(:[0-9]+)?(/[^\s]*)?$' and value !~ '/$');

create or replace function public.nn_app_remote_config_touch() returns trigger language plpgsql set search_path = '' as $$
begin new.updated_at := now(); return new; end;
$$;
drop trigger if exists app_remote_config_touch on public.app_remote_config;
create trigger app_remote_config_touch before update on public.app_remote_config
  for each row execute function public.nn_app_remote_config_touch();

-- RLS: baca terbuka (read-only), tanpa kebijakan INSERT/UPDATE/DELETE → klien tidak bisa menulis sama sekali.
alter table public.app_remote_config enable row level security;
drop policy if exists app_remote_config_read on public.app_remote_config;
create policy app_remote_config_read on public.app_remote_config for select to anon, authenticated using (true);

revoke all on public.app_remote_config from anon, authenticated;
grant select on public.app_remote_config to anon, authenticated;
-- service_role melewati RLS (dipakai panel Supabase / skrip admin).
