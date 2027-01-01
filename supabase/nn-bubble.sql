-- Bubble chat gratis yang dibuka dengan pencapaian (tema 28 sampai 43). Jalankan sekali di SQL Editor (setelah nn-chat-style.sql). Aman dijalankan ulang.
-- Yang sudah terbuka dicatat, jadi tetap terbuka walau catatan tontonannya nanti dihapus.
create table if not exists public.nn_bubble_open (
  user_id uuid not null references auth.users(id) on delete cascade,
  bubble int not null check (bubble between 28 and 99),
  opened_at timestamptz not null default now(),
  primary key (user_id, bubble)
);
-- tanpa policy: isinya hanya lewat fungsi di bawah
alter table public.nn_bubble_open enable row level security;
revoke all on public.nn_bubble_open from public, anon, authenticated;

-- Syarat tiap bubble. HARUS sama dengan BubbleFeat di aplikasi (data/BubbleFeat.kt, dijaga BubbleFeatTest).
create or replace function public.nn_bubble_goals() returns table (bubble int, kind text, goal int) language sql immutable set search_path = '' as $$
  values (28, 'episode', 10), (29, 'episode', 50), (30, 'hour', 24), (31, 'title', 15), (32, 'chapter', 25), (33, 'chapter', 200), (34, 'streak', 7), (35, 'streak', 30), (36, 'like', 25), (37, 'comment', 10),
    (38, 'title', 5), (39, 'hour', 5), (40, 'episode', 200), (41, 'hour', 100), (42, 'chapter', 500), (43, 'like', 100);
$$;

create or replace function public.nn_bubble_stats(p_uid uuid) returns json language sql stable security definer set search_path = public as $$
  select json_build_object(
    'episode', (select count(distinct (anime_id, episode)) from public.nn_watch_log where user_id = p_uid and finished),
    'hour', (select coalesce(sum(minutes), 0) / 60 from public.nn_watch_log where user_id = p_uid),
    'title', (select count(distinct anime_id) from public.nn_watch_log where user_id = p_uid and minutes > 0),
    'chapter', (select count(distinct (source, comic_id, chapter)) from public.read_log where user_id = p_uid),
    'streak', (select coalesce(max(greatest(best, streak)), 0) from public.streaks where user_id = p_uid),
    'like', (select count(*) from public.nn_ep_likes where user_id = p_uid),
    'comment', (select count(*) from public.nn_comments where user_id = p_uid and not hidden));
$$;

-- Kemajuan sendiri dan bubble yang sudah terbuka. Yang baru tercapai langsung dicatat.
create or replace function public.nn_bubble_feats() returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); s json;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  s := public.nn_bubble_stats(uid);
  insert into public.nn_bubble_open (user_id, bubble) select uid, g.bubble from public.nn_bubble_goals() g where (s ->> g.kind)::numeric >= g.goal on conflict do nothing;
  return json_build_object('ok', true, 'stats', s, 'open', (select coalesce(json_agg(o.bubble order by o.bubble), '[]'::json) from public.nn_bubble_open o where o.user_id = uid));
end $$;

-- Sama dengan sebelumnya, ditambah tema 28 ke atas.
create or replace function public.nn_style_ok(p_uid uuid, p_v integer) returns boolean language sql stable security definer set search_path = public as $$
  select case
    when p_v is null or p_v < 0 or p_v > 43 then false
    when exists (select 1 from public.nn_admins a where a.user_id = p_uid) then true
    when p_v <= 7 then coalesce((select pr.exp from public.profiles pr where pr.id = p_uid), 0)
                       >= (array[0, 4320, 15750, 46625, 98640, 166740, 263265, 374085])[p_v + 1]
    when p_v >= 28 then exists (select 1 from public.nn_bubble_open o where o.user_id = p_uid and o.bubble = p_v)
    else exists (select 1 from public.nn_frame_owned o where o.user_id = p_uid
                 and o.frame_id = 'sov_' || lpad((p_v - 7)::text, 2, '0') and (o.expires_at is null or o.expires_at > now()))
  end;
$$;

-- Tema pencapaian hanya untuk bubble, bukan untuk label rank.
create or replace function public.nn_style_set(p_chat integer, p_name integer, p_label integer) returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); n int;
begin
  if uid is null then raise exception 'Belum masuk.'; end if;
  update public.nn_profiles set
    chat_style  = case when public.nn_style_ok(uid, p_chat)  then p_chat  end,
    name_style  = case when p_name <= 27 and public.nn_style_ok(uid, p_name)  then p_name  end,
    label_style = case when p_label <= 27 and public.nn_style_ok(uid, p_label) then p_label end
  where user_id = uid;
  get diagnostics n = row_count;
  if n = 0 then raise exception 'Profil belum terhubung. Buat username dulu.'; end if;
  return json_build_object('ok', true);
end $$;

revoke all on function public.nn_bubble_stats(uuid) from public, anon, authenticated;
revoke all on function public.nn_bubble_goals() from public, anon, authenticated;
revoke all on function public.nn_bubble_feats() from public, anon;
grant execute on function public.nn_bubble_feats() to authenticated;
notify pgrst, 'reload schema';
