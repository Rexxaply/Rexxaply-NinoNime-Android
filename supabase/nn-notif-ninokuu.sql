-- Notifikasi Ninokuu (manga) ikut tampil di kotak lonceng NinoNime. JALANKAN MANUAL di Supabase SQL Editor (aplikasi/agen tidak menulis DB).
-- Prasyarat: nn-chat2.sql + nn-notif-topup.sql (nn_notifs / nn_badges versi 14 hari) dan skema Ninokuu (tabel public.notifications).
-- Tabel Ninokuu `notifications` terpisah dari `nn_notifications`. Fungsi di bawah menggabungkan keduanya:
--   * baris Ninokuu tampil dengan kind='ninokuu', id NEGATIF (= -id aslinya) supaya tidak bentrok dengan id NinoNime;
--   * kolom baru `read` di tabel Ninokuu (default false) hanya dipakai NinoNime; aplikasi Ninokuu tidak membacanya, jadi aman.

alter table public.notifications add column if not exists read boolean not null default false;

create or replace function public.nn_notifs()
returns json language plpgsql security definer set search_path = public as $$
begin
  delete from public.nn_notifications where user_id = auth.uid() and created_at < now() - interval '14 days';
  return json_build_object(
    'unread',
      (select count(*) from public.nn_notifications n where n.user_id = auth.uid() and not n.read)
    + (select count(*) from public.notifications k where k.user_id = auth.uid() and not k.read and k.created_at > now() - interval '7 days'),
    'items', coalesce((select json_agg(x order by x.created_at desc) from (
      select * from (
        select n.id, n.title, n.body, n.anime_id, n.episode, n.cover, n.kind, n.ref_id, n.read, n.created_at,
               null::text as source, null::text as comic_id, null::text as chapter, null::text as link
        from public.nn_notifications n
        where n.user_id = auth.uid() and n.created_at > now() - interval '14 days'
        union all
        select -k.id, k.title, k.body, null::bigint, null::int, k.cover, 'ninokuu'::text, null::bigint, k.read, k.created_at,
               'ninokuu'::text, k.comic_id, k.chapter, k.link
        from public.notifications k
        where k.user_id = auth.uid() and k.created_at > now() - interval '7 days'
      ) u order by u.created_at desc limit 50) x), '[]'::json));
end;
$$;

create or replace function public.nn_notifs_read()
returns void language sql security definer set search_path = public as $$
  update public.nn_notifications set read = true where user_id = auth.uid() and not read;
  update public.notifications set read = true where user_id = auth.uid() and not read;
$$;

create or replace function public.nn_notif_delete(p_id bigint default null)
returns void language sql security definer set search_path = public as $$
  delete from public.nn_notifications where user_id = auth.uid() and (p_id is null or id = p_id);
  delete from public.notifications where user_id = auth.uid() and (p_id is null or id = -p_id);
$$;

create or replace function public.nn_badges()
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then return json_build_object('notif', 0, 'chat', 0); end if;
  return json_build_object(
    'notif',
      (select count(*) from public.nn_notifications n where n.user_id = auth.uid() and not n.read and n.created_at > now() - interval '14 days')
    + (select count(*) from public.notifications k where k.user_id = auth.uid() and not k.read and k.created_at > now() - interval '7 days'),
    'chat', public.nn_chat_unread_after(public.nn_chat_last_read()));
end;
$$;

do $$ declare f text; begin
  foreach f in array array['nn_notifs()', 'nn_notifs_read()', 'nn_notif_delete(bigint)', 'nn_badges()'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
