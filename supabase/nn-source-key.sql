-- NinoNime · Tahap 6: kunci sumber (source_key) pada anime yang disimpan / berlonceng.
-- Jalankan SESUDAH nn-favorit.sql (dan nn-bot-notif.sql bila bot notifikasi dipakai). Aman diulang.
-- Gunanya: bot notifikasi bisa mengecek daftar episode ASLI di sumbernya memakai source_id + source_key
-- (seperti pengecek chapter Ninokuu), bukan hanya jadwal Jikan. Aplikasi tetap jalan bila file ini belum dijalankan.

alter table public.nn_saved add column if not exists source_key text not null default '';

-- simpan / ubah lonceng; argumen null = biarkan nilai lama
drop function if exists public.nn_save_anime(bigint, text, text, boolean, text, text, text);
create or replace function public.nn_save_anime(
  p_anime bigint, p_title text, p_cover text default null, p_notify boolean default null,
  p_category text default null, p_source text default null, p_air text default null, p_source_key text default null)
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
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
returns table (anime_id bigint, title text, cover text, notify boolean, added_at timestamptz, category text, source_id text, air text, source_key text)
language sql stable security definer set search_path = public as $$
  select s.anime_id, s.title, s.cover, s.notify, s.added_at, s.category, s.source_id, s.air, s.source_key from public.nn_saved s
  where s.user_id = auth.uid() order by s.added_at desc limit 500;
$$;

do $$
declare f text;
begin
  foreach f in array array['nn_save_anime(bigint,text,text,boolean,text,text,text,text)', 'nn_saved_list()'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;

-- Bot notifikasi: daftar anime berlonceng kini ikut membawa kategori, sumber, dan kuncinya.
-- (Hanya bila nn-bot-notif.sql sudah dijalankan; kalau belum, bagian ini dilewati.)
do $$
begin
  if to_regprocedure('public.nn_bot_ok(text)') is null then return; end if;
  execute $f$
    create or replace function public.nn_bot_ep_state(p_key text)
    returns json language plpgsql security definer set search_path = public as $b$
    begin
      if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
      return json_build_object('ok', true,
        'saved', coalesce((select json_agg(x) from (
            select distinct on (anime_id) anime_id, title, cover, category, source_id, source_key from public.nn_saved
            where notify and (category is null or category = 'ANIME') order by anime_id, (source_key <> '') desc limit 5000) x), '[]'::json),
        'state', coalesce((select json_agg(s) from public.nn_ep_notified s
            where s.anime_id in (select anime_id from public.nn_saved where notify)), '[]'::json));
    end;
    $b$;
  $f$;
  execute 'revoke all on function public.nn_bot_ep_state(text) from public';
  execute 'grant execute on function public.nn_bot_ep_state(text) to anon, authenticated';
end $$;
