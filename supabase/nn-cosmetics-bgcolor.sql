-- Warna latar nameplate (opsional) per item kosmetik. Idempotent; dijalankan manual di Supabase SQL Editor.
-- Kosong (NULL) = aplikasi memakai warna dominan gambar nameplate secara otomatis. Diisi lewat Panel Admin (template warna).
-- Staf menulis lewat kebijakan RLS cosmetic_items yang sudah ada; klien hanya membaca (kolom ikut terbaca oleh kebijakan baca katalog).
alter table public.cosmetic_items add column if not exists bg_color text;
alter table public.cosmetic_items drop constraint if exists cosmetic_items_bg_color_hex;
alter table public.cosmetic_items add constraint cosmetic_items_bg_color_hex check (bg_color is null or bg_color ~ '^#[0-9A-Fa-f]{6}$');
