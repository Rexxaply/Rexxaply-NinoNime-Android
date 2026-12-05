-- PENTING: versi terbaru nn_uname / nn_change_username / nn_set_display_name / nn_reserve_username / nn_username_free ada di
--   nn-name-guard.sql. Bila file ini dijalankan ulang, jalankan nn-name-guard.sql lagi sesudahnya.
-- NinoNime · Hardening reservasi username (Batch 3 · M-1). Jalankan SEKALI di Supabase SQL Editor (aman diulang).
--
-- Masalah lama: nn_reserve_username bisa dipanggil siapa saja (anon) dengan email orang lain:
--   • menghapus reservasi aktif milik pemilik email itu, dan menahan username sampai 7 hari;
--   • batas total 3000 reservasi aktif bisa dipenuhi satu orang → pendaftaran semua orang macet (DoS).
--
-- Aturan baru:
--   • TTL reservasi 15 menit (bukan 7 hari).
--   • Maks. SATU reservasi per email. Reservasi AKTIF milik email itu tidak pernah dihapus oleh pemanggilan lain:
--       - username sama      → sukses tanpa memperpanjang waktu;
--       - username berbeda   → ditolak, kecuali pemanggilnya IP yang sama dengan yang memesan (pengguna asli yang
--                              ganti pilihan username sebelum mendaftar); selain itu tunggu reservasi habis (≤ 15 menit).
--   • Batas percobaan: per email 8/jam, per IP 40/jam (IP disimpan sebagai hash MD5, bukan IP asli).
--   • Batas total reservasi aktif dilonggarkan 3000 → 20000.
--   • Reservasi kedaluwarsa TIDAK langsung dihapus: nn_claim_username masih boleh mengklaimnya sampai 3 hari
--     (pengguna yang baru mengonfirmasi email setelah >15 menit tidak kehilangan username-nya). Username dari reservasi
--     kedaluwarsa tetap bisa dipesan orang lain: baris kedaluwarsa itu diambil alih. Baris > 3 hari dibersihkan.
--
-- Catatan: pastikan IP klien sampai ke database (PostgREST mengisi request.headers). Bila header IP tidak ada,
-- batas per IP dilewati (batas per email tetap jalan).

