-- Tautan pendek chapter komik: https://ninokuu.id/c/<kode>, kode 8 huruf/angka.
-- Jalankan SEKALI di Supabase > SQL Editor. Aman dijalankan ulang; tidak menyentuh tabel lain.
--
-- Keamanan: tabelnya tertutup (RLS aktif, tanpa kebijakan dan tanpa izin), jadi tidak ada yang bisa mengambil seluruh isinya. Membuka tautan lewat
-- get_chapter_share(kode), yang boleh dipanggil siapa pun tetapi hanya menjawab kode yang ditanyakan. Tidak ada catatan siapa yang membagikan apa.
-- Membuat kode butuh akun, isinya diperiksa, dan dibatasi 300 kode BARU per akun per hari (membagikan chapter yang sudah punya kode tidak dihitung).

begin;

create table if not exists public.chapter_share_links (
  code        text primary key,
  source      text not null,
  comic_id    text not null,                                      -- slug / id komik di sumbernya, bukan alamat situs
  chapter_num text not null default '',
  chapter_id  text not null default '',                           -- hanya diisi bila nomornya tidak cukup (kosong atau dipakai lebih dari satu chapter)
  created_at  timestamptz not null default now(),
  constraint chapter_share_links_code check (code ~ '^[A-Za-z0-9]{8,10}$'),
  constraint chapter_share_links_len check (octet_length(source) <= 40 and octet_length(comic_id) <= 1200 and octet_length(chapter_num) <= 40 and octet_length(chapter_id) <= 600),
  constraint chapter_share_links_one unique (source, comic_id, chapter_num, chapter_id)          -- satu chapter = satu kode
);

create table if not exists public.chapter_share_quota (
  user_id uuid not null references auth.users (id) on delete cascade,
  day     date not null,
  n       integer not null default 0,
  constraint chapter_share_quota_pkey primary key (user_id, day)
);

alter table public.chapter_share_links enable row level security;
alter table public.chapter_share_quota enable row level security;
revoke all on public.chapter_share_links, public.chapter_share_quota from public, anon, authenticated;

-- Kode milik chapter ini; dibuat bila belum ada. Dua orang yang membagikan chapter yang sama bersamaan tetap mendapat kode yang sama.
create or replace function public.get_or_create_chapter_share(p_source text, p_comic_id text, p_chapter_num text, p_chapter_id text default '')
returns text language plpgsql security definer set search_path to '' as $$
declare
  uid uuid := auth.uid(); v_num text := coalesce(p_chapter_num, ''); v_id text := coalesce(p_chapter_id, '');
  v_today date := (pg_catalog.now() at time zone 'Asia/Jakarta')::date;
  abc constant text := 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  v_code text; v_new text; b bytea; x int; used int;
begin
  if uid is null then raise exception 'Masuk dulu untuk membagikan chapter.'; end if;
  -- 'local' = berkas di HP, 'doujindesu' = 18+: tidak pernah punya tautan
  if p_source is null or p_source not in ('komiku', 'kiryuu', 'shinigami', 'westmanga', 'bacakomik')
     or p_comic_id is null or pg_catalog.char_length(p_comic_id) > 300 or p_comic_id !~ '^[^/\\:?#<>"[:space:][:cntrl:]]+$' or p_comic_id like '%..%'
     or (v_num <> '' and (v_num !~ '^[A-Za-z0-9]([A-Za-z0-9._-]{0,38}[A-Za-z0-9])?$' or v_num like '%..%'))
     or pg_catalog.octet_length(v_id) > 600 or v_id ~ '[[:cntrl:]]' or (v_num = '' and pg_catalog.btrim(v_id) = '') then
    raise exception 'Chapter tidak sah.';
  end if;

  select s.code into v_code from public.chapter_share_links s
  where s.source = p_source and s.comic_id = p_comic_id and s.chapter_num = v_num and s.chapter_id = v_id;
  if v_code is not null then return v_code; end if;

  insert into public.chapter_share_quota as q (user_id, day, n) values (uid, v_today, 1)
  on conflict on constraint chapter_share_quota_pkey do update set n = q.n + 1 returning q.n into used;
  if used > 300 then raise exception 'Terlalu banyak tautan baru hari ini. Coba lagi besok.'; end if;
  if used = 1 then delete from public.chapter_share_quota where user_id = uid and day < v_today; end if;

  for i in 1..8 loop
    -- 64 byte acak → huruf/angka; byte >= 248 dilewati supaya semua huruf sama besar peluangnya. Kode memanjang bila 8 huruf terus bertabrakan
    b := pg_catalog.sha512(pg_catalog.convert_to(pg_catalog.gen_random_uuid()::text || pg_catalog.gen_random_uuid()::text, 'UTF8')); v_new := '';
    for k in 0..63 loop
      exit when pg_catalog.length(v_new) >= least(8 + (i - 1) / 3, 10);
      x := pg_catalog.get_byte(b, k);
      if x < 248 then v_new := v_new || pg_catalog.substr(abc, x % 62 + 1, 1); end if;
    end loop;
    begin
      insert into public.chapter_share_links (code, source, comic_id, chapter_num, chapter_id) values (v_new, p_source, p_comic_id, v_num, v_id)
      on conflict on constraint chapter_share_links_one do nothing;
      select s.code into v_code from public.chapter_share_links s
      where s.source = p_source and s.comic_id = p_comic_id and s.chapter_num = v_num and s.chapter_id = v_id;
      if v_code is not null then return v_code; end if;
    exception when unique_violation then null;                    -- kodenya kebetulan sudah dipakai chapter lain: coba kode baru
    end;
  end loop;
  raise exception 'Tautan belum bisa dibuat. Coba lagi.';
end;
$$;

-- Isi satu kode; null bila tidak ada. Tidak butuh akun.
create or replace function public.get_chapter_share(p_code text)
returns json language sql stable security definer set search_path to '' as $$
  select pg_catalog.json_build_object('source', s.source, 'comic_id', s.comic_id, 'chapter_num', s.chapter_num, 'chapter_id', s.chapter_id)
  from public.chapter_share_links s where p_code ~ '^[A-Za-z0-9]{8,10}$' and s.code = p_code;
$$;

revoke all on function public.get_or_create_chapter_share(text, text, text, text), public.get_chapter_share(text) from public, anon, authenticated;
grant execute on function public.get_or_create_chapter_share(text, text, text, text) to authenticated;
grant execute on function public.get_chapter_share(text) to anon, authenticated;

commit;

notify pgrst, 'reload schema';

-- Untuk membatalkan (semua tautan pendek yang sudah beredar mati): drop function public.get_or_create_chapter_share(text, text, text, text),
-- public.get_chapter_share(text); drop table public.chapter_share_links, public.chapter_share_quota;
