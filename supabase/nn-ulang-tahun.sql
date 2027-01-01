-- Hadiah ulang tahun karakter: 20 koin, paling banyak sekali dalam 7 hari per akun. Jalankan sekali di SQL Editor (setelah nn-profil.sql).
-- Server tidak bisa memeriksa tanggal lahir karakternya, jadi yang membatasi hadiahnya jarak 7 hari, bukan aplikasinya.
-- p_take = false hanya bertanya apakah hadiahnya bisa diambil.
create or replace function public.nn_birthday_gift(p_take boolean default false)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); v_today date := (now() at time zone 'Asia/Jakarta')::date; v_gift constant int := 20;
begin
  if uid is null then raise exception 'login'; end if;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  -- dua ketukan bersamaan antre di sini, jadi koinnya tidak pernah dobel
  perform 1 from public.nn_wallet where user_id = uid for update;
  if exists (select 1 from public.nn_coin_log where user_id = uid and kind = 'birthday' and day > v_today - 7) then
    return json_build_object('ok', false);
  end if;
  if p_take then
    update public.nn_wallet set coins = coins + v_gift where user_id = uid;
    insert into public.nn_coin_log (user_id, kind, amount) values (uid, 'birthday', v_gift);
  end if;
  return json_build_object('ok', true, 'coins', v_gift);
end;
$$;
revoke all on function public.nn_birthday_gift(boolean) from public, anon;
grant execute on function public.nn_birthday_gift(boolean) to authenticated;
notify pgrst, 'reload schema';
