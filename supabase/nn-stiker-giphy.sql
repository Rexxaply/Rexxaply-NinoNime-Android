-- NinoNime · Stiker dan GIF GIPHY di Chat Publik, komentar (anime, episode, chapter komik), dan Diskusi.
-- Jalankan SEKALI di Supabase > SQL Editor, SEBELUM aplikasi barunya terbit. Aman dijalankan ulang; isi tabel lama tidak diubah.
--
-- Yang berubah
--   1. nn_comments dan nn_chapter_comments mendapat kolom sticker_key (Diskusi memakai nn_comments, jadi ikut).
--   2. Stiker yang diterima hanya: stiker yang terdaftar di nn_stickers, ATAU alamat berkas kecil di server GIPHY (nn_giphy_ok).
--   3. Pembersih berkas yatim (nn_media_used) ikut membaca stiker di komentar dan melewati alamat GIPHY.
--   4. Panel moderasi dan daftar komentar di profil menulis [Stiker], [GIF], atau [Foto] untuk kiriman tanpa teks.
-- Aplikasi versi lama tetap bisa mengirim dan membaca komentar seperti biasa (p_sticker boleh tidak dikirim).
--
-- JANGAN menjalankan ulang sesudah file ini: nn-social, nn-media, nn-discuss, nn-komentar-rank, nn-chat2, nn-dev, nn-audit-*, nn-domain-baru,
-- nn-health, nn-media-used-chat, nn-chapter-sosial. Semuanya masih menulis versi lama dari fungsi di bawah.
begin;

-- ---------------------------------------------------------------------------------------------------------------- aturan stiker
-- Hanya https, hanya media.giphy.com / media0..media99.giphy.com / i.giphy.com, dan hanya ukuran kecil (tinggi atau lebar 100 atau 200 piksel):
-- GIF aslinya bisa puluhan MB. Aturan yang sama ada di aplikasi: GiphyRules.kt. Ubah keduanya bersama.
create or replace function public.nn_giphy_ok(p_url text)
returns boolean language sql immutable set search_path to '' as $$
  select coalesce(pg_catalog.char_length(p_url) <= 600
    and p_url ~ '^https://(media[0-9]{0,2}|i)\.giphy\.com/media/(v1\.[A-Za-z0-9_=-]{1,250}/)?[A-Za-z0-9]{5,40}/(100|100w|200|200w|200_d|200w_d)\.(webp|gif)(\?[A-Za-z0-9_.=&%-]{1,250})?$', false);
$$;

create or replace function public.nn_sticker_ok(p_key text)
returns boolean language sql stable security definer set search_path to 'public' as $$
  select public.nn_giphy_ok(p_key) or exists (select 1 from public.nn_stickers s where s.key = p_key);
$$;

-- Tulisan pengganti untuk daftar yang hanya menampilkan teks.
create or replace function public.nn_body_label(p_body text, p_sticker text, p_image text)
returns text language sql immutable set search_path to '' as $$
  select pg_catalog.btrim(case when p_sticker like 'http%' then '[GIF] ' when p_sticker is not null then '[Stiker] ' when p_image is not null then '[Foto] ' else '' end || coalesce(p_body, ''));
$$;

-- ---------------------------------------------------------------------------------------------------------------- kolom
alter table public.nn_comments add column if not exists sticker_key text;
alter table public.nn_chapter_comments add column if not exists sticker_key text;

-- Penjaga kedua di tabelnya sendiri: alamat selain GIPHY tidak bisa tersimpan lewat jalan apa pun.
do $$
declare t text;
begin
  foreach t in array array['nn_chat', 'nn_comments', 'nn_chapter_comments'] loop
    execute format('alter table public.%I drop constraint if exists %I', t, t || '_sticker');
    execute format($c$alter table public.%I add constraint %I check (sticker_key is null or sticker_key ~ '^u/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' or public.nn_giphy_ok(sticker_key))$c$, t, t || '_sticker');
  end loop;
