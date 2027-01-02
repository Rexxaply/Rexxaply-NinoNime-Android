# NinoNime Android (Kotlin)

Panduan untuk AI/agen (OpenCode, Claude, dll.) dan developer yang mengerjakan repo ini. Bahasa: Indonesia.

## Apa ini
NinoNime versi **Android native** (Kotlin + Jetpack Compose), dibangun ulang dari versi web
(repo `Rexxaply/NinoNime`, HTML/JS + Capacitor) yang akan dihentikan. Aplikasi info & jadwal anime untuk teman dekat,
akun memakai Supabase yang SAMA dengan Ninokuu (aplikasi baca manga, repo `Rexxaply/NinoKuu-Manga`).

## Aturan kerja (WAJIB)
- **Jangan commit/push** sebelum pemilik (Reza) bilang **"kirim"** (→ cabang `dev`), **"send"** (→ cabang `desktop`), atau **"update"** (→ `main`).
  Kerjakan & periksa di lokal dulu.
- **Modularitas sumber video:** Semua penyedia/sumber stream diletakkan terpisah di `data/source/` mengikuti kontrak
  `interface` yang seragam (default pengembangan menggunakan demo publik seperti Big Buck Bunny CC BY 3.0).
- **Batas ruang lingkup edit:** Saat menambah atau memodifikasi sumber data/stream, **jangan mengubah** file di
  `ui/theme/`, `ui/auth/`, `ui/nav/`, `data/Supa.kt`, `data/Account.kt`, maupun dependensi di `gradle/libs.versions.toml`
  dan `app/build.gradle.kts` kecuali diminta eksplisit oleh Reza.
- **Verifikasi wajib:** Setiap selesai mengubah kode Kotlin, jalankan `./gradlew compileDebugKotlin` (jika SDK lokal
  tersedia) dan pastikan tidak memakai API *deprecated* atau menambah pustaka baru tanpa izin.
- **Jangan menulis ke database Supabase** dari agen. Perubahan skema → buat file SQL di `supabase/` untuk dijalankan Reza.
- Masuk di PC lewat QR: SQL `supabase/nn-pc-login.sql`, Edge Function `pc-login`, HP `data/PcLogin.kt` + `ui/screens/PcLoginPage.kt`, PC `desktop/.../ui/auth/scan/`. Token login HP tidak pernah dikirim; PC mendapat sesinya sendiri.
- Jangan menaruh kunci rahasia di repo. Hanya kunci publik/anon Supabase (di `app/build.gradle.kts`).
- Server: **Supabase Cloud** (`ocersqyrztzegwzjvvoh`) = server utama sejak 2026-12-03; tidak ada server cadangan (`FALLBACK_URL/KEY` kosong → logika cadangan di `Supa.kt` mati). Laptop tidak lagi dipakai sebagai server: sinkron `sync.sh` Ninokuu dimatikan dan pencatat `sync` di Cloud dihapus (2026-12-09), jadi jangan jalankan `sync-schema.sql` di Cloud; isi FALLBACK lagi bila sudah ada perangkat server cadangan. Pantau egress Cloud (paket gratis 5 GB/bln).
- Akhiri pesan commit dengan baris atribusi bila alat AI yang dipakai mensyaratkannya.

## Drama & Film: gerbang "Coming Soon" di `main` (JANGAN DILUPAKAN saat merge)
- Fitur Drama & Film hanya terbuka penuh di build `dev` (`BuildConfig.DEV`). Di build global (`main`) ia tampil sebagai teaser **Coming Soon**
  (kartu di Beranda, tab Cari berbadge "Soon"), rute `drama` / `drama-*`, Detail, dan Pemutar Drama diblokir, dan judul Drama disembunyikan dari Riwayat & Favorit.
- Saklarnya `DramaConfig.RELEASED` (`data/source/drama/DramaConfig.kt`). Sekarang `true` (Drama sudah dirilis ke global sejak v1.3.0). Uji pemetaannya: `jvm-tests` (`DramaGateTest`).

### Prioritas sumber Drama & Film
- Semua urutannya di `data/source/drama/DramaPriority.kt` (murni, uji `DramaPriorityTest`). Jangan menulis urutan lain di `DramaSource`, `SourceRegistry`, atau `ServerPolicy`.
- Katalog (Beranda, daftar, genre, pencarian): **IDLIX utama** (keputusan Reza 27 Desember 2026). Tap2Play diminta bersamaan, sekali saja: menggantikan IDLIX bila kosong, gagal, atau lewat 6 detik (halamannya diingat 1 menit saja), dan selebihnya melengkapi di belakang dengan judul yang belum ada. KissKH, VIP, dan BlurayUFR menambah di belakangnya lagi.
- Server: MovieBox (NinoNime 1) selalu pertama, dari sumber mana pun judulnya dibuka (`DramaSource.playerStreams`), lalu Tap2Play, KissKH, VIP, VIP Series, IDLIX, BlurayUFR. Untuk judul dari sumber lain, MovieBox hanya dipakai bila judul, jenis, dan tahunnya cocok persis (`MovieBoxMatch.strict`), supaya tidak memutar judul yang salah.
- Server web Tap2Play hanya cadangan: paling banyak 3 (`Tap2PlayParser.embedServers`, Vip dan KeepFast dulu), dan dibuang begitu ada satu server langsung dari sumber mana pun (`DramaPriority.dropSpareWeb`; di lembar Server `spareWebServers`, karena server langsungnya bisa menyusul). Di PC server web tidak bisa diputar; yang cadangan juga tidak ikut dihitung di keterangan "server lain" (`Servers.hidden`).
- Label resolusi selalu lewat `VideoRes.of(lebar, tinggi)` (`ui/player/VideoRes.kt`, murni, uji `VideoResTest`), jangan dari tinggi saja: film layar lebar 1080p berukuran 1920x800.
- Abyss di NinoNime VIP mulai dari 1080p (`VipEmbeds.startHeight`, keputusan Reza 27 Desember 2026). NinoNime HD tetap mulai dari 720p.
- Server susulan ditambahkan di ujung `PlayerHost.streams` (indeks tidak boleh bergeser); urutan tampil dan perpindahan otomatis lewat `serverOrder`.
- Server bawaan (semua kategori, HP dan PC) hanya berubah bila pengguna memilihnya sendiri; pilihan awal, pindah otomatis, Hemat Data, dan "Coba lagi" tidak menyimpannya. Kuncinya lewat `serverPrefKey`: Drama & Film terpisah dari Anime & Donghua (uji `ServerNamesTest`).
- Lewati Intro/Ending (HP dan PC): aturan di `data/SkipTimes.kt` (murni, uji `SkipTimesTest`). `SkipRules.plan` menentukan jenis kontennya dari rentang id, baru kategorinya: Film & Drama dan 18+ tanpa tombol, tanpa permintaan jaringan, dan tanpa membaca bab video; Donghua tidak ditanyakan ke AniSkip; film anime tetap Anime. Letak yang diketahui (AniSkip, lalu bab bawaan video di PC) didahulukan per jenis; bila tidak ada, tombol cadangan `Lewati Intro (+90s)` dan `Lewati Ending`, masing-masing sekali per episode dan ditahan 4 detik selama datanya dicari. Lewati Ending selalu ke episode berikutnya lewat jalur biasa dan mencatat episodenya selesai; tanpa episode berikutnya ke `endMs`. Kapan tampilnya (`SkipLabel.visible`): yang letaknya diketahui tetap tampil saat kendali tersembunyi, tombol cadangan hanya bersama kendali utama (bukan bilah waktu saat ketuk ganda), dan keduanya hilang saat layar HP dikunci. Di PC yang memutuskan `isyarat.lua` (`ikut`); tombol S untuk cadangan yang tersembunyi memunculkan kontrolnya dulu, tekanan kedua baru melewati. `Anime.id` dari sumber selain katalog BUKAN id MyAnimeList, jadi dicocokkan dulu lewat `AnimeExtras.matchOf`.
- Letak bilah waktu dan tombol di atasnya sama di mode tegak dan layar penuh. Menurunkan bilahnya dan menaikkan tombolnya di mode tegak (demi subtitle yang menyatu dengan videonya) sudah dicoba dan ditolak Reza: terlalu mepet ke tombol tengah.
- Pindah tab hanya lewat `goTab` di `MainActivity.kt`; jangan `navigate` ke rute tab dengan opsi sendiri. `popUpTo` tanpa `saveState` membuat ketukan Beranda berikutnya memulihkan tab terakhir.
- Gambar kartu episode di pemutar HP: `ui/cover/EpisodeArt.kt`. Jangan memakai `SoftCover` (gambar 16x24 yang dibentangkan) di kartu besar; Android 11 ke bawah memakai `PixelBlur` pada resolusi kartunya.
- Ketuk ganda di pemutar HP: `SkipFlow` (`ui/player/SeekGesture.kt`, murni, uji `SkipFlowTest`). Selama animasinya kendali disembunyikan dan yang tampil hanya bilah waktu (`SkipFlow.seekBar`, komponen `SeekRow` yang terpisah dari kendali); `restoreControlsOnEnd` dicatat sekali di awal rangkaian dan tidak boleh ditimpa ketukan berikutnya.
- Genre Pilihan Ninokuu dan Drama & Film memakai chip yang sama (`ui/common/GenreChip.kt`) dan ikon `res/drawable/ic_genre_*.xml` (24x24, garis 2, ujung bulat, tanpa isian). Genre baru: tambah berkasnya, namanya di `data/GenreArt.kt`, dan satu baris di `GenreChip.kt`; `GenreArtTest` memeriksa ketiganya.
- Notifikasi (pop-up HP dan kotak lonceng, juga di PC) menuju halamannya lewat `NotifLogic.link` (murni, uji `NotifLinkTest`) lalu `NotifOpen`. Server tidak menyebut sumber komiknya dan push tidak membawa id komik, jadi dicocokkan dengan bentuk id, Koleksi, lalu isi kotak lonceng. Kode `PendingIntent` harus beda tiap notifikasi. 18+ tidak pernah dibuka dari notifikasi.
- Batas waktu server di HP: `ui/player/ServerWait.kt` (murni, uji `ServerWaitTest`). ExoPlayer melapor timeline sementara sebelum menghubungi server; jangan menganggapnya jawaban server.
- Nomor episode hasil gabungan sumber hanya dari `EpisodeMerge.codes` (episode desimal dan OVA bernomor sesudah episode reguler terakhir), tulisannya lewat `EpisodeMerge.label`. Di PC: `EpisodeList.label`, `cell`, `short`.
- Sampul kosong atau gagal dimuat dipinjam dari sumber lain dengan urutan IDLIX, Tap2Play, MovieBox, KissKH, VIP, VIP Series: `DramaCovers` (latar belakang, pola `posterUpdates` Samehadaku) dengan aturan dan ingatan di `DramaCoverFinder` (uji `DramaCoverFinderTest`). Di layar pakai `uprightCover(a)` atau `watchCover(e)`, jangan `a.cover` langsung. Di PC: `ui/common/DramaCover.kt` (`coverOf`).

