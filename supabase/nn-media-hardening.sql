-- NinoNime · Pengerasan media (audit 2026-12-10). Jalankan sekali di Supabase SQL editor.
-- 1) dev_cleanup / dev_storage: banner JPEG (nn_profiles.banner_path) tidak lagi dianggap yatim.
-- 3) Bucket avatars: tanpa GIF (GIF kini di R2), batas 1 MB (avatar/banner JPEG/WebP hanya puluhan KB).
-- 4) Constraint profiles_avatar_path: jalur bucket dan alamat R2 dikunci ke UID pemilik baris.

-- ---------------------------------------------------------------- 1) dev_cleanup
create or replace function public.dev_cleanup(p_kind text, p_days integer default 30)
returns json language plpgsql security definer set search_path to '' as $function$
declare
  cutoff timestamptz;
  n int := 0;
  imgs text[] := '{}';
begin
  if not public.is_dev() then raise exception 'khusus developer' using errcode = '42501'; end if;
  if p_days is null or p_days < 1 or p_days > 3650 then raise exception 'Jumlah hari harus 1 sampai 3650' using errcode = '22023'; end if;
  cutoff := pg_catalog.now() - pg_catalog.make_interval(days => p_days);

  if p_kind = 'chat_public' or p_kind = 'comments' then
    with d as (
      delete from public.chat_messages
      where created_at < cutoff and ((p_kind = 'chat_public' and room = 'public') or (p_kind = 'comments' and room <> 'public'))
      returning image_path
    ) select count(*), coalesce(array_agg(image_path) filter (where image_path is not null), '{}') into n, imgs from d;

  elsif p_kind = 'chat_images' then
    -- gambar lama dibuang, teksnya tetap; pesan yang isinya hanya gambar ikut dihapus
    with old as (
      select id, image_path, char_length(btrim(body)) > 0 as has_text from public.chat_messages
      where image_path is not null and created_at < cutoff
    ), u as (
      update public.chat_messages m set image_path = null, image_spoiler = false
      from old where m.id = old.id and old.has_text returning old.image_path
    ), d as (
      delete from public.chat_messages m using old where m.id = old.id and not old.has_text returning old.image_path
    ) select count(*), coalesce(array_agg(image_path), '{}') into n, imgs from (select * from u union all select * from d) z;

  elsif p_kind = 'img_orphans' then
    select count(*), coalesce(array_agg(o.name), '{}') into n, imgs from storage.objects o
    where o.bucket_id = 'chat-images' and not exists (select 1 from public.chat_messages m where m.image_path = o.name);

  elsif p_kind = 'avatar_orphans' then
    -- berkas bucket avatars yang tidak dipakai sebagai foto profil MAUPUN banner NinoNime
    select count(*), coalesce(array_agg(o.name), '{}') into n, imgs from storage.objects o
    where o.bucket_id = 'avatars' and o.created_at < pg_catalog.now() - interval '1 hour'
      and not exists (select 1 from public.profiles p where p.avatar_path = o.name)
      and not exists (select 1 from public.nn_profiles np where np.banner_path = o.name);

  elsif p_kind = 'notifications' then
    delete from public.notifications where created_at < cutoff;
    get diagnostics n = row_count;

  elsif p_kind = 'read_log' then
    -- EXP tetap tersimpan di profil; log baca hanya dipakai untuk batas EXP harian
    if p_days < 90 then raise exception 'Log baca minimal disimpan 90 hari' using errcode = '22023'; end if;
    delete from public.read_log where read_at < cutoff;
    get diagnostics n = row_count;

  elsif p_kind = 'bugs_done' then
    delete from public.bug_reports where resolved;
    get diagnostics n = row_count;

  elsif p_kind = 'comic_orphans' then
    delete from public.comic_state cs where not exists
      (select 1 from public.library l where l.source = cs.source and l.comic_id = cs.comic_id and l.notify);
    get diagnostics n = row_count;

  else
    raise exception 'Jenis pembersihan tidak dikenal: %', p_kind using errcode = '22023';
  end if;
  return json_build_object('kind', p_kind, 'deleted', n, 'images', imgs);
