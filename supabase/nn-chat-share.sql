-- Kartu anime di Chat Publik. Jalankan SEKALI di SQL Editor, sesudah nn-title-share.sql. Aman dijalankan ulang.
-- Judul dan posternya datang dari HP pengirim, jadi dibersihkan dengan aturan yang sama dengan tautan bagikan (title_share_title, title_share_cover).
begin;

alter table public.nn_chat add column if not exists share jsonb;

-- Kartu yang sudah diperiksa; null = tidak boleh. Rentang nomor tiap sumber HARUS sama dengan get_or_create_title_share; 'nekopoi' (18+) sengaja tidak ada.
create or replace function public.nn_chat_share_clean(p json) returns jsonb language plpgsql stable security definer set search_path to '' as $$
declare v_id bigint; v_key text := coalesce(p ->> 'y', ''); v_title text; v_ep int := 0; v_lo bigint; v_span bigint;
begin
  if p is null or pg_catalog.json_typeof(p) <> 'object' or pg_catalog.octet_length(p::text) > 6000 then return null; end if;
  if coalesce(p ->> 'i', '') !~ '^[1-9][0-9]{0,9}$' then return null; end if;
  v_id := (p ->> 'i')::bigint;
  select r.lo, r.span into v_lo, v_span from (values
    ('anime', 'mal', 1::bigint, 199999999::bigint), ('anime', 'kuronime', 1000000000, 200000000), ('anime', 'animasu', 1600000000, 200000000),
    ('anime', 'samehadaku', 1800000000, 200000000), ('anime', 'nino3', 2000000000, 50000000), ('anime', 'nino4', 2050000000, 50000000), ('anime', 'alqanime', 2100000000, 40000000),
    ('donghua', 'anichin', 1200000000, 200000000),
    ('drama', 'kisskh', 200000000, 200000000), ('drama', 'vip', 400000000, 200000000), ('drama', 'blurayufr', 600000000, 200000000),
    ('drama', 'drama', 800000000, 200000000), ('drama', 'tap2play', 2140000000, 7000000)
  ) r(kind, source, lo, span) where r.kind = p ->> 'k' and r.source = p ->> 's';
  if v_lo is null or v_id < v_lo or v_id >= v_lo + v_span then return null; end if;
  if p ->> 's' = 'mal' then v_key := '';
  elsif pg_catalog.btrim(v_key) = '' or pg_catalog.octet_length(v_key) > 1200 or v_key ~ '[[:cntrl:]<>"]' then return null; end if;
  v_title := public.title_share_title(p ->> 't');
  if v_title = '' then return null; end if;
  if coalesce(p ->> 'e', '') ~ '^[0-9]{1,5}$' then v_ep := (p ->> 'e')::int; end if;
  return pg_catalog.jsonb_build_object('k', p ->> 'k', 's', p ->> 's', 'i', v_id, 'y', v_key, 't', v_title, 'c', public.title_share_cover(p ->> 'c'), 'e', v_ep);
end $$;
revoke all on function public.nn_chat_share_clean(json) from public, anon, authenticated;

