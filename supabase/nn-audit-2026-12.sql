-- NinoNime · Perbaikan audit keamanan Desember 2026 (laporan "Laporan-final-audit-keamanan.md").
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang). Semua fungsi ditulis ulang dari definisi yang sedang aktif,
-- hanya bagian yang bermasalah yang diubah.
--
-- Isi:
--   1. nn_is_staff() / nn_is_admin(): akun yang di-ban tidak lagi dianggap staf/admin (cabang lama nn_admins).
--   2. Riwayat baca/tonton: pengguna TANPA baris nn_profiles sekarang dianggap privat (dulu publik & tidak bisa dimatikan).
--      Juga sampul "Disukai" di profil hanya diambil dari baris milik pemilik profil sendiri.
--   3. Batas percobaan login username: reservasi percobaan atomik (nn_login_begin / nn_login_finish) dengan
--      pg_advisory_xact_lock, supaya permintaan paralel tidak bisa melewati batas. Fungsi lama tetap ada (kompatibel).
--      Deploy ulang Edge Function `username-login` SESUDAH file ini dijalankan.
--   4. nn_save_anime: tolak anime_id <= 0, maks. 500 judul per pengguna.
--      nn_bot_ep_state: judul/sampul/source_key untuk bot dipilih dari suara terbanyak para pengikut, bukan dari baris
--      pengikut sembarangan; daftar diurutkan dari judul dengan pengikut terbanyak.
--      (Sampul sengaja TIDAK disaring nn_cover_clean: host sumber v1.samehadaku.si & images.kuroni.me belum ada di daftar
--      host sampul, jadi 106 sampul akan hilang. Tambahkan dulu kedua host itu bila ingin memakai saringan.)
--   5. Aktivasi 18+ lewat bot memakai KODE SEKALI PAKAI (MV-XXXXXXXXXX, berlaku 15 menit) dari aplikasi,
--      bukan ID Account TU- yang permanen. Langkah 5b (mematikan jalur TU- lama) ada di akhir file, dalam komentar:
--      jalankan setelah APK baru dan Rexxa Bot baru terpasang.

-- ============================================================================
-- 1. Staf/admin yang di-ban kehilangan hak
-- ============================================================================
create or replace function public.nn_is_staff()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.profiles p where p.id = auth.uid() and p.role in ('admin', 'developer') and not p.banned)
      or (exists (select 1 from public.nn_admins a where a.user_id = auth.uid())
          and not exists (select 1 from public.profiles p where p.id = auth.uid() and p.banned));
$$;

create or replace function public.nn_is_admin()
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.nn_admins a where a.user_id = auth.uid())
     and not exists (select 1 from public.profiles p where p.id = auth.uid() and p.banned);
$$;

-- ============================================================================
-- 2. Privasi riwayat: tanpa baris nn_profiles = privat
-- ============================================================================
create or replace function public.nn_user_recent_read(p_user uuid, p_limit integer default 12)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.read_at desc), '[]'::json) from (
    select h.source, h.comic_id, h.title, h.cover, h.chapter, h.page, h.read_at
    from public.history h
    where h.user_id = p_user and auth.uid() is not null
      and (p_user = auth.uid() or coalesce((select np.history_public from public.nn_profiles np where np.user_id = p_user), false))
    order by h.read_at desc limit least(greatest(coalesce(p_limit, 12), 1), 30)) x;
$$;

create or replace function public.nn_user_recent_watch(p_user uuid, p_limit integer default 12)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.at_ms desc), '[]'::json) from (
    select r.anime_id, r.category, r.source_id, r.source_key, r.title, r.cover, r.episode, r.pos_ms, r.dur_ms, r.at_ms
    from public.nn_resume r
    where r.user_id = p_user and not r.deleted and auth.uid() is not null
      and (p_user = auth.uid() or coalesce((select np.history_public from public.nn_profiles np where np.user_id = p_user), false))
    order by r.at_ms desc limit least(greatest(coalesce(p_limit, 12), 1), 30)) x;
$$;

create or replace function public.nn_public_profile(p_user uuid default null)
returns json language plpgsql stable security definer set search_path = public as $$
declare
  uid uuid := coalesce(p_user, auth.uid());
  np public.nn_profiles%rowtype;
  pr record;
  v_streak integer;
  v_joined timestamptz;
  v_last json;
