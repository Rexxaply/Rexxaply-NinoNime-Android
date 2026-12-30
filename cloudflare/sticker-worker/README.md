# NinoNime Sticker Worker (Cloudflare R2)

Gambar stiker **dan foto** (chat publik & komentar) disimpan di **Cloudflare R2**, bukan di Supabase. Supabase hanya menyimpan baris kecil
(id stiker, pemilik, alamat gambar, watermark, favorit). Kunci R2 tidak pernah ada di APK: aplikasi mengunggah
lewat Worker ini dengan token login Supabase.

## Pasang lewat dashboard (tanpa terminal)
1. **R2 → Create bucket** → nama `ninonime-stickers` (Location: Automatic, Standard).
2. Bucket → **Settings → Custom Domains → Connect Domain** → `stiker.ninokuu.id`
   (domain harus sudah di Cloudflare). Belum mau pakai domain? Lewati, lalu kosongkan `PUBLIC_BASE`.
3. **Workers & Pages → Create → Worker** → nama `ninonime-stickers` → Deploy → **Edit code**,
   tempel isi `src/index.js`, Deploy.
4. Worker → **Settings → Variables and Secrets**, tambahkan (tipe Text):
   - `SUPABASE_URL` = `https://ocersqyrztzegwzjvvoh.supabase.co`
   - `SUPABASE_ANON_KEY` = kunci publik di `wrangler.toml`
   - `PUBLIC_BASE` = `https://stiker.ninokuu.id` (atau kosong)
   - `MAX_BYTES` = `150000`, `MAX_PER_USER` = `300`
   - `MAX_PHOTO_BYTES` = `600000`, `MAX_CHAT_PHOTOS` = `300`, `MAX_COMMENT_PHOTOS` = `500`
5. Worker → **Settings → Bindings → Add → R2 bucket**: Variable name `STICKERS`, bucket `ninonime-stickers`.
6. (Opsional) Worker → **Settings → Domains & Routes** → custom domain `stiker-api.ninokuu.site`.
7. Kirim alamat Worker ke Claude (mis. `https://ninonime-stickers.<akun>.workers.dev` atau domain langkah 6)
   supaya dipasang di aplikasi.

## Perbarui kode (setiap ada versi baru `src/index.js`)
Worker → **Edit code** → hapus semua isi lama → tempel isi `src/index.js` yang baru → **Deploy**.
Tambahkan variabel baru bila ada (lihat langkah 4). Bucket, binding dan domain tidak perlu diubah.

## GIPHY (tab GIPHY di pemilih stiker)
1. Buat kunci di https://developers.giphy.com/dashboard/ (Create an API Key, pilih **API**, bukan SDK).
2. Worker → **Settings → Variables and Secrets → Add** → jenis **Secret**, nama `GIPHY_API_KEY`, isi kuncinya → Deploy.
   Lewat terminal: `cd cloudflare/sticker-worker && wrangler secret put GIPHY_API_KEY`.

Worker hanya menyerahkan kuncinya ke akun ber-keypass (`GET /giphy/key`). Pencarian dan gambarnya diambil aplikasi langsung dari GIPHY,
karena aturan GIPHY melarang perantara dan cache. Kunci gratis dijatah 100 panggilan per jam untuk semua pengguna. Mengganti kunci cukup
mengganti secret-nya; aplikasi mengambil yang baru sendiri. Tanpa secret, tab GIPHY menulis "belum aktif".

## Hapus otomatis foto chat (sekali saja)
Pesan chat publik hanya disimpan 30 hari, fotonya juga perlu ikut terhapus:
R2 → bucket `ninonime-stickers` → **Settings → Object lifecycle rules → Add rule**
- Nama: `foto-chat-30-hari`, Prefix: `c/`
- Centang **Delete objects**, setelah **30 days** → Save.
Folder `u/` (stiker), `k/` (foto komentar), `a/` (avatar GIF) dan `g/` (banner GIF) jangan diberi aturan.

## Pasang lewat terminal (alternatif)
```bash
npm i -g wrangler
wrangler login
wrangler r2 bucket create ninonime-stickers
cd cloudflare/sticker-worker
wrangler deploy
```

## Cek
- `GET https://<worker>/` → `{"ok":true,...}`
- Unggah tanpa token → `401`.
- Unggah stiker, foto chat, atau foto komentar tanpa keypass → `403`. Lebih dari 20 unggahan per menit → `429`.
- Gambar yang melewati batas piksel → `413`: stiker 512, sampul dan avatar GIF 1024, foto dan banner GIF 2048 per sisi.
- `GET /giphy/key` tanpa token → `401`, tanpa keypass → `403`, secret belum diisi → `404`.
- Uji lokal tanpa Cloudflare: `node cloudflare/test/workers.test.mjs`.

## Batas laju
Penghitung bawaan Cloudflare (`UPLOAD_LIMIT` di `wrangler.toml`) hanya terpasang lewat `wrangler deploy`. Bila kode ditempel di dashboard,
Worker memakai hitungan di memorinya sendiri: tetap menahan banjir dari satu akun, tetapi lebih longgar.

## Saat pindah Supabase ke cloud
Ganti `SUPABASE_URL` (dan `SUPABASE_ANON_KEY` bila berubah) di variabel Worker. Gambar di R2 tidak perlu dipindah.

## Batas & biaya
- Satu stiker maks 150 KB, WebP saja; maks 300 stiker per pengguna.
- Satu foto maks 600 KB (aplikasi mengompres ke ±300 KB, sisi terpanjang 1600 px).
  Folder: `u/` stiker, `c/` foto chat (30 hari), `k/` foto komentar.
- Free tier R2: 10 GB penyimpanan, 1 juta tulis & 10 juta baca per bulan, unduhan (egress) gratis.
