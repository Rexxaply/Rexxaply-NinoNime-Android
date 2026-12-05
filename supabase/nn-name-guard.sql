-- NinoNime · Penjaga nama (audit pra-merge M1). Jalankan SESUDAH nn-username-display.sql dan nn-reserve-hardening.sql. Aman diulang.
--
-- Masalah yang ditutup:
--   1) nn_set_display_name / nn_change_username / nn_reserve_username / nn_username_free tidak memakai name_is_reserved() milik Ninokuu,
--      sehingga pengguna biasa bisa memakai nama seperti "Admin", "Developer", "Rexxa Official" (meniru akun resmi).
--      Sekarang nama khusus itu ditolak kecuali untuk admin NinoNime (nn_is_admin()).
--   2) Nama tampilan baru dibandingkan juga dengan nama profil Ninokuu (profiles.name) orang lain, dan dibandingkan setelah
--      dilipat (name_fold: huruf mirip Kiril/Yunani, angka 0/1/3/4/5/7, simbol dibuang) supaya "Rеxxa" (e Kiril) atau "B.u.d.i" tidak lolos.
--   3) profiles.name bisa diubah langsung lewat REST tanpa cek ke nama NinoNime. nn_uname kini mengabaikan profiles.name
--      bila sama dengan nama tampilan / username NinoNime orang lain (yang tampil jatuh ke username pemilik akun itu sendiri).
-- Tidak mengubah data siapa pun; nama yang sudah dipakai tetap berlaku sampai pemiliknya menggantinya.

-- indeks pencocokan nama tampilan tanpa peduli huruf besar/kecil (dipakai nn_uname di setiap pesan chat/komentar);
-- lower(username) sudah punya indeks unik nn_profiles_username_idx
create index if not exists nn_profiles_dn_lower_idx on public.nn_profiles (lower(display_name)) where display_name is not null;

-- 1) nama yang tampil: nama tampilan NinoNime -> nama profil Ninokuu (bila tidak meniru nama NinoNime orang lain) -> username
create or replace function public.nn_uname(p uuid)
returns text language sql stable security definer set search_path = public as $$
  with me as (select np.display_name as dn, np.username as un from public.nn_profiles np where np.user_id = p),
       pr as (select nullif(btrim(x.name), '') as nm from public.profiles x where x.id = p)
  select coalesce(
    nullif(btrim((select dn from me)), ''),
    (select nm from pr where nm is not null and not exists (
       select 1 from public.nn_profiles o
        where o.user_id is not null and o.user_id <> p
          and (lower(o.display_name) = lower(nm) or lower(o.username) = lower(nm)))),
    (select un from me),
    'pengguna');
$$;
revoke all on function public.nn_uname(uuid) from public, anon, authenticated;

-- 2) ganti username: + tolak nama khusus akun resmi (kecuali admin)
create or replace function public.nn_change_username(p_username text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); u text := lower(btrim(coalesce(p_username, ''))); cur text; ch timestamptz;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if u !~ '^[a-z][a-z0-9_.]{2,19}$' then
    return json_build_object('ok', false, 'error', 'Username 3–20 karakter: huruf kecil, angka, titik, atau garis bawah; diawali huruf.');
  end if;
  if public.name_is_reserved(u) and not public.nn_is_admin() then
    return json_build_object('ok', false, 'error', 'Username itu khusus untuk akun resmi. Coba yang lain.');
  end if;
  select username, username_changed_at into cur, ch from public.nn_profiles where user_id = uid;
  if not found then
    -- akun belum punya username sama sekali: buat baris baru, tanpa batas 7 hari
    if exists (select 1 from public.nn_profiles p where lower(p.username) = u and (p.user_id is not null or p.reserved_until > now())) then
      return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
    end if;
    delete from public.nn_profiles where user_id is null and lower(username) = u;
    begin
      insert into public.nn_profiles (username, user_id) values (u, uid);
    exception when unique_violation then
      return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
    end;
    return json_build_object('ok', true, 'username', u);
  end if;
  if cur = u then return json_build_object('ok', true, 'username', cur); end if;
  if ch is not null and ch > now() - interval '7 days' and not public.nn_is_admin() then
    return json_build_object('ok', false, 'error', 'Username hanya bisa diganti sekali tiap 7 hari.');
  end if;
  if exists (select 1 from public.nn_profiles p where lower(p.username) = u and p.user_id is distinct from uid and (p.user_id is not null or p.reserved_until > now())) then
    return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
  end if;
  delete from public.nn_profiles where user_id is null and lower(username) = u;
  begin
    update public.nn_profiles set username = u, username_changed_at = now() where user_id = uid;
  exception when unique_violation then
    return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
  end;
  return json_build_object('ok', true, 'username', u);