end $$;

alter table public.nn_comments drop constraint if exists nn_comments_len;
alter table public.nn_comments add constraint nn_comments_len
  check (char_length(body) <= 300 and (btrim(body) <> '' or image_key is not null or sticker_key is not null));
alter table public.nn_chapter_comments drop constraint if exists nn_chapter_comments_len;
alter table public.nn_chapter_comments add constraint nn_chapter_comments_len
  check (char_length(body) <= 300 and (btrim(body) <> '' or image_key is not null or sticker_key is not null));

-- Urutan tab "Semua" dan "Populer" ikut menghitung stiker yang dipakai di komentar (GIPHY tidak dihitung: fungsinya hanya mencatat isi nn_stickers).
drop trigger if exists nn_sticker_use_comment on public.nn_comments;
create trigger nn_sticker_use_comment after insert on public.nn_comments for each row when (new.sticker_key is not null) execute function public.nn_sticker_use_count();
drop trigger if exists nn_sticker_use_chapter on public.nn_chapter_comments;
create trigger nn_sticker_use_chapter after insert on public.nn_chapter_comments for each row when (new.sticker_key is not null) execute function public.nn_sticker_use_count();

-- ---------------------------------------------------------------------------------------------------------------- kirim
create or replace function public.nn_chat_add(p_body text, p_reply bigint default null, p_sticker text default null, p_tags json default null, p_image text default null, p_iw integer default null, p_ih integer default null)
returns json language plpgsql security definer set search_path to 'public' as $$
declare
  v_id bigint; v_last timestamptz; v_min int; v_owner uuid; v_name text; v_tags jsonb; v_u text; v_t uuid;
  v_body text := left(btrim(coalesce(p_body, '')), 300);
  v_sent uuid[] := array[auth.uid()];
  v_preview text;
  v_gif boolean := public.nn_giphy_ok(p_sticker);          -- GIF dari GIPHY: alamat penuh, bukan stiker di katalog
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then
    return json_build_object('error', 'Butuh keypass untuk mengobrol');
  end if;
  perform pg_advisory_xact_lock(hashtextextended('nnchat:' || auth.uid()::text, 0));
  select max(created_at), count(*) filter (where created_at > now() - interval '1 minute') into v_last, v_min
  from public.nn_chat where user_id = auth.uid();
  if v_last > now() - interval '2 seconds' then return json_build_object('error', 'Pelan-pelan ya, tunggu sebentar'); end if;
  if v_min >= 15 then return json_build_object('error', 'Terlalu banyak pesan, tunggu sebentar'); end if;

  if p_sticker is not null then
    if not v_gif and p_sticker like 'http%' then return json_build_object('error', 'GIF tidak sah'); end if;
    if not v_gif and not exists (select 1 from public.nn_stickers where key = p_sticker) then
      return json_build_object('error', 'Stiker sudah dihapus pembuatnya');
    end if;
    v_body := '';                                   -- stiker dikirim tanpa teks (seperti WhatsApp)
  elsif p_image is not null then
    -- foto: harus berkas milik sendiri di folder chat R2 (c/<id-pengguna>/…)
    if p_image !~ '^c/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' or split_part(p_image, '/', 2) <> auth.uid()::text then
      return json_build_object('error', 'Foto tidak sah');
    end if;
  elsif v_body = '' then
    return json_build_object('error', 'Pesan kosong');
  end if;

  -- tag anime: hanya yang "#judul"-nya benar-benar ada di teks, maks 3
  if p_tags is not null and json_typeof(p_tags) = 'array' and v_body <> '' then
    select jsonb_agg(jsonb_build_object('id', (e ->> 'id')::bigint, 't', left(e ->> 't', 100)))
    into v_tags
    from (select e from json_array_elements(p_tags) e
          where coalesce(e ->> 'id', '') ~ '^[0-9]{1,9}$' and coalesce(e ->> 't', '') <> ''
            and position('#' || left(e ->> 't', 100) in v_body) > 0
          limit 3) s;
  end if;

  if p_reply is not null then
    select user_id into v_owner from public.nn_chat where id = p_reply and not hidden;
    if not found then p_reply := null; end if;
  end if;

  insert into public.nn_chat (user_id, body, reply_to, sticker_key, tags, image_key, image_w, image_h)
  values (auth.uid(), v_body, p_reply, p_sticker, v_tags,
          case when p_sticker is null then p_image end,
          case when v_gif or (p_sticker is null and p_image is not null) then least(greatest(coalesce(p_iw, 0), 0), 10000) end,
          case when v_gif or (p_sticker is null and p_image is not null) then least(greatest(coalesce(p_ih, 0), 0), 10000) end)
  returning id into v_id;

  v_name := coalesce(public.nn_uname(auth.uid()), 'Seseorang');
  v_preview := case when v_body <> '' then (case when p_image is not null and p_sticker is null then '[Foto] ' else '' end) || v_body
                    when v_gif then 'Mengirim GIF' when p_sticker is not null then 'Mengirim stiker' else 'Mengirim foto' end;

  -- 1) @username → "X menyebutmu di chat publik"
  for v_u in
    select distinct lower(m[2]) from regexp_matches(v_body, '(^|[^A-Za-z0-9_.@])@([A-Za-z][A-Za-z0-9_.]{2,19})', 'g') as m limit 8
  loop
    select np.user_id into v_t from public.nn_profiles np
    where np.user_id is not null and lower(np.username) in (v_u, rtrim(v_u, '.'))
    order by (lower(np.username) = v_u) desc limit 1;
    if v_t is not null and not (v_t = any (v_sent)) and cardinality(v_sent) <= 5 then
      -- Batch 3 · M-4: pembatas per pasangan (pengirim, penerima); bila kena batas, notifikasi dilewati (pesan tetap terkirim)
      if public.nn_notify_gate(auth.uid(), v_t) then
        insert into public.nn_notifications (user_id, title, body, kind, ref_id)
        values (v_t, left(v_name || ' menyebutmu di chat publik', 200), left(v_preview, 500), 'chat', v_id);
      end if;
      v_sent := v_sent || v_t;      -- tetap dianggap "sudah diurus" supaya balasan tidak mengulang notifikasi
    end if;
    v_t := null;
  end loop;

  -- 2) balasan → "X membalas pesanmu di chat publik" (kalau belum dapat notifikasi sebutan)
  if p_reply is not null and v_owner is not null and not (v_owner = any (v_sent)) and public.nn_notify_gate(auth.uid(), v_owner) then
    insert into public.nn_notifications (user_id, title, body, kind, ref_id)
    values (v_owner, left(v_name || ' membalas pesanmu di chat publik', 200), left(v_preview, 500), 'chat', v_id);
  end if;

  -- pesan sendiri otomatis terbaca
  perform public.nn_chat_mark(v_id);

  -- bersih-bersih sesekali: pesan > 30 hari, notifikasi > 30 hari
  if v_id % 50 = 0 then
    delete from public.nn_chat where created_at < now() - interval '30 days';
    delete from public.nn_notifications where created_at < now() - interval '30 days';
  end if;
  return json_build_object('id', v_id);
