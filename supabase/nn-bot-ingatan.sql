-- NinoBot: judul di jawabannya bisa diketuk, membalasnya langsung melanjutkan obrolan (hanya untuk yang bertanya), dan ingatan obrolan yang dipadatkan. Jalankan SEKALI, sesudah nn-chat-bot.sql dan nn-chat-share.sql,
-- SEBELUM memasang Edge Function nn-chat-bot yang baru. Aman dijalankan ulang.
begin;

-- Ingatan per orang: dua tanya jawab terakhir, dan ringkasan pendek untuk yang lebih lama. Ukurannya dibatasi, jadi biaya AI tidak ikut membesar.
-- Isinya hanya teks yang sudah tampil di chat publik; dibuang bersama akunnya, dan tidak dipakai lagi setelah sehari.
create table if not exists public.nn_bot_memory (
  user_id    uuid primary key references auth.users (id) on delete cascade,
  summary    text not null default '' check (char_length(summary) <= 500),
  turns      jsonb not null default '[]'::jsonb check (jsonb_typeof(turns) = 'array' and octet_length(turns::text) <= 8000),
  updated_at timestamptz not null default now()
);
alter table public.nn_bot_memory enable row level security;
revoke all on table public.nn_bot_memory from public, anon, authenticated;

-- Pemakaian token per hari, untuk melihat biayanya (tok_hit = bagian masukan yang kena cache penyedia AI, tarifnya jauh lebih murah).
alter table public.nn_bot_daily add column if not exists tok_in bigint not null default 0;
alter table public.nn_bot_daily add column if not exists tok_hit bigint not null default 0;
alter table public.nn_bot_daily add column if not exists tok_out bigint not null default 0;

-- Membalas jawaban NinoBot = melanjutkan obrolan, tanpa perintah apa pun, tetapi hanya untuk orang yang bertanya di awal.
-- Mengembalikan id pertanyaan asalnya; null = bukan balasan ke NinoBot, atau pertanyaan itu milik orang lain (NinoBot diam).
create or replace function public.nn_bot_thread(p_uid uuid, p_msg bigint) returns bigint language sql stable security definer set search_path = public as $$
  select q.id from nn_chat m join nn_chat r on r.id = m.reply_to and r.is_bot and not r.hidden join nn_chat q on q.id = r.reply_to and q.user_id = p_uid
  where m.id = p_msg and m.user_id = p_uid;
$$;

-- Tiga fungsi dari nn-chat-bot.sql, ditambah: tanda 'thread', jeda 10 detik untuk balasan lanjutan, dan @nama yang bertanya di awal jawaban.
create or replace function public.nn_bot_fetch(p_uid uuid, p_msg bigint) returns json
language plpgsql security definer set search_path = public as $$
declare v_bot uuid := public.nn_bot_id(); m record; v_ctx json;
begin
  if v_bot is null or p_uid is null or p_uid = v_bot then return json_build_object('ok', false); end if;
  select c.id, c.body into m from public.nn_chat c
  where c.id = p_msg and c.user_id = p_uid and not c.hidden and not c.is_bot
    and c.sticker_key is null and c.image_key is null and c.created_at > now() - interval '2 minutes';
  if not found then return json_build_object('ok', false); end if;
  if not exists (select 1 from public.nn_keypass k where k.user_id = p_uid and not k.revoked) then return json_build_object('ok', false); end if;
  if exists (select 1 from public.nn_bot_reply r where r.msg_id = p_msg) then return json_build_object('ok', false, 'dup', true); end if;
  select coalesce(json_agg(t.body order by t.id), '[]'::json) into v_ctx from (
    select c.id, left(c.body, 300) as body from public.nn_chat c
    where c.id < p_msg and not c.hidden and not c.is_bot and c.sticker_key is null and btrim(c.body) <> ''
      and c.created_at > now() - interval '1 hour'
    order by c.id desc limit 5) t;
  return json_build_object('ok', true, 'body', m.body, 'context', v_ctx, 'thread', public.nn_bot_thread(p_uid, p_msg) is not null);
end;
$$;