## Mode Baca (Ninokuu di dalam NinoNime): gerbang `KomikConfig.RELEASED` (JANGAN DILUPAKAN saat merge)
- Saklarnya `KomikConfig.RELEASED` (`data/komik/KomikConfig.kt`) = **`true`** sejak v2.0.0 (dirilis atas izin Reza). Jangan diubah lagi tanpa izin Reza.
- Build `dev` (`BuildConfig.DEV`): Mode Baca penuh. Build `main` dengan `RELEASED=false`: tombol "Beralih ke Ninokuu" hanya memunculkan dialog "Segera hadir" (tanpa splash, tanpa layar komik),
  `AppMode` dipaksa Tonton, dan rute `k-*` diblokir (dialihkan ke Beranda Tonton). Logikanya murni di `KomikGate` (uji: `KomikGateTest`).
- Bila `RELEASED` diset `false` lagi: build `main` kembali menampilkan "Segera hadir".
- Domain: utama `ninokuu.id` sejak 25 Desember 2026, `ninokuu.site` tetap dikenali sampai habis (14 November 2027). Jangan menulis domain langsung di kode; pakai `data/OwnDomain.kt` dan `StickerConfig.key` / `MusicConfig.key`. Aturan server: `supabase/nn-domain-baru.sql` (jangan menjalankan ulang SQL lama yang disebut di kepalanya). Pengalih alamat lama: `cloudflare/alih-domain`. `NOTIFY_URL` di `tools/fcm-notify.mjs` sengaja masih domain lama karena aplikasi main 2.1.2 ke bawah hanya mau membuka host itu.
- Sampul HP mengikuti PC dan semuanya ada di `ui/cover/`: gambar utuh 2:3 (`WholeCover.kt`), lencana dan pita jenis (`CoverMarks.kt`), kartu biasa (`PosterItem`, `ComicItem`), rak Tamat/Movie/Drama/Donghua (`StackCard`, `TicketCard`, `CinemaRow`, `Showcase`). **Favorit komik juga dikecualikan (permintaan Reza):** sampulnya dipotong memenuhi kartu tanpa latar buram (`ui/komik/LibCover.kt`), lencananya NEW UPDATE di kiri atas serta Terbaru dan Dibaca di kiri bawah, jenis komik ditulis di bawah judul; jangan diganti `ComicItem` atau `TypeRibbon`. **Pengecualian dari Reza: banner, Top 10, dan New Update (kedua mode) tetap memakai desain lamanya** (`GridItem`, `CatCard` dengan `from = "list"`, `KomikCard`). Sampul tegak Komiku dicari `data/komik/KomikUpright.kt`.
- Tablet boleh miring di kedua mode (`ui/common/OrientationPolicy.kt`), HP selalu tegak. Susunan miring Ninokuu hanya berlaku bila `isWideWindow()`; tegak = desain HP. Kepala Info komik `KomikDetailWide.kt`, bilah pembaca `ReaderDock.kt`, pasangan halaman Slide `data/komik/PageSpread.kt` (uji `PageSpreadTest`), rak Beranda `KomikShelf.kt` (tiap rak baru memuat saat hampir terlihat).
- Data komik: jalurnya dipilih `KomikApi.route`. BacaKomik lewat Edge Function `ninokuu-api`; Komiku, Kiryuu, dan WestManga lewat jaringan HP dengan cadangan server; Shinigami hanya HP. Gambar langsung dari situs asal (tidak lewat Supabase). Domain semua sumber dibaca dari baris `sources` (`KomikSourceConfig`); bila satu permintaan gagal, termasuk 404/410, `KomikSourceConfig.retry` memuat ulang domainnya (paling sering 2 menit sekali) dan mencoba sekali lagi bila sudah diganti. Jangan menulis domain langsung di sumbernya.
- Kiryuu: situs bacanya `v8.kiryuu.to` (WordPress, pembaca murni `KiryuuParser`, uji `KiryuuParserTest`). `kiryuu.io` hanya portal (alamat baca terbaru di `kiryuu.io/domain/`) dan `kiryuu.net` tutup; keduanya dialihkan `KiryuuParser.site`. Id komik = slug atau nomor WordPress (koleksi lama), id chapter SENGAJA tetap `https://kiryuu.net/manga/<slug>/chapter/<nomor>` (`KiryuuParser.canon`) supaya tanda baca tidak putus saat domain berganti; jangan diganti. Aturannya sama dengan server `ninokuu-api` ≥ 1.9.7: ubah keduanya bersama.
- Komiku pindah ke `komiku.to` (API JSON `/api/...`, pembaca murni `KomikuParser`, uji `KomikuParserTest`). Id komik dan chapter SENGAJA tetap alamat `komiku.org` supaya favorit, riwayat, dan unduhan tidak putus; jangan diganti. Parser Komiku di server masih untuk tampilan lama (0 chapter), jadi jangan mengembalikan Komiku ke "server dulu" sebelum fungsinya diperbarui. Slug lama dicocokkan `KomikuParser.guesses` (situsnya memotong slug di 100 huruf dan membuang huruf ber-%XX), lalu `words`/`match` lewat pencarian (dibatasi per menit, jadi maksimal dua kali). Aturannya sama dengan server `ninokuu-api` ≥ 1.9.6: ubah keduanya bersama.
- Gambar chapter Kiryuu lama (sebelum `v8.kiryuu.to`): cermin `*.edgerelay.cc` diblokir Cloudflare (403 dari mana pun), dialihkan `KomikImg.liveMirror` ke penyimpanan asalnya, yang menolak permintaan ber-Referer (`KomikImg.prefersNoRef`). Uji `KiryuuParserTest`.
- NEW UPDATE dan urutan Update terbaru di Koleksi hanya memakai waktu rilis chapter dari sumbernya, kurang dari 24 jam: `KomikFresh` (uji `KomikFreshTest`). Waktu cek server (`at` dari `nn_komik_latest`) tidak boleh dipakai.
- Daftar akun yang bisa lebih dari 1.000 baris wajib dibaca lewat `readAllPages`; server memotong satu jawaban di 1.000 baris tanpa memberi tahu.
- Unduhan komik: aturan gagal, coba ulang, dan antrean tersimpan ada di `ChapterBatch.kt` (murni, uji `ChapterBatchTest`). Kabar "Selesai" hanya bila semua chapter tersimpan.

