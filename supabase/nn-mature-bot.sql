-- NinoNime · Aktivasi toggle 18+ otomatis lewat Rexxa Bot (WhatsApp), sama seperti keypass.
-- Pengguna menekan "Hubungi" di Akun → WhatsApp terbuka ke bot dengan Kode ID Top Up → bot memanggil fungsi ini → akses 18+ aktif.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang). Butuh nn-mature-access.sql dan nn-bot-notif.sql (nn_bot_ok).
--
-- HARDENING (Batch 2):
--  • p_wa WAJIB: nomor WhatsApp PENGIRIM pesan ke bot (bot mengirim nomor pengirim, mis. "628123456789" atau "0812-3456-789").
--    Nomor dinormalisasi ke format 62xxxxxxxxxx, dicatat di nn_mature_bot_log, dan dikunci ke akun saat aktivasi pertama
--    (kolom nn_mature_access.activated_wa). Nomor lain tidak bisa mengaktifkan / mengaktifkan ulang akun yang sama.
--  • Satu nomor maks. 3 akun berbeda; 5 percobaan gagal dalam 1 jam mengunci nomor itu 1 jam (mencegah tebak kode TU-).
--  • Semua kegagalan memakai pesan yang SAMA (tidak membocorkan apakah kode ada / nomor cocok).
--  • BOT HARUS DIPERBARUI: wajib mengirim p_wa (nomor pengirim). Tanpa p_wa, fungsi menolak.
--  • Nomor salah-kunci (ganti nomor): admin hapus pengikatan:  update public.nn_mature_access set activated_wa = null where user_id = '<uuid>';

alter table public.nn_mature_access add column if not exists activated_wa text;

-- Batch 3 · M-2 — KEBIJAKAN AKTIVASI 18+
--  • Akun yang DICABUT ADMIN (revoked_by_admin = true) tidak bisa diaktifkan ulang oleh bot; hanya admin
--    (nn_admin_set_mature_access(kode, true) di Panel developer) yang bisa membukanya lagi.
--  • Selain itu kebijakan TETAP TERBUKA seperti sebelumnya: pemilik Kode ID Top Up yang mengirim dari nomor WhatsApp-nya
--    boleh mengaktifkan sendiri (belum ada syarat donasi / persetujuan admin). Bila nanti ingin lebih ketat, ubah di
--    fungsi nn_bot_mature_access di bawah (cek "-- KEBIJAKAN").
alter table public.nn_mature_access add column if not exists revoked_by_admin boolean not null default false;
alter table public.nn_mature_access add column if not exists revoked_at timestamptz;
-- Data lama: baris yang dimatikan oleh admin (updated_by terisi, mature_unlocked = false) ditandai dicabut.
update public.nn_mature_access set revoked_by_admin = true, revoked_at = coalesce(revoked_at, updated_at)
  where not mature_unlocked and updated_by is not null and not revoked_by_admin;

create table if not exists public.nn_mature_bot_log (
  id bigserial primary key,
  wa text not null,                    -- nomor pengirim ternormalisasi (62…)
  user_id uuid references auth.users (id) on delete set null,
  ok boolean not null,
  reason text,
  created_at timestamptz not null default now()
);
create index if not exists nn_mature_bot_log_wa_idx on public.nn_mature_bot_log (wa, created_at desc);
alter table public.nn_mature_bot_log enable row level security;       -- tanpa policy: hanya lewat fungsi / SQL Editor
revoke all on table public.nn_mature_bot_log from anon, authenticated;
revoke all on sequence public.nn_mature_bot_log_id_seq from anon, authenticated;

-- Normalisasi nomor: buang selain angka; 0xxxx → 62xxxx; 8xxxx → 628xxxx; hasil harus 8–15 digit (tanpa 0 di depan), selain itu null.
create or replace function public.nn_wa_norm(p text)
returns text language sql immutable set search_path = public as $$
  select case when d ~ '^[1-9][0-9]{7,14}$' then d end
  from (select case
          when raw like '0%' then '62' || substr(raw, 2)
          when raw like '8%' then '62' || raw
          else raw end as d
        from (select regexp_replace(coalesce(p, ''), '\D', '', 'g') as raw) a) b;
$$;
revoke all on function public.nn_wa_norm(text) from public, anon, authenticated;

create or replace function public.nn_bot_mature_access(p_key text, p_topup_code text, p_wa text default null)
returns json language plpgsql security definer set search_path = public as $$
declare
  v_uid uuid; v_name text; v_was boolean; v_bound text; v_revoked boolean;
  v_code text := upper(btrim(coalesce(p_topup_code, '')));
  v_wa text := public.nn_wa_norm(p_wa);
  v_msg constant text := 'Aktivasi gagal. Periksa Kode ID Top Up dan nomor pengirim.';   -- SAMA untuk semua penyebab gagal
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  if v_wa is null then return json_build_object('ok', false, 'error', v_msg); end if;

  -- kunci sementara: 5 percobaan gagal dalam 1 jam dari nomor yang sama
  if (select count(*) from public.nn_mature_bot_log where wa = v_wa and not ok and created_at > now() - interval '1 hour') >= 5 then
    return json_build_object('ok', false, 'error', v_msg);
  end if;

  if v_code !~ '^TU-[A-Z0-9]{8}$' then
    insert into public.nn_mature_bot_log (wa, ok, reason) values (v_wa, false, 'format');
    return json_build_object('ok', false, 'error', v_msg);
  end if;
  select user_id into v_uid from public.nn_topup_id where code = v_code;
  if v_uid is null then
    insert into public.nn_mature_bot_log (wa, ok, reason) values (v_wa, false, 'notfound');
    return json_build_object('ok', false, 'error', v_msg);
  end if;

  select mature_unlocked, activated_wa, revoked_by_admin into v_was, v_bound, v_revoked from public.nn_mature_access where user_id = v_uid;
  -- KEBIJAKAN: dicabut admin → bot tidak boleh mengaktifkan ulang (pesan gagal sama, tidak membocorkan alasan)
  if coalesce(v_revoked, false) then
    insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, false, 'revoked');
    return json_build_object('ok', false, 'error', v_msg);
  end if;
  if v_bound is not null and v_bound <> v_wa then
    insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, false, 'wa_mismatch');
    return json_build_object('ok', false, 'error', v_msg);
  end if;
  if v_bound is null and (select count(distinct user_id) from public.nn_mature_bot_log
                          where wa = v_wa and ok and user_id <> v_uid) >= 3 then
    insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, false, 'wa_many');
    return json_build_object('ok', false, 'error', v_msg);
  end if;

  insert into public.nn_mature_access (user_id, mature_unlocked, updated_at, updated_by, activated_wa)
    values (v_uid, true, now(), null, v_wa)
    on conflict (user_id) do update set mature_unlocked = true, updated_at = now(), updated_by = null,
      activated_wa = coalesce(public.nn_mature_access.activated_wa, excluded.activated_wa);
  insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, true, 'ok');

  select username into v_name from public.nn_profiles where user_id = v_uid limit 1;
  return json_build_object('ok', true, 'already', coalesce(v_was, false), 'username', coalesce(v_name, 'pengguna'));
end;
$$;
revoke all on function public.nn_bot_mature_access(text, text, text) from public, anon, authenticated;
grant execute on function public.nn_bot_mature_access(text, text, text) to anon, authenticated;   -- dipanggil bot dengan kunci publik + kunci bot (divalidasi di dalam)
