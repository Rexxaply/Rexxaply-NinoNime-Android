-- Developer/admin otomatis memiliki SEMUA bingkai toko (dan tema bubble, nameplate, label yang ikut), termasuk bingkai yang ditambahkan nanti.
-- Jalankan sesudah nn-frame-pilih.sql dan nn-frame-sovereign.sql. Tidak mengubah data; hanya mengganti dua fungsi (aman dijalankan ulang).

create or replace function public.nn_wallet_get()
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); w public.nn_wallet; adm boolean;
begin
  if uid is null then raise exception 'login'; end if;
  adm := public.nn_is_admin();
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select * into w from public.nn_wallet where user_id = uid;
  -- bingkai yang tidak dimiliki lagi (dicabut) kembali ke bingkai rank; admin memiliki semuanya
  if not adm and w.frame <> 'rank' and w.frame !~ '^rank:[1-8]$' and not exists (select 1 from public.nn_frame_owned o where o.user_id = uid and o.frame_id = w.frame) then
    update public.nn_wallet set frame = 'rank' where user_id = uid; w.frame := 'rank';
  end if;
  return json_build_object(
    'coins', w.coins, 'frame', w.frame,
    'daily_ready', coalesce(w.daily_at, date '2000-01-01') < (now() at time zone 'Asia/Jakarta')::date,
    'owned', case when adm then coalesce((select json_agg(s.id order by s.sort) from public.nn_frame_shop s), '[]'::json)
                  else coalesce((select json_agg(o.frame_id) from public.nn_frame_owned o where o.user_id = uid), '[]'::json) end,
    'shop', coalesce((select json_agg(json_build_object('id', s.id, 'name', s.name, 'price', s.price, 'premium', s.premium) order by s.sort) from public.nn_frame_shop s), '[]'::json));
end;
$$;

create or replace function public.nn_frame_set(p_id text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); adm boolean;
begin
  if uid is null then raise exception 'login'; end if;
  adm := public.nn_is_admin();
  if p_id <> 'rank' and p_id !~ '^rank:[1-8]$' then
    if adm then
      if not exists (select 1 from public.nn_frame_shop where id = p_id) then return json_build_object('ok', false, 'error', 'Bingkai tidak ada.'); end if;
    elsif not exists (select 1 from public.nn_frame_owned where user_id = uid and frame_id = p_id) then
      return json_build_object('ok', false, 'error', 'Kamu belum punya bingkai ini.');
    end if;
  end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  update public.nn_wallet set frame = p_id where user_id = uid;
  return json_build_object('ok', true);
end;
$$;
