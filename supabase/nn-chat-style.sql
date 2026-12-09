-- Gaya chat (bubble / nameplate / label rank) disimpan di server supaya terlihat di semua perangkat dan oleh pengguna lain.
-- Indeks tema Sovereign: 0..7 = rank, 8..27 = bingkai toko. NULL = otomatis (ikut rank).
alter table public.nn_profiles add column if not exists chat_style int;
alter table public.nn_profiles add column if not exists name_style int;
alter table public.nn_profiles add column if not exists label_style int;

create or replace function public.nn_style_set(p_chat int, p_name int, p_label int)
returns json language plpgsql security definer set search_path = public as $$
declare n int;
begin
  if auth.uid() is null then raise exception 'Belum masuk.'; end if;
  update public.nn_profiles set
    chat_style  = case when p_chat  between 0 and 27 then p_chat  end,
    name_style  = case when p_name  between 0 and 27 then p_name  end,
    label_style = case when p_label between 0 and 27 then p_label end
  where user_id = auth.uid();
  get diagnostics n = row_count;
  if n = 0 then raise exception 'Profil belum terhubung. Buat username dulu.'; end if;
  return json_build_object('ok', true);
end $$;

create or replace function public.nn_style_get()
returns json language sql stable security definer set search_path = public as $$
  select json_build_object('chat', chat_style, 'name', name_style, 'label', label_style)
  from public.nn_profiles where user_id = auth.uid();
$$;

-- daftar pesan chat publik: tambah gaya pengirim (s_chat, s_name, s_label)
create or replace function public.nn_chat_list(p_after bigint default null, p_before bigint default null, p_limit int default 50)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from (
    select m.id, m.body, m.created_at, public.nn_uname(m.user_id) as name, public.nn_uusername(m.user_id) as username,
           public.nn_uavatar(m.user_id) as avatar, public.nn_uverified(m.user_id) as verified,
           coalesce(pr.exp, 0) as exp, coalesce(pr.role, 'user') as role, (m.user_id = auth.uid()) as mine,
           m.sticker_key, m.tags, m.image_key, m.image_w, m.image_h,
           m.reply_to, case when r.id is not null then public.nn_uname(r.user_id) end as reply_name, r.body as reply_body, r.sticker_key as reply_sticker, r.image_key as reply_image,
           np.chat_style as s_chat, np.name_style as s_name, np.label_style as s_label
    from public.nn_chat m
    left join public.profiles pr on pr.id = m.user_id
    left join public.nn_profiles np on np.user_id = m.user_id
    left join public.nn_chat r on r.id = m.reply_to and not r.hidden
    where not m.hidden and m.created_at > now() - interval '30 days'
      and (p_after is null or m.id > p_after) and (p_before is null or m.id < p_before)
    order by m.id desc limit least(greatest(p_limit, 1), 100)) x;
$$;

do $$ declare f text; begin
  foreach f in array array['nn_style_set(int,int,int)', 'nn_style_get()', 'nn_chat_list(bigint,bigint,int)'] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
