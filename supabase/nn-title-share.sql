-- Tautan pendek halaman Info: https://ninokuu.id/i/<kode> untuk Komik, Anime, Donghua, dan Drama & Film.
-- Jalankan SEKALI di Supabase > SQL Editor, SESUDAH nn-chapter-share.sql. Aman dijalankan ulang; tabel dan tautan chapter (/c/) tidak disentuh.
--
-- Keamanan: sama dengan tautan chapter. Tabelnya tertutup (RLS aktif, tanpa kebijakan dan tanpa izin); membuka tautan lewat get_title_share(kode)
-- yang hanya menjawab kode yang ditanyakan. Sumber 18+ (nekopoi, doujindesu), 'local', dan sumber tak dikenal selalu ditolak.
-- Kuotanya digabung dengan tautan chapter: 300 kode BARU per akun per hari.
--
-- Judul dan poster untuk pratinjau berasal dari HP yang membagikan, jadi bisa dipalsukan. Pagarnya:
--   * hanya akun berkeypass yang judul dan posternya dipakai (komik boleh dibagikan tanpa keypass, tetapi pratinjaunya umum);
--   * tiap akun punya kode sendiri per judul, jadi judul palsu tidak pernah muncul di tautan orang lain;
--   * judul tidak boleh memuat alamat situs, dan poster hanya dari situs di title_share_hosts.
-- Situs sumber pindah domain? Tambahkan satu baris: insert into public.title_share_hosts values ('domain.baru') on conflict do nothing;

begin;

create table if not exists public.title_share_links (
  code       text primary key,
  kind       text not null,
  source     text not null,
  item_id    text not null,                                       -- komik: slug di sumbernya; lainnya: nomor judul di aplikasi
  item_key   text not null default '',                            -- kunci judul di sumbernya (kosong untuk komik dan Segera Tayang)
  title      text not null default '',
  cover      text not null default '',
  created_by uuid references auth.users (id) on delete set null,  -- akun dihapus: tautannya tetap terbuka, tanpa nama
  created_at timestamptz not null default now(),
  constraint title_share_links_code check (code ~ '^[A-Za-z0-9]{8,10}$'),
  constraint title_share_links_kind check (kind in ('comic', 'anime', 'donghua', 'drama')),
  constraint title_share_links_len check (octet_length(source) <= 40 and octet_length(item_id) <= 1200 and octet_length(item_key) <= 1200 and char_length(title) <= 150 and octet_length(cover) <= 1000),
  constraint title_share_links_one unique (created_by, kind, source, item_id)
);

create table if not exists public.title_share_hosts (host text primary key, constraint title_share_hosts_ok check (host ~ '^[a-z0-9-]+(\.[a-z0-9-]+)+$'));
insert into public.title_share_hosts (host) values
  ('komiku.org'), ('komiku.to'), ('kiryuu.to'), ('shinigami.gg'), ('shngm.id'), ('westmanga.my'), ('westmanga.top'), ('bacakomik.cx'), ('bacakomik.my'),
  ('berkasdrive.com'), ('hatsu.id'), ('voratoon.id'),
  ('samehadaku.how'), ('samehadaku.si'), ('samehadaku.casa'), ('kuroni.me'), ('kuronime.net'), ('kuronime.sbs'), ('animasu.love'), ('mynimeku.com'), ('anime-indo.lol'),
  ('alqanime.net'), ('anichin.moe'), ('image.tmdb.org'), ('aoneroom.com'), ('poster.assetsy.de'), ('blurayufr.site'), ('kisskh.do'), ('tap2play.st'),
  ('myanimelist.net'), ('anilist.co')
on conflict do nothing;

alter table public.title_share_links enable row level security;
alter table public.title_share_hosts enable row level security;
revoke all on public.title_share_links, public.title_share_hosts from public, anon, authenticated;

