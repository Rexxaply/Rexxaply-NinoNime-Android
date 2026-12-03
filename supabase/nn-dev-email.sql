-- NinoNime · Panel developer (Pendukung): cari pengguna lewat EMAIL (username bisa sembarangan).
-- Jalankan sekali di Supabase SQL Editor. Aman diulang. Username lama tetap dikenali (tanpa "@" = username).

-- cari user_id: berisi "@" → email akun; selain itu → username (kapital diabaikan)
create or replace function public.nn_find_user(p_who text)
returns uuid language plpgsql stable security definer set search_path = public, auth as $$
declare w text := btrim(coalesce(p_who, '')); v uuid;
begin
  if w like '%@%' then
    select id into v from auth.users where lower(email) = lower(w) limit 1;
  else
    select user_id into v from public.nn_profiles where lower(username) = lower(w) and user_id is not null limit 1;
  end if;
  return v;
end;
$$;
revoke all on function public.nn_find_user(text) from public, anon, authenticated;

create or replace function public.nn_frame_grant(p_username text, p_frame text, p_on boolean default true)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  v_uid := public.nn_find_user(p_username);
  if v_uid is null then return json_build_object('ok', false, 'error', 'Email tidak ditemukan.'); end if;
  if not exists (select 1 from public.nn_frame_shop where id = p_frame) then return json_build_object('ok', false, 'error', 'Bingkai tidak ada.'); end if;
  if p_on then
    insert into public.nn_frame_owned (user_id, frame_id, source) values (v_uid, p_frame, 'trakteer') on conflict do nothing;
  else
    delete from public.nn_frame_owned where user_id = v_uid and frame_id = p_frame;
  end if;
  return json_build_object('ok', true);
end;
$$;

create or replace function public.nn_coin_grant(p_username text, p_amount int)
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_coins int;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_amount is null or p_amount = 0 or abs(p_amount) > 100000 then return json_build_object('ok', false, 'error', 'Jumlah koin tidak valid.'); end if;
  v_uid := public.nn_find_user(p_username);
  if v_uid is null then return json_build_object('ok', false, 'error', 'Email tidak ditemukan.'); end if;
  insert into public.nn_wallet (user_id) values (v_uid) on conflict do nothing;
  update public.nn_wallet set coins = greatest(coins + p_amount, 0) where user_id = v_uid returning coins into v_coins;
  insert into public.nn_coin_log (user_id, kind, amount) values (v_uid, 'grant', p_amount);
  return json_build_object('ok', true, 'coins', v_coins);
end;
$$;

-- daftar pemberian terbaru: tampilkan email pendukung
create or replace function public.nn_frame_grants()
returns json language plpgsql stable security definer set search_path = public, auth as $$
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  return coalesce((select json_agg(x order by x.created_at desc) from (
    select (select p.username from public.nn_profiles p where p.user_id = o.user_id) as username,
           (select u.email from auth.users u where u.id = o.user_id) as email, o.frame_id, o.created_at
    from public.nn_frame_owned o where o.source = 'trakteer' order by o.created_at desc limit 30) x), '[]'::json);
end;
$$;

revoke all on function public.nn_frame_grant(text,text,boolean) from public, anon;
revoke all on function public.nn_coin_grant(text,int) from public, anon;
revoke all on function public.nn_frame_grants() from public, anon;
grant execute on function public.nn_frame_grant(text,text,boolean), public.nn_coin_grant(text,int), public.nn_frame_grants() to authenticated;
