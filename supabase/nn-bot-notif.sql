-- Notifikasi episode baru + push FCM lewat Rexxa Bot (jalan 24 jam di Termux), tanpa Edge Function / GitHub Actions.
-- Jalankan SESUDAH nn-social.sql, nn-push.sql, dan nn-episode-notif.sql. Memakai kunci bot yang SAMA dengan keypass (nkbot_…).
-- Bot memanggil fungsi di bawah dengan kunci publik (anon) + kunci bot; kunci bot divalidasi di dalam fungsi.

alter table public.nn_notifications add column if not exists pushed_at timestamptz;
-- notifikasi yang sudah ada sebelum push dipasang dianggap terkirim (tidak dibanjirkan ke HP)
update public.nn_notifications set pushed_at = now() where pushed_at is null;
create index if not exists nn_notifications_unpushed_idx on public.nn_notifications (id) where pushed_at is null;

create or replace function public.nn_bot_ok(p_key text)
returns boolean language plpgsql security definer set search_path = public as $$
declare bid bigint;
begin
  select id into bid from public.nn_bot_keys
    where key_hash = encode(extensions.digest(coalesce(p_key, ''), 'sha256'), 'hex') and not revoked;
  if bid is null then return false; end if;
  update public.nn_bot_keys set last_used_at = now() where id = bid;
  return true;
end;
$$;
revoke all on function public.nn_bot_ok(text) from public, anon, authenticated;

-- 1) anime berlonceng (hanya ANIME) + catatan episode terakhir
create or replace function public.nn_bot_ep_state(p_key text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  return json_build_object('ok', true,
    'saved', coalesce((select json_agg(x) from (
        select distinct on (anime_id) anime_id, title, cover from public.nn_saved
        where notify and (category is null or category = 'ANIME') order by anime_id limit 5000) x), '[]'::json),
    'state', coalesce((select json_agg(s) from public.nn_ep_notified s
        where s.anime_id in (select anime_id from public.nn_saved where notify)), '[]'::json));
end;
$$;

-- 2) simpan catatan (cache jadwal Jikan + episode terakhir) beberapa anime sekaligus
create or replace function public.nn_bot_ep_save(p_key text, p_rows jsonb)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  insert into public.nn_ep_notified (anime_id, episode, first_from, bday, btime, total, detail_at, checked_at)
  select (r->>'anime_id')::bigint, coalesce((r->>'episode')::int, 0), r->>'first_from', r->>'bday', r->>'btime',
         nullif(r->>'total', '')::int, nullif(r->>'detail_at', '')::timestamptz, now()
  from jsonb_array_elements(coalesce(p_rows, '[]'::jsonb)) r
  on conflict (anime_id) do update set episode = excluded.episode, first_from = excluded.first_from, bday = excluded.bday,
    btime = excluded.btime, total = excluded.total, detail_at = excluded.detail_at, checked_at = now();
  return json_build_object('ok', true);
end;
$$;

-- 3) buat notifikasi episode baru untuk semua pengikut lonceng
create or replace function public.nn_bot_ep_notify(p_key text, p_anime bigint, p_episode int, p_title text, p_cover text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  perform public.nn_notify_episode(p_anime, p_episode, p_title, p_cover);
  return json_build_object('ok', true);
end;
$$;

-- 4) notifikasi yang belum dikirim + token HP pemiliknya
create or replace function public.nn_bot_push_pending(p_key text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  return json_build_object('ok', true, 'items', coalesce((select json_agg(x) from (
    select n.id, n.title, n.body, case when n.episode is not null then 'episode' else 'info' end as kind, n.anime_id, n.episode,
           coalesce((select json_agg(t.token) from public.nn_push_tokens t where t.user_id = n.user_id), '[]'::json) as tokens
    from public.nn_notifications n where n.pushed_at is null order by n.id limit 300) x), '[]'::json));
end;
$$;

-- 5) tandai terkirim, buang token yang sudah mati
create or replace function public.nn_bot_push_done(p_key text, p_ids bigint[], p_dead text[])
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  update public.nn_notifications set pushed_at = now() where id = any(coalesce(p_ids, '{}'));
  delete from public.nn_push_tokens where token = any(coalesce(p_dead, '{}'));
  return json_build_object('ok', true);
end;
$$;

revoke all on function public.nn_bot_ep_state(text), public.nn_bot_ep_save(text, jsonb),
  public.nn_bot_ep_notify(text, bigint, int, text, text), public.nn_bot_push_pending(text),
  public.nn_bot_push_done(text, bigint[], text[]) from public;
grant execute on function public.nn_bot_ep_state(text), public.nn_bot_ep_save(text, jsonb),
  public.nn_bot_ep_notify(text, bigint, int, text, text), public.nn_bot_push_pending(text),
  public.nn_bot_push_done(text, bigint[], text[]) to anon, authenticated;
