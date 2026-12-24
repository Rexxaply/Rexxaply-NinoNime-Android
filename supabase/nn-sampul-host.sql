-- NinoNime · Sampul diskusi yang kosong. Jalankan SEKALI di Supabase SQL Editor (aman diulang), sesudah nn-media-guard.sql.
--
-- nn_cover_clean membuang sampul dari host yang tidak ada di nn_cover_hosts. Host sampul Drama & Film (TMDB), Kuronime, dan alamat
-- Samehadaku yang baru belum pernah didaftarkan, jadi komentar di judul itu tersimpan tanpa sampul.

-- 1. Host sampul milik sumber yang sudah dipakai aplikasi. Bila satu sumber pindah alamat lagi, tambahkan di sini.
insert into public.nn_cover_hosts (host) values
  ('image.tmdb.org'),                                  -- Drama & Film
  ('aoneroom.com'),                                    -- Drama (pbcdn / pbcdnw)
  ('poster.assetsy.de'),                               -- Drama VIP
  ('blurayufr.site'),
  ('images.kuroni.me'),                                -- Kuronime
  ('samehadaku.si')                                    -- Samehadaku
on conflict do nothing;

-- 2. Komentar lama yang sampulnya kosong diisi dari riwayat tonton, lanjut tonton, dan favorit judul yang sama: alamat yang paling banyak
--    dipakai, dan tetap harus lolos nn_cover_clean. Komentar yang sudah punya sampul tidak disentuh.
with calon as (
  select anime_id, public.nn_cover_clean(cover) as cover from public.nn_watch_log
  union all select anime_id, public.nn_cover_clean(cover) from public.nn_resume where not coalesce(deleted, false)
  union all select anime_id, public.nn_cover_clean(cover) from public.nn_saved
), pilih as (
  select anime_id, mode() within group (order by cover) as cover from calon
  where cover is not null and anime_id in (select anime_id from public.nn_comments where anime_cover is null)
  group by anime_id
)
update public.nn_comments c set anime_cover = p.cover from pilih p where p.anime_id = c.anime_id and c.anime_cover is null;
