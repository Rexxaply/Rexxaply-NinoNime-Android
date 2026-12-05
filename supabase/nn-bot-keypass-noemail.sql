-- NinoNime · Keypass lewat bot WA tanpa email di pesan chat.
-- Aplikasi kini hanya mengirim "Kode aktivasi : AK-XXXX-XXXX"; email diambil server dari baris nn_activation milik kode itu.
-- Pesan lama yang masih membawa email tetap diterima (dan wajib cocok dengan email kode). Jalankan sekali di Supabase SQL Editor. Aman diulang.
-- Perubahan dari versi sebelumnya: hanya awal fungsi (email boleh kosong -> diisi dari kode aktivasi); sisanya sama.

create or replace function public.nn_bot_keypass(p_key text, p_email text, p_wa text default null, p_activation text default null)
returns json language plpgsql security definer set search_path to 'public' as $function$
declare
  bk public.nn_bot_keys;
  act public.nn_activation;
  e text := lower(trim(coalesce(p_email, '')));
  w text := nullif(regexp_replace(coalesce(p_wa, ''), '[^0-9]', '', 'g'), '');
  ac text := upper(trim(coalesce(p_activation, '')));
  uid uuid; c text; n int; st text; wait int;
begin
  select * into bk from public.nn_bot_keys
    where key_hash = encode(extensions.digest(coalesce(p_key, ''), 'sha256'), 'hex') and not revoked;
  if bk.id is null then return json_build_object('ok', false, 'error', 'Kunci bot tidak valid.'); end if;
  update public.nn_bot_keys set last_used_at = now() where id = bk.id;
  if w is null then return json_build_object('ok', false, 'error', 'Nomor pengirim tidak terbaca.'); end if;
  if ac = '' then return json_build_object('ok', false, 'error', 'Kode aktivasi tidak ada di pesan. Tekan tombol "belum mempunyai keypass" di aplikasi, lalu kirim pesannya tanpa diubah.'); end if;

  select * into act from public.nn_activation where code = ac;
  -- email kosong (pesan baru tanpa email): pakai email milik kode aktivasi
  if e = '' and act.id is not null then e := lower(act.email); end if;
  if e !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then return json_build_object('ok', false, 'error', 'Kode aktivasi tidak valid. Ulangi dari aplikasi tanpa mengubah pesan.'); end if;
  if act.id is null or lower(act.email) <> e then
    return json_build_object('ok', false, 'error', 'Kode aktivasi tidak cocok dengan email. Ulangi dari aplikasi tanpa mengubah pesan.');
  end if;
  if act.used_at is not null then return json_build_object('ok', false, 'error', 'Kode aktivasi ini sudah dipakai. Minta kode baru dari aplikasi.'); end if;
  if act.expires_at <= now() then return json_build_object('ok', false, 'error', 'Kode aktivasi kedaluwarsa. Minta kode baru dari aplikasi.'); end if;
  uid := act.user_id;
  if not exists (select 1 from auth.users u where u.id = uid and u.email_confirmed_at is not null) then
    return json_build_object('ok', false, 'error', 'Email belum dikonfirmasi. Cek kotak masuk emailmu, lalu coba lagi.');
  end if;

  select code into c from public.nn_keypass where user_id = uid and not revoked;
  if c is not null then st := 'sudah_aktif'; end if;
  if c is null then
    select code into c from public.nn_keypass where lower(reserved_email) = e and user_id is null and not revoked and (expires_at is null or expires_at > now()) order by created_at desc limit 1;
    if c is not null then st := 'sudah_ada'; update public.nn_keypass set expires_at = now() + interval '30 minutes' where code = c and expires_at is not null; end if;
  end if;
  if c is null then
    select count(*) into n from public.nn_keypass where wa = w and created_at > now() - interval '24 hours';
    if n >= 3 then
      select extract(epoch from (min(t.created_at) + interval '24 hours' - now()))::int into wait
        from (select created_at from public.nn_keypass where wa = w and created_at > now() - interval '24 hours' order by created_at desc limit 3) t;
      wait := greatest(coalesce(wait, 60), 60);
      return json_build_object('ok', false, 'limit', true, 'retry_after', wait,
        'error', 'Permintaan keypass dari nomor ini sudah mencapai batas (3 per 24 jam). Coba lagi dalam ' ||
          case when wait >= 3600 then (wait / 3600) || ' jam ' || ((wait % 3600) / 60) || ' menit' else greatest(wait / 60, 1) || ' menit' end || '.');
    end if;
    select count(*) into n from public.nn_keypass where note = 'bot:' || bk.id and created_at > now() - interval '1 hour';
    if n >= 60 then return json_build_object('ok', false, 'error', 'Bot sedang sibuk. Coba lagi sebentar.'); end if;
    c := public.nn_keypass_new_code();
    insert into public.nn_keypass (code, note, reserved_email, wa, expires_at) values (c, 'bot:' || bk.id, e, w, now() + interval '30 minutes');
    st := 'baru';
  end if;
  update public.nn_activation set used_at = now(), wa = w where id = act.id;
  return json_build_object('ok', true, 'status', st, 'code', c, 'expires_in', case when st = 'sudah_aktif' then null else 1800 end);
end;
$function$;