-- Poster yang boleh dipakai pratinjau; selain itu kosong (halamannya memakai gambar NinoNime).
create or replace function public.title_share_cover(p text)
returns text language plpgsql stable security definer set search_path to '' as $$
declare v text := pg_catalog.btrim(coalesce(p, '')); h text;
begin
  if v = '' or pg_catalog.octet_length(v) > 1000 or v !~ '^https://[a-zA-Z0-9.-]+/[^[:space:][:cntrl:]<>"''\\]*$' then return ''; end if;
  h := pg_catalog.lower(pg_catalog.substring(v, '^https://([a-zA-Z0-9.-]+)/'));
  -- wp.com menyajikan gambar situs mana pun: yang dinilai situs aslinya
  if h ~ '^i[0-9]\.wp\.com$' then h := pg_catalog.lower(coalesce(pg_catalog.substring(v, '^https://[a-zA-Z0-9.]+/([a-zA-Z0-9.-]+)/'), '')); end if;
  if exists (select 1 from public.title_share_hosts s where h = s.host or pg_catalog.right(h, pg_catalog.length(s.host) + 1) = '.' || s.host) then return v; end if;
  return '';
end;
$$;

-- Judul satu baris tanpa huruf kendali, tanpa penanda arah tulisan, dan tanpa alamat situs.
create or replace function public.title_share_title(p text)
returns text language plpgsql immutable security definer set search_path to '' as $$
declare v text := coalesce(p, '');
begin
  v := pg_catalog.regexp_replace(pg_catalog.left(v, 600), '[[:cntrl:]\u200B-\u200F\u2028-\u202E\u2060-\u2069\uFEFF]', ' ', 'g');
  v := pg_catalog.btrim(pg_catalog.left(pg_catalog.btrim(pg_catalog.regexp_replace(v, '\s+', ' ', 'g')), 150));
  if v ~* '(://|www\.|https?:|wa\.me|t\.me/|bit\.ly)' then return ''; end if;
  return v;
end;
$$;

-- Kode milikku untuk judul ini; dibuat bila belum ada. Judul dan posternya diperbarui bila berubah.
create or replace function public.get_or_create_title_share(p_kind text, p_source text, p_item text, p_key text default '', p_title text default '', p_cover text default '')
returns text language plpgsql security definer set search_path to '' as $$
declare
  uid uuid := auth.uid(); v_key text := coalesce(p_key, ''); v_title text; v_cover text; pass boolean; ok boolean; lo bigint; span bigint; n bigint;
  v_today date := (pg_catalog.now() at time zone 'Asia/Jakarta')::date;
  abc constant text := 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  v_code text; v_new text; b bytea; x int; used int;
