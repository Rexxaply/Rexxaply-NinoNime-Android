-- NinoNime: foto di chat publik & komentar anime.
-- Jalankan di SQL Editor Supabase SETELAH nn-social.sql, nn-chat.sql, nn-chat2.sql dan nn-media-guard.sql (Batch 3). Aman dijalankan ulang.
-- Berkas foto TIDAK disimpan di Supabase: ada di Cloudflare R2 (Worker ninonime-stickers).
--   c/<id-pengguna>/<uuid>.webp = foto chat (hapus otomatis 30 hari lewat lifecycle rule R2)
--   k/<id-pengguna>/<uuid>.webp = foto komentar
-- Di sini hanya nama berkas + ukuran (lebar/tinggi, supaya aplikasi bisa menyiapkan tempatnya sebelum gambar termuat).

-- =====================================================================
-- 1. Kolom
-- =====================================================================
alter table public.nn_chat add column if not exists image_key text;
alter table public.nn_chat add column if not exists image_w int;
alter table public.nn_chat add column if not exists image_h int;
alter table public.nn_chat drop constraint if exists nn_chat_len;
alter table public.nn_chat add constraint nn_chat_len check (
  char_length(body) <= 300 and (btrim(body) <> '' or sticker_key is not null or image_key is not null));

alter table public.nn_comments add column if not exists image_key text;
alter table public.nn_comments add column if not exists image_w int;
alter table public.nn_comments add column if not exists image_h int;
alter table public.nn_comments drop constraint if exists nn_comments_len;
alter table public.nn_comments add constraint nn_comments_len check (
  char_length(body) <= 300 and (btrim(body) <> '' or image_key is not null));

-- =====================================================================
-- 2. Chat publik
-- =====================================================================
create or replace function public.nn_chat_list(p_after bigint default null, p_before bigint default null, p_limit int default 50)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select m.id, m.body, m.created_at, public.nn_uname(m.user_id) as name, public.nn_uusername(m.user_id) as username,
           public.nn_uavatar(m.user_id) as avatar, public.nn_uverified(m.user_id) as verified,
           coalesce(pr.exp, 0) as exp, coalesce(pr.role, 'user') as role, (m.user_id = auth.uid()) as mine,
           m.sticker_key, m.tags, m.image_key, m.image_w, m.image_h,
           m.reply_to, case when r.id is not null then public.nn_uname(r.user_id) end as reply_name, r.body as reply_body, r.sticker_key as reply_sticker, r.image_key as reply_image
    from public.nn_chat m
    left join public.profiles pr on pr.id = m.user_id
    left join public.nn_chat r on r.id = m.reply_to and not r.hidden
    where not m.hidden and m.created_at > now() - interval '30 days'
      and (p_after is null or m.id > p_after) and (p_before is null or m.id < p_before)
    order by m.id desc limit least(greatest(p_limit, 1), 100)) x;
$$;

drop function if exists public.nn_chat_add(text, bigint, text, json);
create or replace function public.nn_chat_add(p_body text, p_reply bigint default null, p_sticker text default null, p_tags json default null,
  p_image text default null, p_iw int default null, p_ih int default null)
returns json language plpgsql security definer set search_path = public as $$
declare
  v_id bigint; v_last timestamptz; v_min int; v_owner uuid; v_name text; v_tags jsonb; v_u text; v_t uuid;
  v_body text := left(btrim(coalesce(p_body, '')), 300);
  v_sent uuid[] := array[auth.uid()];
  v_preview text;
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
    if not exists (select 1 from public.nn_stickers where key = p_sticker) then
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
          case when p_sticker is null and p_image is not null then least(greatest(coalesce(p_iw, 0), 0), 10000) end,
          case when p_sticker is null and p_image is not null then least(greatest(coalesce(p_ih, 0), 0), 10000) end)
  returning id into v_id;

  v_name := coalesce(public.nn_uname(auth.uid()), 'Seseorang');
  v_preview := case when v_body <> '' then (case when p_image is not null and p_sticker is null then '[Foto] ' else '' end) || v_body
                    when p_sticker is not null then 'Mengirim stiker' else 'Mengirim foto' end;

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

