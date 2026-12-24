-- Sampul di notifikasi HP: nn_bot_push_pending ikut mengembalikan kolom `cover` (episode NinoNime dan chapter Ninokuu).
-- Jalankan SESUDAH nn-bot-ninokuu-push.sql. Hanya mengganti satu fungsi; tidak ada data atau tabel yang berubah, dan bot versi lama tetap jalan.

create or replace function public.nn_bot_push_pending(p_key text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  return json_build_object('ok', true, 'items', coalesce((select json_agg(x) from (
    (select n.id, n.title, n.body, case when n.episode is not null then 'episode' else 'info' end as kind, n.anime_id, n.episode, n.cover,
            coalesce((select json_agg(t.token) from public.nn_push_tokens t where t.user_id = n.user_id), '[]'::json) as tokens
     from public.nn_notifications n where n.pushed_at is null order by n.id limit 300)
    union all
    (select -k.id as id, k.title, k.body, 'ninokuu'::text as kind, null::bigint as anime_id, null::int as episode, k.cover,
            coalesce((select json_agg(t.token) from public.nn_push_tokens t where t.user_id = k.user_id), '[]'::json) as tokens
     from public.notifications k where k.pushed_at is null and k.created_at > now() - interval '1 day' order by k.id limit 300)
  ) x), '[]'::json));
end;
$$;
