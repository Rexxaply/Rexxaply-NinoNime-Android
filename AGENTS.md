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
- Server web Tap2Play hanya cadangan: paling banyak 3 (`Tap2PlayParser.embedServers`, Vip dan KeepFast dulu), dan dibuang begitu ada satu server langsung dari sumber mana pun (`DramaPriority.dropSpareWeb`; di lembar Server `spareWebServers`, karena server langsungnya bisa menyusul).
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
- Sampul kosong atau gagal dimuat dipinjam dari sumber lain dengan urutan IDLIX, Tap2Play, MovieBox, KissKH, VIP, VIP Series: `DramaCovers` (latar belakang, pola `posterUpdates` Samehadaku) dengan aturan dan ingatan di `DramaCoverFinder` (uji `DramaCoverFinderTest`). Di layar pakai `uprightCover(a)` atau `watchCover(e)`, jangan `a.cover` langsung.

## Mode Baca (Ninokuu di dalam NinoNime): gerbang `KomikConfig.RELEASED` (JANGAN DILUPAKAN saat merge)
- Saklarnya `KomikConfig.RELEASED` (`data/komik/KomikConfig.kt`) = **`true`** sejak v2.0.0 (dirilis atas izin Reza). Jangan diubah lagi tanpa izin Reza.
- Build `dev` (`BuildConfig.DEV`): Mode Baca penuh. Build `main` dengan `RELEASED=false`: tombol "Beralih ke Ninokuu" hanya memunculkan dialog "Segera hadir" (tanpa splash, tanpa layar komik),
  `AppMode` dipaksa Tonton, dan rute `k-*` diblokir (dialihkan ke Beranda Tonton). Logikanya murni di `KomikGate` (uji: `KomikGateTest`).