create or replace function public.nn_bot_begin(p_uid uuid, p_msg bigint, p_hash text) returns json
language plpgsql security definer set search_path = public as $$
declare
  v_cd int := public.nn_bot_int('cooldown_sec', 45, 30, 120);
  v_cap int := public.nn_bot_int('daily_cap', 300, 1, 100000);
  v_day date := (now() at time zone 'Asia/Jakarta')::date;
  v_last timestamptz; v_reply text; v_n int;
begin
  if public.nn_bot_id() is null or coalesce(public.nn_bot_cfg('enabled'), 'false') <> 'true' then return json_build_object('status', 'off'); end if;
  if p_uid is null or p_hash is null or p_hash !~ '^[0-9a-f]{64}$' then return json_build_object('status', 'bad'); end if;
  if public.nn_bot_thread(p_uid, p_msg) is not null then v_cd := 10; end if;        -- melanjutkan obrolannya sendiri: tidak perlu menunggu lama
  perform pg_advisory_xact_lock(hashtextextended('nnbot:' || p_uid::text, 0));

  select last_call into v_last from public.nn_bot_usage where user_id = p_uid;
  if v_last is not null and v_last > now() - make_interval(secs => v_cd) then
    return json_build_object('status', 'cooldown', 'wait', ceil(extract(epoch from (v_last + make_interval(secs => v_cd) - now())))::int);
  end if;

  insert into public.nn_bot_reply (msg_id, user_id) values (p_msg, p_uid) on conflict do nothing;
  get diagnostics v_n = row_count;
  if v_n = 0 then return json_build_object('status', 'duplicate'); end if;
  insert into public.nn_bot_usage (user_id, last_call) values (p_uid, now())
  on conflict (user_id) do update set last_call = excluded.last_call;

  select reply into v_reply from public.nn_bot_cache where hash = p_hash and expires_at > now();
  if found then
    update public.nn_bot_cache set hits = hits + 1 where hash = p_hash;
    return json_build_object('status', 'cached', 'reply', v_reply);
  end if;

  insert into public.nn_bot_daily (day, api_calls) values (v_day, 1)
  on conflict (day) do update set api_calls = public.nn_bot_daily.api_calls + 1 where public.nn_bot_daily.api_calls < v_cap;
  get diagnostics v_n = row_count;
  if v_n = 0 then
    delete from public.nn_bot_reply where msg_id = p_msg;        -- plafon habis: pesan boleh dicoba lagi besok
    return json_build_object('status', 'cap');
  end if;
  return json_build_object('status', 'go');
end;
$$;

create or replace function public.nn_bot_post(p_reply_to bigint, p_body text) returns json
language plpgsql security definer set search_path = public as $$
declare v_bot uuid := public.nn_bot_id(); v_user uuid; v_id bigint; v_body text := btrim(coalesce(p_body, '')); v_tag text;
begin
  if v_bot is null then return json_build_object('error', 'bot'); end if;
  if v_body = '' or char_length(v_body) > 500 or v_body ~* '(https?:|www\.|://)' or position('@' in v_body) > 0
     or v_body ~* '(/tanya|/rek)' then
    return json_build_object('error', 'body');
  end if;
  select user_id into v_user from public.nn_bot_reply where msg_id = p_reply_to and not posted for update;
  if not found then return json_build_object('error', 'reply'); end if;
  v_tag := coalesce('@' || nullif(public.nn_uusername(v_user), '') || ' ', '');        -- menandai yang bertanya; notifikasinya satu, di bawah
  if char_length(v_tag || v_body) > 500 then v_tag := ''; end if;
  insert into public.nn_chat (user_id, body, reply_to, is_bot) values (v_bot, v_tag || v_body, p_reply_to, true) returning id into v_id;
  update public.nn_bot_reply set posted = true where msg_id = p_reply_to;
  insert into public.nn_notifications (user_id, title, body, kind, ref_id)
  values (v_user, 'NinoBot membalas pesanmu di chat publik', left(v_body, 200), 'chat', v_id);
  return json_build_object('id', v_id);
end;
$$;