end;
$$;

-- Bentuk lama (tanpa p_sticker) dihapus supaya tidak ada dua fungsi bernama sama; panggilan aplikasi lama jatuh ke yang baru.
drop function if exists public.nn_comment_add(bigint, integer, text, text, text, bigint, text, integer, integer);
create or replace function public.nn_comment_add(p_anime bigint, p_episode integer, p_body text, p_title text default null, p_cover text default null, p_reply bigint default null, p_image text default null, p_iw integer default null, p_ih integer default null, p_sticker text default null)
returns json language plpgsql security definer set search_path to 'public' as $$
declare v_id bigint; v_last timestamptz; v_hour int; v_owner uuid; v_name text; v_root bigint;
  -- Batch 3 · M-3: sampul hanya https dari host yang diizinkan (selain itu dibuang); judul dibersihkan dari karakter kontrol
  v_cover text := public.nn_cover_clean(p_cover);
  v_title text := nullif(btrim(left(regexp_replace(coalesce(p_title, ''), '[[:cntrl:]]', '', 'g'), 300)), '');
  v_body text := left(btrim(coalesce(p_body, '')), 300);
  v_gif boolean := public.nn_giphy_ok(p_sticker);
begin
  if auth.uid() is null then raise exception 'login'; end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = auth.uid() and not k.revoked) then
    return json_build_object('error', 'Butuh keypass untuk berkomentar');
  end if;
  perform pg_advisory_xact_lock(hashtextextended('nncmt:' || auth.uid()::text, 0));
  select max(created_at), count(*) filter (where created_at > now() - interval '1 hour') into v_last, v_hour
  from public.nn_comments where user_id = auth.uid();
  if v_last > now() - interval '5 seconds' then return json_build_object('error', 'Tunggu sebentar sebelum berkomentar lagi'); end if;
  if v_hour >= 20 then return json_build_object('error', 'Terlalu banyak komentar, coba lagi nanti'); end if;
  if p_sticker is not null then                     -- stiker dikirim sendiri, tanpa teks dan foto (sama dengan Chat Publik)
    if not public.nn_sticker_ok(p_sticker) then return json_build_object('error', case when p_sticker like 'http%' then 'GIF tidak sah' else 'Stiker sudah dihapus pembuatnya' end); end if;
    v_body := ''; p_image := null;
  end if;
  if p_image is not null and (p_image !~ '^k/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' or split_part(p_image, '/', 2) <> auth.uid()::text) then
    return json_build_object('error', 'Foto tidak sah');
  end if;
  if v_body = '' and p_image is null and p_sticker is null then return json_build_object('error', 'Komentar kosong'); end if;
  -- balasan harus ke komentar di ruang yang sama
  if p_reply is not null then
    select user_id, coalesce(root_id, id) into v_owner, v_root from public.nn_comments
    where id = p_reply and anime_id = p_anime and episode = coalesce(p_episode, 0) and not hidden;
    if not found then p_reply := null; v_root := null; end if;
  end if;
  insert into public.nn_comments (user_id, anime_id, episode, body, anime_title, anime_cover, reply_to, root_id, image_key, image_w, image_h, sticker_key)
  values (auth.uid(), p_anime, coalesce(p_episode, 0), v_body, v_title, v_cover, p_reply, v_root,
          p_image, case when p_image is not null or v_gif then least(greatest(coalesce(p_iw, 0), 0), 10000) end,
          case when p_image is not null or v_gif then least(greatest(coalesce(p_ih, 0), 0), 10000) end, p_sticker)
  returning id into v_id;
  -- judul & sampul terbaru dipakai komentar LAMA MILIK SENDIRI di ruang itu. Komentar milik orang lain TIDAK disentuh
  -- (Batch 3 · M-3: dulu komentar baru bisa menimpa judul/sampul komentar orang lain pada anime yang sama).
  if v_title is not null then
    update public.nn_comments set anime_title = v_title, anime_cover = coalesce(v_cover, anime_cover)
    where anime_id = p_anime and user_id = auth.uid() and anime_title is distinct from v_title;
  end if;
  -- beri tahu pemilik komentar yang dibalas
  if p_reply is not null and v_owner is not null and v_owner <> auth.uid() and public.nn_notify_gate(auth.uid(), v_owner) then
    v_name := public.nn_uname(auth.uid());
    insert into public.nn_notifications (user_id, title, body, anime_id, cover)
    values (v_owner, left(coalesce(v_name, 'Seseorang') || ' membalas komentarmu', 200),
            left(coalesce(v_title, 'Anime') || case when coalesce(p_episode, 0) > 0 then ' · Eps ' || p_episode else '' end || ': ' || case when v_body <> '' then v_body when v_gif then 'Mengirim GIF' when p_sticker is not null then 'Mengirim stiker' else 'Mengirim foto' end, 500),
            p_anime, v_cover);
  end if;
  return json_build_object('id', v_id);