begin
  if auth.uid() is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  select * into np from public.nn_profiles where user_id = uid;
  if not found and not exists (select 1 from public.profiles where id = uid) then
    return json_build_object('ok', false, 'error', 'Pengguna tidak ditemukan.');
  end if;
  select coalesce(p.exp, 0) as exp, coalesce(p.role, 'user') as role into pr from public.profiles p where p.id = uid;
  begin
    select coalesce((to_jsonb(s) ->> 'streak')::integer, (to_jsonb(s) ->> 'current')::integer) into v_streak
    from public.streaks s where s.user_id = uid limit 1;
  exception when others then v_streak := null;
  end;
  select u.created_at into v_joined from auth.users u where u.id = uid;
  if uid = auth.uid() or coalesce(np.history_public, false) then
  select row_to_json(x) into v_last from (
    select r.anime_id, r.category, r.source_id, r.source_key, r.title, r.cover, r.episode, r.pos_ms, r.dur_ms, r.at_ms
    from public.nn_resume r where r.user_id = uid and not r.deleted order by r.at_ms desc limit 1) x;
  end if;
  return json_build_object(
    'ok', true, 'uid', uid, 'mine', (uid = auth.uid()),
    'name', public.nn_show_name(uid), 'username', public.nn_uusername(uid), 'bio', np.bio,
    'avatar', public.nn_uavatar(uid), 'banner', np.banner_path, 'banner_video', np.banner_video, 'verified', public.nn_uverified(uid),
    'exp', coalesce(pr.exp, 0), 'role', coalesce(pr.role, 'user'),
    'frame', coalesce((select w.frame from public.nn_wallet w where w.user_id = uid), 'rank'),
    'streak', v_streak, 'joined', v_joined, 'last', v_last, 'history_public', coalesce(np.history_public, false),
    'music_url', np.profile_music_url, 'music_title', np.profile_music_title, 'music_artist', np.profile_music_artist,
    'music_artwork', np.profile_music_artwork, 'music_start_ms', np.profile_music_start_ms,
    'primary_color', np.profile_primary_color, 'accent_color', np.profile_accent_color);
end;
$$;

create or replace function public.nn_profile_activity(p_user uuid default null)
returns json language plpgsql stable security definer set search_path = public as $$
declare uid uuid := coalesce(p_user, auth.uid());
begin
  if auth.uid() is null or uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  return json_build_object(
    'ok', true,
    'liked',    (select count(distinct anime_id) from public.nn_ep_likes where user_id = uid),
    'comments', (select count(*) from public.nn_comments where user_id = uid and not hidden),
    'replies',  (select count(*) from public.nn_chat where user_id = uid and reply_to is not null and not hidden),
    'chats',    (select count(*) from public.nn_chat where user_id = uid and not hidden),
    'liked_list', (select coalesce(json_agg(x), '[]'::json) from (
        select l.anime_id, max(l.title) as title, count(*) as eps,
               -- sampul hanya dari baris milik pemilik profil (dulu dari baris pengguna mana pun)
               (select r.cover from public.nn_resume r
                 where r.user_id = uid and r.anime_id = l.anime_id and coalesce(r.cover, '') <> '' limit 1) as cover
        from public.nn_ep_likes l where l.user_id = uid
        group by l.anime_id order by max(l.created_at) desc limit 20) x)
  );
end;
$$;

-- ============================================================================
-- 3. Batas percobaan login: reservasi atomik
-- ============================================================================
-- nn_login_begin mengunci (per username dan per IP), menghitung percobaan gagal + yang sedang berjalan, lalu langsung
-- mencatat percobaan ini sebagai "gagal". nn_login_finish mengubahnya jadi sukses bila password benar.
-- Jadi 50 permintaan paralel tetap hanya mendapat jatah sesuai batas.
create or replace function public.nn_login_begin(p_ip text, p_name text)
returns json language plpgsql security definer set search_path = public as $$
declare
  v_ip text := left(coalesce(p_ip, ''), 80);
  v_n text := left(lower(btrim(coalesce(p_name, ''))), 20);
  c_win constant interval := interval '15 minutes';
  v_ip_n int; v_ip_old timestamptz; v_n_n int; v_n_old timestamptz; v_pair_n int; v_pair_old timestamptz;
  v_wait int := 0; v_id bigint;