## Build
- Tidak perlu Android Studio: **GitHub Actions** (`.github/workflows/apk.yml`) membangun APK setiap push.
  - `dev`  → paket `com.ninonime.dev`, rilis pra-rilis `apk-dev` (`ninonime-dev.apk`)
  - `main` → paket `com.ninonime.app`, rilis `apk-terbaru` (`ninonime.apk`)
- Lokal (butuh JDK 17 + Android SDK):
  - Cek cepat Kotlin: `./gradlew compileDebugKotlin`
  - Build APK penuh: `./gradlew assembleDebug`
- Identitas & versi dari properti Gradle (`gradle.properties`, ditimpa workflow dengan `-P`):
  `ninoAppId`, `ninoAppName`, `ninoVersionCode`, `ninoVersionName`. Berkas `VERSION`: build `main` memakai isinya apa adanya (naikkan sebelum tiap rilis supaya pop-up pembaruan muncul), build `dev` memakai mayor.minor + nomor build.
- Tanda tangan: secret `ANDROID_KEYSTORE_B64` (kunci SAMA dengan APK lama → bisa dipasang menimpa).
  versionCode = 1000 + nomor build (selalu lebih besar dari APK lama).

## Struktur
~~~~
app/src/main/java/com/ninonime/app/
  MainActivity.kt          aktivitas tunggal, NavHost, tombol kembali
  ui/theme/Theme.kt        warna (objek Nn, sama dengan css/base.css versi web), huruf, tipografi
  ui/theme/NnIcons.kt      ikon garis 24×24 hasil konversi js/icons.js versi web
  ui/nav/BottomBar.kt      bilah bawah melayang (5 tab) + enum Tab
  data/Supa.kt             Supabase: sesi (SharedPreferences), Auth, REST, RPC, terjemahan galat
  data/Account.kt          akses keypass, username, profil Ninokuu, nama tampilan, masuk/daftar
  data/source/             lapisan sumber: VideoSource (kontrak), SourceRegistry (pintu tunggal semua layar), SourceHttp (OkHttp DoH + Jsoup),
                           DemoSources (Anime: katalog MyAnimeList/demo · Donghua demo · 18+ demo; stream uji Big Buck Bunny)
  ui/player/               pemutar: PlayerHost (keadaan + ExoPlayer), PlayerOverlay (halaman/mini/layar penuh), PlayerControls, WebEmbed, Pip
  ui/common/Components.kt  NnField (kolom isian), NnButton, Shaker (getar)
  ui/auth/AuthScreen.kt    masuk / daftar (kartu berbalik) / lupa password, ketentuan
  ui/auth/GateScreen.kt    gerbang keypass + minta keypass lewat bot WhatsApp
  ui/screens/              HomeScreen (salam + kalimat anime acak), AkunScreen, Placeholder (tab yang belum jadi)
~~~~
Alur: belum masuk → AuthScreen (tanpa bilah bawah). Sudah masuk tanpa keypass → GateScreen di semua tab kecuali Akun.
Teknologi: Compose Material3, Navigation Compose, Coil (gambar), OkHttp + kotlinx.serialization (Supabase REST &
Jikan API), Media3 ExoPlayer + OkHttpDataSource (pemutar), WebView (stream embed), Jsoup & okhttp-dnsoverhttps (sumber). Daftar versi pustaka: `gradle/libs.versions.toml`.

## Desain (ikuti versi web)
- Latar `#0B1018`, permukaan `#141B27` / `#1C2533`, merah `#E0242B`, emas `#F2B33D`, teks `#F2F4F8`, redup `#A3ACBD`.
- Huruf: Plus Jakarta Sans (isi), Instrument Serif (salam besar "Selamat Pagi, Nama" di Beranda).
- Jam tayang selalu dalam **WIB**.
- Tombol kembali: lapisan terbuka ditutup dulu → halaman dalam kembali ke asalnya → tab lain ke Beranda →
  di Beranda tekan sekali lagi untuk keluar.

## Rencana pembangunan ulang (urutan)
0. Kerangka: Gradle, tema, ikon, 5 tab, workflow ✅
1. Supabase: masuk/daftar/lupa password, sesi; akses keypass (gerbang, tukar, minta via bot WA) ✅
2. Data anime: Jikan (MyAnimeList) + mode demo; Beranda (Terakhir Ditonton, 10 Hot Anime, Musim ini; "Tayang hari ini" dihapus) ✅
3. Info anime (parallax, episode, Anime Terkait) + animasi sampul (shared element) ✅
4. Jadwal (minggu WIB, SEKARANG, bilah tanggal menempel), Pencarian (filter jenis) ✅
5. Favorit (Koleksi Ongoing/Tamat, Riwayat Single/Multi) + Akun (level/rank Ninokuu, backup/pulihkan, panel developer) ✅
   (SQL baru: `supabase/nn-favorit.sql`, jalankan setelah nn-social.sql. Riwayat disimpan di HP lewat `WatchHistory`;
   pemutar tahap 6 cukup memanggil `WatchHistory.record(anime, episode, posMs, durMs)`.)
   Panel developer 5 tab (Ringkasan, Pengumuman, Moderasi, Pendukung, Keypass): SQL `supabase/nn-dev.sql` (setelah nn-social.sql & nn-chat.sql).
   Profil (foto, ganti username, koin, bingkai rank/toko/Trakteer): SQL `supabase/nn-profil.sql` (setelah nn-dev.sql).