end;
$$;

drop function if exists public.nn_chapter_comment_add(text, text, text, text, boolean, text, text, bigint, text, integer, integer);
create or replace function public.nn_chapter_comment_add(p_source text, p_comic text, p_chapter text, p_body text, p_spoiler boolean default false, p_title text default null, p_cover text default null, p_reply bigint default null, p_image text default null, p_iw integer default null, p_ih integer default null, p_sticker text default null)
returns json language plpgsql security definer set search_path to 'public' as $$
declare uid uuid := auth.uid(); v_id bigint; v_last timestamptz; v_hour int; v_owner uuid; v_root bigint;
  v_cover text := public.nn_cover_clean(p_cover);
  v_title text := nullif(btrim(left(regexp_replace(coalesce(p_title, ''), '[[:cntrl:]]', '', 'g'), 300)), '');
  v_body text := left(btrim(coalesce(p_body, '')), 300);
  v_gif boolean := public.nn_giphy_ok(p_sticker);
begin
  if uid is null then raise exception 'login'; end if;
  if not public.nn_has_keypass() then return json_build_object('error', 'Butuh keypass untuk berkomentar'); end if;
  if not public.nn_chapter_ref_ok(p_source, p_comic, p_chapter) then return json_build_object('error', 'Chapter tidak sah'); end if;
  perform pg_advisory_xact_lock(hashtextextended('nnchcmt:' || uid::text, 0));
  -- dicatat terpisah dari komentarnya, supaya kirim lalu hapus tidak mengosongkan hitungan
  select t.last_at, case when t.hour_at > now() - interval '1 hour' then t.n else 0 end into v_last, v_hour
  from public.nn_chapter_comment_rate t where t.user_id = uid;
  if v_last > now() - interval '5 seconds' then return json_build_object('error', 'Tunggu sebentar sebelum berkomentar lagi'); end if;
  if v_hour >= 20 then return json_build_object('error', 'Terlalu banyak komentar, coba lagi nanti'); end if;
  if p_sticker is not null then                     -- stiker dikirim sendiri, tanpa teks dan foto (sama dengan Chat Publik)
    if not public.nn_sticker_ok(p_sticker) then return json_build_object('error', case when p_sticker like 'http%' then 'GIF tidak sah' else 'Stiker sudah dihapus pembuatnya' end); end if;
    v_body := ''; p_image := null;
  end if;
  if p_image is not null and (p_image !~ '^k/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' or split_part(p_image, '/', 2) <> uid::text) then
    return json_build_object('error', 'Foto tidak sah');
  end if;
  if v_body = '' and p_image is null and p_sticker is null then return json_build_object('error', 'Komentar kosong'); end if;
  if p_reply is not null then                                    -- balasan harus ke komentar di chapter yang sama
    select user_id, coalesce(root_id, id) into v_owner, v_root from public.nn_chapter_comments
    where id = p_reply and source = p_source and comic_id = p_comic and chapter_id = p_chapter and not hidden;
    if not found then return json_build_object('error', 'Komentar yang dibalas sudah dihapus'); end if;
  end if;
  insert into public.nn_chapter_comments (user_id, source, comic_id, chapter_id, body, spoiler, comic_title, comic_cover, reply_to, root_id, image_key, image_w, image_h, sticker_key)
  values (uid, p_source, p_comic, p_chapter, v_body, coalesce(p_spoiler, false), v_title, v_cover, p_reply, v_root,
          p_image, case when p_image is not null or v_gif then least(greatest(coalesce(p_iw, 0), 0), 10000) end,
          case when p_image is not null or v_gif then least(greatest(coalesce(p_ih, 0), 0), 10000) end, p_sticker)
  returning id into v_id;
  insert into public.nn_chapter_comment_rate as t (user_id, last_at, hour_at, n) values (uid, now(), now(), 1)
  on conflict (user_id) do update set last_at = now(),
    n = case when t.hour_at > now() - interval '1 hour' then t.n + 1 else 1 end,
    hour_at = case when t.hour_at > now() - interval '1 hour' then t.hour_at else now() end;
  -- kabari pemilik komentar yang dibalas lewat lonceng Ninokuu (ketuk = buka komiknya); isi spoiler tidak dibocorkan
  if v_owner is not null and v_owner <> uid and public.nn_notify_gate(uid, v_owner) then
    insert into public.notifications (user_id, title, body, cover, source, comic_id, chapter, link)
    values (v_owner, left(coalesce(public.nn_uname(uid), 'Seseorang') || ' membalas komentarmu', 200),
            left(coalesce(v_title, 'Komik') || ' · Ch. ' || p_chapter || ': ' || case when coalesce(p_spoiler, false) then 'Balasan berisi spoiler'
              when v_body <> '' then v_body when v_gif then 'Mengirim GIF' when p_sticker is not null then 'Mengirim stiker' else 'Mengirim foto' end, 500),
            v_cover, p_source, p_comic, p_chapter,
            left('#/detail/' || p_source || '/' || replace(replace(replace(p_comic, '%', '%25'), '?', '%3F'), '#', '%23'), 600));
  end if;
  return json_build_object('id', v_id);
