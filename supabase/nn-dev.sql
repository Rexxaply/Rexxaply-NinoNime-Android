-- =====================================================================
-- NinoNime · Panel developer: statistik, pengumuman, moderasi, pembersihan data
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-chat.sql, nn-social.sql, nn_is_admin().
-- Semua fungsi panel dicek ulang oleh server: bukan admin NinoNime -> ditolak.
-- =====================================================================

-- ---------- 1. Pengumuman ----------
create table if not exists public.nn_announcements (
  id bigint generated always as identity primary key,
  title text not null,
  body text not null default '',
  pinned boolean not null default true,
  pinned_until timestamptz,
  push boolean not null default false,
  created_at timestamptz not null default now(),
  constraint nn_ann_len check (char_length(btrim(title)) between 1 and 80 and char_length(body) <= 500)
);
alter table public.nn_announcements enable row level security;
revoke all on table public.nn_announcements from anon, authenticated;

alter table public.nn_notifications add column if not exists announcement_id bigint references public.nn_announcements (id) on delete cascade;
create index if not exists nn_notif_ann_idx on public.nn_notifications (announcement_id) where announcement_id is not null;

-- ---------- 2. Pembatasan pengguna (bisu / blokir) ----------
create table if not exists public.nn_restrict (
  user_id uuid primary key references auth.users (id) on delete cascade,
  muted_until timestamptz,
  banned boolean not null default false,
  created_at timestamptz not null default now()
);
alter table public.nn_restrict enable row level security;
revoke all on table public.nn_restrict from anon, authenticated;

-- pesan chat & komentar baru ditolak untuk pengguna yang dibisukan / diblokir
create or replace function public.nn_restrict_guard()
returns trigger language plpgsql security definer set search_path = public as $$
begin
  if exists (select 1 from public.nn_restrict r where r.user_id = new.user_id and (r.banned or r.muted_until > now())) then
    raise exception 'Akunmu sedang dibatasi oleh admin, jadi belum bisa mengirim pesan atau komentar.';
  end if;
  return new;
end;
$$;
drop trigger if exists nn_chat_restrict on public.nn_chat;
create trigger nn_chat_restrict before insert on public.nn_chat for each row execute function public.nn_restrict_guard();
drop trigger if exists nn_comments_restrict on public.nn_comments;
create trigger nn_comments_restrict before insert on public.nn_comments for each row execute function public.nn_restrict_guard();

-- ---------- 3. Fungsi untuk semua pengguna ----------
-- pengumuman tersemat yang masih berlaku (satu, terbaru); null bila tidak ada
create or replace function public.nn_ann_current()
returns json language sql stable security definer set search_path = public as $$
  select (select json_build_object('id', a.id, 'title', a.title, 'body', a.body, 'created_at', a.created_at)
          from public.nn_announcements a
          where a.pinned and (a.pinned_until is null or a.pinned_until > now())
          order by a.id desc limit 1);
$$;

-- ---------- 4. Fungsi khusus admin ----------
create or replace function public.nn_dev_stats()
returns json language plpgsql stable security definer set search_path = public as $$
declare v_today timestamptz := (now() at time zone 'Asia/Jakarta')::date::timestamp at time zone 'Asia/Jakarta';
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return json_build_object(
    'users', (select count(distinct user_id) from public.nn_keypass where user_id is not null and not revoked),
    'chat_today', (select count(*) from public.nn_chat where created_at >= v_today),
    'chat_total', (select count(*) from public.nn_chat),
    'comments_total', (select count(*) from public.nn_comments),
    'comments_today', (select count(*) from public.nn_comments where created_at >= v_today),
    'saved_total', (select count(*) from public.nn_saved),
    'hidden', (select (select count(*) from public.nn_chat where hidden) + (select count(*) from public.nn_comments where hidden)),
    'restricted', (select count(*) from public.nn_restrict where banned or muted_until > now()),
    'announcements', (select count(*) from public.nn_announcements));
end;
$$;