6. Pemutar ExoPlayer + WebView fallback + lapisan sumber modular ✅
   - Semua layar (Beranda, Jadwal, Cari, Folder 18+, Info, Favorit) membaca data lewat `SourceRegistry`; AnimeApi kini hanya mesin katalog Anime.
     Tambah penyedia = kelas `VideoSource` baru di `data/source/` lalu daftarkan di `SourceRegistry.sources`. Item wajib membawa
     `sourceId` (+ `sourceKey` bila kuncinya bukan `id`); `id: Int` tetap dipakai Komentar, Diskusi, Notifikasi, nn_saved.
   - Isolasi 18+: sumber MATURE hanya bisa dicapai lewat `SourceRegistry` dan ditolak (tanpa panggilan sama sekali) selama sakelar mati.
   - Pemutar global (`PlayerOverlay` di App): halaman pemutar, mini melayang, layar penuh miring, PiP dengan tombol; ExoPlayer memakai
     OkHttp ber-DoH + header stream, stream `isEmbed` dibuka di WebView aman. Riwayat dicatat dari pemutar (`WatchHistory.record`, 18+ → MatureLib).
   - SQL: `supabase/nn-source-key.sql` (kolom source_key di nn_saved, dibawa ke bot lewat nn_bot_ep_state).
   Notifikasi episode: sekarang dihitung dari jadwal Jikan oleh Rexxa Bot (`lib/ninonime-episode.js` di repo rexxa-bot, SQL `supabase/nn-bot-notif.sql`).
   Saat sumber nyata ada, tambahkan pengambil daftar episode per sumber di bot (pakai source_id + source_key dari nn_bot_ep_state,
   seperti komiku()/shinigami() di pengecek chapter Ninokuu) supaya notifikasi muncul saat episode benar-benar ada di sumber; jadwal Jikan jadi cadangan.
7. Peringatan pembaruan APK ✅ (`data/Updater.kt` + `update.json` di rilis, popup `ui/common/UpdateDialog.kt`, catatan versi `ui/common/WhatsNew.kt`)
   - Yang diunduh hanya tambalan (±2–4 MB): `apk.yml` membuat `tambalan-<versionCode>.bin` dari 6 APK terakhir di pra-rilis `arsip-dev`/`arsip-main` (`tools/tambalan/buat.py`, dicoba dulu oleh `BinaryPatchTest`), dan HP menyusun APK barunya dari APK yang terpasang (`data/BinaryPatch.kt`, `data/AppUpdate.kt`). Hasilnya harus cocok SHA-256; tidak cocok atau versinya terlalu lama = unduh penuh.
   - Pra-rilis arsip jangan dihapus. `useLegacyPackaging = false` untuk dex jangan diubah: dex yang dikompresi membuat tambalannya 5x lebih besar.
   - PC: `NinoNime-Update.exe` hanya berisi berkas yang berganti dan dipakai bila `app/dasar.txt` (sidik jari berkas lainnya, `desktop/dasar.ps1`) sama. Menambah pustaka, bingkai, bubble, atau huruf mengganti dasarnya, jadi update berikutnya sekali unduh penuh.
   - PC layar penuh: `platform/FullFrame.kt` (WinAPI: bingkai dilepas, jendela seukuran monitor). Jangan kembali ke `WindowPlacement.Fullscreen`: dari jendela maksimal menyisakan celah 8 px dan keadaannya hilang saat keluar. Tombol jendela (`shell/WindowFrame.kt`) membaca keadaan asli Windows, bukan catatan Compose.
   - PC RAM: gambar bergerak selalu lewat `images/FrameRing.kt` (jangan memesan bitmap baru tiap gambar: memori Skia ada di luar Java dan lama dibersihkan). `platform/Idle.kt` menghentikan animasi dan melepas gambar saat jendela dikecilkan; opsi Java di `desktop/build.gradle.kts` mengembalikan memori kosong ke Windows.
   - Musik Profil: `data/MusicSearch.kt` (iTunes) dan `data/Spectrum.kt` (equalizer) dipakai HP dan PC. Di PC lagu diunduh ke cache, potongan 30 detiknya diubah jadi PCM oleh mpv (`music/SongFiles.kt`), lalu dibunyikan lewat Java Sound (`music/SongPlayer.kt`); tampilannya di `ui/music/`, simpan dan unggahnya di `account/Songs.kt`. Alamat yang boleh diputar harus sama dengan aturan `supabase/nn-profile-music.sql`.
   - Pop-up unduhan (HP dan PC): aturan tampilnya `data/download/DownloadPopLogic.kt` (murni, uji `DownloadPopTest`), keadaannya `DownloadPop.kt`, kartunya `ui/download/DownloadPopCard.kt`, baris daftar dan pilihan arsip batch `ui/download/DownloadParts.kt`; semuanya dikompilasi juga oleh PC. Letaknya: HP `ui/download/DownloadPopHost.kt`, PC `desktop/.../ui/download/PopHost.kt`. Terbuka 5 detik lalu mini; ditutup = tidak muncul lagi sampai antrean itu habis. Selama pop-up aktif jangan menampilkan pesan "masuk antrean" (`DownloadPop.speaks`). Teks ukuran, kecepatan, dan persen selalu lewat `DlText`.
   - `DownloadService` menjaga unduhan anime dan komik di latar belakang; komik memberi tahu lewat `KomikPop`. Situs komik tidak memberi ukuran, jadi totalnya perkiraan (±). PC belum punya unduhan komik.
   - Pencarian anime berkata kunci bertahap: `data/source/ProgressiveSearch.kt` (murni, uji `ProgressiveSearchTest`) lewat `SourceRegistry.searchSteps`, dipakai HP (`CariScreen`) dan PC (`SearchResult.open`). Hasil sumber tercepat tampil dulu, tanda memuat hilang paling lama 3 detik setelah ada hasil, dan yang menyusul digabung sampai 12 detik. Hasil lengkap diingat 10 menit.
   - Kunci kartu di daftar yang beranimasi (`animateItem`) harus identitas itemnya saja. Jangan menambahkan nomor urut ke kuncinya: animasi pindah tempatnya mati. Cegah kunci ganda dengan `distinctBy`.
   - Daftar episode pemutar HP: `ui/player/EpisodePicker.kt` (Detail atau Nomor, pilihannya diingat di HP). Sampul Favorit komik yang gagal dimuat diambil ulang dari sumbernya oleh `CoverFix` di `LibCover.kt`.
   - Teks antarmuka: pendek, bahasa sehari-hari, tanpa istilah teknis, tanpa tanda pisah panjang, tanpa kalimat penutup yang mengulang.
   - HP banner Beranda: `ui/common/BannerMotion.kt` (animasi menunggu sampul `BannerArt`/`BannerLoading`, dan kemunculan `BannerEntry` yang hanya diputar saat pertama dibuka atau pindah NinoNime/Ninokuu).
