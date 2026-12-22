-- Chapter terbaru koleksi manga langsung dari server (comic_state, diperbarui cron ninokuu-api), satu panggilan ringan.
-- JALANKAN MANUAL di Supabase SQL Editor (aplikasi/agen tidak menulis DB). Aman diulang. Hanya membaca; tidak mengubah tabel.
-- Mengembalikan, untuk komik di koleksi PEMANGGIL saja, chapter terbaru yang tercatat server (komik berlonceng yang dicek cron).
-- Tanpa fungsi ini aplikasi tetap jalan seperti sebelumnya (cek per komik dari HP).

create or replace function public.nn_komik_latest()
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(json_build_object(
           'source', c.source, 'comic_id', c.comic_id, 'ch', c.last_chapter, 'num', c.last_num,
           'at', to_char(c.checked_at at time zone 'utc', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
           -- age hanya bila cek terakhir BERHASIL (last_error kosong). Cek gagal (mis. situs diblokir Cloudflare untuk server)
           -- tetap memperbarui checked_at; tanpa syarat ini aplikasi mengira komik "baru dicek" dan berhenti mengecek dari HP.
           'age', case when c.last_error is null then greatest(0, extract(epoch from (now() - c.checked_at))::int) end)), '[]'::json)
  from public.comic_state c
  where auth.uid() is not null and c.last_chapter is not null and c.checked_at is not null
    and exists (select 1 from public.library l where l.user_id = auth.uid() and l.source = c.source and l.comic_id = c.comic_id);
$$;

revoke all on function public.nn_komik_latest() from public, anon;
grant execute on function public.nn_komik_latest() to authenticated;
