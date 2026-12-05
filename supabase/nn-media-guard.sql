-- NinoNime · Penjaga komentar & notifikasi (Batch 3 · M-3 dan M-4). Jalankan SEKALI di Supabase SQL Editor (aman diulang),
-- SEBELUM nn-media.sql (fungsi nn_comment_add / nn_chat_add di sana memanggil helper di file ini).
--
-- M-3: sampul (p_cover) hanya boleh URL https:// dari host sumber/CDN yang diizinkan → tak ada pelacak IP lewat gambar
--      dan sampul palsu. Sampul tak sah DIBUANG (komentar tetap terkirim tanpa sampul), bukan ditolak.
--      Daftar host ada di tabel nn_cover_hosts (cocok dengan host itu sendiri atau subdomainnya). Tambah host baru:
--        insert into public.nn_cover_hosts (host) values ('cdn-baru.example') on conflict do nothing;
-- M-4: notifikasi @mention / balasan dibatasi per pasangan (pengirim, penerima) dan per pengirim, supaya satu akun tak bisa
--      membanjiri satu orang (atau banyak orang) dengan notifikasi + push. Yang dibatasi hanya NOTIFIKASInya;
--      pesan/komentarnya tetap terkirim.

-- ---------- M-3: host sampul ----------
create table if not exists public.nn_cover_hosts (host text primary key check (host = lower(host) and host !~ '[/:@\s]'));
alter table public.nn_cover_hosts enable row level security;           -- tanpa policy: hanya lewat fungsi / SQL Editor
revoke all on table public.nn_cover_hosts from anon, authenticated;

insert into public.nn_cover_hosts (host) values
  ('wp.com'),                 -- i0.wp.com … i3.wp.com (Jetpack CDN yang dipakai situs sumber)
  ('anichin.moe'), ('animasu.love'), ('kuronime.net'), ('kuronime.sbs'), ('samehadaku.how'), ('nekopoi.care'),
  ('animeku.org'),
  ('myanimelist.net'), ('jikan.moe'),   -- cdn.myanimelist.net (katalog Jikan)
  ('googleusercontent.com'), ('blogger.com'), ('bp.blogspot.com'),
  ('ninokuu.site'), ('supabase.co'), ('r2.dev')
on conflict do nothing;

-- Mengembalikan URL sampul yang sudah dibersihkan, atau NULL bila tidak sah.
create or replace function public.nn_cover_clean(p text)
returns text language plpgsql stable security definer set search_path = public as $$
declare v text := btrim(coalesce(p, '')); h text;
begin
  if v = '' or length(v) > 1000 then return null; end if;
  if v !~* '^https://[a-z0-9.-]+(:443)?(/[^\s<>"'']*)?$' then return null; end if;   -- hanya https, tanpa userinfo / spasi / tanda kutip
  h := lower(substring(v from '^https://([a-z0-9.-]+)'));
  if h is null or h !~ '\.' or h ~ '\.\.' then return null; end if;
  if exists (select 1 from public.nn_cover_hosts c where h = c.host or h like '%.' || c.host) then return v; end if;
  return null;
end;
$$;
revoke all on function public.nn_cover_clean(text) from public, anon;
grant execute on function public.nn_cover_clean(text) to authenticated;

-- ---------- M-4: pembatas notifikasi per pasangan ----------
create table if not exists public.nn_notif_pair (
  id bigserial primary key,
  from_id uuid not null,
  to_id uuid not null,
  created_at timestamptz not null default now()
);
create index if not exists nn_notif_pair_idx on public.nn_notif_pair (from_id, to_id, created_at desc);
create index if not exists nn_notif_pair_from_idx on public.nn_notif_pair (from_id, created_at desc);
alter table public.nn_notif_pair enable row level security;           -- tanpa policy: hanya lewat fungsi
revoke all on table public.nn_notif_pair from anon, authenticated;
revoke all on sequence public.nn_notif_pair_id_seq from anon, authenticated;

-- true = boleh mengirim notifikasi (dan langsung dicatat); false = lewati notifikasinya.
--   per pasangan : maks. 3 per 10 menit dan 15 per hari
--   per pengirim : maks. 40 notifikasi per jam (ke semua penerima)
create or replace function public.nn_notify_gate(p_from uuid, p_to uuid)
returns boolean language plpgsql security definer set search_path = public as $$
begin
  if p_from is null or p_to is null or p_from = p_to then return false; end if;
  if (select count(*) from public.nn_notif_pair where from_id = p_from and to_id = p_to and created_at > now() - interval '10 minutes') >= 3 then return false; end if;
  if (select count(*) from public.nn_notif_pair where from_id = p_from and to_id = p_to and created_at > now() - interval '1 day') >= 15 then return false; end if;
  if (select count(*) from public.nn_notif_pair where from_id = p_from and created_at > now() - interval '1 hour') >= 40 then return false; end if;
  insert into public.nn_notif_pair (from_id, to_id) values (p_from, p_to);
  if random() < 0.02 then delete from public.nn_notif_pair where created_at < now() - interval '2 days'; end if;
  return true;
end;
$$;
revoke all on function public.nn_notify_gate(uuid, uuid) from public, anon, authenticated;   -- hanya dipanggil fungsi SECURITY DEFINER lain