begin
  -- urutan kunci selalu sama (username dulu, lalu IP) supaya tidak saling menunggu
  perform pg_advisory_xact_lock(hashtextextended('nn_login:u:' || v_n, 0));
  perform pg_advisory_xact_lock(hashtextextended('nn_login:i:' || v_ip, 0));

  select count(*), min(created_at) into v_ip_n, v_ip_old from public.nn_login_log
    where ip = v_ip and not ok and created_at > now() - c_win;
  select count(*), min(created_at) into v_n_n, v_n_old from public.nn_login_log
    where uname = v_n and not ok and created_at > now() - c_win;
  select count(*), min(created_at) into v_pair_n, v_pair_old from public.nn_login_log
    where ip = v_ip and uname = v_n and not ok and created_at > now() - c_win;

  if v_ip_n >= 20 then v_wait := greatest(v_wait, ceil(extract(epoch from (v_ip_old + c_win - now())))::int); end if;
  if v_n_n >= 8 then v_wait := greatest(v_wait, ceil(extract(epoch from (v_n_old + c_win - now())))::int); end if;
  if v_pair_n >= 5 then v_wait := greatest(v_wait, ceil(extract(epoch from (v_pair_old + c_win - now())))::int); end if;
  if v_wait > 0 then return json_build_object('allowed', false, 'retry_after', least(greatest(v_wait, 1), 900)); end if;

  insert into public.nn_login_log (ip, uname, ok) values (v_ip, v_n, false) returning id into v_id;
  if random() < 0.02 then delete from public.nn_login_log where created_at < now() - interval '2 days'; end if;
  return json_build_object('allowed', true, 'retry_after', 0, 'attempt', v_id);
end;
$$;

create or replace function public.nn_login_finish(p_attempt bigint, p_ok boolean)
returns void language plpgsql security definer set search_path = public as $$
declare r public.nn_login_log;
begin
  if not coalesce(p_ok, false) then return; end if;   -- gagal: catatan "gagal" dari nn_login_begin tetap
  update public.nn_login_log set ok = true where id = p_attempt and not ok returning * into r;
  if r.id is not null then
    delete from public.nn_login_log where ip = r.ip and uname = r.uname and not ok;
  end if;
end;
$$;

revoke all on function public.nn_login_begin(text, text) from public, anon, authenticated;
revoke all on function public.nn_login_finish(bigint, boolean) from public, anon, authenticated;
grant execute on function public.nn_login_begin(text, text) to service_role;
grant execute on function public.nn_login_finish(bigint, boolean) to service_role;

-- ============================================================================
-- 4. Judul tersimpan & data bersama untuk bot episode
-- ============================================================================
create or replace function public.nn_save_anime(p_anime bigint, p_title text, p_cover text default null, p_notify boolean default null,
  p_category text default null, p_source text default null, p_air text default null, p_source_key text default null)
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if p_anime is null or p_anime <= 0 then raise exception 'ID judul tidak valid.'; end if;
  -- batas per pengguna (judul baru saja; memperbarui judul yang sudah ada selalu boleh)
  if not exists (select 1 from public.nn_saved where user_id = auth.uid() and anime_id = p_anime) then
    perform pg_advisory_xact_lock(hashtextextended('nn_saved:' || auth.uid()::text, 0));
    if (select count(*) from public.nn_saved where user_id = auth.uid()) >= 500 then
      raise exception 'Batas 500 judul tersimpan tercapai. Hapus beberapa judul dulu.';
    end if;
  end if;
  insert into public.nn_saved (user_id, anime_id, title, cover, notify, category, source_id, air, source_key)
  values (auth.uid(), p_anime, left(coalesce(p_title, ''), 300), left(p_cover, 1000), coalesce(p_notify, false),
          upper(left(coalesce(p_category, 'ANIME'), 12)), left(coalesce(p_source, ''), 40), left(coalesce(p_air, ''), 12),
          left(coalesce(p_source_key, ''), 500))
  on conflict (user_id, anime_id) do update
    set title      = excluded.title,
        cover      = coalesce(excluded.cover, public.nn_saved.cover),
        notify     = coalesce(p_notify, public.nn_saved.notify),
        category   = case when p_category   is null then public.nn_saved.category   else excluded.category   end,
        source_id  = case when p_source     is null then public.nn_saved.source_id  else excluded.source_id  end,
        air        = case when p_air        is null then public.nn_saved.air        else excluded.air        end,
        source_key = case when p_source_key is null then public.nn_saved.source_key else excluded.source_key end;
  return public.nn_saved_state(p_anime);
