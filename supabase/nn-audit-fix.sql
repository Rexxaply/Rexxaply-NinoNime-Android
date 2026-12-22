-- NinoNime · Perbaikan hasil audit keamanan (3 hal). Aman dijalankan ulang; tidak menghapus data pengguna.
-- 1) nn_style_set: gaya chat/nameplate/label divalidasi di server (rank cukup atau bingkai dimiliki).
-- 2) nn_coin_add: kunci per pengguna supaya batas koin harian (chat/komentar) tidak bisa ditembus request serentak.
-- 3) fallback_log: cabut hak TRUNCATE/TRIGGER/REFERENCES dari anon & authenticated (INSERT dibiarkan seperti sebelumnya).

-- 1) Indeks gaya: 0..7 = rank 1..8, 8..27 = bingkai toko sov_01..sov_20 (lihat nn-chat-style.sql).
--    Awal EXP tiap rank (tangga 500.000 EXP): 0, 4.320, 15.750, 46.625, 98.640, 166.740, 263.265, 374.085.
--    Admin boleh semuanya; bingkai toko harus ada di nn_frame_owned dan belum kedaluwarsa.
create or replace function public.nn_style_ok(p_uid uuid, p_v integer)
returns boolean language sql stable security definer set search_path = public as $$
  select case
    when p_v is null or p_v < 0 or p_v > 27 then false
    when exists (select 1 from public.nn_admins a where a.user_id = p_uid) then true
    when p_v <= 7 then coalesce((select pr.exp from public.profiles pr where pr.id = p_uid), 0)
                       >= (array[0, 4320, 15750, 46625, 98640, 166740, 263265, 374085])[p_v + 1]
    else exists (select 1 from public.nn_frame_owned o where o.user_id = p_uid
                 and o.frame_id = 'sov_' || lpad((p_v - 7)::text, 2, '0') and (o.expires_at is null or o.expires_at > now()))
  end;
$$;
revoke all on function public.nn_style_ok(uuid, integer) from public, anon, authenticated;

-- Pilihan yang tidak berhak disimpan sebagai NULL (= otomatis ikut rank), tanpa menggagalkan seluruh panggilan,
-- supaya sinkronisasi dari HP tidak macet bila satu gaya sudah tidak dimiliki.
create or replace function public.nn_style_set(p_chat integer, p_name integer, p_label integer)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); n int;
begin
  if uid is null then raise exception 'Belum masuk.'; end if;
  update public.nn_profiles set
    chat_style  = case when public.nn_style_ok(uid, p_chat)  then p_chat  end,
    name_style  = case when public.nn_style_ok(uid, p_name)  then p_name  end,
    label_style = case when public.nn_style_ok(uid, p_label) then p_label end
  where user_id = uid;
  get diagnostics n = row_count;
  if n = 0 then raise exception 'Profil belum terhubung. Buat username dulu.'; end if;
  return json_build_object('ok', true);
end $$;
revoke all on function public.nn_style_set(integer, integer, integer) from public, anon;
grant execute on function public.nn_style_set(integer, integer, integer) to authenticated;

-- Bersihkan gaya yang sudah tersimpan tapi tidak berhak (mis. hasil panggilan langsung sebelum perbaikan ini).
update public.nn_profiles np set
  chat_style  = case when public.nn_style_ok(np.user_id, np.chat_style)  then np.chat_style  end,
  name_style  = case when public.nn_style_ok(np.user_id, np.name_style)  then np.name_style  end,
  label_style = case when public.nn_style_ok(np.user_id, np.label_style) then np.label_style end
where np.chat_style is not null or np.name_style is not null or np.label_style is not null;

-- 2) nn_coin_add + kunci per pengguna (kunci sama dengan fungsi EXP/koin lain; reentrant bila sudah dipegang pemanggil).
create or replace function public.nn_coin_add(p_user uuid, p_kind text, p_amount integer, p_cap integer)
returns boolean language plpgsql security definer set search_path = public as $$
declare v_today date := (now() at time zone 'Asia/Jakarta')::date; v_sum int;
begin
  perform pg_advisory_xact_lock(hashtext('exp:' || p_user::text));
  insert into public.nn_wallet (user_id) values (p_user) on conflict do nothing;
  select coalesce(sum(amount), 0) into v_sum from public.nn_coin_log where user_id = p_user and day = v_today and kind = p_kind;
  if v_sum + p_amount > p_cap then return false; end if;
  update public.nn_wallet set coins = coins + p_amount where user_id = p_user;
  insert into public.nn_coin_log (user_id, kind, amount) values (p_user, p_kind, p_amount);
  return true;
end;
$$;
revoke all on function public.nn_coin_add(uuid, text, integer, integer) from public, anon, authenticated;

-- 3) fallback_log
revoke truncate, trigger, references on table public.fallback_log from anon, authenticated;
