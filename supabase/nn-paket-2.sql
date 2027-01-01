-- Paket 2: lencana tester awal, rekap bulan lalu, bandingkan rekap, dan peta jalan fitur.
-- Jalankan sekali di SQL Editor (setelah nn-recap-sync.sql dan nn-profile-page.sql). Aman dijalankan ulang.

-- =====================================================================
-- 1. Lencana tester awal: semua yang sudah bergabung sebelum 1 Januari 2027 WIB. Untuk mengganti batasnya, ubah tanggal di bawah.
-- =====================================================================
create or replace function public.nn_testers() returns json language sql stable security definer set search_path = public as $$
  select case when auth.uid() is null then '[]'::json else coalesce((
    select json_agg(lower(np.username) order by np.created_at) from public.nn_profiles np
    where np.user_id is not null and np.username is not null and np.created_at < timestamptz '2027-01-01 00:00+07'), '[]'::json) end;
$$;

-- =====================================================================
-- 2. Rekap satu bulan kalender WIB
-- =====================================================================
-- Hanya dipanggil fungsi di berkas ini; tidak bisa dipanggil dari aplikasi.
create or replace function public.nn_month_stats(p_uid uuid, p_from date) returns json language sql stable security definer set search_path = public as $$
  with w as (select * from public.nn_watch_log where user_id = p_uid and day >= p_from and day < (p_from + interval '1 month')::date)
  select json_build_object(
    'minutes', (select coalesce(sum(minutes), 0) from w), 'episodes', (select count(*) from w where finished),
    'anime', (select count(distinct anime_id) from w), 'active', (select count(distinct day) from w));
$$;

-- Bentuknya sama dengan nn_recap('month'), untuk bulan yang mana saja.
create or replace function public.nn_recap_month(p_month date) returns json language plpgsql stable security definer set search_path = public as $$
declare uid uuid := auth.uid(); d0 date := date_trunc('month', p_month)::date; d1 date; t0 timestamptz; t1 timestamptz;
begin
  if uid is null or d0 is null or d0 > public.wib_today() then return null; end if;
  d1 := (d0 + interval '1 month')::date; t0 := d0::timestamp at time zone 'Asia/Jakarta'; t1 := d1::timestamp at time zone 'Asia/Jakarta';
  return (public.nn_month_stats(uid, d0)::jsonb || jsonb_build_object(
    'period', 'month', 'from', d0, 'to', least(d1 - 1, public.wib_today()),
    'likes', (select count(*) from public.nn_ep_likes where user_id = uid and created_at >= t0 and created_at < t1),
    'comments', (select count(*) from public.nn_comments where user_id = uid and created_at >= t0 and created_at < t1),
    'exp', (select coalesce(sum(amount), 0) from public.exp_log where user_id = uid and created_at >= t0 and created_at < t1),
    'chats', (select count(*) from public.nn_chat where user_id = uid and created_at >= t0 and created_at < t1),
    'genres', (select coalesce(jsonb_agg(jsonb_build_object('name', g.name, 'n', g.n) order by g.n desc), '[]') from (
      select btrim(x) as name, count(*) as n from public.nn_watch_log w, unnest(string_to_array(w.genres, ',')) x
      where w.user_id = uid and w.day >= d0 and w.day < d1 and btrim(x) <> '' group by btrim(x) order by n desc limit 3) g),
    'series', (select coalesce(jsonb_agg(jsonb_build_object('label', to_char(d, 'DD'), 'v',
        (select coalesce(sum(minutes), 0) from public.nn_watch_log where user_id = uid and day = d::date)) order by d), '[]')
      from generate_series(d0::timestamp, (d1 - 1)::timestamp, interval '1 day') d),
    'top', (select coalesce(jsonb_agg(jsonb_build_object('anime_id', t.anime_id, 'title', t.title, 'cover', t.cover, 'minutes', t.m, 'eps', t.e) order by t.m desc), '[]') from (
      select anime_id, max(title) as title, max(cover) as cover, sum(minutes) as m, count(distinct episode) as e
      from public.nn_watch_log where user_id = uid and day >= d0 and day < d1 group by anime_id order by m desc limit 5) t)))::json;