end;
$$;

create or replace function public.nn_bot_ep_state(p_key text)
returns json language plpgsql security definer set search_path = public as $$
begin
  if not public.nn_bot_ok(p_key) then
    return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.');
  end if;
  return json_build_object(
    'ok', true,
    'saved', coalesce((
      select json_agg(json_build_object('anime_id', anime_id, 'title', title, 'cover', cover, 'category', category,
                                        'source_id', source_id, 'source_key', source_key) order by followers desc, anime_id)
      from (
        -- per judul: kelompok (sumber, kunci) dengan pengikut terbanyak menang; judul/sampul = nilai terbanyak di kelompok itu
        select distinct on (anime_id) anime_id, title, cover, category, source_id, source_key, followers
        from (
          select anime_id, source_id, source_key,
                 count(*) as votes,
                 sum(count(*)) over (partition by anime_id) as followers,
                 mode() within group (order by title) as title,
                 mode() within group (order by cover) filter (where coalesce(cover, '') <> '') as cover,
                 mode() within group (order by category) as category
          from public.nn_saved
          where notify and anime_id > 0
            and (category is null or category in ('ANIME', 'DONGHUA'))
            and coalesce(category, 'ANIME') <> 'MATURE'
          group by anime_id, source_id, source_key
        ) g
        order by anime_id, votes desc, (source_key <> '') desc, source_key
      ) pick
      where pick.anime_id in (
        -- 5000 judul dengan pengikut terbanyak (baris sampah dengan 1 pengikut tidak menggeser judul asli)
        select anime_id from public.nn_saved
        where notify and anime_id > 0 and (category is null or category in ('ANIME', 'DONGHUA')) and coalesce(category, 'ANIME') <> 'MATURE'
        group by anime_id order by count(*) desc, anime_id limit 5000)
    ), '[]'::json),
    'state', coalesce((
      select json_agg(s) from public.nn_ep_notified s
      where s.anime_id in (
        select anime_id from public.nn_saved
        where notify
          and (category is null or category in ('ANIME', 'DONGHUA'))
          and coalesce(category, 'ANIME') <> 'MATURE'
      )
    ), '[]'::json)
  );
end;
$$;

-- ============================================================================
-- 5. Aktivasi 18+ dengan kode sekali pakai
-- ============================================================================
create table if not exists public.nn_mature_codes (
  code text primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '15 minutes',
  used_at timestamptz
);
create index if not exists nn_mature_codes_user_idx on public.nn_mature_codes (user_id, created_at desc);
alter table public.nn_mature_codes enable row level security;          -- tanpa policy: hanya lewat fungsi
revoke all on table public.nn_mature_codes from anon, authenticated;

-- Dipanggil aplikasi (tombol "Hubungi" di Akun). Kode lama yang masih berlaku dipakai ulang.
create or replace function public.nn_request_mature_code()
returns json language plpgsql security definer set search_path = public as $$
declare
  uid uuid := auth.uid();
  c public.nn_mature_codes; n int;
  abc constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  j int; s text; b bytea;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu ke akunmu.'); end if;
  select * into c from public.nn_mature_codes where user_id = uid and used_at is null and expires_at > now() + interval '2 minutes'
    order by created_at desc limit 1;
  if c.code is null then
    select count(*) into n from public.nn_mature_codes where user_id = uid and created_at > now() - interval '1 hour';
    if n >= 5 then return json_build_object('ok', false, 'error', 'Terlalu sering meminta kode. Coba lagi nanti.'); end if;
    loop
      b := extensions.gen_random_bytes(10); s := '';
      for j in 0 .. 9 loop s := s || substr(abc, (get_byte(b, j) % 32) + 1, 1); end loop;
      s := 'MV-' || s;
      exit when not exists (select 1 from public.nn_mature_codes where code = s);
    end loop;
    insert into public.nn_mature_codes (code, user_id) values (s, uid) returning * into c;
    delete from public.nn_mature_codes where created_at < now() - interval '2 days';
  end if;
  return json_build_object('ok', true, 'code', c.code, 'expires_at', c.expires_at);
