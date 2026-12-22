-- =====================================================================
-- NinoNime · Kode bagikan profil. Tautan profil memakai kode acak 12 karakter (hash dari UUID acak), BUKAN UID akun:
--   https://ninokuu.site/ninonime/u/<kode>
-- Kode tidak bisa ditebak dan tidak membuka UID asli; aplikasi menukar kode → UID lewat nn_profile_by_code (wajib login).
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang).
-- =====================================================================
create table if not exists public.nn_share_codes (
  user_id uuid primary key references auth.users (id) on delete cascade,
  code text not null unique,
  created_at timestamptz not null default now(),
  constraint nn_share_code_fmt check (code ~ '^[0-9a-f]{12}$')
);
alter table public.nn_share_codes enable row level security;
revoke all on table public.nn_share_codes from anon, authenticated;

-- Kode milik akun (p_uid kosong = akun sendiri); dibuat bila belum ada. Hanya untuk akun yang memang ada.
create or replace function public.nn_share_code(p_uid uuid default null)
returns text language plpgsql security definer set search_path = public as $$
declare
  target uuid := coalesce(p_uid, auth.uid());
  c text;
begin
  if auth.uid() is null or target is null then return null; end if;
  if not exists (select 1 from public.profiles p where p.id = target) then return null; end if;
  select s.code into c from public.nn_share_codes s where s.user_id = target;
  if c is not null then return c; end if;
  for i in 1..5 loop
    c := substr(encode(sha256(convert_to(gen_random_uuid()::text || clock_timestamp()::text, 'utf8')), 'hex'), 1, 12);
    begin
      insert into public.nn_share_codes (user_id, code) values (target, c) on conflict (user_id) do nothing;
      select s.code into c from public.nn_share_codes s where s.user_id = target;
      return c;
    exception when unique_violation then
      -- kode kembar (sangat jarang): ulangi dengan kode baru
      null;
    end;
  end loop;
  return null;
end;
$$;
revoke all on function public.nn_share_code(uuid) from public, anon;
grant execute on function public.nn_share_code(uuid) to authenticated;

-- Kode → UID (teks). null bila kode tidak sah / tidak ada.
create or replace function public.nn_profile_by_code(p_code text)
returns text language plpgsql stable security definer set search_path = public as $$
declare c text := lower(btrim(coalesce(p_code, '')));
begin
  if auth.uid() is null or c !~ '^[0-9a-f]{12}$' then return null; end if;
  return (select s.user_id::text from public.nn_share_codes s where s.code = c);
end;
$$;
revoke all on function public.nn_profile_by_code(text) from public, anon;
grant execute on function public.nn_profile_by_code(text) to authenticated;
