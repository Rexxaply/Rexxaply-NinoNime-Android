-- NinoNime · LANGKAH TERAKHIR H-1: cabut akses publik ke nn_login_email (pemetaan username → email).
-- JALANKAN HANYA SETELAH:
--   1) nn-login-guard.sql sudah dijalankan,
--   2) Edge Function `username-login` sudah di-deploy dan diuji (login username berhasil lewat fungsi itu),
--   3) APK baru (yang memanggil username-login) sudah dirilis dan dipakai pengguna.
-- APK LAMA memanggil nn_login_email langsung → setelah file ini dijalankan, login pakai USERNAME di APK lama gagal
-- (login pakai EMAIL tetap jalan). Jalankan di SEMUA server database yang dipakai aplikasi (utama dan cadangan).
-- Aman diulang.

revoke all on function public.nn_login_email(text) from public, anon, authenticated;
grant execute on function public.nn_login_email(text) to service_role;   -- hanya Edge Function (service role) yang boleh memakainya
