-- NinoNime · tahap 5: tab Favorit. Jalankan SETELAH nn-social.sql (di SQL Editor Supabase, aman diulang).
-- Menambah kategori, sumber, dan keadaan tayang pada anime yang disimpan, supaya tab Favorit bisa membuka Info
-- dengan sumber yang benar dan menyaring Ongoing / Tamat. Aplikasi tetap jalan bila file ini belum dijalankan
-- (Favorit hanya memakai judul & sampul, filter memakai data yang sudah ada di HP).

alter table public.nn_saved add column if not exists category  text not null default 'ANIME';
alter table public.nn_saved add column if not exists source_id text not null default '';
alter table public.nn_saved add column if not exists air       text not null default '';   -- ONGOING | TAMAT | DITUNDA | OTHER | ''

-- simpan / ubah lonceng; p_notify null = biarkan nilai lama. Kategori/sumber/keadaan tayang baru hanya menimpa bila dikirim.
drop function if exists public.nn_save_anime(bigint, text, text, boolean);
create or replace function public.nn_save_anime(
  p_anime bigint, p_title text, p_cover text default null, p_notify boolean default null,
  p_category text default null, p_source text default null, p_air text default null)
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
  insert into public.nn_saved (user_id, anime_id, title, cover, notify, category, source_id, air)
  values (auth.uid(), p_anime, left(coalesce(p_title, ''), 300), left(p_cover, 1000), coalesce(p_notify, false),
          upper(left(coalesce(p_category, 'ANIME'), 12)), left(coalesce(p_source, ''), 40), left(coalesce(p_air, ''), 12))
  on conflict (user_id, anime_id) do update
    set title     = excluded.title,
        cover     = coalesce(excluded.cover, public.nn_saved.cover),
        notify    = coalesce(p_notify, public.nn_saved.notify),
        category  = case when p_category is null then public.nn_saved.category  else excluded.category  end,
        source_id = case when p_source   is null then public.nn_saved.source_id else excluded.source_id end,
        air       = case when p_air      is null then public.nn_saved.air       else excluded.air       end;
  return public.nn_saved_state(p_anime);
end;
$$;

-- daftar simpanan milik sendiri (tab Favorit)
drop function if exists public.nn_saved_list();
create or replace function public.nn_saved_list()
returns table (anime_id bigint, title text, cover text, notify boolean, added_at timestamptz, category text, source_id text, air text)
language sql stable security definer set search_path = public as $$
  select s.anime_id, s.title, s.cover, s.notify, s.added_at, s.category, s.source_id, s.air from public.nn_saved s
  where s.user_id = auth.uid() order by s.added_at desc limit 500;
$$;

do $$
declare f text;
begin
  foreach f in array array['nn_save_anime(bigint,text,text,boolean,text,text,text)', 'nn_saved_list()'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