-- ukuran database + isi tabel NinoNime (hanya baca)
create or replace function public.nn_dev_storage()
returns json language plpgsql stable security definer set search_path = public as $$
declare t record; n bigint; res json[] := '{}';
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  for t in
    select c.relname as name, pg_total_relation_size(c.oid) as bytes
    from pg_class c join pg_namespace s on s.oid = c.relnamespace
    where s.nspname = 'public' and c.relkind = 'r' and c.relname like 'nn\_%'
    order by pg_total_relation_size(c.oid) desc
  loop
    execute format('select count(*) from public.%I', t.name) into n;
    res := res || json_build_object('name', t.name, 'rows', n, 'bytes', t.bytes);
  end loop;
  return json_build_object('db_bytes', pg_database_size(current_database()), 'db_quota', 524288000, 'tables', to_json(res));
end;
$$;

-- hapus data lama. kind: chat | comments | notifs | hidden | restrict. Mengembalikan jumlah yang dihapus.
create or replace function public.nn_dev_cleanup(p_kind text, p_days int default 30)
returns json language plpgsql security definer set search_path = public as $$
declare n int := 0; v_cut timestamptz := now() - make_interval(days => greatest(coalesce(p_days, 30), 0));
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_kind = 'chat' then delete from public.nn_chat where created_at < v_cut;
  elsif p_kind = 'comments' then delete from public.nn_comments where created_at < v_cut;
  elsif p_kind = 'notifs' then delete from public.nn_notifications where created_at < v_cut;
  elsif p_kind = 'hidden' then
    delete from public.nn_chat where hidden;
    get diagnostics n = row_count;
    delete from public.nn_comments where hidden;
    declare m int; begin get diagnostics m = row_count; n := n + m; end;
    return json_build_object('deleted', n);
  elsif p_kind = 'restrict' then delete from public.nn_restrict where not banned and (muted_until is null or muted_until <= now());
  else raise exception 'Jenis pembersihan tidak dikenal.';
  end if;
  get diagnostics n = row_count;
  return json_build_object('deleted', n);
end;
$$;

create or replace function public.nn_ann_list()
returns json language plpgsql stable security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((select json_agg(x order by x.id desc) from (
    select a.id, a.title, a.body, a.created_at, a.push, a.pinned_until,
           (a.pinned and (a.pinned_until is null or a.pinned_until > now())) as live,
           (select count(*) from public.nn_notifications n where n.announcement_id = a.id) as sent
    from public.nn_announcements a order by a.id desc limit 20) x), '[]'::json);
end;
$$;

-- buat pengumuman. p_days: lama disematkan (0 = sampai dilepas). p_push: kirim ke lonceng semua pengguna NinoNime.
create or replace function public.nn_ann_post(p_title text, p_body text, p_pin boolean, p_days int, p_push boolean)
returns json language plpgsql security definer set search_path = public as $$
declare v_id bigint; v_sent int := 0; v_title text := left(btrim(coalesce(p_title, '')), 80);
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if v_title = '' then raise exception 'Judul pengumuman kosong.'; end if;
  insert into public.nn_announcements (title, body, pinned, pinned_until, push)
  values (v_title, left(btrim(coalesce(p_body, '')), 500), coalesce(p_pin, false),
          case when coalesce(p_pin, false) and coalesce(p_days, 0) > 0 then now() + make_interval(days => p_days) end,
          coalesce(p_push, false))
  returning id into v_id;
  if coalesce(p_push, false) then
    insert into public.nn_notifications (user_id, title, body, announcement_id)
    select distinct k.user_id, left('Pengumuman: ' || v_title, 200), left(btrim(coalesce(p_body, '')), 500), v_id
    from public.nn_keypass k where k.user_id is not null and not k.revoked;
    get diagnostics v_sent = row_count;
  end if;
  return json_build_object('id', v_id, 'sent', v_sent);
end;
$$;

