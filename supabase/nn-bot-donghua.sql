-- NinoNime · Notifikasi episode baru Rexxa Bot untuk ANIME + DONGHUA (MATURE tetap dikecualikan).
-- Jalankan SESUDAH nn-favorit.sql, nn-bot-notif.sql, dan nn-source-key.sql. Aman dijalankan ulang.

create or replace function public.nn_bot_ep_state(p_key text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then
    return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.');
  end if;
  return json_build_object(
    'ok', true,
    'saved', coalesce((
      select json_agg(x) from (
        select distinct on (anime_id) anime_id, title, cover, category, source_id, source_key
        from public.nn_saved
        where notify
          and (category is null or category in ('ANIME', 'DONGHUA'))
          and coalesce(category, 'ANIME') <> 'MATURE'
        order by anime_id, (source_key <> '') desc
        limit 5000
      ) x
    ), '[]'::json),
    'state', coalesce((
      select json_agg(s) from public.nn_ep_notified s
      where s.anime_id in (
        select anime_id from public.nn_saved
        where notify
          and (category is null or category in ('ANIME', 'DONGHUA'))
          and coalesce(category, 'ANIME') <> 'MATURE'
      )
    ), '[]'::json)
  );
end;
$$;

revoke all on function public.nn_bot_ep_state(text) from public;
grant execute on function public.nn_bot_ep_state(text) to anon, authenticated;