- Bila `RELEASED` diset `false` lagi: build `main` kembali menampilkan "Segera hadir".
- Domain: utama `ninokuu.id` sejak 25 Desember 2026, `ninokuu.site` tetap dikenali sampai habis (14 November 2027). Jangan menulis domain langsung di kode; pakai `data/OwnDomain.kt` dan `StickerConfig.key` / `MusicConfig.key`. Aturan server: `supabase/nn-domain-baru.sql` (jangan menjalankan ulang SQL lama yang disebut di kepalanya). Pengalih alamat lama: `cloudflare/alih-domain`. `NOTIFY_URL` di `tools/fcm-notify.mjs` sengaja masih domain lama karena aplikasi main 2.1.2 ke bawah hanya mau membuka host itu.
- Sampul HP mengikuti PC dan semuanya ada di `ui/cover/`: gambar utuh 2:3 (`WholeCover.kt`), lencana dan pita jenis (`CoverMarks.kt`), kartu biasa (`PosterItem`, `ComicItem`), rak Tamat/Movie/Drama/Donghua (`StackCard`, `TicketCard`, `CinemaRow`, `Showcase`). **Favorit komik juga dikecualikan (permintaan Reza):** sampulnya dipotong memenuhi kartu tanpa latar buram (`ui/komik/LibCover.kt`), lencananya NEW UPDATE di kiri atas serta Terbaru dan Dibaca di kiri bawah, jenis komik ditulis di bawah judul; jangan diganti `ComicItem` atau `TypeRibbon`. **Pengecualian dari Reza: banner, Top 10, dan New Update (kedua mode) tetap memakai desain lamanya** (`GridItem`, `CatCard` dengan `from = "list"`, `KomikCard`). Sampul tegak Komiku dicari `data/komik/KomikUpright.kt`.
- Tablet boleh miring di kedua mode (`ui/common/OrientationPolicy.kt`), HP selalu tegak. Susunan miring Ninokuu hanya berlaku bila `isWideWindow()`; tegak = desain HP. Kepala Info komik `KomikDetailWide.kt`, bilah pembaca `ReaderDock.kt`, pasangan halaman Slide `data/komik/PageSpread.kt` (uji `PageSpreadTest`), rak Beranda `KomikShelf.kt` (tiap rak baru memuat saat hampir terlihat).
- Pembaca komik mode Scroll menyambung antar-chapter dan hanya bertambah ke bawah. Hitungannya murni di `data/komik/ReaderStrip.kt` (uji `ReaderStripTest`): `ReaderStrip` untuk baris, posisi, dan kapan chapter berikutnya diambil; `ReaderGuard` untuk tanda terbaca, riwayat, dan EXP yang hanya sekali per chapter. Pemuatnya `ui/komik/ReaderChain.kt`, kartu pembatas `ChapterDivider.kt`. Di `KomikReaderScreen`, `startId` = awal gulungan dan `chId` = chapter yang terlihat: yang harus bertahan saat melewati pembatas dikunci `runKey`, bukan `chId`. Chapter yang baru disiapkan tidak boleh dicatat apa pun. Slide dan 18+ tetap satu chapter (`EndOfChapter`, `Lanjut otomatis`).
- Reaksi 5 emote dan komentar per chapter komik: `supabase/nn-chapter-sosial.sql`, `data/komik/ChapterSocial.kt`, `ChapterReact.kt` (murni, uji `ChapterReactTest`), halaman `ui/komik/ChapterComments.kt`. Kuncinya sumber + id komik + nomor chapter (sama dengan `likes.chapter`), bukan alamat chapter. Tabelnya terpisah dari `nn_comments` karena Diskusi, Recap, dan aktivitas profil menganggap isinya anime. Tidak ada untuk berkas di HP dan 18+.
- Tautan chapter: `https://ninokuu.id/c/<kode>` (8–10 huruf/angka, `data/komik/ChapterShare.kt`, `supabase/nn-chapter-share.sql`); bila server tidak menjawab dalam 4 detik dipakai token AES (≥16 huruf, `ComicLink.kt`, murni, uji `ComicLinkTest`). Dua bentuk itu dibedakan dari panjangnya saja, jadi token tidak boleh lebih pendek dari 16 dan kode tidak boleh lebih dari 10. Siapa pun bisa membuat keduanya: isinya selalu lewat `ComicLink.target` (id komik wajib slug, id chapter hanya dicocokkan dengan daftar chapter, 18+ dan berkas HP ditolak). `SEED` dan `CODES` jangan diganti, karena mematikan tautan lama; `ComicLinkTest` memegang satu token tetap untuk menjaganya. Diterima `MainActivity.takePush` → `PushOpen.chapterCode` / `chapter` (menunggu login) → `KomikResume.stageLink`, yang tidak pernah jatuh ke chapter lain. Halaman webnya `docs/ninokuu-id/`, terpasang di repo `ninokuu-site`; pratinjau WhatsApp butuh `cloudflare/tautan-chapter/`.
- Tautan halaman Info: `https://ninokuu.id/i/<kode>` untuk Komik, Anime, Donghua, Drama & Film, dan Segera Tayang (`data/TitleLink.kt` murni, uji `TitleLinkTest`; `data/TitleShare.kt`; `supabase/nn-title-share.sql`). Terpisah dari `/c/`, tetapi kuota hariannya sama. Tidak ada token cadangan: server tidak menjawab = pesan galat. Isi dari server selalu lewat `TitleLink.target` (nomor judul harus cocok dengan kuncinya; 18+, `local`, dan sumber asing ditolak); daftar sumber di SQL harus ikut diubah bila `SourceRanges` bertambah, dan domain sampul baru ditambahkan ke tabel `title_share_hosts`. Judul dan poster pratinjau berasal dari pembagi, jadi kodenya per akun dan `cloudflare/tautan-chapter/` selalu meng-escape judulnya. Tujuannya dibuka App lewat `PushOpen.titleCode` → `title`.
- Rak Beranda HP tegak (`phoneLayout()`) punya susunan sendiri di `ui/cover/PhoneLayouts.kt` (Anime = panggung satu poster besar dengan sampul bersih, dipakai di semua layar; Donghua = Bento, Movie = Spotlight, Tamat = daftar bernomor), dipetakan di `ui/screens/PhoneShelves.kt`. Beranda Ninokuu sengaja lebih simpel (permintaan Reza, 31 Des 2026) dan sama di HP, tablet, dan PC: `ui/komik/HomeShelves.kt` berisi New Update dan Paling banyak dibaca (daftar tiga baris per lembar), Koleksi (satu kisi, jenisnya dipilih lewat tombol), serta Pilihan terbaik, Mirip bacaanmu, Sudah tamat, dan Genre hari ini (baris sampul), sampulnya bersih tanpa pita dan lencana; banner dan Top 10 tidak ikut berubah. Chapter terbaru dan genrenya dari `KomikItem.chapter`/`genres`, dilengkapi `KomikFacts` untuk sumber yang daftarnya tidak memuatnya. Isi rak tambahannya `data/komik/KomikHomeFeed.kt`, pembagiannya `data/komik/KomikPicks.kt` (murni, uji `KomikPicksTest`; keduanya dipakai PC): Paling banyak dibaca melanjutkan Top 10 dari peringkat 11 dan Pilihan terbaik diambil dari sisanya, jadi tidak dobel. Peringkatnya milik sumber, bukan dari `read_log`: pembaca aplikasinya masih terlalu sedikit dan akan membocorkan bacaan orang. Halaman Info di HP: satu tombol utama + `InfoActionRow` + `PlainSynopsis` (`ui/screens/InfoActions.kt`); tablet tetap `SaveBar`/`Synopsis`.
- Info komik dari Beranda Ninokuu memudar sambil membesar sedikit (`comicIn`/`comicOut` di `MainActivity.kt`); dari tempat lain masuk dengan geseran. Animasi buku membuka sudah dihapus atas permintaan Reza (31 Des 2026), jangan dikembalikan.
- `WebView` di dalam `AndroidView` wajib diberi `layoutParams` MATCH_PARENT. Tanpa itu tinggi halamannya dihitung 0, jadi isi ber-`height:100%` tidak terlihat (kotak hitam). Halaman trailer: `data/TrailerPage.kt` (murni, uji `TrailerPageTest`), pemutarnya `ui/player/TrailerFrame.kt`.
- Segera Tayang: `data/SoonStore.kt` (AniList, cadangan Tenrai; API publik Jikan tutup 1 Oktober 2026), logika murni `data/SoonLogic.kt` (uji `SoonLogicTest`), halaman `ui/screens/SoonDetail.kt`. Id-nya nomor MyAnimeList dengan `sourceId = SRC_SOON` ("mal"), dan TIDAK boleh dikirim ke `SourceRegistry`. Setelah ditemukan di sumber streaming (`SoonStore.find`, disaring `SoonLogic.plausible`), halamannya berganti menjadi versi tetap dan simpanannya dipindahkan. Loncengnya alarm di HP (`data/SoonReminder.kt`), bukan `nn_saved.notify`, karena bot tidak mengenal id ini.
- Halaman genre terpisah dari tab Pencarian. Komik: rute `k-genre/<ref>` (`KomikGenreScreen`), dengan `KomikSearchBox` sendiri per kunjungan (`KomikVisits`); jangan membaca atau menulis `KomikSearchState` (isi tab Pencarian) dari halaman lain. Anime: rute `cat/...` (`CategoryScreen`), ingatannya juga per kunjungan (`CatStore`); chip Info di luar Genre Pilihan dan Donghua memakai kind `tag` / `tag-donghua` (`GenreLogic`). Rute baru tanpa bilah bawah wajib ditambahkan ke `isInner` di `MainActivity`.
- Data komik: jalurnya dipilih `KomikApi.route`. BacaKomik lewat Edge Function `ninokuu-api`; Komiku, Kiryuu, dan WestManga lewat jaringan HP dengan cadangan server; Shinigami hanya HP. Gambar langsung dari situs asal (tidak lewat Supabase). Domain semua sumber dibaca dari baris `sources` (`KomikSourceConfig`); bila satu permintaan gagal, termasuk 404/410, `KomikSourceConfig.retry` memuat ulang domainnya (paling sering 2 menit sekali) dan mencoba sekali lagi bila sudah diganti. Jangan menulis domain langsung di sumbernya.
- Kiryuu: situs bacanya `v8.kiryuu.to` (WordPress, pembaca murni `KiryuuParser`, uji `KiryuuParserTest`). `kiryuu.io` hanya portal (alamat baca terbaru di `kiryuu.io/domain/`) dan `kiryuu.net` tutup; keduanya dialihkan `KiryuuParser.site`. Id komik = slug atau nomor WordPress (koleksi lama), id chapter SENGAJA tetap `https://kiryuu.net/manga/<slug>/chapter/<nomor>` (`KiryuuParser.canon`) supaya tanda baca tidak putus saat domain berganti; jangan diganti. Aturannya sama dengan server `ninokuu-api` ≥ 1.9.8: ubah keduanya bersama. Gambar chapter ada di `section[data-image-data]` yang bersarang di section lain, dan chapter lama tidak punya teks alt.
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
  versionCode = 1000 + nomor build (selalu lebih besar dari APK lama). Nomor build = nomor run Actions + variabel repo `BUILD_OFFSET` (`.github/nomor-build.sh`), wajib diisi bila repo dibuat baru atau berganti nama.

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
7. Peringatan pembaruan APK ✅ (`data/Updater.kt` + `update.json` di rilis, bilah di Beranda dan bilah 10 detik di pemutar `ui/common/UpdateBar.kt` dengan aturan `data/UpdateNotice.kt`, layar unduh/pasang `ui/common/UpdateDialog.kt`, catatan versi `ui/common/WhatsNew.kt`)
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
   - Tombol Tonton/Baca di banner (Beranda anime, Drama & Film, Beranda komik) langsung membuka pemutar atau pembaca, lalu memuat di dalamnya; jangan mengambil daftar episode atau chapter dulu di Beranda. Anime dan Drama lewat `PlayerHost.openFirst` (selama `picking`, `episode` masih 0: tulisan episode pakai `pickText`, sedangkan like, unduh, dan komentar disembunyikan), komik lewat `readComic` dan `KomikResume`. Ketiganya melanjutkan dari riwayat.
   - HP banner Beranda: `ui/common/BannerMotion.kt` (animasi menunggu sampul `BannerArt`/`BannerLoading`, dan kemunculan `BannerEntry` yang hanya diputar saat pertama dibuka atau pindah NinoNime/Ninokuu).
   - Kolom cari memakai `ReleaseFocusWithKeyboard` (keyboard ditutup = fokus dan kursor padam) dan `TypingHint` (judul contoh yang diketik bergantian, aturan `data/SearchHints.kt`); keduanya di `ui/common/TypingHint.kt`.
   - Ikon membaca selalu `KomikIcons.READ` (buku terbuka); jangan `book` atau `play`. Rinciannya di PRD.md bagian 7.
   - Gacha di Beranda: alurnya `ui/common/GachaFlow.kt`, tulisannya `ui/common/GachaCard.kt` (PC `desktop/.../ui/gacha/`), gambarnya `ui/common/GachaStage.kt` dengan rumus gerak `data/GachaMotion.kt`, aturan undian `data/GachaLogic.kt`, permintaannya `data/GachaDraw.kt` (semuanya dipakai juga oleh PC, kecuali `GachaCard`), isinya `ui/screens/AnimeGacha.kt` dan `ui/komik/KomikGacha.kt`. Gacha Drama & Film ada di Hub Drama (`DramaGacha`). Genre paling banyak dua dan harus cocok keduanya (`ui/common/GenreSheet.kt`, dipakai juga oleh Cari). Cara mengocok (`Mix`) dan mengambil (`Take`) selalu berganti. Permintaan ke sumber hanya saat "Acak" ditekan; 18+ tidak pernah ikut.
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
- Latar Chat Publik: gambarnya rumus murni `data/ChatWall.kt` (`ChatWall` = daftar pilihan, `ChatWallArt.back` diam dan `front` bergerak), ditampilkan `ui/common/ChatWallView.kt` (`ChatWallpaper`, pilihan di `ChatWalls`, kunci `chat_wall` di `SettingsSync`). Dipakai bersama HP (`ChatWallSheet`) dan PC (`ui/chat/ChatLook.kt`), jadi harus sama di `dev` dan `desktop`. Bawaannya Coretan anime; `id` jangan diganti. Menambah latar = satu baris di `ChatWall` dan satu fungsi gambar.
- Bubble chat (`ChatFrame.kt`, `Modifier.chatFrame`): isi gradien warna rank (`Sov.theme`) + `sov_cx_rN` (partikel, menutup) + `sov_cf_rN` (bingkai 9-slice melar) + `sov_co_rN` (ornamen tetap). Rank 1–3 hanya bingkai tipis.
- Label rank (`RankPlate.kt`): `sov_lb_rN` 3-slice, teks digambar Compose.
- Bake ulang: `tools/sovereign` (engine2.js = mesin Canvas; `bake.py` avatar, `bake4.py` bubble/label; harness*.html). Jalur kerja di `/tmp/sov`; keluaran disalin ke `res/raw`. Tema spesial hanya avatar; bubble chat mengikuti rank.
- Katalog toko: `supabase/nn-frame-sovereign.sql` (hapus 6 bingkai lama + isi 20 baru; harga usulan). Android < 9 memakai cincin polos berwarna rank.