create table if not exists public.nn_reserve_log (
  id bigserial primary key,
  ip text,                      -- hash MD5 IP (boleh null)
  email_h text not null,        -- hash MD5 email
  ok boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists nn_reserve_log_email_idx on public.nn_reserve_log (email_h, id desc);
create index if not exists nn_reserve_log_ip_idx on public.nn_reserve_log (ip, created_at desc);
alter table public.nn_reserve_log enable row level security;          -- tanpa policy: hanya lewat fungsi
revoke all on table public.nn_reserve_log from anon, authenticated;
revoke all on sequence public.nn_reserve_log_id_seq from anon, authenticated;

create or replace function public.nn_reserve_username(p_username text, p_email text)
returns json language plpgsql security definer set search_path = public as $$
declare
  u text := lower(trim(coalesce(p_username, '')));
  e text := lower(trim(coalesce(p_email, '')));
  c_ttl constant interval := interval '15 minutes';
  v_hdr json; v_ip text; v_eh text; v_log bigint; v_old record; v_last_ip text; v_other record;
begin
  if u !~ '^[a-z][a-z0-9_.]{2,19}$' then return json_build_object('ok', false, 'error', 'Format username tidak valid.'); end if;
  if e !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' or length(e) > 254 then return json_build_object('ok', false, 'error', 'Format email tidak valid.'); end if;

  -- IP klien (header proxy), disimpan sebagai hash
  begin v_hdr := nullif(current_setting('request.headers', true), '')::json; exception when others then v_hdr := null; end;
  v_ip := nullif(btrim(split_part(coalesce(v_hdr ->> 'cf-connecting-ip', v_hdr ->> 'x-forwarded-for', ''), ',', 1)), '');
  if v_ip is not null then v_ip := md5(v_ip); end if;
  v_eh := md5(e);

  -- serialisasi per email (tidak ada dua pemanggilan bersamaan untuk email yang sama)
  perform pg_advisory_xact_lock(hashtextextended('nnres:' || e, 0));

  if (select count(*) from public.nn_reserve_log where email_h = v_eh and created_at > now() - interval '1 hour') >= 8 then
    return json_build_object('ok', false, 'error', 'Terlalu banyak percobaan. Coba lagi nanti.');
  end if;
  if v_ip is not null and (select count(*) from public.nn_reserve_log where ip = v_ip and created_at > now() - interval '1 hour') >= 40 then
    return json_build_object('ok', false, 'error', 'Terlalu banyak percobaan. Coba lagi nanti.');
  end if;
  insert into public.nn_reserve_log (ip, email_h) values (v_ip, v_eh) returning id into v_log;

  -- bersih-bersih sesekali
  if random() < 0.05 then
    delete from public.nn_reserve_log where created_at < now() - interval '1 day';
    delete from public.nn_profiles where user_id is null and reserved_until <= now() - interval '3 days';
  end if;

  if (select count(*) from public.nn_profiles where user_id is null and reserved_until > now()) > 20000 then
    return json_build_object('ok', false, 'error', 'Server sedang ramai. Coba lagi nanti.');
  end if;

  -- reservasi milik email ini (maks. satu)
  select id, username, reserved_until into v_old from public.nn_profiles
    where user_id is null and lower(reserved_email) = e order by created_at desc limit 1;
  if found then
    if v_old.reserved_until > now() then
      -- reservasi AKTIF
      if lower(v_old.username) = u then
        update public.nn_reserve_log set ok = true where id = v_log;
        return json_build_object('ok', true, 'username', u);            -- sudah milik email ini; waktu TIDAK diperpanjang
      end if;
      select ip into v_last_ip from public.nn_reserve_log where email_h = v_eh and ok order by id desc limit 1;
      if v_ip is null or v_last_ip is null or v_ip <> v_last_ip then
        return json_build_object('ok', false, 'error', 'Email ini sedang dipakai untuk memesan username. Tunggu sekitar 15 menit, atau lanjutkan dengan username yang sama.');
      end if;
      -- IP sama dengan pemesan sebelumnya: pengguna asli mengganti pilihan username
    end if;
    delete from public.nn_profiles where id = v_old.id;
  end if;

  -- pesan; username yang dipegang reservasi KEDALUWARSA milik email lain diambil alih
  for i in 1..2 loop
    begin
      insert into public.nn_profiles (username, reserved_email, reserved_until) values (u, e, now() + c_ttl);
      update public.nn_reserve_log set ok = true where id = v_log;
      return json_build_object('ok', true, 'username', u);
    exception when unique_violation then
      select user_id, reserved_until into v_other from public.nn_profiles where lower(username) = u limit 1;
      if i = 1 and found and v_other.user_id is null and v_other.reserved_until <= now() then
        delete from public.nn_profiles where user_id is null and reserved_until <= now() and lower(username) = u;
      else
        return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
      end if;
    end;
  end loop;
  return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
end;
$$;
revoke all on function public.nn_reserve_username(text, text) from public;
grant execute on function public.nn_reserve_username(text, text) to anon, authenticated;   -- dipanggil sebelum daftar (belum login)

-- Klaim username setelah masuk: sekarang menerima reservasi sampai 3 hari lewat TTL (email sudah terverifikasi saat masuk),
-- supaya konfirmasi email yang lambat (> 15 menit) tidak menghilangkan username.
create or replace function public.nn_claim_username()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); em text; u text;
begin
  if uid is null then return json_build_object('ok', false); end if;
  select username into u from public.nn_profiles where user_id = uid;
  if u is not null then return json_build_object('ok', true, 'username', u); end if;
  select lower(x.email) into em from auth.users x where x.id = uid;
  update public.nn_profiles set user_id = uid, reserved_until = null
    where id = (select id from public.nn_profiles
                where user_id is null and lower(reserved_email) = em and reserved_until > now() - interval '3 days'
                order by created_at desc limit 1)
    returning username into u;
  if u is null then return json_build_object('ok', false); end if;
  return json_build_object('ok', true, 'username', u);
end;
$$;
