-- NinoNime · sinkron riwayat tontonan antar perangkat (satu akun, banyak perangkat).
-- Jalankan di SQL Editor Supabase (aman diulang). Hanya menambah objek baru; aplikasi lama tidak terpengaruh.
-- Konten 18+ TIDAK pernah disimpan di sini (ditolak di server). Tabel tanpa policy: hanya lewat fungsi di bawah.

create sequence if not exists public.nn_resume_seq;

create table if not exists public.nn_resume (
  user_id    uuid    not null,
  anime_id   bigint  not null,
  category   text    not null default 'ANIME',
  source_id  text    not null default '',
  source_key text    not null default '',
  title      text    not null default '',
  cover      text    not null default '',
  episode    int     not null default 0,
  pos_ms     bigint  not null default 0,
  dur_ms     bigint  not null default 0,
  at_ms      bigint  not null default 0,
  eps_done   int[]   not null default '{}',
  deleted    boolean not null default false,
  seq        bigint  not null default nextval('public.nn_resume_seq'),
  updated_at timestamptz not null default now(),
  primary key (user_id, anime_id)
);
create index if not exists nn_resume_user_seq on public.nn_resume (user_id, seq);
alter table public.nn_resume enable row level security;          -- tanpa policy: hanya lewat fungsi
revoke all on public.nn_resume from public, anon, authenticated;

-- pembatas laju per akun (jendela 60 detik); dipanggil dari dalam fungsi, tidak untuk klien
create table if not exists public.nn_resume_rl (
  user_id uuid primary key, win timestamptz not null default now(), cnt int not null default 0
);
alter table public.nn_resume_rl enable row level security;
revoke all on public.nn_resume_rl from public, anon, authenticated;

create or replace function public.nn_resume_hit(p_max int)
returns boolean language plpgsql security definer set search_path = public as $$
declare c int;
begin
  insert into public.nn_resume_rl as r (user_id, win, cnt) values (auth.uid(), now(), 1)
  on conflict (user_id) do update
    set win = case when now() - r.win > interval '60 seconds' then now() else r.win end,
        cnt = case when now() - r.win > interval '60 seconds' then 1 else r.cnt + 1 end
  returning cnt into c;
  return c <= p_max;
end;
$$;
revoke all on function public.nn_resume_hit(int) from public, anon, authenticated;

-- ---------------------------------------------------------------------------------------------------------
-- push: p_items = array JSON, maks 50 item. Tiap item: {a, c, s, k, t, v, e, p, d, at, w?}
--   a anime_id, c kategori, s source_id, k source_key, t judul, v sampul, e episode, p pos_ms, d dur_ms, at waktu (ms), w eps_done (opsional).
-- Aturan: yang `at` lebih baru menang; eps_done digabung (union), tidak pernah ditimpa. Respons kecil (tidak mengembalikan baris).
-- ---------------------------------------------------------------------------------------------------------
create or replace function public.nn_resume_push(p_items jsonb)
returns json language plpgsql security definer set search_path = public as $$
declare
  uid uuid := auth.uid();
  now_ms bigint := (extract(epoch from clock_timestamp()) * 1000)::bigint;
  it jsonb; n int := 0; mx bigint;
  a bigint; cat text; at_v bigint; ep int; dur bigint; pos bigint; cov text; w int[]; wv jsonb;