end;
$$;

-- ---------------------------------------------------------------------------------------------------------------- baca
create or replace function public.nn_comment_list(p_anime bigint, p_episode integer default 0, p_before bigint default null, p_limit integer default 30)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
  select c.id, c.body, c.created_at, c.episode, c.image_key, c.image_w, c.image_h, c.sticker_key, public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
  public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine,
  coalesce((select pr.exp from public.profiles pr where pr.id = c.user_id), 0) as exp,
  coalesce((select pr.role from public.profiles pr where pr.id = c.user_id), 'user') as role,
  (select count(*) from public.nn_comments r where r.root_id = c.id and not r.hidden) as replies
  from public.nn_comments c
  where (select public.nn_has_keypass())   -- T1-09
  and c.anime_id = p_anime and c.episode = p_episode and c.root_id is null and not c.hidden
  and (p_before is null or c.id < p_before)
  order by c.id desc limit least(greatest(p_limit, 1), 50)) x;
$$;

create or replace function public.nn_comment_replies(p_root bigint)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
  select c.id, c.body, c.created_at, c.episode, c.image_key, c.image_w, c.image_h, c.sticker_key, public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
  public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine, c.reply_to, c.root_id,
  coalesce((select pr.exp from public.profiles pr where pr.id = c.user_id), 0) as exp,
  coalesce((select pr.role from public.profiles pr where pr.id = c.user_id), 'user') as role,
  (select public.nn_uname(p.user_id) from public.nn_comments p where p.id = c.reply_to) as reply_name
  from public.nn_comments c
  where (select public.nn_has_keypass())   -- T1-09
  and c.root_id = p_root and not c.hidden
  order by c.id limit 300) x;
