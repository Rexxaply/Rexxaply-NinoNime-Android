# NinoNime PC penuh (Kotlin + Compose Desktop)

Satu berkas per seksi, sama seperti aplikasi HP. Jangan mengumpulkan beberapa seksi dalam satu berkas.

| Folder (`src/main/kotlin/com/ninonime/desktop`) | Isi |
|---|---|
| `Main.kt`, `MainWindow.kt`, `App.kt` | pembuka, jendela, urutan gerbang (masuk, keypass, nama asli, isi) |
| `boot/` | menyalakan logika bersama |
| `layout/` | semua ukuran tampilan dari lebar dan tinggi jendela; diuji di `LayoutTest` |
| `shell/` | baris atas, menu samping, menu bawah. `WindowFrame.kt` menggambar tombol jendela dan membuat bagian atasnya bisa digeser; bilah judul Windows dihilangkan `platform/TitleBar.kt` (diuji di `FrameTest`) |
| `ui/common/` | kartu, baris geser, tombol, sampul, parallax. Sampul yang bisa berisi Drama & Film diambil lewat `coverOf` (`DramaCover.kt`), supaya yang gagal dimuat diganti dari sumber lain |
| `ui/home/`, `ui/browse/`, `ui/drama/`, `ui/schedule/`, `ui/favorites/`, `ui/search/`, `ui/detail/`, `ui/account/`, `ui/auth/` | halaman; `*Screen` menyambung data, `*Content` menyusun seksi |
| `theme/Look.kt` | nama, ikon, dan warna tiap jenis daftar; dipakai Beranda, menu Pintasan, dan "Lihat semua" |
| `player/`, `ui/player/` | menonton: `Player` mengatur episode, server, dan riwayat; `mpv/` berbicara dengan mpv; `net/` menerjemahkan nama host. `Player.floating` memindahkan mpv ke jendela kecilnya sendiri. Urutan server Drama & Film mengikuti `DramaPriority`, dan resolusi server "Otomatis" dibaca dari videonya (`VideoRes`) |
| `resources/mpv/pemutar/*.lua` | kontrol di atas video, satu berkas per bagian (daftarnya di `main.lua`); ikonnya dibuat `desktop/alat/ikon.py`. Penerima Cast punya tampilannya sendiri di `pc/cast/tampilan` |
| `resources/glyph/*.svg` | ikon dua warna buatan sendiri; path berkelas `main` dan `accent`, warnanya diatur saat dipakai |
| `resources/ornament/*.svg` | hiasan kepala "Lihat semua", satu per jenis (`theme/Ornaments.kt`) |
| `komik/`, `ui/komik/`, `ui/reader/` | Ninokuu: data dan koleksi (`Comics`), pembaca (`Reader`), halaman, dan tampilan pembaca. Dibuka dari menu samping, Ctrl+B, atau `--ninokuu`. `ReadWindow` + `ReadingWindow.kt` = jendela baca sendiri; `ComicCovers` = sampul tegak Komiku dari halaman infonya; `ComicSearch` = pencarian yang memeriksa beberapa halaman |
| `account/`, `ui/account/` | dekorasi (`Looks`), profil, cadangan, dan semua halaman pengaturan (`Route.Settings`). Panel admin ada di halaman Data dan penyimpanan: `ConfigAdmin` (domain dan sakelar sumber), `ComicDomains` (domain komik, Uji, dan Uji isi), `DomainCheck` (uji domain yang dipakai keduanya) |
| `boot/Fresh.kt` | riwayat, koleksi, dan pengaturan disamakan dengan HP saat jendela dipakai lagi, ditinggalkan, dan ditutup. Aturan pengaturannya di `data/SettingsSync.kt` milik `:app` |
| `link/`, `ui/link/` | HP di WiFi yang sama: server HTTPS, pemasangan, dan perpindahan tontonan. Bentuk pesannya di `pc/PROTOKOL.md` |
| `shell/TrayIcon.kt`, `platform/Startup.kt` | tetap berjalan di dekat jam, dan nyala bersama Windows (`--diam`) |
| `ui/download/` | kartu Arsip Batch (`BatchArchive`), daftar unduhan (`DownloadList`, dipakai Akun dan Favorit), dan pop-up unduhan (`PopHost`); kartu, baris, dan aturannya dipakai bersama HP dari `:app` |
| `update/`, `ui/update/` | pembaruan otomatis: cek, unduh, pasang, dan pop-up-nya. Yang tertulis di pop-up diambil dari `CHANGELOG.txt` |
| `nav/Keys.kt` | tombol papan ketik; daftar yang tampil di F1 (`SHORTCUTS`) ada di berkas yang sama |
| `images/`, `nav/`, `platform/`, `theme/` | gambar, navigasi, urusan Windows, warna dan huruf |

- Sumber, akun, riwayat, dan favorit dikompilasi langsung dari `:app` lewat `bersama.txt`. Perubahan di HP ikut ke PC tanpa disalin.
- Gambar rank (`bg_/fx_/ic_rank_*.xml`) dan bingkai klasik (`sov_av_*.webp`) diambil dari `app/src/main/res` saat dibangun; `images/Motion.kt` memutar WebP bergerak.
- `src/android-pc` berisi pengganti kecil kelas Android yang dipakai berkas bersama itu.
- `./gradlew :desktop:run` menjalankan, `:desktop:test` menguji dan menggambar tiap layar ke `build/layar`.
- Pemasang: `pemasang.iss` (Inno Setup) memakai tampilan bersama `pc/pemasang/tampilan.iss`. `packageMsi` bawaan Compose hanya dipakai CI untuk menguji perpindahan dari versi awal.