-- Sama dengan sebelumnya, ditambah p_share. Fungsi lama dihapus dulu supaya tidak ada dua fungsi bernama sama; panggilan dari aplikasi lama tetap cocok.
drop function if exists public.nn_chat_add(text, bigint, text, json, text, integer, integer);
create or replace function public.nn_chat_add(p_body text, p_reply bigint default null, p_sticker text default null, p_tags json default null, p_image text default null, p_iw integer default null, p_ih integer default null, p_share json default null)
returns json language plpgsql security definer set search_path to 'public' as $function$
declare
  v_id bigint; v_last timestamptz; v_min int; v_owner uuid; v_name text; v_tags jsonb; v_u text; v_t uuid;
  v_body text := left(btrim(coalesce(p_body, '')), 300);
  v_sent uuid[] := array[auth.uid()];
  v_preview text; v_share jsonb; v_bare boolean := false;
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

  if p_share is not null and p_sticker is null then
    v_share := public.nn_chat_share_clean(p_share);
    if v_share is null then return json_build_object('error', 'Judul ini tidak bisa dikirim'); end if;
  end if;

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
  elsif v_body = '' and v_share is null then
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

  -- kartu tanpa keterangan: judulnya ikut jadi isi pesan supaya aplikasi lama, cermin chat, dan kutipan balasan tetap punya tulisan
  if v_body = '' and v_share is not null then v_bare := true; v_body := btrim(left('#' || (v_share ->> 't'), 300)); end if;

  if p_reply is not null then
    select user_id into v_owner from public.nn_chat where id = p_reply and not hidden;
    if not found then p_reply := null; end if;
  end if;

  insert into public.nn_chat (user_id, body, reply_to, sticker_key, tags, image_key, image_w, image_h, share)
  values (auth.uid(), v_body, p_reply, p_sticker, v_tags,
          case when p_sticker is null then p_image end,
          case when v_gif or (p_sticker is null and p_image is not null) then least(greatest(coalesce(p_iw, 0), 0), 10000) end,
          case when v_gif or (p_sticker is null and p_image is not null) then least(greatest(coalesce(p_ih, 0), 0), 10000) end, v_share)
  returning id into v_id;

  v_name := coalesce(public.nn_uname(auth.uid()), 'Seseorang');
  v_preview := case when v_bare then 'Merekomendasikan ' || (v_share ->> 't')
                    when v_body <> '' then (case when p_image is not null and p_sticker is null then '[Foto] ' else '' end) || v_body
                    when v_gif then 'Mengirim GIF' when p_sticker is not null then 'Mengirim stiker' else 'Mengirim foto' end;

  -- 1) @username → "X menyebutmu di chat publik"
  if not v_bare then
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
  end if;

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
$function$;
revoke all on function public.nn_chat_add(text, bigint, text, json, text, integer, integer, json) from public, anon;
grant execute on function public.nn_chat_add(text, bigint, text, json, text, integer, integer, json) to authenticated, service_role;

-- Sama dengan sebelumnya, ditambah kolom share.
create or replace function public.nn_chat_list(p_after bigint default null, p_before bigint default null, p_limit integer default 50)
returns json language sql stable security definer set search_path to 'public' as $function$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select m.id, m.body, m.created_at, public.nn_uname(m.user_id) as name, public.nn_uusername(m.user_id) as username,
           public.nn_uavatar(m.user_id) as avatar, public.nn_uverified(m.user_id) as verified,
           coalesce(pr.exp, 0) as exp, coalesce(pr.role, 'user') as role, (m.user_id = auth.uid()) as mine,
           m.sticker_key, m.tags, m.image_key, m.image_w, m.image_h,
           m.reply_to, case when r.id is not null then public.nn_uname(r.user_id) end as reply_name, r.body as reply_body, r.sticker_key as reply_sticker, r.image_key as reply_image,
           np.chat_style as s_chat, np.name_style as s_name, np.label_style as s_label,
           coalesce(w.frame, 'rank') as frame,
           ue.avatar_frame_id as cf, m.share
    from public.nn_chat m
    left join public.profiles pr on pr.id = m.user_id
    left join public.nn_profiles np on np.user_id = m.user_id
    left join public.nn_wallet w on w.user_id = m.user_id
    left join public.user_equipped_cosmetics ue on ue.user_id = m.user_id
    left join public.nn_chat r on r.id = m.reply_to and not r.hidden
    where (select public.nn_need_keypass())   -- T1-09
      and not m.hidden and m.created_at > now() - interval '30 days'
      and (p_after is null or m.id > p_after) and (p_before is null or m.id < p_before)
    order by m.id desc limit least(greatest(p_limit, 1), 100)) x;
$function$;

commit;

notify pgrst, 'reload schema';