-- =====================================================================
-- 3. Komentar
-- =====================================================================
create or replace function public.nn_comment_list(p_anime bigint, p_episode int default 0, p_before bigint default null, p_limit int default 30)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.episode, c.image_key, c.image_w, c.image_h, public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
           public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine,
           (select count(*) from public.nn_comments r where r.root_id = c.id and not r.hidden) as replies
    from public.nn_comments c
    where c.anime_id = p_anime and c.episode = p_episode and c.root_id is null and not c.hidden
      and (p_before is null or c.id < p_before)
    order by c.id desc limit least(greatest(p_limit, 1), 50)) x;
$$;

create or replace function public.nn_comment_replies(p_root bigint)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select c.id, c.body, c.created_at, c.episode, c.image_key, c.image_w, c.image_h, public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
           public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine, c.reply_to, c.root_id,
           (select public.nn_uname(p.user_id) from public.nn_comments p where p.id = c.reply_to) as reply_name
    from public.nn_comments c
    where c.root_id = p_root and not c.hidden
    order by c.id limit 300) x;
$$;

create or replace function public.nn_comment_recent(p_limit int default 10)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.image_key, c.anime_id, c.episode, coalesce(c.anime_title, '') as title, coalesce(c.anime_cover, '') as cover,
           public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
           (select count(*) from public.nn_comments k where k.anime_id = c.anime_id and k.episode = c.episode and not k.hidden) as total
    from public.nn_comments c
    where not c.hidden and c.created_at > now() - interval '60 days'
    order by c.id desc limit least(greatest(p_limit, 1), 30)) x;
$$;

drop function if exists public.nn_comment_add(bigint, int, text, text, text, bigint);
create or replace function public.nn_comment_add(
  p_anime bigint, p_episode int, p_body text, p_title text default null, p_cover text default null, p_reply bigint default null,
  p_image text default null, p_iw int default null, p_ih int default null)
returns json language plpgsql security definer set search_path = public as $$
declare v_id bigint; v_last timestamptz; v_hour int; v_owner uuid; v_name text; v_root bigint;
  -- Batch 3 · M-3: sampul hanya https dari host yang diizinkan (selain itu dibuang); judul dibersihkan dari karakter kontrol
  v_cover text := public.nn_cover_clean(p_cover);
  v_title text := nullif(btrim(left(regexp_replace(coalesce(p_title, ''), '[[:cntrl:]]', '', 'g'), 300)), '');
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
  if p_image is not null and (p_image !~ '^k/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' or split_part(p_image, '/', 2) <> auth.uid()::text) then
    return json_build_object('error', 'Foto tidak sah');
  end if;
  if btrim(coalesce(p_body, '')) = '' and p_image is null then return json_build_object('error', 'Komentar kosong'); end if;
  -- balasan harus ke komentar di ruang yang sama
  if p_reply is not null then
    select user_id, coalesce(root_id, id) into v_owner, v_root from public.nn_comments
    where id = p_reply and anime_id = p_anime and episode = coalesce(p_episode, 0) and not hidden;
    if not found then p_reply := null; v_root := null; end if;
  end if;
  insert into public.nn_comments (user_id, anime_id, episode, body, anime_title, anime_cover, reply_to, root_id, image_key, image_w, image_h)
  values (auth.uid(), p_anime, coalesce(p_episode, 0), left(btrim(coalesce(p_body, '')), 300), v_title, v_cover, p_reply, v_root,
          p_image, case when p_image is not null then least(greatest(coalesce(p_iw, 0), 0), 10000) end,
          case when p_image is not null then least(greatest(coalesce(p_ih, 0), 0), 10000) end)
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
            left(coalesce(v_title, 'Anime') || case when coalesce(p_episode, 0) > 0 then ' · Eps ' || p_episode else '' end || ': ' || coalesce(nullif(btrim(coalesce(p_body, '')), ''), 'Mengirim foto'), 500),
            p_anime, v_cover);
  end if;
  return json_build_object('id', v_id);
end;
$$;

-- =====================================================================
-- 4. Hak panggil
-- =====================================================================
do $$
declare f text;
begin
  foreach f in array array[
    'nn_chat_list(bigint,bigint,int)', 'nn_chat_add(text,bigint,text,json,text,int,int)',
    'nn_comment_list(bigint,int,bigint,int)', 'nn_comment_replies(bigint)', 'nn_comment_recent(int)',
    'nn_comment_add(bigint,int,text,text,text,bigint,text,int,int)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