end $$;

-- Rekapku di samping rekap teman. Temannya harus menampilkan riwayat tontonannya di profil; judul 18+ tidak disebut.
create or replace function public.nn_recap_vs(p_name text, p_month date) returns json language plpgsql stable security definer set search_path = public as $$
declare uid uuid := auth.uid(); d0 date := date_trunc('month', p_month)::date; d1 date; who uuid; shown boolean; un text; same json; n int;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if d0 is null or d0 > public.wib_today() then return json_build_object('ok', false, 'error', 'Bulan ini belum ada rekapnya.'); end if;
  select np.user_id, coalesce(np.history_public, false), np.username into who, shown, un from public.nn_profiles np
    where np.user_id is not null and lower(np.username) = lower(btrim(coalesce(p_name, ''))) limit 1;
  if who is null then return json_build_object('ok', false, 'error', 'Username itu tidak ditemukan.'); end if;
  if who = uid then return json_build_object('ok', false, 'error', 'Pilih teman, bukan akunmu sendiri.'); end if;
  if not shown then return json_build_object('ok', false, 'error', public.nn_uname(who) || ' menyembunyikan riwayat tontonannya.'); end if;
  d1 := (d0 + interval '1 month')::date;
  with a as (select anime_id, sum(minutes) m from public.nn_watch_log where user_id = uid and day >= d0 and day < d1 group by anime_id),
       b as (select anime_id, max(title) title, max(cover) cover, sum(minutes) m from public.nn_watch_log
             where user_id = who and day >= d0 and day < d1 and coalesce(genres, '') !~* '(hentai|erotica|dewasa|18\+)' group by anime_id),
       c as (select b.title, b.cover, a.m + b.m as m from a join b using (anime_id))
  select (select count(*) from c), (select coalesce(json_agg(json_build_object('title', x.title, 'cover', x.cover) order by x.m desc), '[]'::json) from (select * from c order by m desc limit 6) x) into n, same;
  return json_build_object('ok', true, 'name', public.nn_uname(who), 'username', un, 'avatar', public.nn_uavatar(who),
    'me', public.nn_month_stats(uid, d0), 'them', public.nn_month_stats(who, d0), 'common', n, 'titles', same);
end $$;

