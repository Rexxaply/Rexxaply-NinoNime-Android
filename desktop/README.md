# NinoNime PC penuh (Kotlin + Compose Desktop)

Satu berkas per seksi, sama seperti aplikasi HP. Jangan mengumpulkan beberapa seksi dalam satu berkas.

| Folder (`src/main/kotlin/com/ninonime/desktop`) | Isi |
|---|---|
| `Main.kt`, `MainWindow.kt`, `App.kt` | pembuka, jendela, urutan gerbang (masuk, keypass, nama asli, isi) |
| `boot/` | menyalakan logika bersama |
| `layout/` | semua ukuran tampilan dari lebar dan tinggi jendela; diuji di `LayoutTest` |
| `shell/` | bilah atas, menu samping, menu bawah |
| `ui/common/` | kartu, baris geser, tombol, sampul, parallax |
| `ui/home/`, `ui/browse/`, `ui/drama/`, `ui/schedule/`, `ui/favorites/`, `ui/search/`, `ui/detail/`, `ui/account/`, `ui/auth/` | halaman; `*Screen` menyambung data, `*Content` menyusun seksi |
| `theme/Look.kt` | nama, ikon, dan warna tiap jenis daftar; dipakai Beranda, menu Pintasan, dan "Lihat semua" |
| `player/`, `ui/player/` | menonton: `Player` mengatur episode, server, dan riwayat; `mpv/` berbicara dengan mpv; `net/` menerjemahkan nama host. Kontrol di atas video digambar oleh `pc/cast/tampilan/pemutar.lua` (mode tertanam), sama dengan penerima Cast |
| `resources/glyph/*.svg` | ikon dua warna buatan sendiri; path berkelas `main` dan `accent`, warnanya diatur saat dipakai |
| `update/`, `ui/update/` | pembaruan otomatis: cek, unduh, pasang, dan pop-up-nya. Yang tertulis di pop-up diambil dari `CHANGELOG.txt` |
| `nav/Keys.kt` | tombol papan ketik; daftar yang tampil di F1 (`SHORTCUTS`) ada di berkas yang sama |
| `images/`, `nav/`, `platform/`, `theme/` | gambar, navigasi, urusan Windows, warna dan huruf |

- Sumber, akun, riwayat, dan favorit dikompilasi langsung dari `:app` lewat `bersama.txt`. Perubahan di HP ikut ke PC tanpa disalin.
- `src/android-pc` berisi pengganti kecil kelas Android yang dipakai berkas bersama itu.
- `./gradlew :desktop:run` menjalankan, `:desktop:test` menguji dan menggambar tiap layar ke `build/layar`.
- Pemasang: `pemasang.iss` (Inno Setup) memakai tampilan bersama `pc/pemasang/tampilan.iss`. `packageMsi` bawaan Compose hanya dipakai CI untuk menguji perpindahan dari versi awal.
