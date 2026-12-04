-- Notifikasi: (1) "Top up berhasil" masuk kotak notifikasi, (2) notifikasi hanya disimpan 14 hari dan dibersihkan otomatis.
-- Jalankan SATU KALI di SQL Editor (setelah nn-chat2.sql dan nn-topup-semua.sql). Aman diulang.

-- kotak notifikasi & titik merah: jendela 14 hari; baris yang lewat 14 hari dihapus saat kotak dimuat
create or replace function public.nn_notifs()
returns json language plpgsql security definer set search_path = public as $$
begin
  delete from public.nn_notifications where user_id = auth.uid() and created_at < now() - interval '14 days';
  return json_build_object(
    'unread', (select count(*) from public.nn_notifications n where n.user_id = auth.uid() and not n.read),
    'items', coalesce((select json_agg(x order by x.created_at desc) from (
      select n.id, n.title, n.body, n.anime_id, n.episode, n.cover, n.kind, n.ref_id, n.read, n.created_at
      from public.nn_notifications n
      where n.user_id = auth.uid() and n.created_at > now() - interval '14 days'
      order by n.created_at desc limit 50) x), '[]'::json));
end;
$$;

create or replace function public.nn_badges()
returns json language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then return json_build_object('notif', 0, 'chat', 0); end if;
  return json_build_object(
    'notif', (select count(*) from public.nn_notifications n where n.user_id = auth.uid() and not n.read and n.created_at > now() - interval '14 days'),
    'chat', public.nn_chat_unread_after(public.nn_chat_last_read()));
end;
$$;

-- pembersihan menyeluruh (semua pengguna), dipanggil dari fungsi kredit tiap top up
create or replace function public.nn_notif_cleanup()
returns void language sql security definer set search_path = public as $$
  delete from public.nn_notifications where created_at < now() - interval '14 days';
$$;
revoke all on function public.nn_notif_cleanup() from public, anon, authenticated;

-- kredit koin sama seperti nn-topup-semua.sql, ditambah notifikasi "Top up berhasil"
create or replace function public.nn_topup_credit(p_tx text, p_code text, p_price numeric, p_raw jsonb default null, p_provider text default 'trakteer')
returns json language plpgsql security definer set search_path = public as $$
declare v_uid uuid; v_coins int; v_total int; v_pro boolean := false; v_legacy boolean := false; v_tail text := nullif(right(btrim(coalesce(p_code, '')), 4), '');
begin
  if coalesce(btrim(p_tx), '') = '' then return json_build_object('ok', false, 'error', 'tx kosong'); end if;
  if exists (select 1 from public.nn_topup where tx = p_tx) then return json_build_object('ok', true, 'dup', true); end if;
  if p_provider = 'saweria' then
    v_coins := floor(coalesce(p_price, 0) / 5)::int;
  else
    v_coins := floor(coalesce(p_price, 0) / 1000)::int * 200;
  end if;
  if coalesce(btrim(p_code), '') <> '' then
    select user_id into v_uid from public.nn_topup_id where code = upper(btrim(p_code));
    if v_uid is null then
      select user_id into v_uid from public.nn_topup_code
        where code = upper(btrim(p_code)) and used_at is null and expires_at > now() for update;
      v_legacy := v_uid is not null;
    end if;
  end if;
  if v_uid is null then
    insert into public.nn_topup (tx, code_tail, price, coins, status, raw) values (p_tx, v_tail, coalesce(p_price, 0), v_coins, 'unmatched', p_raw);
    return json_build_object('ok', true, 'status', 'unmatched');
  end if;
  if v_coins <= 0 then
    insert into public.nn_topup (tx, user_id, code_tail, price, coins, status, raw) values (p_tx, v_uid, v_tail, coalesce(p_price, 0), 0, 'toosmall', p_raw);
    return json_build_object('ok', true, 'status', 'toosmall');
  end if;
  if v_legacy then update public.nn_topup_code set used_at = now() where code = upper(btrim(p_code)); end if;
  insert into public.nn_wallet (user_id) values (v_uid) on conflict do nothing;
  update public.nn_wallet set coins = coins + v_coins where user_id = v_uid returning coins into v_total;
  insert into public.nn_coin_log (user_id, kind, amount) values (v_uid, 'topup', v_coins);
  if p_price >= 20000 then
    insert into public.nn_frame_owned (user_id, frame_id, source, expires_at)
      select v_uid, s.id, 'trakteer', now() + interval '30 days' from public.nn_frame_shop s where s.premium
    on conflict (user_id, frame_id) do update set expires_at = case
      when public.nn_frame_owned.expires_at is null then null
      else greatest(public.nn_frame_owned.expires_at, now()) + interval '30 days' end;
    v_pro := true;
  end if;
  insert into public.nn_topup (tx, user_id, code_tail, price, coins, status, raw) values (p_tx, v_uid, v_tail, p_price, v_coins, 'ok', p_raw);
  insert into public.nn_notifications (user_id, title, body, kind)
    values (v_uid, 'Top up berhasil', left('+' || v_coins || ' koin sudah masuk ke akunmu. Saldo sekarang ' || v_total || ' koin.' || case when v_pro then ' Frame premium aktif 30 hari.' else '' end, 500), 'topup');
  perform public.nn_notif_cleanup();
  return json_build_object('ok', true, 'status', 'ok', 'coins_added', v_coins, 'coins', v_total, 'premium', v_pro);
end;
$$;
revoke all on function public.nn_topup_credit(text, text, numeric, jsonb, text) from public, anon, authenticated;
grant execute on function public.nn_topup_credit(text, text, numeric, jsonb, text) to service_role;
