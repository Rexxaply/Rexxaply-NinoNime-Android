-- NinoNime · Penjaga login username (Batch 3 · H-1). Dipakai Edge Function `username-login`.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang), SEBELUM men-deploy fungsi `username-login`.
--
-- Mengapa: RPC lama `nn_login_email(username)` bisa dipanggil siapa saja (anon) dan mengembalikan ALAMAT EMAIL pemilik username
-- → bisa dipakai memanen email seluruh pengguna. Sekarang pemetaan username → email terjadi di server (Edge Function),
-- email tidak pernah dikirim ke klien sebelum password terbukti benar, dan percobaan dibatasi di sini.
--
-- Batas (per jendela 15 menit, hanya percobaan GAGAL yang dihitung):
--   • per IP        : 20 gagal   → IP itu ditolak sampai jendela lewat
--   • per username  : 8 gagal    → username itu ditolak sampai jendela lewat (siapa pun yang menebak)
--   • per IP+username: 5 gagal
-- Catatan: batas per username bisa dipakai penyerang untuk "mengunci" korban sementara (maks. 15 menit, dan korban tetap bisa
-- masuk memakai EMAIL). Itu dipilih sengaja: lebih baik terkunci sebentar daripada password bisa ditebak.
-- IP disimpan sebagai hash (dihitung Edge Function, bukan IP asli).

create table if not exists public.nn_login_log (
  id bigserial primary key,
  ip text not null,            -- hash IP (hex), BUKAN IP asli
  uname text not null,         -- username yang dicoba (huruf kecil, maks. 20 karakter)
  ok boolean not null,
  created_at timestamptz not null default now()
);
create index if not exists nn_login_log_ip_idx on public.nn_login_log (ip, created_at desc) where not ok;
create index if not exists nn_login_log_name_idx on public.nn_login_log (uname, created_at desc) where not ok;
create index if not exists nn_login_log_time_idx on public.nn_login_log (created_at);
alter table public.nn_login_log enable row level security;           -- tanpa policy: hanya lewat fungsi di bawah
revoke all on table public.nn_login_log from anon, authenticated;
revoke all on sequence public.nn_login_log_id_seq from anon, authenticated;

-- Boleh mencoba? → {allowed: bool, retry_after: detik}
create or replace function public.nn_login_allowed(p_ip text, p_name text)
returns json language plpgsql security definer set search_path = public as $$
declare
  v_ip text := left(coalesce(p_ip, ''), 80);
  v_n text := left(lower(btrim(coalesce(p_name, ''))), 20);
  c_win constant interval := interval '15 minutes';
  v_ip_n int; v_ip_old timestamptz; v_n_n int; v_n_old timestamptz; v_pair_n int; v_pair_old timestamptz;
  v_wait int := 0;
begin
  select count(*), min(created_at) into v_ip_n, v_ip_old from public.nn_login_log
    where ip = v_ip and not ok and created_at > now() - c_win;
  select count(*), min(created_at) into v_n_n, v_n_old from public.nn_login_log
    where uname = v_n and not ok and created_at > now() - c_win;
  select count(*), min(created_at) into v_pair_n, v_pair_old from public.nn_login_log
    where ip = v_ip and uname = v_n and not ok and created_at > now() - c_win;

  if v_ip_n >= 20 then v_wait := greatest(v_wait, ceil(extract(epoch from (v_ip_old + c_win - now())))::int); end if;
  if v_n_n >= 8 then v_wait := greatest(v_wait, ceil(extract(epoch from (v_n_old + c_win - now())))::int); end if;
  if v_pair_n >= 5 then v_wait := greatest(v_wait, ceil(extract(epoch from (v_pair_old + c_win - now())))::int); end if;

  if v_wait > 0 then return json_build_object('allowed', false, 'retry_after', least(v_wait, 900)); end if;
  return json_build_object('allowed', true, 'retry_after', 0);
end;
$$;

-- Catat hasil percobaan. Login berhasil menghapus catatan gagal username itu dari IP yang sama (pemilik asli tidak ikut terkunci).
create or replace function public.nn_login_record(p_ip text, p_name text, p_ok boolean)
returns void language plpgsql security definer set search_path = public as $$
declare
  v_ip text := left(coalesce(p_ip, ''), 80);
  v_n text := left(lower(btrim(coalesce(p_name, ''))), 20);
begin
  insert into public.nn_login_log (ip, uname, ok) values (v_ip, v_n, coalesce(p_ok, false));
  if coalesce(p_ok, false) then
    delete from public.nn_login_log where ip = v_ip and uname = v_n and not ok;
  end if;
  -- bersih-bersih sesekali: catatan > 2 hari
  if random() < 0.02 then delete from public.nn_login_log where created_at < now() - interval '2 days'; end if;
end;
$$;

-- Hanya service_role (Edge Function). anon / authenticated TIDAK boleh memanggil.
revoke all on function public.nn_login_allowed(text, text) from public, anon, authenticated;
revoke all on function public.nn_login_record(text, text, boolean) from public, anon, authenticated;
grant execute on function public.nn_login_allowed(text, text) to service_role;
grant execute on function public.nn_login_record(text, text, boolean) to service_role;
