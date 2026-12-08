-- NinoNime · Kunci sumber judul untuk komentar/Diskusi ("Buka info anime"). DRAF: BELUM DIJALANKAN. Aman diulang.
-- Jalankan SESUDAH nn-media.sql (butuh tabel nn_keypass). Tidak mengubah tabel/fungsi komentar yang sudah ada.
--
-- Masalah: komentar hanya menyimpan anime_id + judul + sampul. Untuk judul sumber nyata (Drama/Film MovieBox, Donghua, Anime sumber lokal)
-- id hanyalah CRC32 dari slug, jadi kunci sumbernya (slug/path) tidak bisa dipulihkan dari id, dan Info anime gagal dimuat pada orang
-- yang belum pernah membuka judul itu. Aplikasi sudah mencari kuncinya lewat judul (Tahap 1); tabel ini menyimpan kuncinya sekali
-- sehingga pembukaan berikutnya langsung berhasil tanpa pencarian.
--
-- Mengapa tabel pemetaan terpisah (bukan kolom baru di nn_comments + perluasan 4 fungsi komentar): nn_comment_add memuat pengerasan
-- keamanan (M-3, batas laju, keypass) yang tidak layak ditulis ulang tanpa bisa menjalankannya; satu baris per judul (bukan per komentar)
-- lebih hemat; dan komentar lama ikut tertolong begitu salah satu pengguna membuka/mengomentari judulnya.
--
-- Keamanan baris (semua dicek di server, dan klien memeriksa ulang rumus id-nya sebelum memakai):
--   • kategori/sumber hanya dari daftar putih (18+ / nekopoi TIDAK PERNAH masuk) dan harus cocok dengan rentang id sumbernya;
--   • kunci: 1–300 karakter, hanya A-Z a-z 0-9 / _ . : % ~ + = & -, tanpa "..";
--   • tulis-sekali (baris pertama menang; tidak bisa ditimpa pengguna lain); koreksi lewat SQL oleh admin (lihat bawah);
--   • hanya pemegang keypass aktif, maks 60 judul baru per jam per pengguna; tabel tertutup untuk klien (RLS, hanya lewat dua fungsi).

create table if not exists public.nn_title_src (
  anime_id   bigint primary key,
  category   text not null,
  source_id  text not null,
  source_key text not null,
  created_by uuid references auth.users (id) on delete set null,
  created_at timestamptz not null default now(),
  constraint nn_title_src_key check (
    char_length(source_key) between 1 and 300 and source_key ~ '^[A-Za-z0-9/_.:%~+=&-]+$' and position('..' in source_key) = 0),
  -- sumber ↔ kategori ↔ rentang id (SourceRanges di aplikasi: tiap sumber 200 juta id sejak offsetnya)
  constraint nn_title_src_range check (
       (source_id = 'drama'      and category = 'DRAMA'   and anime_id >=   800000000 and anime_id < 1000000000)
    or (source_id = 'kuronime'   and category = 'ANIME'   and anime_id >=  1000000000 and anime_id < 1200000000)
    or (source_id = 'anichin'    and category = 'DONGHUA' and anime_id >=  1200000000 and anime_id < 1400000000)
    or (source_id = 'animasu'    and category = 'ANIME'   and anime_id >=  1600000000 and anime_id < 1800000000)
    or (source_id = 'samehadaku' and category = 'ANIME'   and anime_id >=  1800000000 and anime_id < 2000000000))
);
create index if not exists nn_title_src_by_idx on public.nn_title_src (created_by, created_at);
alter table public.nn_title_src enable row level security;
revoke all on table public.nn_title_src from anon, authenticated;

-- Catat kunci sumber satu judul (tulis-sekali). Nilai tidak sah / batas laju terlampaui: diabaikan diam-diam (tidak mengganggu komentar).
create or replace function public.nn_title_src_put(p_anime bigint, p_category text, p_source text, p_key text)
returns void language plpgsql security definer set search_path = public as $$
declare v_n int;
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then return; end if;
  select count(*) into v_n from public.nn_title_src where created_by = auth.uid() and created_at > now() - interval '1 hour';
  if v_n >= 60 then return; end if;
  begin
    insert into public.nn_title_src (anime_id, category, source_id, source_key, created_by)
    values (p_anime, upper(btrim(coalesce(p_category, ''))), lower(btrim(coalesce(p_source, ''))), btrim(coalesce(p_key, '')), auth.uid())
    on conflict (anime_id) do nothing;
  exception when check_violation then null;
  end;
end;
$$;

-- Baca kunci sumber untuk paling banyak 50 judul sekaligus (satu panggilan per halaman Diskusi).
create or replace function public.nn_title_src_get(p_ids bigint[])
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(json_build_object('anime_id', t.anime_id, 'category', t.category, 'source_id', t.source_id, 'source_key', t.source_key)), '[]'::json)
  from public.nn_title_src t where t.anime_id = any (coalesce(p_ids[1:50], '{}'::bigint[]));
$$;

revoke all on function public.nn_title_src_put(bigint, text, text, text) from public, anon;
revoke all on function public.nn_title_src_get(bigint[]) from public, anon;
grant execute on function public.nn_title_src_put(bigint, text, text, text) to authenticated;
grant execute on function public.nn_title_src_get(bigint[]) to authenticated;

-- ---------------------------------------------------------------------------------------------------------
-- Uji cepat (tanpa meninggalkan data: transaksi dibatalkan di akhir). Jalankan terpisah di SQL Editor bila mau:
--   begin;
--   insert into public.nn_title_src (anime_id, category, source_id, source_key) values (800000123, 'DRAMA', 'drama', 'mb:the-odyssey');
--   -- harus GAGAL (check_violation) satu per satu:
--   --   insert ... (800000123, 'ANIME', 'drama', 'mb:x');        kategori salah
--   --   insert ... (1450000000, 'MATURE', 'nekopoi', 'x');        18+ ditolak
--   --   insert ... (800000124, 'DRAMA', 'drama', 'mb:../x');      ".." ditolak
--   --   insert ... (800000125, 'DRAMA', 'drama', 'mb:a b');       spasi ditolak
--   rollback;
-- Koreksi / hapus pemetaan yang salah (admin, di SQL Editor):  delete from public.nn_title_src where anime_id = <id>;
