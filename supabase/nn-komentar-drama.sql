-- NinoNime · DRAFT OPSIONAL: batas nomor episode komentar untuk DRAMA. BELUM DIJALANKAN.
-- Kode episode DRAMA = season*1000 + nomor (S5E1 = 5001), sedangkan constraint lama membatasi kolom episode 0..5000,
-- jadi komentar episode di Season 5 ke atas akan ditolak server. Aman diulang; hanya melonggarkan batas atas ke 100000
-- (sama dengan batas nn_resume). Jalankan hanya bila Season ≥ 5 memang dipakai.
-- ---------------------------------------------------------------------------------------------------------
alter table public.nn_comments drop constraint if exists nn_comments_ep;
alter table public.nn_comments add constraint nn_comments_ep check (episode between 0 and 100000);