$$;

create or replace function public.nn_comment_recent(p_limit integer default 10)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
  select c.id, c.body, c.created_at, c.image_key, c.sticker_key, c.anime_id, c.episode, coalesce(c.anime_title, '') as title, coalesce(c.anime_cover, '') as cover,
  public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
  (select count(*) from public.nn_comments k where k.anime_id = c.anime_id and k.episode = c.episode and not k.hidden) as total
  from public.nn_comments c
  where (select public.nn_has_keypass())   -- T1-09
  and not c.hidden and c.created_at > now() - interval '60 days'
  order by c.id desc limit least(greatest(p_limit, 1), 30)) x;
$$;

create or replace function public.nn_discuss_list(p_before bigint default null, p_limit integer default 20)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
  select c.id, c.body, c.created_at, c.anime_id, c.episode, c.image_key, c.image_w, c.image_h, c.sticker_key,
  coalesce(c.anime_title, '') as title, coalesce(c.anime_cover, '') as cover,
  public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
  public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine,
  (select count(*) from public.nn_comments r where r.root_id = c.id and not r.hidden) as replies
  from public.nn_comments c
  where (select public.nn_has_keypass())   -- T1-09
  and c.root_id is null and not c.hidden and (p_before is null or c.id < p_before)
  order by c.id desc limit least(greatest(p_limit, 1), 50)) x;