revoke all on function public.nn_bot_thread(uuid, bigint), public.nn_bot_fetch(uuid, bigint), public.nn_bot_begin(uuid, bigint, text), public.nn_bot_post(bigint, text) from public, anon, authenticated;
grant execute on function public.nn_bot_thread(uuid, bigint), public.nn_bot_fetch(uuid, bigint), public.nn_bot_begin(uuid, bigint, text), public.nn_bot_post(bigint, text) to service_role;

-- Ingatan pemanggil, dan isi jawaban NinoBot yang sedang dibalas pesan [p_msg] (walau jawaban itu untuk orang lain).
create or replace function public.nn_bot_recall(p_uid uuid, p_msg bigint) returns json language sql stable security definer set search_path = public as $$
  select json_build_object(
    'summary', (select summary from nn_bot_memory where user_id = p_uid and updated_at > now() - interval '24 hours'),
    'turns', (select turns from nn_bot_memory where user_id = p_uid and updated_at > now() - interval '24 hours'),
    'quoted', (select left(r.body, 500) from nn_chat m join nn_chat r on r.id = m.reply_to where m.id = p_msg and m.user_id = p_uid and r.is_bot and not r.hidden),
    'asked', (select left(body, 300) from nn_chat where id = nn_bot_thread(p_uid, p_msg)));
$$;

create or replace function public.nn_bot_remember(p_uid uuid, p_summary text, p_turns jsonb) returns void language plpgsql security definer set search_path = public as $$
begin
  if p_uid is null or p_turns is null or jsonb_typeof(p_turns) <> 'array' or octet_length(p_turns::text) > 8000 then return; end if;
  insert into nn_bot_memory (user_id, summary, turns) values (p_uid, left(coalesce(p_summary, ''), 500), p_turns)
  on conflict (user_id) do update set summary = excluded.summary, turns = excluded.turns, updated_at = now();
  if random() < 0.05 then delete from nn_bot_memory where updated_at < now() - interval '2 days'; end if;
end $$;

create or replace function public.nn_bot_spent(p_in int, p_hit int, p_out int) returns void language sql security definer set search_path = public as $$
  update nn_bot_daily set tok_in = tok_in + greatest(coalesce(p_in, 0), 0), tok_hit = tok_hit + greatest(coalesce(p_hit, 0), 0), tok_out = tok_out + greatest(coalesce(p_out, 0), 0)
  where day = (now() at time zone 'Asia/Jakarta')::date;
$$;

revoke all on function public.nn_bot_recall(uuid, bigint), public.nn_bot_remember(uuid, text, jsonb), public.nn_bot_spent(int, int, int) from public, anon, authenticated;
grant execute on function public.nn_bot_recall(uuid, bigint), public.nn_bot_remember(uuid, text, jsonb), public.nn_bot_spent(int, int, int) to service_role;

-- Sama dengan yang di nn-chat-share.sql, ditambah "bot": aplikasi mengubah "Judul" menjadi #Judul yang bisa diketuk hanya di pesan bot yang asli.
create or replace function public.nn_chat_list(p_after bigint default null, p_before bigint default null, p_limit int default 50) returns json
language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select m.id, m.body, m.created_at, public.nn_uname(m.user_id) as name, public.nn_uusername(m.user_id) as username,
           public.nn_uavatar(m.user_id) as avatar, public.nn_uverified(m.user_id) as verified,
           coalesce(pr.exp, 0) as exp, coalesce(pr.role, 'user') as role, (m.user_id = auth.uid()) as mine,
           m.sticker_key, m.tags, m.image_key, m.image_w, m.image_h,
           m.reply_to, case when r.id is not null then public.nn_uname(r.user_id) end as reply_name, r.body as reply_body, r.sticker_key as reply_sticker, r.image_key as reply_image,
           np.chat_style as s_chat, np.name_style as s_name, np.label_style as s_label,
           coalesce(w.frame, 'rank') as frame,
           ue.avatar_frame_id as cf, m.share, m.is_bot as bot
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
$$;

commit;

notify pgrst, 'reload schema';