end;
$$;
revoke all on function public.nn_request_mature_code() from public, anon;
grant execute on function public.nn_request_mature_code() to authenticated;

-- Dipanggil Rexxa Bot. Aturan sama seperti nn_bot_mature_access (nomor terkunci, maks. 3 akun per nomor,
-- 5 gagal/jam mengunci nomor, akun yang dicabut admin tidak bisa dibuka bot), tapi akun dicari dari kode sekali pakai.
create or replace function public.nn_bot_mature_access_code(p_key text, p_code text, p_wa text default null)
returns json language plpgsql security definer set search_path = public as $$
declare
  v_uid uuid; v_name text; v_was boolean; v_bound text; v_revoked boolean;
  v_code text := upper(btrim(coalesce(p_code, '')));
  v_wa text := public.nn_wa_norm(p_wa);
  v_msg constant text := 'Aktivasi gagal. Tekan Hubungi lagi di Akun untuk kode baru, lalu kirim tanpa diubah.';
begin
  if not public.nn_bot_ok(p_key) then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  if v_wa is null then return json_build_object('ok', false, 'error', v_msg); end if;
  if (select count(*) from public.nn_mature_bot_log where wa = v_wa and not ok and created_at > now() - interval '1 hour') >= 5 then
    return json_build_object('ok', false, 'error', v_msg);
  end if;
  if v_code !~ '^MV-[A-Z0-9]{10}$' then
    insert into public.nn_mature_bot_log (wa, ok, reason) values (v_wa, false, 'format');
    return json_build_object('ok', false, 'error', v_msg);
  end if;
  -- kode dipakai sekali: ditandai terpakai dalam statement yang sama dengan pencariannya
  update public.nn_mature_codes set used_at = now()
    where code = v_code and used_at is null and expires_at > now()
    returning user_id into v_uid;
  if v_uid is null then
    insert into public.nn_mature_bot_log (wa, ok, reason) values (v_wa, false, 'notfound');
    return json_build_object('ok', false, 'error', v_msg);
  end if;

  select mature_unlocked, activated_wa, revoked_by_admin into v_was, v_bound, v_revoked from public.nn_mature_access where user_id = v_uid;
  if coalesce(v_revoked, false) then
    insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, false, 'revoked');
    return json_build_object('ok', false, 'error', v_msg);
  end if;
  if v_bound is not null and v_bound <> v_wa then
    insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, false, 'wa_mismatch');
    return json_build_object('ok', false, 'error', v_msg);
  end if;
  if v_bound is null and (select count(distinct user_id) from public.nn_mature_bot_log
                          where wa = v_wa and ok and user_id <> v_uid) >= 3 then
    insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, false, 'wa_many');
    return json_build_object('ok', false, 'error', v_msg);
  end if;

  insert into public.nn_mature_access (user_id, mature_unlocked, updated_at, updated_by, activated_wa)
    values (v_uid, true, now(), null, v_wa)
    on conflict (user_id) do update set mature_unlocked = true, updated_at = now(), updated_by = null,
      activated_wa = coalesce(public.nn_mature_access.activated_wa, excluded.activated_wa);
  insert into public.nn_mature_bot_log (wa, user_id, ok, reason) values (v_wa, v_uid, true, 'ok');

  select username into v_name from public.nn_profiles where user_id = v_uid limit 1;
  return json_build_object('ok', true, 'already', coalesce(v_was, false), 'username', coalesce(v_name, 'pengguna'));
end;
$$;
revoke all on function public.nn_bot_mature_access_code(text, text, text) from public, anon, authenticated;
grant execute on function public.nn_bot_mature_access_code(text, text, text) to anon, authenticated;   -- dipanggil bot dengan kunci publik + kunci bot (divalidasi di dalam)

-- ============================================================================
-- 5b. MATIKAN jalur lama ID Account TU- (jalankan NANTI, setelah APK baru dan Rexxa Bot baru terpasang).
--     Hapus tanda komentar "--" di 2 baris di bawah, lalu jalankan.
-- ============================================================================
-- revoke execute on function public.nn_bot_mature_access(text, text, text) from anon, authenticated;
-- comment on function public.nn_bot_mature_access(text, text, text) is 'Dimatikan (audit 2026-12): pakai nn_bot_mature_access_code.';
