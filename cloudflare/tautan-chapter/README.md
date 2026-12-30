# Pratinjau tautan chapter (ninokuu.id/c/<kode>)

Opsional: tanpa ini tautan chapter tetap terbuka, hanya kartu pratinjau di WhatsApp yang kemungkinan tidak muncul (lihat keterangan di `src/index.js`).

1. Workers & Pages → Create → Worker, beri nama `tautan-chapter`, tempel isi `src/index.js`, lalu Deploy.
2. Settings → Domains & Routes → Add → **Route** (bukan Custom domain), zona `ninokuu.id`: `ninokuu.id/c/*`.
3. DNS `ninokuu.id`: empat record A `ninokuu.id` ke GitHub Pages diubah ke **Proxied** (awan oranye), dan SSL/TLS → mode **Full**.
   Route tidak jalan di record DNS only.

Periksa: `curl -I https://ninokuu.id/c/a7K9mP2x` harus 200, dan `https://ninokuu.id/.well-known/assetlinks.json` tetap terbuka.
Membatalkan: hapus route-nya dan kembalikan record A ke DNS only. Uji: `node test.mjs`.
