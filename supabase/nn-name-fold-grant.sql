-- Perbaikan: "permission denied for function name_fold" saat pengguna mengubah baris profiles (mis. ganti foto/avatar).
-- Pemicu profiles_guard berjalan sebagai pengguna, memanggil name_is_reserved → name_fold, tetapi name_fold tidak punya izin EXECUTE
-- untuk role authenticated. name_fold hanya fungsi murni pengubah teks (immutable, tanpa akses tabel), jadi aman diberi izin.
grant execute on function public.name_fold(text, text) to authenticated;
