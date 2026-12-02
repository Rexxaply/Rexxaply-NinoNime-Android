-- Komentar membawa exp & peran penulis (untuk cincin rank di samping foto). Jalankan di Supabase.
create or replace function public.nn_comment_list(p_anime bigint, p_episode int default 0, p_before bigint default null, p_limit int default 30)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.episode, c.image_key, c.image_w, c.image_h, public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
           public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine,
           coalesce((select pr.exp from public.profiles pr where pr.id = c.user_id), 0) as exp,
           coalesce((select pr.role from public.profiles pr where pr.id = c.user_id), 'user') as role,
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
           coalesce((select pr.exp from public.profiles pr where pr.id = c.user_id), 0) as exp,
           coalesce((select pr.role from public.profiles pr where pr.id = c.user_id), 'user') as role,
           (select public.nn_uname(p.user_id) from public.nn_comments p where p.id = c.reply_to) as reply_name
    from public.nn_comments c
    where c.root_id = p_root and not c.hidden
    order by c.id limit 300) x;
$$;
