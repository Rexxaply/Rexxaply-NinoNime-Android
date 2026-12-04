-- NinoNime · Aktivasi toggle 18+ otomatis lewat Rexxa Bot (WhatsApp), sama seperti keypass.
-- Pengguna menekan "Hubungi" di Akun → WhatsApp terbuka ke bot dengan Kode ID Top Up → bot memanggil fungsi ini → akses 18+ aktif.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang). Butuh nn-mature-access.sql dan nn-bot-notif.sql (nn_bot_ok).
create or replace function public.nn_bot_mature_access(p_key text, p_topup_code text, p_wa text default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_name text; v_was boolean; v_code text := upper(btrim(coalesce(p_topup_code, '')));
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  if v_code !~ '^TU-[A-Z0-9]{8}$' then return json_build_object('ok', false, 'error', 'Format Kode ID Top Up tidak valid.'); end if;
  select user_id into v_uid from public.nn_topup_id where code = v_code;
  if v_uid is null then return json_build_object('ok', false, 'error', 'Kode ID Top Up tidak ditemukan.'); end if;
  select mature_unlocked into v_was from public.nn_mature_access where user_id = v_uid;
  insert into public.nn_mature_access (user_id, mature_unlocked, updated_at, updated_by)
    values (v_uid, true, now(), null)
    on conflict (user_id) do update set mature_unlocked = true, updated_at = now(), updated_by = null;
  select username into v_name from public.nn_profiles where user_id = v_uid limit 1;
  return json_build_object('ok', true, 'already', coalesce(v_was, false), 'username', coalesce(v_name, 'pengguna'));
end;
$$;
revoke all on function public.nn_bot_mature_access(text, text, text) from public, anon, authenticated;
grant execute on function public.nn_bot_mature_access(text, text, text) to anon, authenticated;   -- dipanggil bot dengan kunci publik + kunci bot (divalidasi di dalam)
