-- NinoNime · Kenalkan sumber NinoNime 3 (AnimeIndo) & NinoNime 4 (MyNimeku) ke aturan server. Aman diulang.
-- Jalankan sesudah nn-title-source.sql dan nn-media-guard.sql.
--
-- 1. Sampulnya diizinkan. Tanpa ini komentar di judul dari kedua sumber tersimpan tanpa sampul (lihat nn-sampul-host.sql).
insert into public.nn_cover_hosts (host) values ('anime-indo.lol'), ('mynimeku.com') on conflict do nothing;

-- 2. Rentang id-nya diterima di nn_title_src (sama dengan SourceRanges.kt). Tanpa ini kunci sumbernya dibuang diam-diam, dan
--    "Buka info anime" dari Diskusi harus mencari ulang lewat judul.
alter table public.nn_title_src drop constraint if exists nn_title_src_range;
alter table public.nn_title_src add constraint nn_title_src_range check (
     (source_id = 'drama'      and category = 'DRAMA'   and anime_id >=  800000000 and anime_id < 1000000000)
  or (source_id = 'kuronime'   and category = 'ANIME'   and anime_id >= 1000000000 and anime_id < 1200000000)
  or (source_id = 'anichin'    and category = 'DONGHUA' and anime_id >= 1200000000 and anime_id < 1400000000)
  or (source_id = 'animasu'    and category = 'ANIME'   and anime_id >= 1600000000 and anime_id < 1800000000)
  or (source_id = 'samehadaku' and category = 'ANIME'   and anime_id >= 1800000000 and anime_id < 2000000000)
  or (source_id = 'nino3'      and category = 'ANIME'   and anime_id >= 2000000000 and anime_id < 2050000000)
  or (source_id = 'nino4'      and category = 'ANIME'   and anime_id >= 2050000000 and anime_id < 2100000000));