- Maskot (HP dan PC): pose dan gambarnya `data/Mascot.kt` (`MascotPick` memilih pose dari ikon dan tulisannya, murni, uji `MascotPickTest`), gambar `res/drawable-nodpi/maskot_*.webp` 384 px. Dipakai lewat `MascotNote` di HP dan `Notice` di PC. Jangan dipasang di halaman 18+ (di HP `KomikMessage` dan `ErrorBox` punya sakelar `mascot`).
- Perayaan tamat: aturan `data/FinishRules.kt` (murni, uji `FinishRulesTest`), catatannya `data/FinishParty.kt`, tampilannya `ui/common/PartyParts.kt` (dipakai PC juga). Sekali per judul, hanya judul yang statusnya sudah tamat dan minimal 70% episodenya ditonton; judul yang statusnya tidak diketahui tidak dirayakan.
- Ulang tahun karakter: deretan paling banyak 12 karakter dari AniList sekali sehari (`data/Birthday.kt`, urutannya `data/BirthdayLogic.kt`, uji `BirthdayLogicTest`): yang animenya pernah ditonton di depan, lalu yang paling disukai. AniList memakai tanggal Jepang (22.00 WIB sudah besok), jadi jawabannya disimpan menurut tanggalnya dan yang tampil selalu milik tanggal di HP atau PC.
- Halaman karakter dan pengisi suara (`ui/party/PersonScreen.kt`, `Route.Person`): tampilannya satu berkas untuk HP dan PC (`ui/common/PeopleView.kt`), datanya `data/People.kt` dan `data/PeopleLogic.kt` (uji `PeopleLogicTest`). Dibuka dari deretan ulang tahun dan dari tab karakter di halaman Info. Judul 18+ dan bocoran cerita (`~!…!~`) selalu dibuang. Anime yang diketuk dicari lewat `AnimePlace` (riwayat, lalu sumber); bila tidak ada yang persis sama, dibuka pencarian.
- Deretan ulang tahun berdiri sendiri di bawah Top Leaderboard dan tidak bisa ditutup (permintaan Reza 1 Januari 2027).
- Hadiah ulang tahun karakter: `supabase/nn-ulang-tahun.sql`, 20 koin, paling banyak sekali dalam 7 hari. SQL belum dijalankan = deretannya tetap tampil tanpa tombol hadiah.
- Suara aplikasi: pilihan dan kejadiannya `data/Chimes.kt`, berkasnya `res/raw/nada_*.wav` (dibuat sendiri, bebas dipakai). Yang membunyikan: HP `ui/common/ChimePlayer.kt`, PC `music/ChimeBox.kt`; keduanya diam selama video diputar. Bawaannya semua tanpa suara; volumenya `Chimes.volume` (kunci `nada_volume`).
- Naik turun peringkat (`LeaderRules.moves`, tandanya `Moved` di `RankTag.kt`): naik ditulis di atas nomor, turun di bawahnya (permintaan Reza). Hanya untuk Minggu Ini, dibandingkan dengan Minggu Lalu; periode lain tidak punya peringkat lama.
## Panel Admin (Kosmetik, Bundle, Promo) — folder `admin/`
- Web ringan JS biasa (ES modules, TANPA build), dipublikasikan ke GitHub Pages oleh `.github/workflows/admin-pages.yml` (pengaktifan Pages: Settings → Pages → Source = GitHub Actions). `apk.yml` mengabaikan perubahan `admin/**`.
- Login Supabase Auth lalu `nn_is_staff()` / `is_developer()`; tab Audit Log hanya developer. Hak sebenarnya dijaga RLS & RPC (skema: `supabase/nn-cosmetics-v2.sql`, pencarian user: `nn-cosmetics-v2-staff.sql`); menu panel hanya tampilan.
- Unggah aset: Edge Function `r2-presign-upload` → PUT langsung ke R2 (CORS bucket: contoh `admin/r2-cors.json`). Push promo: `promo-broadcast`.
- `admin/vendor/supabase.js` = supabase-js UMD (v2.120.0) yang dibundel lokal agar CSP ketat (`script-src 'self'`); jangan memuat skrip dari CDN. Tanpa `innerHTML`/gaya inline (CSP). `admin/config.js` hanya kunci publik.
- Uji: `TZ=America/New_York node admin/test/rules.test.mjs` (aturan murni, semua waktu panel = WIB).

## Aturan egress server (wajib)
- Server Supabase Cloud berbatas egress (free 5 GB). Semua pemrosesan jalan di HP: kompres foto, stiker/WebP, cache gambar (Coil disk 200 MB, abaikan header cache).
- Yang boleh lewat server: REST/RPC kecil, avatar (256 px JPEG q72), dan sampul anime (dari CDN sumber, bukan Supabase). Video/stream TIDAK PERNAH lewat Supabase.
- Polling hanya selagi aplikasi terlihat (lifecycle STARTED), minimal 60 detik. Dilarang menambah polling cepat, realtime berat, atau `select=*` pada tabel besar.

## Bingkai Sovereign (WebP animasi, semua lokal, nol egress)
- Semua bingkai lama (lukisan PNG, painter Kotlin, WebP Ninokuu/toko lama) sudah dihapus. Sekarang satu sistem: `ui/screens/Sov.kt` (pemuat + gambar 9-slice/3-slice) dengan WebP di `res/raw/sov_*`.
- Avatar: `sov_av_r1..r8` (rank) dan `sov_av_s01..s20` (toko, id `sov_01..sov_20` di `nn_frame_shop`); kanvas 256, lubang foto r=60. `FrameUi.kt` (`frameRing`).
- Bubble chat (`ChatFrame.kt`, `Modifier.chatFrame`): isi gradien warna rank (`Sov.theme`) + `sov_cx_rN` (partikel, menutup) + `sov_cf_rN` (bingkai 9-slice melar) + `sov_co_rN` (ornamen tetap). Rank 1–3 hanya bingkai tipis.
- Label rank (`RankPlate.kt`): `sov_lb_rN` 3-slice, teks digambar Compose.
- Bake ulang: `tools/sovereign` (engine2.js = mesin Canvas; `bake.py` avatar, `bake4.py` bubble/label; harness*.html). Jalur kerja di `/tmp/sov`; keluaran disalin ke `res/raw`. Tema spesial hanya avatar; bubble chat mengikuti rank.
- Katalog toko: `supabase/nn-frame-sovereign.sql` (hapus 6 bingkai lama + isi 20 baru; harga usulan). Android < 9 memakai cincin polos berwarna rank.