create or replace function public.nn_ann_pin(p_id bigint, p_on boolean, p_days int default 3)
returns void language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  update public.nn_announcements
     set pinned = p_on, pinned_until = case when p_on and coalesce(p_days, 0) > 0 then now() + make_interval(days => p_days) end
   where id = p_id;
end;
$$;

-- tarik pengumuman: hilang dari chat dan dari lonceng semua pengguna
create or replace function public.nn_ann_delete(p_id bigint)
returns void language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  delete from public.nn_announcements where id = p_id;
end;
$$;

-- pesan chat / komentar terbaru untuk moderasi (termasuk yang disembunyikan). p_kind: chat | comment
create or replace function public.nn_mod_recent(p_kind text, p_limit int default 40)
returns json language plpgsql stable security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_kind = 'chat' then
    return coalesce((select json_agg(x order by x.id desc) from (
      select m.id, m.body, m.created_at, m.hidden, m.user_id, public.nn_uname(m.user_id) as name, null::bigint as anime_id, null::int as episode,
             exists (select 1 from public.nn_restrict r where r.user_id = m.user_id and (r.banned or r.muted_until > now())) as restricted
      from public.nn_chat m order by m.id desc limit least(greatest(p_limit, 1), 100)) x), '[]'::json);
  end if;
  return coalesce((select json_agg(x order by x.id desc) from (
    select m.id, m.body, m.created_at, m.hidden, m.user_id, public.nn_uname(m.user_id) as name, m.anime_id, m.episode,
           exists (select 1 from public.nn_restrict r where r.user_id = m.user_id and (r.banned or r.muted_until > now())) as restricted
    from public.nn_comments m order by m.id desc limit least(greatest(p_limit, 1), 100)) x), '[]'::json);
end;
$$;

create or replace function public.nn_mod_hide(p_kind text, p_id bigint, p_hidden boolean)
returns void language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_kind = 'chat' then update public.nn_chat set hidden = p_hidden where id = p_id;
  else update public.nn_comments set hidden = p_hidden where id = p_id; end if;
end;
$$;

-- p_mute_minutes: >0 bisukan, 0 cabut bisu, null biarkan. p_ban: true blokir, false cabut blokir, null biarkan.
create or replace function public.nn_mod_restrict(p_user uuid, p_mute_minutes int default null, p_ban boolean default null)
returns void language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_user = auth.uid() then raise exception 'Tidak bisa membatasi akunmu sendiri.'; end if;
  insert into public.nn_restrict (user_id) values (p_user) on conflict (user_id) do nothing;
  update public.nn_restrict set
    muted_until = case when p_mute_minutes is null then muted_until when p_mute_minutes <= 0 then null else now() + make_interval(mins => p_mute_minutes) end,
    banned = coalesce(p_ban, banned)
  where user_id = p_user;
  delete from public.nn_restrict where user_id = p_user and not banned and (muted_until is null or muted_until <= now());
end;
$$;

create or replace function public.nn_mod_restricted()
returns json language plpgsql stable security definer set search_path = public as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((select json_agg(x order by x.created_at desc) from (
    select r.user_id, public.nn_uname(r.user_id) as name, r.banned, r.muted_until, r.created_at
    from public.nn_restrict r where r.banned or r.muted_until > now() limit 100) x), '[]'::json);
end;
$$;

-- ---------- 5. Hak panggil ----------
do $$
declare f text;
begin
  foreach f in array array[
    'nn_ann_current()', 'nn_dev_stats()', 'nn_dev_storage()', 'nn_dev_cleanup(text,int)', 'nn_ann_list()',
    'nn_ann_post(text,text,boolean,int,boolean)', 'nn_ann_pin(bigint,boolean,int)', 'nn_ann_delete(bigint)',
    'nn_mod_recent(text,int)', 'nn_mod_hide(text,bigint,boolean)', 'nn_mod_restrict(uuid,int,boolean)', 'nn_mod_restricted()']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
revoke all on function public.nn_restrict_guard() from public, anon, authenticated;