$$;

create or replace function public.nn_discuss_get(p_id bigint)
returns json language sql stable security definer set search_path to 'public' as $$
  select row_to_json(x) from (
  select c.id, c.body, c.created_at, c.anime_id, c.episode, c.image_key, c.image_w, c.image_h, c.sticker_key,
  coalesce(c.anime_title, '') as title, coalesce(c.anime_cover, '') as cover,
  public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
  public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine,
  (select count(*) from public.nn_comments r where r.root_id = c.id and not r.hidden) as replies
  from public.nn_comments c
  where (select public.nn_has_keypass())   -- T1-09
  and c.id = p_id and c.root_id is null and not c.hidden) x;
$$;

drop function if exists public.nn_chapter_comment_rows(bigint[]);        -- kolom hasilnya bertambah, jadi harus dibuat ulang
create or replace function public.nn_chapter_comment_rows(p_ids bigint[])
returns TABLE(id bigint, body text, spoiler boolean, created_at timestamp with time zone, image_key text, image_w integer, image_h integer, name text, avatar text, verified boolean, mine boolean, can_delete boolean, exp bigint, role text, reply_to bigint, root_id bigint, reply_name text, replies bigint, likes bigint, liked boolean, sticker_key text) language sql stable security definer set search_path to 'public' as $$
  select c.id, c.body, c.spoiler, c.created_at, c.image_key, c.image_w, c.image_h, public.nn_uname(c.user_id), public.nn_uavatar(c.user_id),
         public.nn_uverified(c.user_id), c.user_id = auth.uid(), c.user_id = auth.uid() or (select public.nn_is_admin()),
         coalesce(pr.exp, 0)::bigint, coalesce(pr.role, 'user')::text, c.reply_to, c.root_id,
         (select public.nn_uname(p.user_id) from public.nn_chapter_comments p where p.id = c.reply_to and not p.hidden),
         (select count(*) from public.nn_chapter_comments r where r.root_id = c.id and not r.hidden),
         (select count(*) from public.nn_chapter_comment_likes l where l.comment_id = c.id),
         exists (select 1 from public.nn_chapter_comment_likes l where l.comment_id = c.id and l.user_id = auth.uid()),
         c.sticker_key
  from public.nn_chapter_comments c left join public.profiles pr on pr.id = c.user_id
  where c.id = any (p_ids);
$$;

create or replace function public.nn_user_comments(p_user uuid, p_limit integer default 20)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
  select c.id, public.nn_body_label(c.body, c.sticker_key, c.image_key) as body, c.created_at, c.anime_id, c.episode
  from public.nn_comments c
  where c.user_id = p_user and not c.hidden and auth.uid() is not null
  and (p_user = auth.uid() or (select public.nn_has_keypass()))   -- T1-09
  order by c.id desc limit least(greatest(coalesce(p_limit, 20), 1), 50)) x;
$$;

