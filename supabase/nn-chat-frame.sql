-- daftar pesan chat publik: tambah bingkai avatar pengirim (frame)
create or replace function public.nn_chat_list(p_after bigint default null, p_before bigint default null, p_limit int default 50)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select m.id, m.body, m.created_at, public.nn_uname(m.user_id) as name, public.nn_uusername(m.user_id) as username,
           public.nn_uavatar(m.user_id) as avatar, public.nn_uverified(m.user_id) as verified,
           coalesce(pr.exp, 0) as exp, coalesce(pr.role, 'user') as role, (m.user_id = auth.uid()) as mine,
           m.sticker_key, m.tags, m.image_key, m.image_w, m.image_h,
           m.reply_to, case when r.id is not null then public.nn_uname(r.user_id) end as reply_name, r.body as reply_body, r.sticker_key as reply_sticker, r.image_key as reply_image,
           np.chat_style as s_chat, np.name_style as s_name, np.label_style as s_label,
           coalesce(w.frame, 'rank') as frame
    from public.nn_chat m
    left join public.profiles pr on pr.id = m.user_id
    left join public.nn_profiles np on np.user_id = m.user_id
    left join public.nn_wallet w on w.user_id = m.user_id
    left join public.nn_chat r on r.id = m.reply_to and not r.hidden
    where not m.hidden and m.created_at > now() - interval '30 days'
      and (p_after is null or m.id > p_after) and (p_before is null or m.id < p_before)
    order by m.id desc limit least(greatest(p_limit, 1), 100)) x;
$$;