end;
$$;
revoke all on function public.nn_change_username(text) from public, anon;
grant execute on function public.nn_change_username(text) to authenticated;

-- 3) ganti nama tampilan: + nama khusus ditolak (kecuali admin), + dibandingkan dengan username, nama tampilan, DAN nama profil Ninokuu
--    orang lain, baik apa adanya maupun setelah dilipat (name_fold) supaya huruf mirip / simbol sisipan tidak lolos
create or replace function public.nn_set_display_name(p_name text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); n text := btrim(regexp_replace(coalesce(p_name, ''), '\s+', ' ', 'g')); f text;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then
    return json_build_object('ok', false, 'error', 'Buat username dulu.');
  end if;
  if n = '' then
    update public.nn_profiles set display_name = null where user_id = uid;
    return json_build_object('ok', true, 'name', null, 'shown', public.nn_uname(uid));
  end if;
  if char_length(n) < 2 or char_length(n) > 24 then
    return json_build_object('ok', false, 'error', 'Nama tampilan 2–24 karakter.');
  end if;
  if n ~ '[[:cntrl:]@]' then
    return json_build_object('ok', false, 'error', 'Nama tampilan tidak boleh memuat @ atau karakter kontrol.');
  end if;
  if public.name_is_reserved(n) and not public.nn_is_admin() then
    return json_build_object('ok', false, 'error', 'Nama itu khusus untuk akun resmi. Coba nama lain.');
  end if;
  f := nullif(public.name_fold(n, 'i'), '');     -- kosong (mis. hanya emoji) = cukup dibandingkan apa adanya
  if exists (select 1 from public.nn_profiles p where p.user_id is not null and p.user_id <> uid
             and (lower(p.display_name) = lower(n) or lower(p.username) = lower(n)
                  or (f is not null and (public.name_fold(p.display_name, 'i') = f or public.name_fold(p.username, 'i') = f))))
     or exists (select 1 from public.profiles pr where pr.id <> uid and pr.name is not null
             and (lower(btrim(pr.name)) = lower(n) or (f is not null and public.name_fold(pr.name, 'i') = f))) then
    return json_build_object('ok', false, 'error', 'Nama itu sudah dipakai orang lain.');
  end if;
  update public.nn_profiles set display_name = n where user_id = uid;
  return json_build_object('ok', true, 'name', n, 'shown', n);
end;
$$;
revoke all on function public.nn_set_display_name(text) from public, anon;
grant execute on function public.nn_set_display_name(text) to authenticated;

-- 4) pesan username saat daftar: + nama khusus akun resmi ditolak
create or replace function public.nn_reserve_username(p_username text, p_email text)
returns json language plpgsql security definer set search_path = public as $$
declare
  u text := lower(trim(coalesce(p_username, '')));
  e text := lower(trim(coalesce(p_email, '')));
  c_ttl constant interval := interval '15 minutes';
  v_hdr json; v_ip text; v_eh text; v_log bigint; v_old record; v_last_ip text; v_other record;
