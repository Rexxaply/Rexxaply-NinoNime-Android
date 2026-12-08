-- NinoNime · Aturan nama tampilan kosong → username. DRAF: BELUM DIJALANKAN. Aman diulang.
-- Jalankan SESUDAH nn-name-guard.sql (nn_uname versi terbaru ada di sana; file ini TIDAK mengubahnya).
--
-- Aturan: nama tampilan yang kosong / NULL / hanya spasi dianggap "belum diisi", dan nama yang tampil jatuh ke username.
--
-- Yang sudah berlaku tanpa perubahan (jangan ditulis ulang):
--   • Semua query baca nama (chat nn_chat, komentar, saran @, profil, notifikasi, panel developer, nn_mirror_fetch → Discord) memakai
--     public.nn_uname(uid). Urutannya: nullif(btrim(display_name), '') → nama profil Ninokuu (profiles.name) → username → 'pengguna'.
--     Jadi pengguna lama yang display_name-nya kosong sudah tampil dengan username-nya (termasuk di Discord).
--   • Langkah "nama profil Ninokuu" SENGAJA dipertahankan: akun yang punya nama di Ninokuu tetap tampil dengan nama itu, dan
--     akun NinoBot mengambil namanya dari sana. Menghapusnya akan mengganti nama banyak orang menjadi username.
--   • nn_set_display_name('') sudah menyimpan NULL, dan kolom display_name punya check (2–24 karakter, tanpa spasi tepi), sehingga
--     isi kosong / spasi saja tidak mungkin tersimpan.
--
-- Yang ditambahkan di sini:
--   1) public.nn_clean_display_name(text): merapikan spasi; hasil kosong → NULL.
--   2) Trigger di nn_profiles: setiap INSERT / UPDATE display_name dirapikan memakai fungsi itu, jadi tulisan langsung (REST, skrip)
--      dengan nilai kosong / spasi menjadi NULL (→ tampil username), bukan galat check constraint.
--   Catatan desain: display_name SENGAJA dibiarkan NULL, bukan disalin dari username. Salinan akan basi saat username diganti (7 hari
--   sekali), membuat kolom tampak "sudah diisi" padahal pengguna tidak memilihnya, dan menghalangi tombol "kembali ke bawaan".

-- 1) pembersih nama tampilan
create or replace function public.nn_clean_display_name(p text)
returns text language sql immutable as $$
  select nullif(btrim(regexp_replace(coalesce(p, ''), '[[:space:]]+', ' ', 'g')), '');
$$;

-- 2) trigger: dirapikan SEBELUM check constraint dievaluasi
create or replace function public.nn_profiles_clean_dn_trg()
returns trigger language plpgsql as $$
begin
  new.display_name := public.nn_clean_display_name(new.display_name);
  return new;
end;
$$;
drop trigger if exists nn_profiles_clean_dn on public.nn_profiles;
create trigger nn_profiles_clean_dn
  before insert or update of display_name on public.nn_profiles
  for each row execute function public.nn_profiles_clean_dn_trg();

-- 3) uji cepat (tanpa menulis data; gagal = galat). Jalankan bersama file ini.
do $$ begin
  assert public.nn_clean_display_name(null) is null,                       'null → null';
  assert public.nn_clean_display_name('') is null,                         'kosong → null';
  assert public.nn_clean_display_name('   ') is null,                      'spasi → null';
  assert public.nn_clean_display_name(E'\t \n') is null,                   'tab/baris baru → null';
  assert public.nn_clean_display_name('  Budi   Santoso ') = 'Budi Santoso', 'spasi dirapikan';
  assert public.nn_clean_display_name('Budi') = 'Budi',                    'nama biasa tetap';
end $$;

-- 4) pemeriksaan data lama (hanya membaca): harus 0 baris. Baris yang muncul = nama kosong yang lolos entah bagaimana.
--    select user_id, username, display_name from public.nn_profiles
--     where user_id is not null and display_name is not null and btrim(display_name) = '';
--
--    Pemeriksaan yang tampil untuk akun tanpa nama tampilan (ganti <uuid>): harus berisi username-nya, bukan 'pengguna'.
--    select public.nn_uname('<uuid>');   -- dijalankan sebagai postgres di SQL Editor
