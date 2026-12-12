-- =====================================================================
-- NinoNime · Panel developer batch 3: Domain Ninokuu + Pengawasan database.
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-dev.sql (nn_is_admin) dan tabel app_config Ninokuu.
-- Tidak menghapus apa pun saat dijalankan; penghapusan hanya lewat tombol di panel (dengan konfirmasi).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Domain sumber Ninokuu (app_config "sources", kunci yang sama dengan Panel developer Ninokuu PWA).
--    Tambahan dibanding set_source_config Ninokuu: domain sampul ("cover"). Mode: auto | app (langsung dari HP) | server.
--    Catatan: menyimpan dari panel Ninokuu PWA menulis ulang entri sumber itu tanpa "cover".
-- ---------------------------------------------------------------------
create or replace function public.nn_source_config_set(p_source text, p_site text, p_api text, p_cover text, p_mode text)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  v_site text := nullif(pg_catalog.btrim(coalesce(p_site, '')), '');
  v_api text := nullif(pg_catalog.btrim(coalesce(p_api, '')), '');
  v_cover text := nullif(pg_catalog.btrim(coalesce(p_cover, '')), '');
  v_mode text := coalesce(nullif(p_mode, ''), 'auto');
  u text; entry jsonb; cur jsonb;
begin
  if not public.nn_is_admin() and not exists (select 1 from public.profiles where id = auth.uid() and role = 'developer' and not banned) then
    raise exception 'Khusus developer.';
  end if;
  if p_source not in ('komiku', 'kiryuu', 'shinigami', 'westmanga', 'bacakomik') then raise exception 'Sumber tidak dikenal.'; end if;
  if v_mode not in ('auto', 'app', 'server') then raise exception 'Mode tidak valid.'; end if;
  foreach u in array pg_catalog.string_to_array(coalesce(v_site, '') || ',' || coalesce(v_api, '') || ',' || coalesce(v_cover, ''), ',') loop
    u := pg_catalog.lower(pg_catalog.btrim(u));
    continue when u = '';
    if u !~ '^https://[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+/?$' or u ~ '^https://[0-9.]+/?$' or u ~ '(localhost|\.local|\.internal|\.arpa)/?$' then
      raise exception 'Alamat tidak valid: % (harus https://nama.domain, tanpa jalur)', u;
    end if;
  end loop;
  if pg_catalog.length(coalesce(v_site, '')) > 300 or pg_catalog.length(coalesce(v_api, '')) > 200 or pg_catalog.length(coalesce(v_cover, '')) > 200 then
    raise exception 'Alamat terlalu panjang.';
  end if;
  entry := pg_catalog.jsonb_strip_nulls(pg_catalog.jsonb_build_object(
    'site', pg_catalog.regexp_replace(pg_catalog.lower(v_site), '/+(,|$)', '\1', 'g'),
    'api', pg_catalog.regexp_replace(pg_catalog.lower(v_api), '/+$', ''),
    'cover', pg_catalog.regexp_replace(pg_catalog.lower(v_cover), '/+$', ''),
    'mode', nullif(v_mode, 'auto')));
  select value into cur from public.app_config where key = 'sources';
  cur := coalesce(cur, '{}'::jsonb);
  cur := case when entry = '{}'::jsonb then cur - p_source else pg_catalog.jsonb_set(cur, array[p_source], entry) end;
  insert into public.app_config (key, value, updated_at, updated_by) values ('sources', cur, pg_catalog.now(), auth.uid())
  on conflict (key) do update set value = excluded.value, updated_at = excluded.updated_at, updated_by = excluded.updated_by;
  return cur;
end;
$$;
revoke all on function public.nn_source_config_set(text, text, text, text, text) from public, anon;
grant execute on function public.nn_source_config_set(text, text, text, text, text) to authenticated;

-- ---------------------------------------------------------------------
-- 2) Pengawasan database: ukuran total, tabel terbesar, isi Storage, dan jumlah data yang aman dibersihkan.
-- ---------------------------------------------------------------------
-- Daftar pembersihan yang diizinkan (selain ini ditolak). Data penting (akun, koleksi, riwayat, EXP, koin, kosmetik,
-- chat, komentar, log audit) tidak pernah ada di sini.
create or replace function public.nn_dev_clean_count(p_kind text)
returns bigint language plpgsql stable security definer set search_path = public as $$
declare n bigint := 0; m bigint;
begin
  case p_kind
    when 'reports' then select count(*) into n from chapter_reports where created_at < now() - interval '7 days';
    when 'notif' then
      select count(*) into n from notifications where created_at < now() - interval '60 days';
      select count(*) into m from nn_notifications where read and created_at < now() - interval '60 days'; n := n + m;
    when 'cache' then
      select count(*) into n from nn_source_cache where exp < now();
      select count(*) into m from nn_bot_cache where expires_at < now(); n := n + m;
    when 'logs' then
      select count(*) into n from nn_login_log where created_at < now() - interval '30 days';
      select count(*) into m from nn_reserve_log where created_at < now() - interval '30 days'; n := n + m;
      select count(*) into m from nn_keypass_tries where at < now() - interval '30 days'; n := n + m;
      select count(*) into m from nn_activation_log where at < now() - interval '30 days'; n := n + m;
      select count(*) into m from fallback_log where at < now() - interval '30 days'; n := n + m;
      select count(*) into m from nn_mature_bot_log where created_at < now() - interval '30 days'; n := n + m;
      select count(*) into m from nn_error_log where created_at < now() - interval '14 days'; n := n + m;
    when 'presence' then
      select count(*) into n from nn_presence where seen_at < now() - interval '30 days';
      select count(*) into m from nn_resume_rl where win < now() - interval '1 day'; n := n + m;
    when 'tokens' then
      select count(*) into n from devices where updated_at < now() - interval '120 days';
      select count(*) into m from nn_push_tokens where updated_at < now() - interval '120 days'; n := n + m;
    else raise exception 'Jenis pembersihan tidak dikenal.';
  end case;
  return n;
