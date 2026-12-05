-- PENTING: versi terbaru nn_uname / nn_change_username / nn_set_display_name / nn_reserve_username / nn_username_free ada di
--   nn-name-guard.sql. Bila file ini dijalankan ulang, jalankan nn-name-guard.sql lagi sesudahnya.
-- Username hanya huruf kecil / angka / titik / garis bawah + "Nama Tampilan" NinoNime (kolom baru nn_profiles.display_name).
--   • username  : kunci unik untuk masuk dan tag (@username). Format ^[a-z][a-z0-9_.]{2,19}$
--   • nama tampilan : nama yang dilihat orang lain di chat, komentar, dan notifikasi (2–24 karakter, boleh huruf besar, spasi, emoji).
--     Urutan nama yang tampil: nama tampilan NinoNime → nama profil Ninokuu → username → "pengguna".
-- Jalankan sesudah nn-username-baru.sql dan nn-security-batch3.sql. Aman diulang (idempotent).

-- 1) kolom nama tampilan
alter table public.nn_profiles add column if not exists display_name text;
alter table public.nn_profiles drop constraint if exists nn_profiles_dn;
alter table public.nn_profiles add constraint nn_profiles_dn
  check (display_name is null or (char_length(display_name) between 2 and 24 and display_name = btrim(display_name) and display_name !~ '[[:cntrl:]@]'));

-- 2) migrasi: username berkapital (mis. "Rexxa") → nama tampilan mengambil penulisan lamanya (hanya bila belum ada nama Ninokuu),
--    lalu username dijadikan huruf kecil. Keunikan sudah tidak peka huruf besar/kecil, jadi tidak ada tabrakan.
update public.nn_profiles np
   set display_name = left(np.username, 24)
 where np.user_id is not null and np.display_name is null and np.username <> lower(np.username)
   and nullif(btrim(coalesce((select pr.name from public.profiles pr where pr.id = np.user_id), '')), '') is null;
update public.nn_profiles set username = lower(username) where username <> lower(username);

alter table public.nn_profiles drop constraint if exists nn_profiles_fmt;
alter table public.nn_profiles add constraint nn_profiles_fmt check (username ~ '^[a-z][a-z0-9_.]{2,19}$');

-- 3) nama yang tampil: nama tampilan NinoNime → nama profil Ninokuu → username
create or replace function public.nn_uname(p uuid)
returns text language sql stable security definer set search_path = public as $$
  select coalesce(nullif(btrim((select np.display_name from public.nn_profiles np where np.user_id = p)), ''),
                  nullif(btrim((select pr.name from public.profiles pr where pr.id = p)), ''),
                  (select np.username from public.nn_profiles np where np.user_id = p), 'pengguna');
$$;
revoke all on function public.nn_uname(uuid) from public, anon, authenticated;

-- 4) ganti username (hanya huruf kecil; masukan otomatis diturunkan ke huruf kecil)
create or replace function public.nn_change_username(p_username text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); u text := lower(btrim(coalesce(p_username, ''))); cur text; ch timestamptz;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if u !~ '^[a-z][a-z0-9_.]{2,19}$' then
    return json_build_object('ok', false, 'error', 'Username 3–20 karakter: huruf kecil, angka, titik, atau garis bawah; diawali huruf.');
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

-- 5) ganti nama tampilan (kosong = hapus, kembali ke nama Ninokuu / username). Boleh kapan saja.
create or replace function public.nn_set_display_name(p_name text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); n text := btrim(regexp_replace(coalesce(p_name, ''), '\s+', ' ', 'g'));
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
  -- cegah meniru: tidak boleh sama (tanpa peduli huruf besar/kecil) dengan nama tampilan atau username orang lain
  if exists (select 1 from public.nn_profiles p where p.user_id is not null and p.user_id <> uid
             and (lower(p.display_name) = lower(n) or lower(p.username) = lower(n))) then
    return json_build_object('ok', false, 'error', 'Nama itu sudah dipakai orang lain.');
  end if;
  update public.nn_profiles set display_name = n where user_id = uid;
  return json_build_object('ok', true, 'name', n, 'shown', n);
end;
$$;
revoke all on function public.nn_set_display_name(text) from public, anon;
grant execute on function public.nn_set_display_name(text) to authenticated;

-- 6) nama tampilan milik sendiri (null bila belum diatur)
create or replace function public.nn_my_display_name()
returns text language sql stable security definer set search_path = public as $$
  select np.display_name from public.nn_profiles np where np.user_id = auth.uid();
$$;
revoke all on function public.nn_my_display_name() from public, anon;
grant execute on function public.nn_my_display_name() to authenticated;

-- 7) username → nama yang tampil, untuk menampilkan "@username" di teks chat sebagai "@Nama Tampilan" (maks 30 per panggilan)
create or replace function public.nn_user_names(p_usernames text[])
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_object_agg(lower(np.username), public.nn_uname(np.user_id)), '{}'::json)
  from public.nn_profiles np
  where np.user_id is not null
    and lower(np.username) = any (select lower(x) from unnest((coalesce(p_usernames, '{}'::text[]))[1:30]) x);
$$;
revoke all on function public.nn_user_names(text[]) from public, anon;
grant execute on function public.nn_user_names(text[]) to authenticated;