### Chat dan komentar di PC
- Aturan susunan chat (hari, rentetan, @ # /, sebutan) ada di `data/ChatFlow.kt`, warna dan ukuran bubble di `ui/screens/SovTheme.kt`; keduanya dipakai HP dan PC. Datanya `Chat`, `Social`, `Stickers`, `ChatPresence` milik HP apa adanya, tanpa SQL baru.
- PC: logika di `desktop/.../social/` (`Talk` = panel yang terbuka, `ChatRoom`, `ChatDraft`, `CommentRoom`, `Photos`), tampilan di `ui/chat/`, `ui/comment/`, `ui/notice/`, komponen bersama `ui/talk/`. Panel chat dipasang di `shell/ChatDock.kt`: di jendela ≥1100 dp halamannya menyempit, di bawah itu panelnya menutupi halaman.
- Chat di PC hanya memeriksa pesan baru selama panelnya terbuka: 4 detik saat jendelanya dipakai, 30 detik saat ditinggal. Angka belum dibaca tiap 60 detik (`SocialPulse`). Pesan dianggap dibaca hanya bila jendelanya sedang dipakai.
- Kolom tulis memakai `TalkBar`; selama aktif `InputKind.leave` terisi supaya huruf tidak dianggap pintasan pemutar. Gambar bergerak yang dipakai banyak baris (bingkai, bubble) lewat `rememberShared`, bukan `rememberMotion`.

### Kostumisasi tampilan chat
- `data/Style.kt` menyimpan pilihan bubble / label rank per akun (SharedPreferences, -1 = otomatis ikut rank). UI: `StylePage.kt` (Akun → Profil → Tampilan chat).
- Indeks tema `Sov.COUNT=28`: 0..7 tema rank (terbuka bila rank sudah terlewat), 8..27 = `sov_01..sov_20` (terbuka bila bingkai dimiliki).
- Gaya kustom hanya terlihat lokal (pesan sendiri + profil); pesan orang lain memakai gaya rank sampai server Ninokuu menyertakan pilihan gaya.

### Tema profil kustom (primary & accent)
- SQL `supabase/nn-profile-theme.sql`: kolom `nn_profiles.profile_primary_color/profile_accent_color` (#RRGGBB, CHECK), RPC `nn_profile_theme_set` (milik sendiri; NULL = bawaan), dibaca lewat `nn_public_profile`.
- Pemilih warna: hitungan `data/ColorPick.kt` (murni, uji `ColorPickTest`) dan bidangnya `ui/common/ColorSurface.kt` dipakai bersama HP dan PC (jangan ada kelas Android di sana); tampilannya `ui/screens/ProfileTheme.kt` + `profile/ColorPicker.kt` di HP, `ui/account/{ThemeBlock,ColorPicker}.kt` di PC. Kosong/null tetap berarti otomatis. Aplikasi: pratinjau `ui/screens/profile/PreviewCard.kt`. Hitungan kontras dasar di `data/ProfileThemeMath.kt`. Skema `nameplate` kosmetik v2 dipakai nanti sebagai latar kartu statistik.

### Halaman profil & warna otomatis
- `data/ProfilePalette.kt` (murni, dipakai HP dan PC, uji `ProfilePaletteTest`): warna pilihan pemilik atau warna banner → kulit kartu lewat OKLCH; kontras teks dijamin. Kosong = otomatis dari video banner → gambar banner → foto; tidak ada kolom baru di server.
- Susunan kartu (sama di HP, tablet, PC): banner memudar di balik foto, rank di sebelah nama, bio di bawah username, Share dan Edit Profile di titik tiga pojok banner. Tombol di atas banner digambar sesudah efek profil supaya tidak tertutup.
- HP `ui/screens/profile/`: `PhoneProfile` (3 tab), `WideProfile` (≥700dp, dua panel), `ProfileParts`/`ProfileHeader`/`ProfileLists`. Komponen lama (statistik, musik) mengikuti `LocalProfileSkin`; di luar profil nilainya `ProfileSkin.Plain`.
- Foto dan banner: semua batas ukuran, rasio 5:4, bitrate, dan aturan rentang ada di `data/BannerRules.kt`, alamat server unggahan di `data/MediaConfig.kt` (murni, dipakai HP dan PC, uji `BannerRulesTest`). Jangan menulis angka batas di tempat lain.
- PC banner video: `images/VideoTool` menjalankan mpv yang ikut dipasang untuk memeriksa, mengurai, dan memotong MP4 (selalu dibaca sebagai berkas lokal). `images/Clips` mengunduh sekali lalu memutar deretan gambarnya di Compose; `ProfileInfo.art` = video atau banner. Memangkas: `ui/trim/`. Unggah dan hapus: `account/Upload`.
- Efek masuk chat: daftar dan warnanya `data/EnterFx.kt` (murni; `EntranceGate` = satu orang sekali dalam 5 menit), keadaannya `data/Enters.kt` (kunci `chat_enter` di `SettingsSync`), gambarnya `ui/common/EnterParts.kt`. Dikirim lewat presence (`ChatPresence.enter`, kolom `enter`), tanpa tabel. Hanya perubahan presence yang dianggap masuk, bukan daftar hadir saat baru tersambung, dan foto hanya diterima dari penyimpanan sendiri. Uji `FlashbackTest`.
- Lencana tester, kartu QR, kilas balik, banding rekap, peta jalan: tampilannya `ui/common/SocialParts.kt`, datanya `data/{Testers,QrCode,FlashbackLogic,Flashbacks,RecapDuel,Roadmap}.kt`, servernya `supabase/nn-paket-2.sql` dan `nn-tester.sql`. Lencana tester hanya diberikan developer dari HP (Panel developer, tab Tester), tidak pernah otomatis. Semuanya dipakai HP dan PC, jadi harus sama di `dev` dan `desktop`. Halamannya: HP `ui/screens/SocialPages.kt`, PC `ui/party/SocialScreens.kt`.
  - `QrCode` pembuat QR sendiri (koreksi H, paling panjang 58 huruf). Yang menutupi tengahnya paling lebar 20%, lebih dari itu sebagian kamera gagal membaca. Isi pindaian diperiksa `ProfileLink.code`. Uji `QrCodeTest`; isi `QR_KELUAR` dengan nama folder untuk menulis polanya dan membacanya dengan pemindai sungguhan.
  - Kilas balik melihat tanggal yang sama 1, 3, 6, 12, dan 24 bulan lalu, yang paling lama didahulukan, dan tidak pernah menyebut judul 18+. Catatan tontonan baru ada sejak 5 Desember 2026.
  - Rekap bulan lalu ditawarkan di Beranda tanggal 1 sampai 5. Banding rekap hanya dengan orang yang menampilkan riwayat tontonannya.
  - Isi peta jalan ditambah dan diubah developer dari HP (Akun, Peta jalan).
- Latar Chat Publik: `data/ChatWall.kt` (daftar dan gambarnya) dan `ui/common/ChatWallView.kt` dipakai bersama HP, jadi harus sama di `dev` dan `desktop`. Pilihannya kunci `chat_wall` di `SettingsSync`; di PC tombolnya `ui/chat/ChatLook.kt`.
- Pengaturan chat: tab Latar, Bubble, dan Efek masuk, isinya `ui/common/ChatSetup.kt` (dipakai HP dan PC). **Bubble gratis** nomor 28 sampai 43: daftar dan syaratnya `data/BubbleFeat.kt`, gambarnya `data/BubbleArt.kt` (murni, uji `BubbleFeatTest`; tiap bubble adegan kecil yang bergerak di tepinya, di belakang tulisan harus redup, kanan bawah tempat jam), dipasang `Modifier.featBubble` memakai `FxClock`; yang `paper` tulisannya gelap (`Paper`), yang terbuka dan kemajuannya `data/Bubbles.kt`, servernya `supabase/nn-bubble.sql`; menambah bubble berarti menambah baris di kedua tempat itu. Yang memutuskan terbuka adalah server. **Latar buatan sendiri**: `data/OwnWall.kt`, kunci `chat_wall_own` (bukan `chat_wall`, supaya versi lama tidak menimpanya). **Foto latar** hanya di perangkat (`platform/WallPhoto.kt`), tidak dikirim ke mana pun. **Nameplate di efek masuk**: kunci `chat_enter_plate`, dikirim di presence bersama efek biasa sebagai gantinya untuk versi lama.
- Kartu anime di Chat Publik: `data/ChatShare.kt` (isi kartu; yang datang dari server selalu lewat `parse`), aturan judul yang boleh dibagikan `data/TitleKey.kt` (dipakai juga `TitleLink`), tampilannya `ui/common/ShareCard.kt` (`ShareCard` di pesan, `SharePending` di kolom tulis, `SharePicker` pemilihnya), dipakai HP dan PC. Servernya `supabase/nn-chat-share.sql` (kolom `nn_chat.share`); rentang nomor sumber di sana harus sama dengan `SourceRanges`. Kartu tanpa tulisan disimpan dengan isi `#Judul` supaya versi lama tetap punya tulisan, jadi tampilkan `m.text`, bukan `m.body`. Kolom tulisnya: `ui/chat/ChatComposer.kt` di atas `ui/talk/TalkBar.kt`.
- Koleksi anime buatan sendiri: `data/AnimeLists.kt` (data di akun, `supabase/nn-anime-lists.sql`, maks 30 koleksi dan 300 judul, tanpa 18+), tampilannya `ui/common/ListParts.kt` (`ListShelf` rak di Favorit, `ListEditor`, `ListPicker` di Info, `ListPage` isinya), dipakai HP dan PC. HP: `ui/screens/ListScreens.kt`, rute `koleksi/{id}`. PC: `ui/favorites/ListScreen.kt`, `Route.AnimeList`, kotaknya `ui/common/Panel.kt`.
- Warna halaman Info mengikuti sampul: aturannya `data/CoverTone.kt` (murni, kontras tulisan dijaga `StageThreeTest`), dibagikan lewat `LocalPageTone` (`ui/common/ToneParts.kt`). Di dalam Info pakai `LocalPageTone`, jangan `Nn.Bg` atau `Nn.Red`, untuk latar, tombol utama, dan garis tab. Sampul hitam putih, 18+, dan yang belum terbaca memakai warna NinoNime.
- Cari anime dari gambar: `data/SceneSearch.kt` mengirim JPEG 960 piksel langsung dari perangkat ke trace.moe (jatah 100 sebulan per alamat internet, satu pencarian sekaligus; jangan lewat server kita karena jatahnya jadi dipakai bersama), jawabannya dibaca `data/SceneLogic.kt`, tampilannya `ui/common/SceneFind.kt`.
- NinoBot dari riwayat: hanya bila diminta terang-terangan (`wantsTaste` di `supabase/functions/nn-chat-bot/text.ts`, perintah `/rek riwayatku`). `nn_bot_taste` (`supabase/nn-bot-selera.sql`) memberi judul dan genre tanpa identitas; jawabannya tidak di-cache dan tidak boleh menyebut judul yang sudah ditonton, karena chatnya dibaca semua orang.
- Judul di jawaban NinoBot: AI menulisnya di antara tanda kutip dua, `data/BotTitles.kt` mengubahnya menjadi `#Judul` (hanya pesan dengan `bot` = true dari `nn_chat_list`), dan `data/TitleFind.kt` mencari letaknya di sumber saat diketuk (nama yang berbeda ditanyakan ke AniList dulu; yang tidak ada dibuka di pencarian).
- Membalas jawaban NinoBot melanjutkan obrolan tanpa perintah, hanya untuk yang bertanya di awal (`nn_bot_thread`, diperiksa server; balasan orang lain diam). Jedanya 10 detik, "makasih" dan sejenisnya tidak dijawab (`isThanks`), dan jawabannya diawali @nama yang bertanya (`nn_bot_post`).
- Ingatan NinoBot (`supabase/nn-bot-ingatan.sql`, `remember` dan `memoryBlock` di `text.ts`): dua tanya jawab terakhir ditambah ringkasan yang dipadatkan tanpa memanggil AI, paling banyak ±1.800 karakter, kedaluwarsa 24 jam, dan hanya dikirim untuk pertanyaan lanjutan. Prompt sistem harus tetap statis di depan supaya kena cache penyedia AI. Pemakaian token tercatat di `nn_bot_daily` (`tok_in`, `tok_hit`, `tok_out`).
- Gaya nama: rumus murni `data/NameLook.kt` (`NameFont`, `NameFx`, `NameLook.code` = "huruf:efek:WARNA:WARNA", 2 sampai 5 warna, gambar di `NameFxArt`), digambar `ui/common/NameView.kt` (`NameText`, gaya orang dicari lewat `lookOf(jenis, id)`), pengaturannya `ui/common/NameEditor.kt`, simpanan dan permintaan beramai-ramai di `data/NameLooks.kt`. Semuanya dipakai bersama HP dan PC, jadi harus sama di `dev` dan `desktop`; hanya `NameFonts.kt` yang berbeda. Server: `supabase/nn-gaya-nama.sql`; level tiap efek diubah di fungsi `nn_name_fx` dan langsung berlaku tanpa rilis. Semua efek bisa diwarnai: bagian yang bisa diatur ada di `NameFx.parts`, warna aslinya di `NameFx.palette`, dan rumusnya hanya boleh memakai warna dari sana (putih untuk kilaunya boleh). Huruf baru: berkas `.ttf` ke `res/font` (ikut ke PC sendiri), `NameFont`, dua `NameFonts.kt`, daftar di SQL, dan `THIRD_PARTY_FONTS.md`. `id` huruf dan efek jangan diganti; menambah satu berarti menambah di aplikasi dan di SQL (dijaga `NameLookTest`). Nama pengguna baru di layar mana pun pakai `NameText`, dan jangan ditaruh di dalam elemen yang memotong tepinya karena efeknya menjulur keluar.
- Gacha: mesinnya dipakai bersama HP lewat `bersama.txt` (`data/GachaDraw.kt` permintaan, `data/GachaLogic.kt` aturan undian, `data/GachaMotion.kt` rumus gerak, `ui/common/GachaFlow.kt` alur, `ui/common/GachaStage.kt` panggung), jadi harus sama di `dev` dan `desktop`. Tampilan PC di `desktop/.../ui/gacha/` (`GachaPanel`, `GachaGenre`, `Gachas` untuk Anime, Drama & Film, dan Komik); uji gambarnya `GachaTest`.
- PC `desktop/.../ui/profile/`: `ProfileWindow` (dari kartu di halaman Akun) dan `ProfileSheet` (pratinjau Edit Profile).
- Top Leaderboard HP/tablet `ui/screens/leader/`: `LeaderScreen` (halaman; tablet landscape dua kolom: panggung kiri, daftar kanan), `Podium` (`BigThree`: langsung di latar halaman, tanpa kartu, balok, atau nameplate; urutannya nama, `Lv.`, label rank berlambang, EXP), `MineBar` (peringkat sendiri + `LeaderRules.mineLine`), `HomeCards` (kartu Beranda NinoNime & Ninokuu: `BigThree` ukuran `PodiumSize.Card` + peringkat 4 ke bawah; HP bergeser antar periode, layar lebar dua kolom). Hiasan latar `Spotlight.kt` + `Ornaments.kt` dan tulisan `RankTag.kt` (`RankChip`, `LevelText`, `FitText`) DIPAKAI BERSAMA PC lewat `desktop/bersama.txt`: ubah di `dev`, lalu salin sama persis ke `desktop`, dan jangan memakai apa pun yang hanya ada di Android. 50 besar (`LeaderRules.MAX`); bingkai foto bergerak di semua peringkat (Reza, 30 Des 2026). Baris daftar = `MemberRow` di `TopLeader.kt`, dipakai juga pratinjau Dekorasi. Nameplate tidak digelapkan; keterbacaan teks memakai `onPlate()` dan alas gelap kecil di belakang EXP.
- PC panggung Anime (`ui/home/AnimeStage.kt`, ukuran `layout/StageLayout.kt`) mengikuti HP. Beranda Ninokuu: `ui/komik/HomeShelves.kt`, susunannya sama dengan `ui/komik/HomeShelves.kt` di `dev`; isi raknya `KomikHomeFeed` + `KomikPicks` milik HP, disimpan `Comics.extra`. Top 10 populer (`BookRow`) tetap. Animasi buku membuka sudah dihapus atas permintaan Reza (31 Des 2026).
- PC Top Leaderboard: `ui/leader/`. Halaman penuh `LeaderScreen` (`Route.Leaders`) susunannya sama dengan HP/tablet: `BigThree`, `RankRow`, `MineBar`; dua kolom mulai lebar isi 1000 dp, di bawah itu satu kolom. Kartu Beranda `LeaderCard` memakai `BigThree` dan `RankRow` yang sama. Data `data/Leader.kt`, hiasan, dan label rank milik HP. Latar nameplate `images/PlateTone.kt` meniru `NameplateBg` HP. Profil siapa pun dibuka lewat `nav.profile = uid` (`Navigator.ME` = akun ini).

### Kosmetik v2 di Edit Profil (avatar_frame · profile_effect · nameplate)
- Data: `data/Cosmetics.kt` (katalog aktif, kepemilikan, slot terpasang; embed REST publik), pasang/lepas lewat RPC `nn_cosmetic_equip` (`supabase/nn-cosmetics-equip.sql`, jalankan setelah nn-cosmetics-v2.sql).
- UI: `ui/screens/CosmeticUi.kt` (`AnimWebp`, `CosmeticAvatar`, `NameplateBg`, `EffectLayer`, `ProfilePreviewCard`, `CosmeticSheet`). Grid memakai `static_url`; `animated_url`/`intro_url` hanya di pratinjau dan profil. Intro diputar 1× lalu animasi berulang. Nameplate = latar kartu stat (+ scrim gelap).
- Toko kosmetik v2 ada di Store (`ui/screens/CosmeticShop.kt` → `CosmeticStore`, dipanggil dari `StorePage`): tab Bundle · Avatar · Nameplate · Efek profil · Klasik (bingkai Sovereign lama) dengan `MorphChips` + transisi geser. Tab item = pratinjau besar + grid. Bundle: `Cosmetics.bundles`, RPC `purchase_bundle`; item: `purchase_cosmetic`; harga ikut diskon toko aktif (`get_active_shop_discount`), konfirmasi sebelum beli. Penanda NEW (`data/ShopNews.kt`): item `is_new` dari panel admin + bundle 14 hari terakhir; yang sudah dilihat disimpan per akun di HP; tampil di tab dan baris Store (Akun & Lainnya Mode Baca). "Buka Toko" di sheet Edit Profil membuka Store ini; kepemilikan dimuat ulang tiap sheet dibuka.
- Chat publik memakai bingkai avatar kosmetik v2 pengirim: `nn_chat_list` mengirim kolom `cf` (id bingkai terpasang, `supabase/nn-chat-cosmetic-frame.sql`), aplikasi memuat item per id sekali (`Cosmetics.ensureItems` / `itemCache`). Tanpa `cf` → bingkai lama.
- Halaman komik dimuat dengan urutan yang sama seperti Ninokuu: langsung dengan cara yang terbukti per host (`KomikImg.prefersNoRef/learn`) → langsung cara satunya (tanpa/dengan Referer; penanda `KomikImg.NO_REF_HEADER` dihormati `SourceHttp.imageClient`) → lewat proxy `ninokuu-api` (alamat `p` bertanda tangan dari respons "pages", cadangan terakhir, memakai egress). Galat menampilkan kode (HTTP 403/TLS/DNS/…) + host. Berlaku juga untuk unduhan chapter.
- Pencarian (Komik & Tontonan) disaring AND di aplikasi oleh `data/source/SearchFilter.kt` (murni, uji `SearchFilterTest`): semua kata kueri wajib ada di judul/judul alternatif/slug; frasa persis di atas. Dipasang di `KomikApi.browse` (kecuali `strict=false` untuk Backup BK) dan `SourceRegistry.searchIn/searchFiltered/searchGenres`. Halaman yang tersaring habis → tidak ada halaman berikutnya → pesan `SEARCH_EMPTY`.
- Cari Anime tidak bergantung pada satu sumber: sumber yang gagal (HTTP 403, Cloudflare, jaringan) dilewati, dan galat hanya dilempar ke layar bila semuanya gagal. Dengan kata kunci: `AnimeComplement.combineMany` / `orElse`; daftar satu jenis termasuk BD: `TypeCatalog`; tanda situs menolak: `SourceBlock`. Hanya NinoNime 4 yang punya katalog BD, sumber lain dicari lewat kata "BD" di judul. Sumber harus melempar galat saat situsnya tidak menjawab, jangan mengembalikan daftar kosong.
- NinoNime VIP (playcdn): `/verify` hanya memberi `fileUrl` satu resolusi (1080p); master/varian lain tidak ada (dicek 2026-12-19: master/index/playlist & folder saudara 404, 360–1080.m3u8 berisi segmen 1080p yang sama). `fileUrl` diputar apa adanya, tanpa probe tambahan, supaya video cepat mulai. Lembar "Pilih Resolusi" membaca trek dinamis (`readQualities` dari `currentTracks`), pilihan = `TrackSelectionOverride`.

### EXP, login harian, rekap (satu EXP dengan Ninokuu)
- SQL `supabase/nn-exp.sql` (jalankan setelah nn-profil.sql): nn_watch_tick (+5 EXP/menit putar nyata, maks 60 menit/hari), nn_episode_done (+10 EXP +2 koin, sekali/episode, maks 20/hari, wajib ≥3 menit ditonton), nn_ep_like (+3 EXP, sekali/episode, maks 30/hari), nn_exp_today, nn_recap('week'|'month'|'year'). Semua EXP masuk `profiles.exp` + `exp_log` milik Ninokuu.
- Login harian & streak = `claim_daily()` / `daily_status()` Ninokuu (tabel `streaks`): satu klaim per hari per akun untuk kedua aplikasi. Popup: `DailyLogin.kt` (otomatis saat belum diklaim & tepat setelah 00.00 WIB). Klaim juga mengambil bonus koin harian (nn_coin_daily).
- Menonton tanpa internet (Unduhan) atau gagal kirim: `WatchExp` tetap satu-satunya penghitung, lalu `data/ExpSync.kt` memilih kirim langsung atau simpan ke `data/ExpQueue.kt` (murni Kotlin, per akun, `exp_queue_<uid>`). Dikirim saat jaringan kembali, aplikasi dibuka, akun masuk, atau menit berikutnya lewat `nn_watch_offline` (SQL `supabase/nn-exp-offline.sql`), lalu "selesai" lewat `nn_episode_done`. Paket yang pernah dikirim (`sent`) TIDAK boleh ditambah menit atau diganti id-nya: itulah pencegah dobel saat balasan server hilang. Batas 90 menit dihitung pada hari menontonnya, paling lama 7 hari ke belakang. Bila SQL belum dijalankan antrean hanya menunggu. Jangan memakai "jaringan lolos uji" (VALIDATED) sebagai syarat kirim langsung.
- Aplikasi: `data/Exp.kt`, pelacak menit di `ui/player/WatchExp.kt` (embed WebView & 18+ tidak dihitung), like + komentar di pemutar `ui/player/PlayerSocial.kt` (komentar = ruang yang sama dengan Info anime), halaman `ui/screens/LevelPage.kt` (Ringkasan · Riwayat · Rekap · Tangga).

### Performa efek (wajib diikuti)
- Semua efek Sovereign memakai satu jam bersama `FxClock` (~25 fps, `ui/screens/FxClock.kt`). Detak hanya dibaca di dalam lambda gambar lewat `fxTick(t, LocalFxOn.current)` → gambar ulang, bukan recompose. Jangan menambah `rememberInfiniteTransition` per elemen.
- Daftar kartu di kolom yang digulir (Store, Bingkai, Tangga) dibungkus `FxWhenVisible { }` supaya efek berhenti saat di luar layar.

### Panel developer: tab Ninokuu & Database (SQL `supabase/nn-dev-ninokuu.sql`)
- Tab **Ninokuu**: domain utama, alamat API (Komiku: hanya dipakai server), domain sampul (Komiku), dan cara ambil data (Otomatis / Langsung dari HP / Lewat server) per sumber komik. "Uji" memeriksa domainnya, dan untuk Kiryuu serta Komiku juga apakah itu benar situs bacanya (`KomikApi.probe`; sama dengan tab Domain, komponennya di `ui/screens/DevDomain.kt`), "Uji isi" membaca katalog sampai gambar chapter (`KomikApi.check`).
  Ditulis ke baris `sources` di `app_config` (sama dengan Panel developer Ninokuu PWA) lewat RPC `nn_source_config_set`; dibaca `data/komik/KomikSourceConfig.kt`
  (salinan di HP, segarkan ≤ 6 jam, 2 menit bila sumbernya gagal). Menyimpan dari panel Ninokuu PWA (`set_source_config`) menghapus kolom `cover` sumber itu.
- Tab **Database**: ukuran DB vs 500 MB, tabel terbesar, Storage, dan pembersihan data tidak penting (`nn_dev_db`, `nn_dev_clean`, daftar putih jenis; tiap hapus dicatat di `admin_audit_logs`).
- File yang sama juga berisi `nn_user_recent_read` (tab Bacaan di profil orang lain).

