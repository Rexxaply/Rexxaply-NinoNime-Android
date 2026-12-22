-- NinoNime · Pemantau keamanan (peringatan dini lewat email dari Rexxa Bot). JALANKAN MANUAL di Supabase SQL Editor. Aman diulang.
-- Prasyarat: nn-bot-notif.sql (nn_bot_ok), nn-login-guard.sql (nn_login_log), nn-health.sql (nn_error_log).
-- Hanya MEMBACA data (SELECT). Sengaja TIDAK "stable": nn_bot_ok mencatat last_used_at (UPDATE) dan PostgREST menjalankan fungsi stable dalam transaksi baca-saja. Dipanggil bot dengan kunci bot (sama seperti nn_bot_push_pending); tanpa kunci yang sah hasilnya {ok:false}.
-- Tidak mengembalikan email, password, token, maupun isi pesan pengguna: hanya angka, hash IP (sudah hash di nn_login_log),
-- dan id profil staf.

create or replace function public.nn_bot_security_stats(p_key text)
returns json language plpgsql security definer set search_path = public as $$
declare r json;
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  select json_build_object(
    'ok', true,
    'now', now(),
    -- percobaan login gagal (nn_login_log mencatat gagal; yang berhasil diubah menjadi ok)
    'login_fail_10m',   (select count(*) from public.nn_login_log where not ok and created_at > now() - interval '10 minutes'),
    'login_names_10m',  (select count(distinct uname) from public.nn_login_log where not ok and created_at > now() - interval '10 minutes'),
    'login_top_ip_10m', coalesce((select json_agg(t) from (
        select left(ip, 8) as ip, count(*) as n, count(distinct uname) as names
        from public.nn_login_log where not ok and created_at > now() - interval '10 minutes'
        group by ip order by count(*) desc limit 3) t), '[]'::json),
    -- pendaftaran & staf
    'signups_1h',  (select count(*) from public.profiles where created_at > now() - interval '1 hour'),
    'signups_24h', (select count(*) from public.profiles where created_at > now() - interval '24 hours'),
    'staff',  coalesce((select json_agg(json_build_object('id', id, 'role', role) order by id) from public.profiles where role <> 'user'), '[]'::json),
    'banned', (select count(*) from public.profiles where banned),
    'muted',  (select count(*) from public.profiles where muted_until is not null and muted_until > now()),
    -- lonjakan tulis (spam / serangan iseng)
    'chat_10m',     (select count(*) from public.nn_chat where created_at > now() - interval '10 minutes'),
    'comments_10m', (select count(*) from public.nn_comments where created_at > now() - interval '10 minutes'),
    'tombstone_10m',(select count(*) from public.nn_resume where deleted and updated_at > now() - interval '10 minutes'),
    'errors_10m',   (select count(*) from public.nn_error_log where created_at > now() - interval '10 minutes'),
    -- kesehatan pipeline notifikasi & cron
    'push_stuck',  (select count(*) from public.nn_notifications where pushed_at is null and created_at between now() - interval '1 day' and now() - interval '30 minutes')
                 + (select count(*) from public.notifications   where pushed_at is null and created_at between now() - interval '1 day' and now() - interval '30 minutes'),
    'comic_check_age_min', (select extract(epoch from now() - max(checked_at))::int / 60 from public.comic_state),
    'db_mb', (select (pg_database_size(current_database()) / 1048576)::int)
  ) into r;
  return r;
end;
$$;

revoke all on function public.nn_bot_security_stats(text) from public;
grant execute on function public.nn_bot_security_stats(text) to anon, authenticated;
