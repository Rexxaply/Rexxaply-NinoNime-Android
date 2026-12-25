# Alih domain ninokuu.site → ninokuu.id

Pasang lewat dashboard Cloudflare, **sesudah** `https://ninokuu.id/` terbuka normal:

1. Workers & Pages → Create → Worker, beri nama `alih-domain`, tempel isi `src/index.js`, lalu Deploy.
2. Settings → Domains & Routes → Add → **Route** (bukan Custom domain), zona `ninokuu.site`:
   `ninokuu.site/*`, `www.ninokuu.site/*`, dan (bila panel admin ikut pindah) `ninonime.ninokuu.site/*`.
3. DNS `ninokuu.site`: record A `ninokuu.site`, `www`, dan `ninonime` harus **Proxied** (awan oranye). Route tidak jalan di record DNS only.

Jangan memakai pola `*.ninokuu.site/*`: server stiker, musik, dan unggahan domain lama akan ikut teralihkan.

Membatalkan: hapus route-nya. Uji: `node test.mjs`.
