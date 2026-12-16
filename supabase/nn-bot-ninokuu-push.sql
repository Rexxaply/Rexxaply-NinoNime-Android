-- Push FCM untuk notifikasi Ninokuu (tabel public.notifications) lewat Rexxa Bot, supaya pop-up muncul di HP walau NinoNime tertutup.
-- Jalankan SESUDAH nn-bot-notif.sql dan nn-notif-ninokuu.sql. Pola sama dengan notifikasi episode: bot memanggil dua fungsi dengan kunci bot.
--   * baris Ninokuu dikirim dengan kind='ninokuu' dan id NEGATIF (= -id aslinya), sama seperti di nn_notifs;
--   * hanya baris baru (<= 1 hari) yang dikirim; baris lama saat SQL ini dijalankan dianggap sudah terkirim (tidak membanjir).

alter table public.notifications add column if not exists pushed_at timestamptz;
update public.notifications set pushed_at = now() where pushed_at is null;
create index if not exists notifications_unpushed_idx on public.notifications (id) where pushed_at is null;

create or replace function public.nn_bot_push_pending(p_key text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  return json_build_object('ok', true, 'items', coalesce((select json_agg(x) from (
    (select n.id, n.title, n.body, case when n.episode is not null then 'episode' else 'info' end as kind, n.anime_id, n.episode,
            coalesce((select json_agg(t.token) from public.nn_push_tokens t where t.user_id = n.user_id), '[]'::json) as tokens
     from public.nn_notifications n where n.pushed_at is null order by n.id limit 300)
    union all
    (select -k.id as id, k.title, k.body, 'ninokuu'::text as kind, null::bigint as anime_id, null::int as episode,
            coalesce((select json_agg(t.token) from public.nn_push_tokens t where t.user_id = k.user_id), '[]'::json) as tokens
     from public.notifications k where k.pushed_at is null and k.created_at > now() - interval '1 day' order by k.id limit 300)
  ) x), '[]'::json));
end;
$$;

create or replace function public.nn_bot_push_done(p_key text, p_ids bigint[], p_dead text[])
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  update public.nn_notifications set pushed_at = now() where id = any(coalesce(p_ids, '{}'));
  update public.notifications set pushed_at = now() where id in (select -i from unnest(coalesce(p_ids, '{}')) i where i < 0);
  -- baris Ninokuu yang terlalu lama (> 1 hari) tidak akan dikirim: tandai supaya tidak menumpuk
  update public.notifications set pushed_at = now() where pushed_at is null and created_at <= now() - interval '1 day';
  delete from public.nn_push_tokens where token = any(coalesce(p_dead, '{}'));
  return json_build_object('ok', true);
end;
$$;

revoke all on function public.nn_bot_push_pending(text), public.nn_bot_push_done(text, bigint[], text[]) from public;
grant execute on function public.nn_bot_push_pending(text), public.nn_bot_push_done(text, bigint[], text[]) to anon, authenticated;