begin
  if uid is null then raise exception 'login'; end if;
  if p_items is null or jsonb_typeof(p_items) <> 'array' then raise exception 'format'; end if;
  if jsonb_array_length(p_items) > 50 then raise exception 'terlalu banyak'; end if;
  if pg_column_size(p_items) > 262144 then raise exception 'terlalu besar'; end if;      -- 256 KB
  if not public.nn_resume_hit(20) then return json_build_object('ok', false, 'throttled', true); end if;

  for it in select * from jsonb_array_elements(p_items) loop
    if jsonb_typeof(it) is distinct from 'object' then continue; end if;
    -- angka: wajib bilangan bulat dalam rentang aman, selain itu item dilewati
    if jsonb_typeof(it->'a') is distinct from 'number' or jsonb_typeof(it->'at') is distinct from 'number' then continue; end if;
    a := (it->>'a')::numeric::bigint;
    if a <= 0 or a > 9000000000000000 then continue; end if;
    cat := upper(left(coalesce(it->>'c', 'ANIME'), 12));
    if cat not in ('ANIME', 'DONGHUA') then continue; end if;                            -- 18+ & lainnya ditolak
    at_v := least(greatest((it->>'at')::numeric::bigint, 0), now_ms + 60000);             -- jam salah dibatasi
    ep  := least(greatest(coalesce((it->>'e')::numeric::int, 0), 0), 100000);
    dur := least(greatest(coalesce((it->>'d')::numeric::bigint, 0), 0), 86400000);        -- maks 24 jam
    pos := least(greatest(coalesce((it->>'p')::numeric::bigint, 0), 0), 86400000);
    if dur > 0 and pos > dur then pos := dur; end if;
    cov := left(coalesce(it->>'v', ''), 1000);
    if cov <> '' and cov !~* '^https?://' then cov := ''; end if;

    w := null;
    wv := it->'w';
    if wv is not null and jsonb_typeof(wv) = 'array' then
      if jsonb_array_length(wv) > 1200 then raise exception 'eps_done terlalu panjang'; end if;
      select coalesce(array_agg(distinct x order by x), '{}') into w
        from (select (e.value)::numeric::int as x from jsonb_array_elements_text(wv) e(value)
              where e.value ~ '^[0-9]{1,5}$') q where x between 0 and 99999;
    end if;

    insert into public.nn_resume as r
      (user_id, anime_id, category, source_id, source_key, title, cover, episode, pos_ms, dur_ms, at_ms, eps_done, deleted)
    values (uid, a, cat, left(coalesce(it->>'s', ''), 40), left(coalesce(it->>'k', ''), 300), left(coalesce(it->>'t', ''), 300),
            cov, ep, pos, dur, at_v, coalesce(w, '{}'), false)
    on conflict (user_id, anime_id) do update set
      category   = case when excluded.at_ms > r.at_ms then excluded.category   else r.category   end,
      source_id  = case when excluded.at_ms > r.at_ms then excluded.source_id  else r.source_id  end,
      source_key = case when excluded.at_ms > r.at_ms then excluded.source_key else r.source_key end,
      title      = case when excluded.at_ms > r.at_ms then excluded.title      else r.title      end,
      cover      = case when excluded.at_ms > r.at_ms then excluded.cover      else r.cover      end,
      episode    = case when excluded.at_ms > r.at_ms then excluded.episode    else r.episode    end,
      pos_ms     = case when excluded.at_ms > r.at_ms then excluded.pos_ms     else r.pos_ms     end,
      dur_ms     = case when excluded.at_ms > r.at_ms then excluded.dur_ms     else r.dur_ms     end,
      deleted    = case when excluded.at_ms > r.at_ms then false               else r.deleted    end,
      at_ms      = greatest(excluded.at_ms, r.at_ms),
      -- gabung episode tertonton, jaga batas 1200 (yang terbesar dipertahankan); baris yang dihapus & lebih tua tidak dihidupkan lagi
      eps_done   = case
                     when r.deleted and excluded.at_ms <= r.at_ms then r.eps_done
                     else coalesce((select array_agg(x order by x) from (
                            select distinct x from unnest(case when r.deleted then excluded.eps_done else r.eps_done || excluded.eps_done end) x
                            order by x desc limit 1200) z), '{}')
                   end,
      seq        = nextval('public.nn_resume_seq'),
      updated_at = now()
    where (excluded.at_ms > r.at_ms) or (excluded.eps_done <> '{}' and not (excluded.eps_done <@ r.eps_done));
    n := n + 1;
  end loop;

  -- jaga ukuran per akun: simpan maks 220 baris aktif (terbaru), buang tanda hapus > 30 hari
  delete from public.nn_resume where user_id = uid and deleted and updated_at < now() - interval '30 days';
  delete from public.nn_resume where user_id = uid and not deleted and anime_id in (
    select anime_id from public.nn_resume where user_id = uid and not deleted order by at_ms desc offset 220);

  select coalesce(max(seq), 0) into mx from public.nn_resume where user_id = uid;
  return json_build_object('ok', true, 'n', n, 'seq', mx);
end;
$$;

-- pull: hanya yang berubah sejak p_since (kursor seq dari server, bebas dari jam perangkat). Maks 200 baris.
-- Baris yang dihapus dikirim ringkas (tanpa judul/sampul/episode) supaya hemat data.
create or replace function public.nn_resume_pull(p_since bigint default 0)
returns table (anime_id bigint, category text, source_id text, source_key text, title text, cover text, episode int,
               pos_ms bigint, dur_ms bigint, at_ms bigint, eps_done int[], deleted boolean, seq bigint)
language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not public.nn_resume_hit(30) then return; end if;
  return query
    select r.anime_id,
           case when r.deleted then ''  else r.category   end, case when r.deleted then '' else r.source_id  end,
           case when r.deleted then ''  else r.source_key end, case when r.deleted then '' else r.title      end,
           case when r.deleted then ''  else r.cover      end, case when r.deleted then 0  else r.episode    end,
           case when r.deleted then 0::bigint else r.pos_ms end, case when r.deleted then 0::bigint else r.dur_ms end,
           r.at_ms, case when r.deleted then '{}'::int[] else r.eps_done end, r.deleted, r.seq
    from public.nn_resume r
    where r.user_id = auth.uid() and r.seq > greatest(coalesce(p_since, 0), 0)
    order by r.seq asc limit 200;
end;
$$;

-- hapus (tanda hapus, bukan hapus fisik) supaya penghapusan ikut ke perangkat lain; p_at = waktu hapus (ms) dari perangkat.
create or replace function public.nn_resume_delete(p_ids bigint[], p_at bigint)
returns json language plpgsql security definer set search_path = public as $$
declare
  uid uuid := auth.uid();
  now_ms bigint := (extract(epoch from clock_timestamp()) * 1000)::bigint;
  at_v bigint; n int;
begin
  if uid is null then raise exception 'login'; end if;
  if p_ids is null or coalesce(array_length(p_ids, 1), 0) = 0 then return json_build_object('ok', true, 'n', 0); end if;
  if array_length(p_ids, 1) > 200 then raise exception 'terlalu banyak'; end if;
  if not public.nn_resume_hit(20) then return json_build_object('ok', false, 'throttled', true); end if;
  at_v := least(greatest(coalesce(p_at, now_ms), 0), now_ms + 60000);
  update public.nn_resume set deleted = true, at_ms = greatest(at_ms, at_v), eps_done = '{}',
         seq = nextval('public.nn_resume_seq'), updated_at = now()
   where user_id = uid and anime_id = any (p_ids) and at_ms <= at_v;
  get diagnostics n = row_count;
  return json_build_object('ok', true, 'n', n);
end;
$$;

do $$ declare f text; begin
  foreach f in array array['nn_resume_push(jsonb)', 'nn_resume_pull(bigint)', 'nn_resume_delete(bigint[], bigint)'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