### Chat dan komentar di PC
- Aturan susunan chat (hari, rentetan, @ # /, sebutan) ada di `data/ChatFlow.kt`, warna dan ukuran bubble di `ui/screens/SovTheme.kt`; keduanya dipakai HP dan PC. Datanya `Chat`, `Social`, `Stickers`, `ChatPresence` milik HP apa adanya, tanpa SQL baru.
- PC: logika di `desktop/.../social/` (`Talk` = panel yang terbuka, `ChatRoom`, `ChatDraft`, `CommentRoom`, `Photos`), tampilan di `ui/chat/`, `ui/comment/`, `ui/notice/`, komponen bersama `ui/talk/`. Panel chat dipasang di `shell/ChatDock.kt`: di jendela ≥1100 dp halamannya menyempit, di bawah itu panelnya menutupi halaman.
- Chat di PC hanya memeriksa pesan baru selama panelnya terbuka: 4 detik saat jendelanya dipakai, 30 detik saat ditinggal. Angka belum dibaca tiap 60 detik (`SocialPulse`). Pesan dianggap dibaca hanya bila jendelanya sedang dipakai.
- Kolom tulis memakai `TalkBar`; selama aktif `InputKind.leave` terisi supaya huruf tidak dianggap pintasan pemutar. Gambar bergerak yang dipakai banyak baris (bingkai, bubble) lewat `rememberShared`, bukan `rememberMotion`.

### Stiker dan GIPHY (Chat Publik, komentar anime/episode/chapter, Diskusi)
- Satu pemilih untuk semuanya: HP `StickerPanel` (`ChatStickers.kt`, tab GIPHY di `GiphyUi.kt`), PC `StickerTray` + `GiphyTray`. Kolom komentar memanggilnya lewat `onSticker` di `CommentComposer` / `CommentField`. Stiker dikirim sendiri, tanpa teks dan foto.
- GIPHY dipanggil LANGSUNG dari aplikasi (`data/Giphy.kt`, aturan murni `data/GiphyRules.kt`, uji `GiphyRulesTest`), dipakai HP dan PC. Syarat GIPHY: tanpa perantara, tanpa cache di server maupun disk, alamat tidak diubah, "Powered by GIPHY" selalu tampil. Jadi jangan memindahkan pencariannya ke Worker dan jangan memuat gambarnya lewat Coil biasa (pakai `GiphyImage`).
- Kuncinya secret `GIPHY_API_KEY` di Worker stiker, diserahkan `GET /giphy/key` hanya ke akun ber-keypass dan hanya dipegang di memori. Kunci gratis 100 panggilan per jam untuk semua pengguna: jeda ketik 700 ms, trending baru dimuat saat tabnya dibuka, dan jatah habis ditulis sebagai pesan biasa.
- Kunci stiker di database = nama berkas `u/...` atau alamat GIPHY ukuran kecil. Aturannya ada di dua tempat dan harus sama: `GiphyRules.MEDIA` dan `nn_giphy_ok` (`supabase/nn-stiker-giphy.sql`; diuji). `nn_media_used` melewati alamat GIPHY dan ikut membaca stiker di komentar.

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
- PC `desktop/.../ui/profile/`: `ProfileWindow` (dari kartu di halaman Akun) dan `ProfileSheet` (pratinjau Edit Profile).
- Top Leaderboard HP/tablet `ui/screens/leader/`: `LeaderScreen` (halaman; tablet landscape dua kolom: panggung kiri, daftar kanan), `Podium` (`BigThree`: langsung di latar halaman, tanpa kartu, balok, atau nameplate; urutannya nama, `Lv.`, label rank berlambang, EXP), `MineBar` (peringkat sendiri + `LeaderRules.mineLine`), `HomeCards` (kartu Beranda NinoNime & Ninokuu: `BigThree` ukuran `PodiumSize.Card` + peringkat 4 ke bawah; HP bergeser antar periode, layar lebar dua kolom). Hiasan latar `Spotlight.kt` + `Ornaments.kt` dan tulisan `RankTag.kt` (`RankChip`, `LevelText`, `FitText`) DIPAKAI BERSAMA PC lewat `desktop/bersama.txt`: ubah di `dev`, lalu salin sama persis ke `desktop`, dan jangan memakai apa pun yang hanya ada di Android. 50 besar (`LeaderRules.MAX`); bingkai foto bergerak di semua peringkat (Reza, 30 Des 2026). Baris daftar = `MemberRow` di `TopLeader.kt`, dipakai juga pratinjau Dekorasi. Nameplate tidak digelapkan; keterbacaan teks memakai `onPlate()` dan alas gelap kecil di belakang EXP.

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

