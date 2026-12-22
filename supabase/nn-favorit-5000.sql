-- NinoNime · batas judul tersimpan (tab Favorit / Koleksi anime) dinaikkan dari 500 menjadi 5000 per akun.
-- JALANKAN MANUAL di Supabase SQL Editor (aplikasi/agen tidak menulis DB), SESUDAH nn-audit-2026-12.sql dan nn-source-key.sql. Aman diulang.
-- Aplikasi tidak perlu diubah: nn_saved_list() mengembalikan larik JSON dengan kolom yang sama seperti sebelumnya.
--
--   1. nn_save_anime: batas 5000 (sebelumnya 500; isi fungsi selain angka batas tidak berubah).
--   2. nn_saved_list: limit 5000, dan hasilnya kini SATU nilai json (bukan baris tabel). Hasil berbentuk baris dipotong diam-diam
--      oleh PostgREST pada db-max-rows (bawaan Supabase 1000), sehingga daftar >1000 judul akan terpotong tanpa pesan.
--      Nilai json tunggal tidak kena batas itu. Bentuk JSON-nya sama dengan hasil lama (larik objek).
-- Catatan egress: satu pemuatan daftar penuh 5000 judul sekitar 1-2 MB; aplikasi memuatnya hanya saat tab Favorit dibuka dan menyimpannya di HP.

create or replace function public.nn_save_anime(p_anime bigint, p_title text, p_cover text default null, p_notify boolean default null,
  p_category text default null, p_source text default null, p_air text default null, p_source_key text default null)
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if p_anime is null or p_anime <= 0 then raise exception 'ID judul tidak valid.'; end if;
  -- batas per pengguna (judul baru saja; memperbarui judul yang sudah ada selalu boleh)
  if not exists (select 1 from public.nn_saved where user_id = auth.uid() and anime_id = p_anime) then
    perform pg_advisory_xact_lock(hashtextextended('nn_saved:' || auth.uid()::text, 0));
    if (select count(*) from public.nn_saved where user_id = auth.uid()) >= 5000 then
      raise exception 'Batas 5000 judul tersimpan tercapai. Hapus beberapa judul dulu.';
    end if;
  end if;
  insert into public.nn_saved (user_id, anime_id, title, cover, notify, category, source_id, air, source_key)
  values (auth.uid(), p_anime, left(coalesce(p_title, ''), 300), left(p_cover, 1000), coalesce(p_notify, false),
          upper(left(coalesce(p_category, 'ANIME'), 12)), left(coalesce(p_source, ''), 40), left(coalesce(p_air, ''), 12),
          left(coalesce(p_source_key, ''), 500))
  on conflict (user_id, anime_id) do update
    set title      = excluded.title,
        cover      = coalesce(excluded.cover, public.nn_saved.cover),
        notify     = coalesce(p_notify, public.nn_saved.notify),
        category   = case when p_category   is null then public.nn_saved.category   else excluded.category   end,
        source_id  = case when p_source     is null then public.nn_saved.source_id  else excluded.source_id  end,
        air        = case when p_air        is null then public.nn_saved.air        else excluded.air        end,
        source_key = case when p_source_key is null then public.nn_saved.source_key else excluded.source_key end;
  return public.nn_saved_state(p_anime);
end;
$$;

drop function if exists public.nn_saved_list();
create or replace function public.nn_saved_list()
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(json_build_object(
           'anime_id', x.anime_id, 'title', x.title, 'cover', x.cover, 'notify', x.notify, 'added_at', x.added_at,
           'category', x.category, 'source_id', x.source_id, 'air', x.air, 'source_key', x.source_key) order by x.added_at desc), '[]'::json)
  from (select s.* from public.nn_saved s where s.user_id = auth.uid() order by s.added_at desc limit 5000) x;
$$;

do $$
declare f text;
begin
  foreach f in array array['nn_save_anime(bigint,text,text,boolean,text,text,text,text)', 'nn_saved_list()'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
