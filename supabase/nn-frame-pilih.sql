-- Pilih bingkai rank yang sudah terlewat: id 'rank:1'..'rank:8' (selain 'rank' = otomatis mengikuti rank).
-- Jalankan sesudah nn-profil.sql. Hanya tampilan: pembatasan 'hanya rank yang sudah dilewati' dijaga aplikasi.

create or replace function public.nn_wallet_get()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); w public.nn_wallet;
begin
  if uid is null then raise exception 'login'; end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select * into w from public.nn_wallet where user_id = uid;
  -- bingkai yang tidak dimiliki lagi (dicabut) kembali ke bingkai rank
  if w.frame <> 'rank' and w.frame !~ '^rank:[1-8]$' and not exists (select 1 from public.nn_frame_owned o where o.user_id = uid and o.frame_id = w.frame) then
    update public.nn_wallet set frame = 'rank' where user_id = uid; w.frame := 'rank';
  end if;
  return json_build_object(
    'coins', w.coins, 'frame', w.frame,
    'daily_ready', coalesce(w.daily_at, date '2000-01-01') < (now() at time zone 'Asia/Jakarta')::date,
    'owned', coalesce((select json_agg(o.frame_id) from public.nn_frame_owned o where o.user_id = uid), '[]'::json),
    'shop', coalesce((select json_agg(json_build_object('id', s.id, 'name', s.name, 'price', s.price, 'premium', s.premium) order by s.sort) from public.nn_frame_shop s), '[]'::json));
end;
$$;

create or replace function public.nn_frame_set(p_id text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid();
begin
  if uid is null then raise exception 'login'; end if;
  if p_id <> 'rank' and p_id !~ '^rank:[1-8]$' and not exists (select 1 from public.nn_frame_owned where user_id = uid and frame_id = p_id) then
    return json_build_object('ok', false, 'error', 'Kamu belum punya bingkai ini.');
  end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  update public.nn_wallet set frame = p_id where user_id = uid;
  return json_build_object('ok', true);
end;
$$;