end;
$function$;

-- ---------------------------------------------------------------- 1) dev_storage
create or replace function public.dev_storage()
returns json language plpgsql stable security definer set search_path to '' as $function$
declare
  tables json;
begin
  if not public.is_dev() then raise exception 'khusus developer' using errcode = '42501'; end if;
  select json_agg(x order by x.bytes desc) into tables from (
    select c.relname as name, pg_catalog.pg_total_relation_size(c.oid) as bytes,
           coalesce(s.n_live_tup, 0) as rows
    from pg_catalog.pg_class c
    join pg_catalog.pg_namespace n on n.oid = c.relnamespace
    left join pg_catalog.pg_stat_user_tables s on s.relid = c.oid
    where n.nspname = 'public' and c.relkind = 'r'
  ) x;
  return json_build_object(
    'db_bytes', pg_catalog.pg_database_size(pg_catalog.current_database()),
    'db_quota', coalesce((select (c.value #>> '{}')::bigint from public.app_config c where c.key = 'db_quota_bytes' and jsonb_typeof(c.value) = 'number'), 500 * 1024 * 1024),
    'tables', coalesce(tables, '[]'::json),
    'img_bytes', (select coalesce(sum((o.metadata->>'size')::bigint), 0) from storage.objects o where o.bucket_id = 'chat-images'),
    'img_count', (select count(*) from storage.objects o where o.bucket_id = 'chat-images'),
    'img_orphans', (select count(*) from storage.objects o where o.bucket_id = 'chat-images'
                      and not exists (select 1 from public.chat_messages m where m.image_path = o.name)),
    'img_quota', coalesce((select (c.value #>> '{}')::bigint from public.app_config c where c.key = 'img_quota_bytes' and jsonb_typeof(c.value) = 'number'), 1024 * 1024 * 1024),
    'avatar_bytes', (select coalesce(sum((o.metadata->>'size')::bigint), 0) from storage.objects o where o.bucket_id = 'avatars'),
    'avatar_count', (select count(*) from storage.objects o where o.bucket_id = 'avatars'),
    'avatar_orphans', (select count(*) from storage.objects o where o.bucket_id = 'avatars'
                         and not exists (select 1 from public.profiles p where p.avatar_path = o.name)
                         and not exists (select 1 from public.nn_profiles np where np.banner_path = o.name)),
    'chat_public', (select count(*) from public.chat_messages where room = 'public'),
    'comments', (select count(*) from public.chat_messages where room <> 'public'),
    'oldest_chat', (select min(created_at) from public.chat_messages where room = 'public'),
    'notifications', (select count(*) from public.notifications),
    'read_log', (select count(*) from public.read_log),
    'bugs_done', (select count(*) from public.bug_reports where resolved),
    'comic_orphans', (select count(*) from public.comic_state cs where not exists
                        (select 1 from public.library l where l.source = cs.source and l.comic_id = cs.comic_id and l.notify))
  );
end;
$function$;

-- ---------------------------------------------------------------- 3) bucket avatars
update storage.buckets
   set allowed_mime_types = array['image/jpeg', 'image/png', 'image/webp'],
       file_size_limit = 1048576
 where id = 'avatars';

-- ---------------------------------------------------------------- 4) constraint avatar_path terkunci ke UID sendiri
-- Data lama sudah dicek cocok (2 jalur bucket milik sendiri, 2 alamat R2 milik sendiri).
alter table public.profiles drop constraint if exists profiles_avatar_path;
alter table public.profiles add constraint profiles_avatar_path check (
  avatar_path is null or (
    char_length(avatar_path) <= 200 and (
      (avatar_path ~ '^[0-9a-f-]{36}/[A-Za-z0-9._-]+$'
        and split_part(avatar_path, '/', 1) = id::text
        and split_part(avatar_path, '/', 2) not in ('.', '..'))
      or avatar_path ~ ('^https://stiker\.ninokuu\.site/a/' || id::text || '/[0-9a-f-]{36}\.gif$')
    )
  )
);
