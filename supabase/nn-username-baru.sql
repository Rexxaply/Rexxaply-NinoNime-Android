-- Akun yang belum punya username (belum ada baris di nn_profiles) kini bisa membuat username pertama lewat "Ubah" di Akun.
-- Sebelumnya muncul galat "Username belum terhubung ke akunmu". Jalankan sesudah nn-username-kapital.sql. Aman diulang.

create or replace function public.nn_change_username(p_username text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); u text := btrim(coalesce(p_username, '')); cur text; ch timestamptz;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if u !~ '^[A-Za-z][A-Za-z0-9_.]{2,19}$' then
    return json_build_object('ok', false, 'error', 'Username 3–20 karakter: huruf, angka, titik, atau garis bawah; diawali huruf.');
  end if;
  select username, username_changed_at into cur, ch from public.nn_profiles where user_id = uid;
  if not found then
    -- akun belum punya username sama sekali (mis. dibuat sebelum sistem username): buat baris baru, tanpa batas 7 hari
    if exists (select 1 from public.nn_profiles p where lower(p.username) = lower(u) and (p.user_id is not null or p.reserved_until > now())) then
      return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
    end if;
    delete from public.nn_profiles where user_id is null and lower(username) = lower(u);
    begin
      insert into public.nn_profiles (username, user_id) values (u, uid);
    exception when unique_violation then
      return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
    end;
    return json_build_object('ok', true, 'username', u);
  end if;
  if cur = u then return json_build_object('ok', true, 'username', cur); end if;
  -- hanya ganti besar/kecil huruf pada nama yang sama: boleh kapan saja
  if lower(cur) = lower(u) then
    update public.nn_profiles set username = u where user_id = uid;
    return json_build_object('ok', true, 'username', u);
  end if;
  if ch is not null and ch > now() - interval '7 days' and not public.nn_is_admin() then
    return json_build_object('ok', false, 'error', 'Username hanya bisa diganti sekali tiap 7 hari.');
  end if;
  if exists (select 1 from public.nn_profiles p where lower(p.username) = lower(u) and p.user_id is distinct from uid and (p.user_id is not null or p.reserved_until > now())) then
    return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
  end if;
  delete from public.nn_profiles where user_id is null and lower(username) = lower(u);
  begin
    update public.nn_profiles set username = u, username_changed_at = now() where user_id = uid;
  exception when unique_violation then
    return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
  end;
  return json_build_object('ok', true, 'username', u);
end;
$$;
