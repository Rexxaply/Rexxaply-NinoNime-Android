-- Katalog bingkai Sovereign (WebP animasi di res/raw, kunci = id). Jalankan sekali di Supabase SQL editor.
-- PERHATIAN: menghapus bingkai toko lama (aurora, sakura, api, kristal, emas, galaksi). Pengguna yang memilikinya kehilangan kepemilikan
-- (nn_frame_owned ikut terhapus) dan bingkai terpasangnya kembali ke bingkai rank. Harga & kategori di bawah hanya usulan; ubah sesuai selera
-- (price null + premium true = khusus/premium, tidak dijual dengan koin).
delete from public.nn_frame_shop where id in ('aurora', 'sakura', 'api', 'kristal', 'emas', 'galaksi');

insert into public.nn_frame_shop (id, name, price, premium, sort) values
  ('sov_01', 'Abyssal Bone Sovereign', 700, false, 1),
  ('sov_02', 'Blood Moon Vampire Lord', 700, false, 2),
  ('sov_03', 'Eldritch Void Tentacle', 700, false, 3),
  ('sov_04', 'Cursed Reaper Scythe', 700, false, 4),
  ('sov_05', 'Hellfire Demon Overlord', 700, false, 5),
  ('sov_06', 'Crimson Inferno Dragon', null, true, 6),
  ('sov_07', 'Seraphim Celestial Wings', null, true, 7),
  ('sov_08', 'Thunder Emperor Raijin', 500, false, 8),
  ('sov_09', 'Absolute Zero Frost Monarch', null, true, 9),
  ('sov_10', 'Imperial Diamond Crown', 1200, false, 10),
  ('sov_11', 'Pharaoh Solar Dynasty', 1200, false, 11),
  ('sov_12', 'Royal Sakura Shogun', 1200, false, 12),
  ('sov_13', 'Black Hole Event Horizon', null, true, 13),
  ('sov_14', 'Cyber-Mecha Quantum Core', 500, false, 14),
  ('sov_15', 'Prismatic Supernova Spectrum', 500, false, 15),
  ('sov_16', 'Golden Phoenix Rebirth', null, true, 16),
  ('sov_17', 'Nine-Tailed Kitsune Spirit', 500, false, 17),
  ('sov_18', 'Leviathan Deep Sea Tempest', 700, false, 18),
  ('sov_19', 'Venomous Toxic Biohazard', 700, false, 19),
  ('sov_20', 'Astral Galaxy Empress', 1200, false, 20)
on conflict (id) do update set name = excluded.name, price = excluded.price, premium = excluded.premium, sort = excluded.sort;