create or replace function public.nn_mod_recent(p_kind text, p_limit integer default 40)
returns json language plpgsql stable security definer set search_path to 'public' as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_kind = 'chat' then
    return coalesce((select json_agg(x order by x.id desc) from (
      select m.id, public.nn_body_label(m.body, m.sticker_key, m.image_key) as body, m.created_at, m.hidden, m.user_id, public.nn_uname(m.user_id) as name, null::bigint as anime_id, null::int as episode,
             exists (select 1 from public.nn_restrict r where r.user_id = m.user_id and (r.banned or r.muted_until > now())) as restricted
      from public.nn_chat m order by m.id desc limit least(greatest(p_limit, 1), 100)) x), '[]'::json);
  end if;
  return coalesce((select json_agg(x order by x.id desc) from (
    select m.id, public.nn_body_label(m.body, m.sticker_key, m.image_key) as body, m.created_at, m.hidden, m.user_id, public.nn_uname(m.user_id) as name, m.anime_id, m.episode,
           exists (select 1 from public.nn_restrict r where r.user_id = m.user_id and (r.banned or r.muted_until > now())) as restricted
    from public.nn_comments m order by m.id desc limit least(greatest(p_limit, 1), 100)) x), '[]'::json);
end;
$$;

-- ---------------------------------------------------------------------------------------------------------------- berkas R2 yang masih dipakai
create or replace function public.nn_media_used()
returns text[] language plpgsql stable security definer set search_path to 'public' as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((
    select array_agg(distinct k) from (
      select s.key as k from public.nn_stickers s
      -- stiker yang masih tampil di chat dan komentar; alamat GIPHY dilewati karena berkasnya bukan di R2
      union all select x.k from (
        select c.sticker_key as k from public.nn_chat c
        union all select c.sticker_key from public.nn_comments c
        union all select c.sticker_key from public.nn_chapter_comments c
      ) x where x.k like 'u/%'
      union all select c.image_key from public.nn_comments c where c.image_key is not null
      union all select c.image_key from public.nn_chapter_comments c where c.image_key is not null
      union all select substring(x.u from '^https://(?:stiker|musik)\.ninokuu\.(?:id|site)/(.+)$') from (
        select avatar_path as u from public.profiles
        union all select unnest(array[np.banner_path, np.banner_video, np.profile_music_url, np.profile_music_artwork]) from public.nn_profiles np
      ) x where x.u like 'https://%'
    ) q where k is not null), '{}');
end;
$$;

-- ---------------------------------------------------------------------------------------------------------------- izin
revoke all on function public.nn_giphy_ok(text), public.nn_sticker_ok(text), public.nn_body_label(text, text, text), public.nn_chapter_comment_rows(bigint[])
  from public, anon, authenticated;
revoke all on function public.nn_comment_add(bigint, integer, text, text, text, bigint, text, integer, integer, text),
  public.nn_chapter_comment_add(text, text, text, text, boolean, text, text, bigint, text, integer, integer, text) from public, anon;
grant execute on function public.nn_comment_add(bigint, integer, text, text, text, bigint, text, integer, integer, text),
  public.nn_chapter_comment_add(text, text, text, text, boolean, text, text, bigint, text, integer, integer, text) to authenticated;

commit;

notify pgrst, 'reload schema';

-- Periksa: semua kolom harus true.
select public.nn_giphy_ok('https://media2.giphy.com/media/v1.Y2lkPTEyMw/3o7527pa7qs9kCG78A/200w.webp?cid=123&ep=v1_gifs_search&rid=200w.webp&ct=g') as giphy_diterima,
  not public.nn_giphy_ok('https://media.giphy.com.jahat.com/media/3o7527pa7qs9kCG78A/200w.webp') as alamat_lain_ditolak,
  (select count(*) from information_schema.columns where table_schema = 'public' and column_name = 'sticker_key' and table_name in ('nn_comments', 'nn_chapter_comments')) = 2 as kolom_ada,
  (select count(*) from pg_proc where pronamespace = 'public'::regnamespace and proname in ('nn_comment_add', 'nn_chapter_comment_add')) = 2 as tanpa_fungsi_ganda;
