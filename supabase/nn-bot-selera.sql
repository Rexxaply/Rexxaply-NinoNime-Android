-- NinoBot menyarankan judul dari riwayat (/rek riwayatku). Jalankan SEKALI, sesudah nn-chat-bot.sql dan nn-exp.sql, SEBELUM memasang Edge Function nn-chat-bot yang baru.
-- Hanya judul dan genre yang dikembalikan, tanpa id atau nama pengguna, dan hanya service_role (Edge Function) yang bisa memanggilnya.
create or replace function public.nn_bot_taste(p_uid uuid) returns json language sql stable security definer set search_path = public as $$
  with w as (
    select anime_id, max(title) as title, max(genres) as genres, max(updated_at) as at, sum(minutes) as m
    from nn_watch_log where user_id = p_uid and title <> '' and genres !~* '(hentai|erotica|18\+|adult|dewasa)' group by anime_id),
  top as (select * from w order by at desc limit 25)
  select json_build_object(
    'titles', (select coalesce(json_agg(left(title, 80) order by at desc), '[]'::json) from top),
    'genres', (select coalesce(json_agg(g order by n desc, g), '[]'::json) from (select btrim(x) as g, count(*) as n from top, unnest(string_to_array(genres, ',')) x where btrim(x) <> '' group by 1 order by 2 desc, 1 limit 6) t));
$$;
revoke all on function public.nn_bot_taste(uuid) from public, anon, authenticated;
grant execute on function public.nn_bot_taste(uuid) to service_role;