end;
$$;
revoke all on function public.nn_dev_clean_count(text) from public, anon, authenticated;

create or replace function public.nn_dev_db()
returns json language plpgsql stable security definer set search_path = public as $$
declare k text;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return json_build_object(
    'db_bytes', pg_database_size(current_database()),
    'tables', (select coalesce(json_agg(t order by t.bytes desc), '[]'::json) from (
      select c.relname as name, greatest(c.reltuples, 0)::bigint as rows, pg_total_relation_size(c.oid) as bytes
      from pg_class c join pg_namespace s on s.oid = c.relnamespace
      where s.nspname = 'public' and c.relkind = 'r' order by pg_total_relation_size(c.oid) desc limit 20) t),
    'storage', (select coalesce(json_agg(b order by b.bytes desc), '[]'::json) from (
      select o.bucket_id as bucket, count(*) as n, coalesce(sum((o.metadata->>'size')::bigint), 0) as bytes
      from storage.objects o group by o.bucket_id) b),
    'users', (select count(*) from public.profiles),
    'active7', (select count(*) from public.nn_presence where seen_at > now() - interval '7 days'),
    'clean', (select json_agg(json_build_object('kind', x, 'n', public.nn_dev_clean_count(x)))
      from unnest(array['reports', 'notif', 'cache', 'logs', 'presence', 'tokens']) x)
  );
end;
$$;
revoke all on function public.nn_dev_db() from public, anon;
grant execute on function public.nn_dev_db() to authenticated;

create or replace function public.nn_dev_clean(p_kind text)
returns bigint language plpgsql security definer set search_path = public as $$
declare n bigint := 0; m bigint;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  case p_kind
    when 'reports' then delete from chapter_reports where created_at < now() - interval '7 days'; get diagnostics n = row_count;
    when 'notif' then
      delete from notifications where created_at < now() - interval '60 days'; get diagnostics n = row_count;
      delete from nn_notifications where read and created_at < now() - interval '60 days'; get diagnostics m = row_count; n := n + m;
    when 'cache' then
      delete from nn_source_cache where exp < now(); get diagnostics n = row_count;
      delete from nn_bot_cache where expires_at < now(); get diagnostics m = row_count; n := n + m;
    when 'logs' then
      delete from nn_login_log where created_at < now() - interval '30 days'; get diagnostics n = row_count;
      delete from nn_reserve_log where created_at < now() - interval '30 days'; get diagnostics m = row_count; n := n + m;
      delete from nn_keypass_tries where at < now() - interval '30 days'; get diagnostics m = row_count; n := n + m;
      delete from nn_activation_log where at < now() - interval '30 days'; get diagnostics m = row_count; n := n + m;
      delete from fallback_log where at < now() - interval '30 days'; get diagnostics m = row_count; n := n + m;
      delete from nn_mature_bot_log where created_at < now() - interval '30 days'; get diagnostics m = row_count; n := n + m;
      delete from nn_error_log where created_at < now() - interval '14 days'; get diagnostics m = row_count; n := n + m;
    when 'presence' then
      delete from nn_presence where seen_at < now() - interval '30 days'; get diagnostics n = row_count;
      delete from nn_resume_rl where win < now() - interval '1 day'; get diagnostics m = row_count; n := n + m;
    when 'tokens' then
      delete from devices where updated_at < now() - interval '120 days'; get diagnostics n = row_count;
      delete from nn_push_tokens where updated_at < now() - interval '120 days'; get diagnostics m = row_count; n := n + m;
    else raise exception 'Jenis pembersihan tidak dikenal.';
  end case;
  insert into public.admin_audit_logs (actor_id, actor_role, action, target_table, target_id, reason, payload)
  values (auth.uid(), 'admin', 'db_clean', p_kind, null, 'Panel developer NinoNime', json_build_object('deleted', n)::jsonb);
  return n;
end;
$$;
revoke all on function public.nn_dev_clean(text) from public, anon;
grant execute on function public.nn_dev_clean(text) to authenticated;

-- ---------------------------------------------------------------------
-- 3) Tab "Bacaan" di profil (sama dengan supabase/nn-profile-bacaan.sql; disertakan supaya satu kali jalan).
-- ---------------------------------------------------------------------
create or replace function public.nn_user_recent_read(p_user uuid, p_limit integer default 12)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.read_at desc), '[]'::json) from (
    select h.source, h.comic_id, h.title, h.cover, h.chapter, h.page, h.read_at
    from public.history h
    where h.user_id = p_user and auth.uid() is not null
      and (p_user = auth.uid() or coalesce((select np.history_public from public.nn_profiles np where np.user_id = p_user), true))
    order by h.read_at desc limit least(greatest(coalesce(p_limit, 12), 1), 30)) x;
$$;
grant execute on function public.nn_user_recent_read(uuid, integer) to authenticated;
revoke all on function public.nn_user_recent_read(uuid, integer) from public, anon;
