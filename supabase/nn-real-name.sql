-- NinoNime · Nama Asli wajib untuk memakai aplikasi. DRAF: BELUM DIJALANKAN. Aman diulang.
-- Jalankan SESUDAH nn-name-guard.sql. File ini TIDAK menulis ulang fungsi lain selain pembungkus nn_access (lihat bagian 4).
--
-- Aturan: akun yang punya keypass tetapi belum mengisi Nama Asli dianggap "belum boleh memakai aplikasi":
--   • nn_access() menjawab access=false + need_name=true (aplikasi baru menampilkan layar isi nama; APK lama menampilkan layar keypass);
--   • nama disimpan di tabel PRIBADI nn_real_names (RLS aktif, tanpa grant): tidak terbaca pengguna lain lewat REST;
--     hanya terlihat di SQL Editor / lewat dua fungsi di bawah. Nama ini TIDAK ikut tampil di chat/komentar (itu tetap nama tampilan).
--
-- Cakupan penegakan (jujur): gerbang ada di nn_access, yang dibaca aplikasi untuk membuka fitur. RPC lain (chat, komentar, dll.)
-- memeriksa nn_keypass sendiri-sendiri dan TIDAK diubah di sini; menambahkan syarat nama ke tiap RPC itu = langkah terpisah.

-- 1) tabel pribadi
create table if not exists public.nn_real_names (
  user_id    uuid primary key references auth.users (id) on delete cascade,
  real_name  text not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint nn_real_names_len check (char_length(real_name) between 3 and 60 and real_name = btrim(real_name))
);
alter table public.nn_real_names enable row level security;
revoke all on table public.nn_real_names from anon, authenticated;

-- 2) rapikan + validasi (cermin RealName.kt di aplikasi)
create or replace function public.nn_clean_real_name(p text)
returns text language sql immutable as $$
  select btrim(regexp_replace(coalesce(p, ''), '[[:space:]]+', ' ', 'g'));
$$;

create or replace function public.nn_real_name_error(p text)
returns text language plpgsql immutable as $$
declare n text := public.nn_clean_real_name(p); letters text;
begin
  if n = '' then return 'Nama asli wajib diisi.'; end if;
  if char_length(n) < 3 then return 'Nama asli terlalu pendek (minimal 3 karakter).'; end if;
  if char_length(n) > 60 then return 'Nama asli terlalu panjang (maksimal 60 karakter).'; end if;
  if n ~ '[0-9]' then return 'Nama asli tidak boleh memuat angka.'; end if;
  if n !~ '^[[:alpha:]]' or n !~ '[[:alpha:].]$' then return 'Nama asli harus diawali dan diakhiri huruf.'; end if;
  if n ~ '[^[:alpha:] .''-]' then return 'Nama asli hanya boleh huruf, spasi, titik, apostrof, dan tanda hubung.'; end if;
  letters := regexp_replace(n, '[^[:alpha:]]', '', 'g');
  if char_length(letters) < 3 then return 'Nama asli terlalu pendek.'; end if;
  if (select count(distinct c) from regexp_split_to_table(lower(letters), '') c) < 2 then return 'Tulis nama asli yang sebenarnya.'; end if;
  return null;
end;
$$;

-- 3) simpan / baca nama sendiri
create or replace function public.nn_set_real_name(p_name text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); n text := public.nn_clean_real_name(p_name); err text; prev timestamptz;
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  err := public.nn_real_name_error(n);
  if err is not null then return json_build_object('ok', false, 'error', err); end if;
  select updated_at into prev from public.nn_real_names where user_id = uid;
  if prev is not null and prev > now() - interval '1 day' then
    return json_build_object('ok', false, 'error', 'Nama asli baru bisa diubah lagi besok.');
  end if;
  insert into public.nn_real_names (user_id, real_name) values (uid, n)
    on conflict (user_id) do update set real_name = excluded.real_name, updated_at = now();
  return json_build_object('ok', true, 'name', n);
end;
$$;

create or replace function public.nn_my_real_name()
returns text language sql stable security definer set search_path = public as $$
  select real_name from public.nn_real_names where user_id = auth.uid();
$$;

revoke all on function public.nn_set_real_name(text) from public, anon;
revoke all on function public.nn_my_real_name() from public, anon;
grant execute on function public.nn_set_real_name(text) to authenticated;
grant execute on function public.nn_my_real_name() to authenticated;

-- 4) gerbang di nn_access: fungsi lama diganti nama menjadi nn_access_base (isinya TIDAK diubah), lalu pembungkus baru dipasang.
--    Pembungkus hanya mengubah access=true menjadi false + need_name=true bila akun belum punya nama asli. Aman diulang:
--    penggantian nama hanya dilakukan sekali (bila nn_access_base belum ada).
do $$
begin
  if not exists (select 1 from pg_proc p join pg_namespace s on s.oid = p.pronamespace where s.nspname = 'public' and p.proname = 'nn_access_base') then
    if not exists (select 1 from pg_proc p join pg_namespace s on s.oid = p.pronamespace where s.nspname = 'public' and p.proname = 'nn_access' and p.pronargs = 0) then
      raise exception 'public.nn_access() tidak ditemukan; hentikan dan periksa dulu';
    end if;
    alter function public.nn_access() rename to nn_access_base;
  end if;
end $$;

create or replace function public.nn_access()
returns json language plpgsql security definer set search_path = public as $$
declare r jsonb := to_jsonb(public.nn_access_base());
begin
  if coalesce((r ->> 'access')::boolean, false)
     and auth.uid() is not null
     and not exists (select 1 from public.nn_real_names n where n.user_id = auth.uid()) then
    r := r || jsonb_build_object('access', false, 'need_name', true);
  end if;
  return r::json;
end;
$$;
revoke all on function public.nn_access() from public, anon;
grant execute on function public.nn_access() to authenticated;
revoke all on function public.nn_access_base() from public, anon, authenticated;

-- 5) uji cepat validasi (tanpa menulis data; gagal = galat)
do $$ begin
  assert public.nn_real_name_error('Budi Santoso') is null,      'nama biasa lolos';
  assert public.nn_real_name_error('Ir. Soekarno') is null,      'gelar bertitik lolos';
  assert public.nn_real_name_error('Muhammad Al-Fatih') is null, 'tanda hubung lolos';
  assert public.nn_real_name_error('') is not null,              'kosong ditolak';
  assert public.nn_real_name_error('Bu') is not null,            'terlalu pendek ditolak';
  assert public.nn_real_name_error('Budi123') is not null,       'angka ditolak';
  assert public.nn_real_name_error('budi@mail.com') is not null, 'email ditolak';
  assert public.nn_real_name_error('aaaa') is not null,          'huruf sama semua ditolak';
end $$;

-- Lihat siapa saja yang sudah / belum mengisi (hanya membaca, jalankan di SQL Editor):
--   select u.id, p.username, r.real_name, r.updated_at
--   from auth.users u left join public.nn_profiles p on p.user_id = u.id left join public.nn_real_names r on r.user_id = u.id
--   order by r.real_name nulls first, u.created_at desc;
-- Membatalkan fitur ini (pulihkan nn_access lama):
--   drop function public.nn_access();  alter function public.nn_access_base() rename to nn_access;
--   grant execute on function public.nn_access() to authenticated;