-- =====================================================================
-- 3. Peta jalan fitur
-- =====================================================================
create table if not exists public.nn_roadmap (
  id bigint generated always as identity primary key,
  title text not null unique check (length(title) between 3 and 60),
  note text not null default '' check (length(note) <= 160),
  state text not null default 'plan' check (state in ('doing', 'plan', 'done')),
  done_on date,
  created_at timestamptz not null default now()
);
create table if not exists public.nn_roadmap_votes (
  item bigint not null references public.nn_roadmap(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (item, user_id)
);
create index if not exists nn_roadmap_votes_user on public.nn_roadmap_votes(user_id);
-- tanpa policy: isinya hanya lewat fungsi di bawah
alter table public.nn_roadmap enable row level security;
alter table public.nn_roadmap_votes enable row level security;
revoke all on public.nn_roadmap, public.nn_roadmap_votes from public, anon, authenticated;

create or replace function public.nn_roadmap_list() returns json language sql stable security definer set search_path = public as $$
  select case when auth.uid() is null then '[]'::json else coalesce((select json_agg(x order by x.votes desc, x.done_on desc nulls last, x.id) from (
    select r.id, r.title, r.note, r.state, r.done_on, (select count(*) from public.nn_roadmap_votes v where v.item = r.id) as votes,
           exists (select 1 from public.nn_roadmap_votes v where v.item = r.id and v.user_id = auth.uid()) as mine
    from public.nn_roadmap r) x), '[]'::json) end;
$$;

-- Satu akun satu dukungan per fitur; yang sudah selesai tidak bisa didukung lagi.
create or replace function public.nn_roadmap_vote(p_id bigint, p_on boolean) returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid();
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if not exists (select 1 from public.nn_roadmap where id = p_id and state <> 'done') then return json_build_object('ok', false, 'error', 'Fitur ini sudah selesai atau dihapus.'); end if;
  if p_on then insert into public.nn_roadmap_votes(item, user_id) values (p_id, uid) on conflict do nothing;
  else delete from public.nn_roadmap_votes where item = p_id and user_id = uid; end if;
  return json_build_object('ok', true, 'votes', (select count(*) from public.nn_roadmap_votes where item = p_id));
end $$;

-- Developer saja. p_id null = tambah; p_state 'hapus' = hapus.
create or replace function public.nn_roadmap_save(p_id bigint, p_title text, p_note text, p_state text) returns json language plpgsql security definer set search_path = public as $$
declare t text := btrim(coalesce(p_title, '')); n text := btrim(coalesce(p_note, ''));
begin
  if not public.is_dev() then return json_build_object('ok', false, 'error', 'Hanya untuk developer.'); end if;
  if p_state = 'hapus' then delete from public.nn_roadmap where id = p_id; return json_build_object('ok', true); end if;
  if p_state is null or p_state not in ('doing', 'plan', 'done') then return json_build_object('ok', false, 'error', 'Pilih keadaannya dulu.'); end if;
  if length(t) not between 3 and 60 then return json_build_object('ok', false, 'error', 'Judulnya 3 sampai 60 huruf.'); end if;
  if length(n) > 160 then return json_build_object('ok', false, 'error', 'Keterangannya paling panjang 160 huruf.'); end if;
  if exists (select 1 from public.nn_roadmap where title = t and id is distinct from p_id) then return json_build_object('ok', false, 'error', 'Judul itu sudah ada.'); end if;
  if p_id is null then insert into public.nn_roadmap(title, note, state, done_on) values (t, n, p_state, case when p_state = 'done' then public.wib_today() end);
  else update public.nn_roadmap set title = t, note = n, state = p_state, done_on = case when p_state = 'done' then coalesce(done_on, public.wib_today()) end where id = p_id; end if;
  return json_build_object('ok', true);
end $$;

-- isi pertama; hanya bila tabelnya masih kosong
insert into public.nn_roadmap(title, note, state, done_on)
select * from (values
  ('Koleksi anime sendiri', 'Kelompokkan anime ke daftar buatanmu', 'doing', null::date),
  ('Cari anime dari gambar', 'Kirim tangkapan layar, dapat judul dan episodenya', 'plan', null),
  ('Radio anime', 'Lagu pembuka tetap jalan saat layar mati', 'plan', null),
  ('Koleksi kartu karakter', 'Kumpulkan karakter dari anime yang kamu tonton', 'plan', null),
  ('NinoBot menyarankan tontonan', 'Saran judul yang mengikuti riwayatmu', 'plan', null),
  ('Warna halaman ikut sampul', 'Halaman Info berganti warna sesuai sampul animenya', 'plan', null),
  ('Teks dan stiker di Clip', 'Hias potongan adegan sebelum dibagikan', 'plan', null),
  ('Beranda Clip', 'Tempat melihat clip dari semua pengguna', 'plan', null),
  ('Status Discord dari PC', 'Anime yang kamu tonton tampil di Discord', 'plan', null),
  ('Ulang tahun karakter', 'Karakter yang berulang tahun hari ini, lengkap dengan pengisi suaranya', 'done', date '2027-01-01'),
  ('Ikon yang berubah sendiri', 'Ikon aplikasi mengikuti malam dan hari besar', 'done', date '2027-01-01')
) v(title, note, state, done_on) where not exists (select 1 from public.nn_roadmap);

-- =====================================================================
-- 4. Hak panggil: pengguna yang masuk saja
-- =====================================================================
revoke all on function public.nn_month_stats(uuid, date) from public, anon, authenticated;
do $$ declare f text; begin
  foreach f in array array['nn_testers()', 'nn_recap_month(date)', 'nn_recap_vs(text,date)', 'nn_roadmap_list()', 'nn_roadmap_vote(bigint,boolean)', 'nn_roadmap_save(bigint,text,text,text)'] loop
    execute format('revoke all on function public.%s from public, anon', f); execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
notify pgrst, 'reload schema';
