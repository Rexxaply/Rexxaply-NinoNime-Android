# NinoNime PC

Penerima Cast untuk Windows. HP mengirim alamat video + header, PC memutarnya langsung dari server lewat mpv.
Kode murni Go tanpa pustaka luar. Uji: `go test ./cast` (uji penuh butuh `mpv` di PATH atau `NINO_MPV`).
Ikon/manifest berubah → `windres ninonime.rc -O coff -o rsrc_windows_amd64.syso`.

## Penemuan (UDP 47820)
HP menyiarkan teks `NINONIME-CAST?1`; PC membalas ke pengirimnya `{"v":1,"name","id","port"}`.
`id` = 16 karakter awal sidik jari sertifikat, untuk mengenali PC yang sudah dipasangkan walau IP-nya berubah.

## Server (HTTPS 47821, sertifikat buatan sendiri, hanya jaringan lokal)
HP menyimpan SHA-256 sertifikat saat memasangkan dan menolak sertifikat lain. Selain `/v1/pair`, wajib `Authorization: Bearer <token>`.

**POST /v1/pair** `{"name","nonce","proof"}` → `{"token","proof","name"}`
- Dibuka hanya dari PC: kode 6 angka, 3 menit, 5 percobaan, sekali pakai; berganti sendiri selama layar kode terbuka (maksimal 30 menit).
- `kunci = PBKDF2-HMAC-SHA256(kode, "ninonime-cast|<sidik jari hex>|<nonce>", 200000, 32 byte)`; nonce acak minimal 16 byte (hex).
- `proof` HP = `hex(HMAC-SHA256(kunci, "hp"))`. HP WAJIB memeriksa balasan = `hex(HMAC-SHA256(kunci, "pc|<token>"))`.

**DELETE /v1/pair** melepas HP ini.

**POST /v1/play** — contoh lengkap: `cast/testdata/payload.json` (diuji di Go dan Kotlin). Balasan `{"cast_id"}`.
- `headers` wajib berisi header yang dipakai HP: User-Agent, Referer, Origin, Cookie, dan header khusus sumber.
- User-Agent, Referer, Origin, dan header lain diteruskan ke semua permintaan (playlist, segmen, subtitle).
- Cookie hanya dikirim ke host:port alamat video, tidak ke CDN lain.
- Hanya `http`/`https`; playlist tidak bisa membuka berkas di PC atau alamat jaringan rumah.
- Nama host diterjemahkan lewat DNS terenkripsi seperti di HP.
- `hls: true` = alamatnya HLS walau tidak berakhiran `.m3u8`. Tidak ada = PC menebak dari alamat dan isinya.

**GET /v1/status** → `state` (idle, loading, playing, paused, buffering, ended, error, closed), `pos_ms`, `dur_ms`, `volume`, `speed`,
`subs`, `audios`, `muted`, `fullscreen`, `locked`, `pinned`, `ask`, `error`, `http` (kode penolakan server video, mis. 403). `closed` = jendela ditutup dari PC, lanjutkan di HP dari `pos_ms`.
`cast_id` unik per pemutaran, juga setelah aplikasi PC dibuka ulang: HP menyimpannya dan menyambung lagi (tanpa mengirim ulang) bila masih sama.

**POST /v1/episodes** `{"cast_id","now","items":[{"code","label","season","no"}]}` = daftar episode untuk tombol berikutnya dan menu episode di PC (maks. 3000).
`season` dan `no` hanya untuk drama bersesi: menunya dibagi per season. Dikirim setelah `/v1/play` dan tiap kali daftarnya berubah. Episode dipilih di PC → `ask` di status berisi `code`-nya; HP mengirim `/v1/play` baru.

**POST /v1/control** `{"action","value"}`: pause, resume, seek (ms), volume (0-100), mute, speed, sub (id; 0 = mati), audio (id), fullscreen, lock, pin
(1 = ya, 0 = tidak), stop (membalas status terakhir). `fullscreen` membuka kunci jendela dulu, `lock` keluar dari layar penuh dulu.

## Tambahan NinoNime Desktop (`desktop/src/main/kotlin/com/ninonime/desktop/link/`)
Port, sertifikat, pemasangan, dan perintahnya sama, jadi HP lama tetap bisa memakainya sebagai layar. Kolom di bawah diabaikan penerima Cast.
- Balasan penemuan memuat `"app":"desktop"`.
- `/v1/play` menerima `watch` `{"id","title","cover","category","source","key","episode","total","server","quality"}`: Desktop membuka judulnya sendiri (episode, server, dan
  riwayat ikut di PC). `url` boleh kosong bila `watch` ada, mis. server WEB. Kategori `MATURE` ditolak.
- `/v1/status` memuat `watch` yang sama untuk video yang sedang diputar di PC, `floating`, dan `handoff` (`true` = "Lanjutkan di HP" ditekan di PC, berlaku 120 detik): HP membuka episode itu
  di `pos_ms` lalu mengirim `stop`.
- `/v1/control` menambah `float` (1/0), `next`, dan `episode` (nomor episode).
- HP dan Desktop dengan akun yang sama tersambung tanpa kode: Desktop menaruh alamat LAN, sidik jari, dan kuncinya di akun (`nn_pc_put`, dicabut `nn_pc_drop`; SQL:
  `supabase/nn-pc-hubung.sql`). Tanpa SQL itu pemasangan dengan kode tetap berjalan.

## Tampilan pemutar (`cast/tampilan/`)
Skrip mpv + huruf Plus Jakarta Sans (OFL) yang ikut di dalam .exe, ditulis ke folder data tiap pemutar dibuka; gagal ditulis = tampilan bawaan mpv.
`ikon.lua` dibuat oleh `alat/ikon.py` dari ikon dan logo aplikasi HP. Kunci jendela (gembok kanan atas, hanya di mode jendela) = tanpa bilah judul
dan kontrol, layar penuh dibatalkan; bertahan saat ganti episode, lepas saat pemutar ditutup. Properti mpv: `user-data/ninonime/terkunci`. Sematan (`pin`) = selalu di atas aplikasi lain selama
dalam jendela.

## Belum didukung
- Drama lewat CDN Pentos: tokennya harus ditempel dan diperbarui di tiap segmen (lihat `StreamSessions.kt`).
- Halaman WEB/embed.

## Pembaruan otomatis
Tiap rilis (`pc-dev` / `pc-terbaru`) membawa `update.json`, `NinoNimePC.exe.gz`, dan pemasang penuh. Aplikasi mengecek 10 detik setelah dibuka
dan tiap 2 jam, tidak saat video diputar atau kode tampil. mpv sama → hanya aplikasinya diganti; mpv berbeda → pemasang penuh.
Berkas dicocokkan dengan SHA-256 dan dicoba dijalankan dulu; gagal = versi lama tetap dipakai. Catatan untuk pengguna: `pc/CHANGELOG.txt`.
