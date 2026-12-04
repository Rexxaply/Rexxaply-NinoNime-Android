-- NinoNime · Izin toggle 18+ per akun. Toggle "Tampilkan Konten 18+" di Akun terkunci sampai developer mengaktifkannya
-- lewat Panel developer (tab Pendukung → Akses Toggle 18+) memakai Kode ID Top Up (TU-XXXXXXXX) milik pengguna.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang). Butuh nn-topup-id.sql (nn_topup_id) dan nn_is_admin().

-- Tabel terpisah (pola sama dengan nn_topup_id): pengguna tidak punya hak tulis sama sekali; status dibaca lewat RPC.
create table if not exists public.nn_mature_access (
  user_id uuid primary key references auth.users (id) on delete cascade,
  mature_unlocked boolean not null default false,
  updated_at timestamptz not null default now(),
  updated_by uuid
);
alter table public.nn_mature_access enable row level security;
revoke all on table public.nn_mature_access from anon, authenticated;

-- Status izin milik sendiri (ringan, dipanggil aplikasi saat dibuka / masuk / membuka Akun).
create or replace function public.nn_my_mature_access()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v boolean;
begin
  if uid is null then return json_build_object('ok', true, 'mature_unlocked', false); end if;
  select mature_unlocked into v from public.nn_mature_access where user_id = uid;
  return json_build_object('ok', true, 'mature_unlocked', coalesce(v, false));
end;
$$;
revoke all on function public.nn_my_mature_access() from public, anon;
grant execute on function public.nn_my_mature_access() to authenticated;

-- Khusus admin: aktifkan / cabut izin berdasarkan Kode ID Top Up (huruf besar-kecil & spasi diabaikan).
create or replace function public.nn_admin_set_mature_access(p_topup_code text, p_enabled boolean)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_name text; v_code text := upper(btrim(coalesce(p_topup_code, '')));
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if v_code = '' then return json_build_object('ok', false, 'error', 'Kode ID Top Up kosong.'); end if;
  select user_id into v_uid from public.nn_topup_id where code = v_code;
  if v_uid is null then return json_build_object('ok', false, 'error', 'Kode ID Top Up tidak ditemukan.'); end if;
  insert into public.nn_mature_access (user_id, mature_unlocked, updated_at, updated_by)
    values (v_uid, coalesce(p_enabled, false), now(), auth.uid())
    on conflict (user_id) do update set mature_unlocked = excluded.mature_unlocked, updated_at = now(), updated_by = auth.uid();
  select username into v_name from public.nn_profiles where user_id = v_uid limit 1;
  return json_build_object('ok', true, 'username', coalesce(v_name, 'pengguna'), 'display_name', coalesce(v_name, 'pengguna'), 'mature_unlocked', coalesce(p_enabled, false));
end;
$$;
revoke all on function public.nn_admin_set_mature_access(text, boolean) from public, anon;
grant execute on function public.nn_admin_set_mature_access(text, boolean) to authenticated;