begin
  if u !~ '^[a-z][a-z0-9_.]{2,19}$' then return json_build_object('ok', false, 'error', 'Format username tidak valid.'); end if;
  -- nama khusus akun resmi (admin/developer/rexxa/ninokuu/...) tidak bisa dipesan pendaftar
  if public.name_is_reserved(u) then return json_build_object('ok', false, 'error', 'Username itu khusus untuk akun resmi. Coba yang lain.'); end if;
  if e !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' or length(e) > 254 then return json_build_object('ok', false, 'error', 'Format email tidak valid.'); end if;

  -- IP klien (header proxy), disimpan sebagai hash
  begin v_hdr := nullif(current_setting('request.headers', true), '')::json; exception when others then v_hdr := null; end;
  v_ip := nullif(btrim(split_part(coalesce(v_hdr ->> 'cf-connecting-ip', v_hdr ->> 'x-forwarded-for', ''), ',', 1)), '');
  if v_ip is not null then v_ip := md5(v_ip); end if;
  v_eh := md5(e);

  -- serialisasi per email (tidak ada dua pemanggilan bersamaan untuk email yang sama)
  perform pg_advisory_xact_lock(hashtextextended('nnres:' || e, 0));

  if (select count(*) from public.nn_reserve_log where email_h = v_eh and created_at > now() - interval '1 hour') >= 8 then
    return json_build_object('ok', false, 'error', 'Terlalu banyak percobaan. Coba lagi nanti.');
  end if;
  if v_ip is not null and (select count(*) from public.nn_reserve_log where ip = v_ip and created_at > now() - interval '1 hour') >= 40 then
    return json_build_object('ok', false, 'error', 'Terlalu banyak percobaan. Coba lagi nanti.');
  end if;
  insert into public.nn_reserve_log (ip, email_h) values (v_ip, v_eh) returning id into v_log;

  -- bersih-bersih sesekali
  if random() < 0.05 then
    delete from public.nn_reserve_log where created_at < now() - interval '1 day';
    delete from public.nn_profiles where user_id is null and reserved_until <= now() - interval '3 days';
  end if;

  if (select count(*) from public.nn_profiles where user_id is null and reserved_until > now()) > 20000 then
    return json_build_object('ok', false, 'error', 'Server sedang ramai. Coba lagi nanti.');
  end if;

  -- reservasi milik email ini (maks. satu)
  select id, username, reserved_until into v_old from public.nn_profiles
    where user_id is null and lower(reserved_email) = e order by created_at desc limit 1;
  if found then
    if v_old.reserved_until > now() then
      -- reservasi AKTIF
      if lower(v_old.username) = u then
        update public.nn_reserve_log set ok = true where id = v_log;
        return json_build_object('ok', true, 'username', u);            -- sudah milik email ini; waktu TIDAK diperpanjang
      end if;
      select ip into v_last_ip from public.nn_reserve_log where email_h = v_eh and ok order by id desc limit 1;
      if v_ip is null or v_last_ip is null or v_ip <> v_last_ip then
        return json_build_object('ok', false, 'error', 'Email ini sedang dipakai untuk memesan username. Tunggu sekitar 15 menit, atau lanjutkan dengan username yang sama.');
      end if;
      -- IP sama dengan pemesan sebelumnya: pengguna asli mengganti pilihan username
    end if;
    delete from public.nn_profiles where id = v_old.id;
  end if;

  -- pesan; username yang dipegang reservasi KEDALUWARSA milik email lain diambil alih
  for i in 1..2 loop
    begin
      insert into public.nn_profiles (username, reserved_email, reserved_until) values (u, e, now() + c_ttl);
      update public.nn_reserve_log set ok = true where id = v_log;
      return json_build_object('ok', true, 'username', u);
    exception when unique_violation then
      select user_id, reserved_until into v_other from public.nn_profiles where lower(username) = u limit 1;
      if i = 1 and found and v_other.user_id is null and v_other.reserved_until <= now() then
        delete from public.nn_profiles where user_id is null and reserved_until <= now() and lower(username) = u;
      else
        return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
      end if;
    end;
  end loop;
  return json_build_object('ok', false, 'error', 'Username sudah dipakai. Coba yang lain.');
end;
$$;
revoke all on function public.nn_reserve_username(text, text) from public;
grant execute on function public.nn_reserve_username(text, text) to anon, authenticated;   -- dipanggil sebelum daftar (belum login)

-- 5) cek ketersediaan username (layar daftar / ganti username): nama khusus dilaporkan tidak tersedia
create or replace function public.nn_username_free(p_username text)
returns json language plpgsql stable security definer set search_path = public as $$
declare u text := lower(trim(coalesce(p_username, '')));
begin
  if u !~ '^[a-z][a-z0-9_.]{2,19}$' then
    return json_build_object('ok', false, 'free', false, 'error', 'Username 3–20 karakter: huruf kecil, angka, titik, atau garis bawah; diawali huruf.');
  end if;
  if public.name_is_reserved(u) and not public.nn_is_admin() then
    return json_build_object('ok', true, 'free', false, 'error', 'Username itu khusus untuk akun resmi.');
  end if;
  return json_build_object('ok', true, 'free', not exists (
    select 1 from public.nn_profiles p where lower(p.username) = u and (p.user_id is not null or p.reserved_until > now())));
end;
$$;
revoke all on function public.nn_username_free(text) from public;
grant execute on function public.nn_username_free(text) to anon, authenticated;
