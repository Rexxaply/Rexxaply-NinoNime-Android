-- NinoNime · Perbaikan audit keamanan Desember 2026, tahap 2.
-- Jalankan SEKALI di Supabase SQL Editor SESUDAH nn-audit-2026-12.sql (aman diulang). Tidak mengubah aplikasi:
-- klien tetap memanggil nn_resume_push / nn_resume_pull / nn_resume_delete dengan argumen yang sama.
--
-- Isi:
--   1. nn_resume_delete: tanda hapus (tombstone) dikosongkan (judul, sampul, source_key, source_id) dan jumlahnya
--      dibatasi per akun. Sebelumnya tombstone mempertahankan isi lama (sampai ~1,7 KB per baris) dan TIDAK ikut batas
--      220 baris, sedangkan pembersihan hanya menghapus tanda hapus yang berumur > 30 hari. Satu akun bisa menambah
--      ~500 tombstone per menit (push 50 item baru + hapus 50 id, dibatasi 20 panggilan/menit bersama) = sekitar 1,2 GB
--      per hari, cukup untuk menghabiskan kuota database. nn_resume_pull sudah mengembalikan string kosong untuk baris
--      yang dihapus, jadi pengosongan tidak mengubah apa pun bagi klien.
--   2. Pembersihan sekali jalan untuk data yang sudah ada: kosongkan isi tombstone lama dan pangkas yang melebihi batas.
--
-- Batas tombstone: 1000 per akun (yang terbaru berdasarkan updated_at). Tombstone yang lebih tua dari batas itu dibuang;
-- perangkat yang belum sinkron selama itu bisa menghidupkan kembali item yang dihapus (sama seperti pembersihan 30 hari lama).

-- ============================================================================
-- 1. nn_resume_delete: tombstone kecil + batas jumlah
-- ============================================================================
create or replace function public.nn_resume_delete(p_ids bigint[], p_at bigint)
returns json language plpgsql security definer set search_path = public as $$
declare
  uid uuid := auth.uid();
  now_ms bigint := (extract(epoch from clock_timestamp()) * 1000)::bigint;
  at_v bigint; n int;
begin
  if uid is null then raise exception 'login'; end if;
  if p_ids is null or coalesce(array_length(p_ids, 1), 0) = 0 then return json_build_object('ok', true, 'n', 0); end if;
  if array_length(p_ids, 1) > 200 then raise exception 'terlalu banyak'; end if;
  if not public.nn_resume_hit(20) then return json_build_object('ok', false, 'throttled', true); end if;
  at_v := least(greatest(coalesce(p_at, now_ms), 0), now_ms + 60000);
  -- tanda hapus (bukan hapus fisik) supaya penghapusan ikut ke perangkat lain; isinya tidak perlu disimpan
  update public.nn_resume set deleted = true, at_ms = greatest(at_ms, at_v), eps_done = '{}',
         title = '', cover = '', source_key = '', source_id = '', episode = 0, pos_ms = 0, dur_ms = 0,
         seq = nextval('public.nn_resume_seq'), updated_at = now()
   where user_id = uid and anime_id = any (p_ids) and at_ms <= at_v;
  get diagnostics n = row_count;

  -- batasi jumlah tombstone per akun: simpan 1000 yang terbaru
  delete from public.nn_resume
   where user_id = uid and deleted and anime_id in (
     select anime_id from public.nn_resume where user_id = uid and deleted order by updated_at desc, anime_id desc offset 1000);

  return json_build_object('ok', true, 'n', n);
end;
$$;

do $$ declare f text; begin
  foreach f in array array['nn_resume_delete(bigint[], bigint)'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;

-- ============================================================================
-- 2. Pembersihan data yang sudah ada (sekali jalan, aman diulang)
-- ============================================================================
-- (a) kosongkan isi tombstone lama
update public.nn_resume
   set title = '', cover = '', source_key = '', source_id = '', episode = 0, pos_ms = 0, dur_ms = 0
 where deleted and (title <> '' or cover <> '' or source_key <> '' or source_id <> '' or episode <> 0 or pos_ms <> 0 or dur_ms <> 0);

-- (b) pangkas tombstone yang melebihi 1000 per akun (yang terbaru dipertahankan)
delete from public.nn_resume r
 using (select user_id, anime_id,
               row_number() over (partition by user_id order by updated_at desc, anime_id desc) as rn
          from public.nn_resume where deleted) x
 where r.user_id = x.user_id and r.anime_id = x.anime_id and r.deleted and x.rn > 1000;