begin
  if uid is null then raise exception 'Masuk dulu untuk membagikan.'; end if;
  pass := exists (select 1 from public.nn_keypass k where k.user_id = uid and not k.revoked);

  if p_kind = 'comic' then
    -- 'local' = berkas di HP, 'doujindesu' = 18+: tidak pernah punya tautan
    ok := p_source in ('komiku', 'kiryuu', 'shinigami', 'westmanga', 'bacakomik') and v_key = ''
      and pg_catalog.char_length(p_item) <= 300 and p_item ~ '^[^/\\:?#<>"[:space:][:cntrl:]]+$' and p_item not like '%..%';
  else
    if not pass then raise exception 'Butuh keypass NinoNime untuk membagikan judul ini.'; end if;
    -- nomor judul harus berada di rentang sumbernya (SourceRanges.kt), dan sumbernya harus sesuai jenisnya. 'nekopoi' (18+) sengaja tidak ada
    select r.lo, r.span into lo, span from (values
      ('anime', 'mal', 1::bigint, 199999999::bigint), ('anime', 'kuronime', 1000000000, 200000000), ('anime', 'animasu', 1600000000, 200000000),
      ('anime', 'samehadaku', 1800000000, 200000000), ('anime', 'nino3', 2000000000, 50000000), ('anime', 'nino4', 2050000000, 50000000), ('anime', 'alqanime', 2100000000, 40000000),
      ('donghua', 'anichin', 1200000000, 200000000),
      ('drama', 'kisskh', 200000000, 200000000), ('drama', 'vip', 400000000, 200000000), ('drama', 'blurayufr', 600000000, 200000000),
      ('drama', 'drama', 800000000, 200000000), ('drama', 'tap2play', 2140000000, 7000000)
    ) r(kind, source, lo, span) where r.kind = p_kind and r.source = p_source;
    ok := lo is not null and p_item ~ '^[1-9][0-9]{0,9}$';
    if ok then
      n := p_item::bigint;
      ok := n >= lo and n < lo + span and case when p_source = 'mal' then v_key = ''
        else pg_catalog.btrim(v_key) <> '' and pg_catalog.octet_length(v_key) <= 1200 and v_key !~ '[[:cntrl:]<>"]' end;
    end if;
  end if;
  if ok is not true then raise exception 'Judul ini tidak bisa dibagikan.'; end if;
  v_title := case when pass then public.title_share_title(p_title) else '' end;
  v_cover := case when pass then public.title_share_cover(p_cover) else '' end;

  select s.code into v_code from public.title_share_links s where s.created_by = uid and s.kind = p_kind and s.source = p_source and s.item_id = p_item;
  if v_code is not null then
    update public.title_share_links s set item_key = v_key, title = coalesce(nullif(v_title, ''), s.title), cover = coalesce(nullif(v_cover, ''), s.cover)
    where s.code = v_code and (s.item_key, s.title, s.cover) is distinct from (v_key, coalesce(nullif(v_title, ''), s.title), coalesce(nullif(v_cover, ''), s.cover));
    return v_code;
  end if;

  insert into public.chapter_share_quota as q (user_id, day, n) values (uid, v_today, 1)
  on conflict on constraint chapter_share_quota_pkey do update set n = q.n + 1 returning q.n into used;
  if used > 300 then raise exception 'Terlalu banyak tautan baru hari ini. Coba lagi besok.'; end if;
  if used = 1 then delete from public.chapter_share_quota where user_id = uid and day < v_today; end if;

  for i in 1..8 loop
    -- pembuat kodenya sama dengan get_or_create_chapter_share
    b := pg_catalog.sha512(pg_catalog.convert_to(pg_catalog.gen_random_uuid()::text || pg_catalog.gen_random_uuid()::text, 'UTF8')); v_new := '';
    for k in 0..63 loop
      exit when pg_catalog.length(v_new) >= least(8 + (i - 1) / 3, 10);
      x := pg_catalog.get_byte(b, k);
      if x < 248 then v_new := v_new || pg_catalog.substr(abc, x % 62 + 1, 1); end if;
    end loop;
    begin
      insert into public.title_share_links (code, kind, source, item_id, item_key, title, cover, created_by) values (v_new, p_kind, p_source, p_item, v_key, v_title, v_cover, uid)
      on conflict on constraint title_share_links_one do nothing;
      select s.code into v_code from public.title_share_links s where s.created_by = uid and s.kind = p_kind and s.source = p_source and s.item_id = p_item;
      if v_code is not null then return v_code; end if;
    exception when unique_violation then null;                    -- kodenya kebetulan sudah dipakai judul lain: coba kode baru
    end;
  end loop;
  raise exception 'Tautan belum bisa dibuat. Coba lagi.';
end;
$$;

-- Isi satu kode; null bila tidak ada. Tidak butuh akun: dipakai aplikasi dan halaman pratinjau di ninokuu.id.
create or replace function public.get_title_share(p_code text)
returns json language sql stable security definer set search_path to '' as $$
  select pg_catalog.json_build_object('kind', s.kind, 'source', s.source, 'item', s.item_id, 'key', s.item_key, 'title', s.title, 'cover', s.cover)
  from public.title_share_links s where p_code ~ '^[A-Za-z0-9]{8,10}$' and s.code = p_code;
$$;

revoke all on function public.title_share_cover(text), public.title_share_title(text), public.get_or_create_title_share(text, text, text, text, text, text), public.get_title_share(text) from public, anon, authenticated;
grant execute on function public.get_or_create_title_share(text, text, text, text, text, text) to authenticated;
grant execute on function public.get_title_share(text) to anon, authenticated;

commit;

notify pgrst, 'reload schema';

-- Untuk membatalkan (semua tautan /i/ mati, tautan /c/ tidak terpengaruh): drop function public.get_or_create_title_share(text, text, text, text, text, text),
-- public.get_title_share(text), public.title_share_cover(text), public.title_share_title(text); drop table public.title_share_links, public.title_share_hosts;
