# NinoNime Android: PRD handoff

Dokumen ringkas untuk tahap berikutnya: **integrasi sumber asli** dan **audit keamanan**.
Status: tahap fondasi 0-7, Sosial, Tablet, Store, dan Top Up Koin sudah selesai di cabang `dev`. `main` belum dibuat (rilis global pertama = "update" pertama).
Aturan kerja ada di `AGENTS.md` (jangan commit/push sebelum "kirim" → `dev`, "send" → `desktop`, atau "update" → `main`, jangan menulis ke DB dari agen, SQL dijalankan Reza).

---

## 1. Ringkasan fitur dan navigasi

Aplikasi satu aktivitas (`NinoActivity` di `MainActivity.kt`) dengan 5 tab (`ui/nav/BottomBar.kt`, `enum Tab`): Beranda, Jadwal, Cari, Favorit, Akun. Belum masuk = `AuthScreen`; sudah masuk tanpa keypass = `GateScreen` di semua tab kecuali Akun.

| Area | Perilaku |
|---|---|
| Beranda (`HomeScreen`, `HomeSections`) | Salam, rak Hot, New Update Anime, Donghua, Tamat dan Movie (campuran Anime + Donghua selang-seling), genre, komentar/diskusi terbaru, Terakhir Ditonton. **Folder 18+** hanya tampil bila `MatureMode.show` menyala; isinya kartu dengan efek blur (`Modifier.matureBlur`, `blur(18.dp)`) bagi item `veiled()`. Buka folder lewat `MatureMode.gate` (konfirmasi usia). |
| Jadwal (`JadwalScreen`, `data/Schedule.kt`) | Lini masa seminggu dalam **WIB** (indeks 0 = Minggu .. 6, plus `DITUNDA = 7`). Status per judul: `AirState` ONGOING / DITUNDA / TAMAT / OTHER. Jam tayang JST dikonversi ke WIB (hari bisa bergeser). Ada hitung mundur ke tayang berikutnya dan tab "Tersimpan". |
| Pencarian (`CariScreen`) | Terpisah dari Beranda, per section kategori dengan saringan jenis (TV/Movie/OVA/ONA/Special). 18+ tidak ikut di sini; punya pencarian sendiri di Folder 18+. Hasil teratas tampil besar ("Paling cocok"), sisanya grid atau daftar; kata yang terakhir dicari disimpan di HP. Saringan yang dipakai terlihat di luar dan bisa dilepas satu per satu atau sekaligus lewat tombol Reset. Pencarian Ninokuu sesusunan, dengan tombol Baca di hasil teratas. |
| Radio anime (`RadioScreen`, kartu `RadioHomeSection` di Beranda) | Lagu opening dan ending disambung terus, tetap jalan saat layar mati, dengan kontrol di notifikasi dan layar kunci. Stasiun: Untukmu, Campuran, Opening, Ending, 2020-an, 2010-an, Nostalgia, Disukai. Timer berhenti 15, 30, atau 60 menit. |
| Favorit (`FavoritScreen`, `RiwayatPane`) | Koleksi (simpanan server `nn_saved`, salinan lokal `LibraryDisk`, kolom cari) dan Riwayat (`WatchHistory`). |
| Akun (`AkunScreen`, `AkunPages`) | Profil, level/rank, Store (bingkai, bubble, nameplate), Top Up, sakelar 18+, cadangan `.json`, Tentang/Update. |
| Tablet (`ui/screens/TwoPane.kt`) | `isWideWindow()` = lebar >= 840dp dan tinggi >= 480dp: dua panel (daftar kiri, Info/detail kanan, `PaneStore.sel[route]`). `isTablet()` (lebar terkecil >= 600dp) membuka rotasi layar dan bilah samping (`SideRail`). Bilah bawah hilang saat panel kanan terbuka. |
| Update APK (`data/Updater.kt`, `ui/common/UpdateDialog.kt`, `WhatsNew.kt`) | Cek rilis GitHub tiap 5 menit selagi terbuka. Utama: `https://github.com/<REPO>/releases/download/<tag>/update.json` (`version`, `notes[]`, maks 10 catatan); cadangan: API GitHub `releases/tags/<tag>`. Tag: `apk-dev` (dev) atau `apk-terbaru` (main). Popup update dan catatan versi memakai dialog `NnAlert` (gaya NinoNime v2). |

Build dan rilis: lihat `AGENTS.md` dan `.github/workflows/apk.yml`. `dev` = `com.ninonime.dev`, `main` = `com.ninonime.app`. FCM: `gradle.properties` berisi App ID `com.ninonime.dev`; build `main` memakai App ID `com.ninonime.app` yang tertanam di `apk.yml` (dapat ditimpa variabel/secret repo `FCM_APP_ID_MAIN`, dan `FCM_API_KEY_MAIN` bila beda).

---

## 2. Kontrak `data/source/`

Package `com.ninonime.app.data.source`. Layar **tidak** memanggil sumber langsung; semuanya lewat `SourceRegistry`.

### 2.1 `VideoStream` dan `ContentDetail`

```kotlin
data class VideoStream(
    val serverName: String, val quality: String, val url: String,
    val headers: Map<String, String> = emptyMap(), val isEmbed: Boolean = false,
)
data class ContentDetail(val anime: Anime, val episodes: List<EpInfo>)
```

`isEmbed = false`: alamat media langsung (MP4/HLS/DASH) untuk ExoPlayer, `headers` diteruskan ke tiap permintaan. `isEmbed = true`: halaman pemutar web untuk WebView terkunci, `headers` ikut di `loadUrl`.

### 2.2 `VideoSource`

```kotlin
interface VideoSource {
    val sourceId: String
    val name: String
    val category: ContentCategory            // ANIME | DONGHUA | MATURE
    val aliases: Set<String> get() = emptySet()

    // inti (wajib)
    suspend fun getHot(): List<Anime>
    suspend fun getLatest(page: Int = 1): List<Anime>
    suspend fun getCompleted(page: Int = 1): List<Anime>
    suspend fun getMovies(page: Int = 1): List<Anime>
    suspend fun getByGenre(genre: String, page: Int = 1): List<Anime>
    suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>>
    suspend fun search(query: String, page: Int = 1): List<Anime>
    suspend fun getDetail(sourceKey: String): ContentDetail
    suspend fun getStreams(episodeKey: String): List<VideoStream>

    // bawaan, boleh ditimpa
    suspend fun latestPage(page: Int): AnimePage
    suspend fun shelf(): List<Anime>                                  // 10 teratas
    suspend fun browse(b: Browse, page: Int): AnimePage               // kind: end | movie | genre | lainnya = latest
    suspend fun searchPage(query: String, type: String, page: Int): AnimePage
    suspend fun scheduleWeek(force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit): Map<Int, List<ScheduleItem>>
    suspend fun getInfo(sourceKey: String): Anime                     // = getDetail().anime
    suspend fun getEpisodes(sourceKey: String): List<EpInfo>          // = getDetail().episodes
    suspend fun episodeThumbs(sourceKey: String): Map<Int, String>    // nomor -> URL; kosong = pakai sampul
    suspend fun related(sourceKey: String): List<Anime>

    companion object { fun dayOf(wib: Int): DayOfWeek; fun wibOf(d: DayOfWeek): Int }
}
```

Aturan: sumber bertanggung jawab atas utas jaringannya (pakai `SourceHttp`); item hasil sumber **wajib** mengisi `Anime.sourceId` (dan `Anime.sourceKey` bila kunci bukan `id`).

### 2.3 `SourceRegistry` (pintu tunggal)

`object SourceRegistry` memegang `private val sources = listOf(DemoAnimeSource, DemoDonghuaSource, DemoMatureSource)`. **Menambah penyedia = kelas `VideoSource` baru di folder ini + daftarkan di `sources`** (atau ganti sumber demo kategori itu); layar tidak diubah.

Resolusi: `forCategory(cat)`, `byId(id)` (cocok `sourceId` atau `aliases`), `of(anime)` (menurut `sourceId`, lalu kategori). API untuk layar: `hot`, `season(page)`, `donghuaLatest`, `matureLatest`, `shelf(kind)`, `browse`, `searchIn(cat,q,type,page)`, `matureSearch`, `scheduleWeek(src,...)`, `info(id,cat,sourceId,sourceKey)`, `episodes`, `thumbs`, `related`, `streams(a, n, info)`.
`streams` mengurutkan stream langsung (ExoPlayer) sebelum embed. `episodeKey(a, n, info)` = `EpInfo.key` bila ada, kalau tidak dibentuk dari kunci judul.

### 2.4 `SourceHttp`

Satu `OkHttpClient` untuk seluruh lapisan sumber **dan** pemutar (`OkHttpDataSource`). DNS lewat **DoH Cloudflare** (`https://cloudflare-dns.com/dns-query`, bootstrap 1.1.1.1 dan 1.0.0.1, tanpa IPv6, tanpa alamat privat), kembali ke DNS sistem bila DoH gagal. Timeout: connect 15 dtk, read 30 dtk, write 20 dtk, call 60 dtk; ikuti redirect. Helper: `get(url, headers)` (galat `ApiError` bila bukan 2xx), `doc(url, headers)` (Jsoup). `UA` seragam (Chrome Android).

### 2.5 `AnimeApi` (`data/Anime.kt`)

Mesin katalog Jikan/MyAnimeList + cache (memori dan `jikan_cache` SharedPreferences, buang > 2 hari) dengan pembatas laju (`Mutex`). Dipakai **oleh sumber Anime**, bukan oleh layar. Mode `BuildConfig.DEMO_DATA` memakai data contoh offline. Sumber demo (`DemoSources.kt`) memakai stream uji Big Buck Bunny (CC BY 3.0).

### 2.6 `sourceId` + `sourceKey` vs `id: Int`

| Field | Peran |
|---|---|
| `Anime.id: Int` | Kunci **internal NinoNime**: Komentar, Diskusi, Notifikasi, `nn_saved`, `WatchHistory`, `MatureLib`, EXP. Harus stabil per judul. (Anime Jikan: id MAL; demo: 900001+ anime, 910001+ donghua, 920001+ 18+.) |
| `Anime.sourceId: String` | Id penyedia (`jikan`, `demo`, `demo-donghua`, `demo-mature`, ...). Dipakai `SourceRegistry.byId`. |
| `Anime.sourceKey: String` | Kunci item di **sumber eksternal** (slug/URL); kosong = pakai `id.toString()` (`SourceRegistry.keyOf`). |
| `EpInfo.key` | Kunci episode untuk `getStreams(episodeKey)`. |

Konsekuensi untuk sumber asli: sumber yang kuncinya bukan angka harus memetakan setiap judul ke `id: Int` stabil (mis. hash tetap atau id MAL bila ada), karena `id` menjadi kunci komentar dan simpanan lintas sumber. `sourceId` dan `sourceKey` disimpan ke server (`nn_save_anime`, kolom `source_id`, `source_key`) supaya Favorit membuka sumber yang benar dan bot bisa mengecek episode asli.

---

## 3. Pemutar dan Riwayat

`ui/player/`: `PlayerHost` (keadaan global + ExoPlayer), `PlayerOverlay` (UI), `PlayerControls`, `WebEmbed`, `Pip`, `PlayerSocial`, `WatchExp`.

- **Mode** (`PlayerHost.Mode`): HIDDEN, halaman/mini-player, layar penuh. Mini-player bisa digeser, disembunyikan di tepi, dan jeda bila PiP ditutup. Kunci layar (`locked`) di layar penuh; kendali muncul lagi dengan ketukan.
- **Stream langsung** (`isEmbed = false`): ExoPlayer (Media3) lewat `OkHttpDataSource` + `SourceHttp.client`; `headers` stream dikirim per permintaan. Pilihan server/kualitas di menu pemutar (`PlayerHost.play(i)`, `qualities`).
- **Stream embed** (`isEmbed = true`): `WebEmbed` memakai WebView terkunci. Aturan `EmbedGuard`: hanya http/https; skema lain (intent, file, content, javascript, market) diblokir; navigasi bingkai utama hanya tetap di domain embed (popup/redirect = iklan, diblokir); host iklan dikenal dijawab kosong; `window.open` ditolak; tanpa akses berkas/konten dan tanpa `@JavascriptInterface`; konten campuran ditolak. ExoPlayer dihentikan saat embed aktif.
- **Orientasi:** HP tegak; layar penuh memaksa landscape (`SENSOR_LANDSCAPE`); tablet (>= 600dp) boleh `FULL_USER`.
- **PiP** (`Pip.kt`): rasio 16:9; aksi mundur 5 dtk / jeda-putar / maju 5 dtk (hanya non-embed); auto-enter di API 31+ saat memutar. `MainActivity` memanggil `attach`, `onUserLeave`, `onModeChanged`.
- **Skip ending:** `inEnding` = 100 dtk terakhir, hanya non-embed dan durasi > 300 dtk (perkiraan; sumber tidak memberi penanda). `skipIntro` = +85 dtk.
- **Ketuk 2x:** kiri/kanan = -5 / +5 dtk (`PlayerHost.seekBy(+-5_000)`), dengan animasi sorot setengah layar.
- **Riwayat:** `WatchHistory.record(anime, episode, posMs, durMs, finished)` dipanggil saat memulai episode (posisi lanjut) dan berkala/akhir oleh `PlayerHost` (hanya non-embed dan durasi valid). Tersimpan per akun di SharedPreferences (`watch_<userId>`), ikut cadangan `.json` (`exportJson`/`importJson`). `WatchHistory.watched(animeId, ep)` menandai episode yang sudah ditonton di daftar.
- **EXP tonton** (`WatchExp`): tiap 60 dtk putar **nyata** (bukan jeda/buffer) memanggil `nn_watch_tick`; posisi >= 90% memanggil `nn_episode_done` sekali per episode (setelah >= 3 menit nyata). Batas harian dan anti-curang dijaga server (`nn-exp.sql`). **Tidak dihitung:** stream embed, konten MATURE, dan pengguna belum masuk. Tanpa internet atau gagal kirim: masuk antrean di HP (`ExpQueue`) lalu dikirim `ExpSync` lewat `nn_watch_offline` dengan batas yang sama.
- **`MatureLib`** (`data/Mature.kt`): Favorit dan Riwayat khusus 18+ **hanya di HP**, terpisah dari `nn_saved` dan `WatchHistory`; kunci `mature_lib_<userId>`, format `{ "f": [id], "h": [{id, at}] }`.

---

## 4. Isolasi Mode 18+ (`MATURE`)

- `MatureMode.show` = sakelar "Tampilkan Konten 18+" di Akun; disimpan di HP (`mature_show`), bawaan mati, **tidak pernah berubah sendiri**. Ditulis dengan `commit()` agar tidak hilang bila proses dimatikan.
- `MatureMode.confirmed` = konfirmasi usia untuk sesi berjalan; hanya di memori, kembali `false` saat aplikasi ditutup atau sakelar dimatikan. `gate(action)` menjalankan aksi bila sudah `confirmed`, kalau belum menampilkan dialog (`pending`); `accept()` / `cancel()`.
- **Penolakan total saat sakelar mati:** `SourceRegistry.allowed()` membuat `forCategory`, `byId`, dan `of` mengembalikan `null` untuk sumber MATURE; `matureLatest()` dan `matureSearch()` mengembalikan kosong **tanpa memanggil sumber**; `info`/`episodes`/`streams` melempar `ApiError("Konten 18+ sedang dimatikan.")`; `MatureMode.visible(a)` menyaring item MATURE di layar. Tidak ada permintaan jaringan ke sumber 18+.
- **Pemisahan data:** Favorit/Riwayat 18+ ada di `MatureLib` (lokal), **tidak** dikirim ke Supabase (`nn_saved` tidak dipakai) dan **tidak** ikut backup `.json`. EXP tonton tidak mencatat MATURE. Pencarian umum tidak memuat MATURE.
- Audit: pastikan sumber asli kategori MATURE tidak bocor lewat jalur lain (notifikasi bot, komentar/diskusi yang menampilkan judul/sampul, cache gambar, `AnimeCache`, Terakhir Ditonton).

---

## 5. Backend Supabase Cloud dan ekonomi

Server utama: **Supabase Cloud**, project `ocersqyrztzegwzjvvoh` (satu akun dengan Ninokuu). Tidak ada server cadangan (`FALLBACK_URL/KEY` kosong). Aplikasi hanya memanggil **RPC**; tabel tertutup untuk akses langsung. Semua file aman dijalankan ulang. Perubahan skema = file `.sql` yang dijalankan Reza; agen tidak menulis ke DB.

### 5.1 Urutan file `supabase/*.sql`

Prasyarat: `schema.sql` versi web NinoNime (`nn_keypass`, `nn_profiles`, `nn_admins`, `nn_is_admin()`).

1. `nn-social.sql` simpan, lonceng, notifikasi, komentar
2. `nn-chat.sql`, `nn-chat2.sql` chat publik, level/rank, stiker, tag
3. `nn-media.sql` foto chat/komentar (berkas di Cloudflare R2; DB hanya metadata)
4. `nn-discuss.sql`, `nn-komentar-rank.sql`, `nn-sticker-use.sql`, `nn-sticker-search.sql`
5. `nn-dev.sql`, `nn-dev-email.sql` panel developer
6. `nn-favorit.sql` kategori, sumber, keadaan tayang pada `nn_saved`
7. `nn-profil.sql` username, koin, bingkai; lalu `nn-username-kapital.sql`, `nn-username-baru.sql`
8. `nn-frame-pilih.sql`, `nn-frame-sovereign.sql`, `nn-frame-dev.sql` bingkai/Store
9. `nn-exp.sql` EXP, koin, like episode, rekap; `nn-koin-mudah.sql` ekonomi koin; `nn-exp-offline.sql` EXP menonton offline
10. `nn-push.sql` token FCM; `nn-episode-notif.sql`; `nn-bot-notif.sql` fungsi untuk Rexxa Bot
11. `nn-source-key.sql` kolom `source_key` pada `nn_saved` (jalankan sesudah `nn-favorit.sql` dan `nn-bot-notif.sql`)
12. `nn-topup.sql` (lama) -> `nn-trakteer-frame.sql` -> **`nn-topup-semua.sql`** (gabungan `nn-topup-2.sql` + `nn-topup-id.sql`; jalankan satu kali setelah `nn-trakteer-frame.sql`)

`nn-topup-2.sql` dan `nn-topup-id.sql` hanya dipakai bila ingin menjalankan terpisah; jangan keduanya plus `nn-topup-semua.sql`.

13. `nn-mature-access.sql` -> `nn-mature-bot.sql` (aktivasi 18+ lewat Rexxa Bot). **Bot wajib mengirim `p_wa` = nomor WhatsApp pengirim**; nomor dinormalisasi (62…), dicatat di `nn_mature_bot_log`, dikunci ke akun (`activated_wa`), maks. 3 akun per nomor, 5 gagal/jam = kunci 1 jam; semua kegagalan memakai satu pesan yang sama.

14. **Audit Pra-Launch (Batch 3)**, urutan jalan:
    1. `nn-login-guard.sql` (tabel `nn_login_log`, `nn_login_allowed`, `nn_login_record`; hanya `service_role`)
    2. `nn-reserve-hardening.sql` (`nn_reserve_username` TTL 15 menit, satu reservasi aktif per email, batas per email/IP, total 20000; `nn_claim_username` menerima reservasi s.d. 3 hari lewat TTL)
    3. `nn-mature-access.sql` lalu `nn-mature-bot.sql` (kolom `revoked_by_admin`; bot tidak bisa mengaktifkan ulang akun yang dicabut admin)
    4. `nn-media-guard.sql` lalu `nn-media.sql` (`nn_cover_clean` + tabel `nn_cover_hosts`; `nn_notify_gate` + tabel `nn_notif_pair`; `nn_comment_add`/`nn_chat_add` memakainya)
    5. Deploy `username-login` (`supabase functions deploy username-login --no-verify-jwt`), uji login username, rilis APK baru
    6. `nn-security-batch3.sql` (L-1: `nn_wallet_get`, `nn_frame_set`, `nn_change_username`, `nn_comment_list`, `nn_comment_replies` dicabut dari anon; L-2: TRUNCATE/TRIGGER/REFERENCES dicabut dari anon+authenticated di semua tabel `nn_*`; L-3: `search_path` pada `nn_app_config_touch`)
    6b. `nn-username-display.sql` (username hanya huruf kecil `^[a-z][a-z0-9_.]{2,19}$`; kolom baru `nn_profiles.display_name` = Nama Tampilan NinoNime; `nn_uname` → nama tampilan › nama Ninokuu › username; RPC `nn_set_display_name`, `nn_my_display_name`, `nn_user_names`; username berkapital lama dimigrasi: ditulis kecil, penulisan lamanya jadi nama tampilan bila belum ada nama Ninokuu)
    7. TERAKHIR: `nn-login-revoke.sql` (cabut `nn_login_email` dari anon/authenticated; APK lama kehilangan login username, login email tetap jalan)

15. `nn-stiker-giphy.sql` stiker dan GIF GIPHY di chat, komentar, dan Diskusi. Jalankan paling akhir (sesudah `nn-domain-baru.sql` dan `nn-chapter-sosial.sql`); kepala berkasnya menyebut SQL lama yang tidak boleh dijalankan ulang sesudahnya.

16. `nn-title-share.sql` tautan bagikan halaman Info (`/i/`). Jalankan sesudah `nn-chapter-share.sql`; memakai kuota harian yang sama.

17. `nn-gaya-nama.sql` gaya nama: kolom `nn_profiles.name_look` dan fungsi `nn_name_look_get`, `nn_name_look_set`, `nn_name_looks`. Berdiri sendiri. Sudah dijalankan 1 Januari 2027, termasuk 20 huruf dan warna bebas (2 sampai 5 warna).

18. `nn-ulang-tahun.sql` hadiah ulang tahun karakter: fungsi `nn_birthday_gift` (20 koin, paling banyak sekali dalam 7 hari). Sesudah `nn-profil.sql`. Dijalankan 1 Januari 2027.
19. `nn-paket-2.sql` rekap bulan lalu (`nn_recap_month`), banding rekap (`nn_recap_vs`), dan peta jalan (tabel `nn_roadmap` dan `nn_roadmap_votes`). Sesudah `nn-recap-sync.sql` dan `nn-profile-page.sql`. Dijalankan 2 Januari 2027.
20. `nn-tester.sql` lencana tester yang hanya diberikan developer: tabel `nn_tester_badges`, fungsi `nn_testers`, `nn_tester_list`, `nn_tester_set`. Dijalankan 2 Januari 2027.
21. `nn-bubble.sql` bubble chat gratis lewat pencapaian: tabel `nn_bubble_open`, fungsi `nn_bubble_goals`, `nn_bubble_stats`, `nn_bubble_feats`, dan aturan baru di `nn_style_ok` serta `nn_style_set`. Dijalankan 2 Januari 2027.
22. `nn-chat-share.sql` kartu anime di Chat Publik: kolom `nn_chat.share`, fungsi `nn_chat_share_clean`, serta `nn_chat_add` dan `nn_chat_list` yang baru. Dijalankan 2 Januari 2027.
23. `nn-anime-lists.sql` koleksi anime buatan sendiri: tabel `nn_anime_lists` dan `nn_anime_list_items`, fungsi `nn_lists`, `nn_list_items`, `nn_list_save`, `nn_list_drop`, `nn_list_put`. Dijalankan 2 Januari 2027.
24. `nn-bot-selera.sql` NinoBot dari riwayat: fungsi `nn_bot_taste`. Jalankan sebelum memasang Edge Function `nn-chat-bot` yang baru. Dijalankan 2 Januari 2027.
25. `nn-bot-ingatan.sql` membalas NinoBot melanjutkan obrolan (hanya yang bertanya), ingatan yang dipadatkan, catatan token harian, dan tanda `bot` di `nn_chat_list`: tabel `nn_bot_memory`, fungsi `nn_bot_recall`, `nn_bot_remember`, `nn_bot_spent`, `nn_bot_thread`. Jalankan sebelum memasang Edge Function `nn-chat-bot` yang baru. Dijalankan 2 Januari 2027.

### 5.2 Edge Functions (`supabase/functions/`, verify_jwt mati)

- `trakteer-webhook`: payload `type "tip"`, `transaction_id`, `supporter_message`, `price`, `quantity`. Harga dihitung `price = round(raw == UNIT ? UNIT * qty : raw)` dengan `UNIT = 5000` (cendol; `quantity` bisa pecahan). Mencari kode `TU-XXXXXXXX` di pesan. Memanggil `nn_topup_credit(p_provider = 'trakteer')`.
- `saweria-webhook`: dua lapis. (1) `?token=` di URL webhook harus sama dengan secret `SAWERIA_URL_TOKEN` (dibandingkan constant-time; env kosong/tidak cocok = 401). (2) Header `Saweria-Callback-Signature` = HMAC-SHA256 hex dengan kunci `SAWERIA_STREAM_KEY` (secret Supabase) atas `version + id + amount_raw + donator_name + donator_email` (digabung tanpa pemisah; `message` tidak ikut ditandatangani). Transaksi diberi awalan `saweria:<id>`. Memanggil `nn_topup_credit(p_provider = 'saweria')`.
- `username-login`: login username di server. Username (regex `^[a-z][a-z0-9_.]{2,19}$`) -> email lewat `nn_login_email` (service role) -> GoTrue password grant; jawaban sukses = jawaban GoTrue (memuat email pemilik akun sendiri, sama dengan login email). Gagal selalu `400 invalid_credentials` yang sama (username tak ada = password salah; GoTrue tetap dipanggil dengan email palsu agar waktu jawab mirip); `429` + `retry_after` bila kena batas (20 gagal/IP, 8 gagal/username, 5 gagal/IP+username per 15 menit; IP disimpan sebagai hash SHA-256 + garam `NN_LOGIN_PEPPER` opsional). Klien: `Supa.signInUsername`, dipakai `Account.signIn` untuk input tanpa `@`.
- Keduanya memakai service role di dalam fungsi; log mentah menyamarkan kode (`TU-••••xxxx`).

### 5.3 Alur top up

1. Aplikasi memanggil `nn_topup_my_id()` (authenticated): satu akun = satu ID permanen `TU-` + 8 heks (tabel `nn_topup_id(user_id pk, code unique)`). Tampil di Profil dan di lembar top up.
2. Pengguna menempel ID di kolom **Pesan** Saweria/Trakteer lalu membayar.
3. Penyedia memanggil webhook -> `nn_topup_credit(p_tx, p_code, p_price, p_raw, p_provider)` (**hanya `service_role`**; `revoke` dari public/anon/authenticated). Mencari akun dari ID (kode sekali pakai lama `nn_topup_code` masih diterima sebagai cadangan), mengidempotenkan per transaksi, lalu menambah koin.
4. Kurs: Rp5.000 = 1.000 koin di kedua penyedia. Saweria `floor(price / 5)` koin (min Rp1.000); Trakteer `floor(price / 1000) * 200` koin. Sekali top up `>= Rp20.000` membuka semua bingkai premium 30 hari (`nn_frame_owned.expires_at`, menumpuk; dikunci lagi oleh `nn_frame_expire()` / pg_cron per jam).
5. Pesan tanpa ID yang dikenal dicatat di `nn_topup` dengan status `unmatched` (koin 0, bisa ditinjau). Aplikasi memantau saldo (`TopUpWatch`): polling 5 dtk, maks 24 kali per kunjungan, hanya saat aplikasi STARTED, status tertunda di `Supa.prefs()` maks 30 menit, lalu memunculkan "Top up berhasil".

Ekonomi lain (`nn-exp.sql`, `nn-koin-mudah.sql`): bonus harian 30 koin (+50 koin pada login beruntun hari ke-7), selesai episode +5 koin (maks 75 koin/hari = 15 episode), chat +1 (maks 10/hari), komentar +3 (maks 30/hari). Batas dicek server.

### 5.4 Notifikasi untuk Rexxa Bot

Bot (repo `Rexxaply/rexxa-bot`, Termux 24 jam, `lib/ninonime-episode.js`) memanggil RPC dengan kunci publik (anon) **dan** kunci bot (`nkbot_...`, sama dengan keypass), divalidasi di `nn_bot_ok(p_key)`:

- `nn_bot_ep_state(p_key)` -> `{ ok, saved, state }`. `saved` = anime berlonceng dari `nn_saved` yang **kategorinya ANIME (atau kosong)**: `anime_id, title, cover, category, source_id, source_key` (tiga kolom terakhir sejak `nn-source-key.sql`; maks 5000). `state` = episode terakhir yang sudah diberitahukan (`nn_ep_notified`). Donghua dan MATURE **belum** dilayani bot; filternya ada di fungsi ini.
- Bot menghitung episode terbaru: dari jadwal siaran, atau (sejak `nn-source-key.sql`) dari daftar episode **asli** sumber memakai `source_id` + `source_key`.
- `nn_bot_ep_save(p_key, p_rows)` menyimpan keadaan; `nn_bot_ep_notify(p_key, anime, episode, title, cover)` menulis ke `nn_notifications` (dedupe di `nn_ep_notified`).
- `nn_bot_push_pending(p_key)` -> notifikasi belum terkirim (`pushed_at is null`) + token FCM dari `nn_push_tokens`; `nn_bot_push_done(p_key, ids, dead_tokens)` menandai terkirim dan membuang token mati.
- FCM: kedua paket (`dev` dan `app`) ada di satu proyek Firebase (`ninokuu`); aplikasi menginisialisasi `FirebaseApp` dari `BuildConfig` (`FCM_APP_ID`, `FCM_API_KEY`, `FCM_PROJECT_ID`, `FCM_SENDER_ID`); kosong = push mati.

**Untuk integrasi sumber asli:** kontrak bot bergantung pada `source_id` + `source_key` yang dikirim aplikasi lewat `nn_save_anime`. Bot harus punya pengecek episode per `source_id`; saat Donghua/sumber lain ditambahkan ke bot, filter `category = 'ANIME'` di `nn_bot_ep_state` harus diubah sadar-sadar, dan MATURE tetap dikecualikan (lonceng 18+ tidak boleh memicu push).

---

## 6. File inti stabil (jangan diubah sembarangan saat integrasi sumber)

Perubahan di sini butuh izin eksplisit Reza (lihat batas lingkup di `AGENTS.md`).

| Kelompok | File |
|---|---|
| **Tema dan UI dasar** | `ui/theme/Theme.kt`, `ui/theme/NnIcons.kt`, `ui/common/Components.kt`, `ui/common/Motion.kt`, `ui/common/AnimeParts.kt`, `ui/common/SharedCover.kt`, `ui/common/Intro.kt`, `ui/common/LogoShape.kt` |
| **Popup v2** | `ui/common/NnPopups.kt` (`NnAlert`, `NnTextButton`, `NnMenu`), `ui/common/NnToast.kt`, `ui/common/UpdateDialog.kt`, `ui/common/WhatsNew.kt` |
| **Navigasi** | `ui/nav/BottomBar.kt`, `ui/nav/SideRail.kt`, `MainActivity.kt`, `ui/screens/TwoPane.kt` |
| **Auth / sesi** | `data/Supa.kt`, `data/Account.kt`, `ui/auth/AuthScreen.kt`, `ui/auth/GateScreen.kt` |
| **Keypass** | `ui/screens/KeypassSection.kt` |
| **Admin / developer** | `data/Admin.kt`, `data/Dev.kt`, `ui/screens/AdminScreen.kt`, `DevAnnounce.kt`, `DevCommon.kt`, `DevModerate.kt`, `DevOverview.kt`, `DevSupport.kt` |
| **Sosial** | `data/Social.kt`, `data/Chat.kt`, `data/Stickers.kt`, `data/Media.kt`, `ui/screens/SocialUi.kt`, `DiscussUi.kt`, `ChatScreen.kt`, `ChatParts.kt`, `ChatFrame.kt`, `ChatPinBanner.kt`, `ChatStickers.kt`, `StickerEditor.kt`, `PhotoUi.kt`, `ui/player/PlayerSocial.kt` |
| **Profil, Store, ekonomi** | `data/Profil.kt`, `data/ProfilEdit.kt`, `data/Exp.kt`, `data/Level.kt`, `ui/screens/ProfilPages.kt`, `StorePage.kt`, `FrameUi.kt`, `Sov.kt`, `RankPlate.kt`, `LevelPage.kt`, `DailyLogin.kt`, `Recap*.kt` |
| **Top Up** | `ui/screens/TopUpCard.kt`, `TopUpWatch.kt`, `TrakteerCard.kt`, `supabase/nn-topup-semua.sql`, `supabase/functions/saweria-webhook`, `supabase/functions/trakteer-webhook` |
| **Push** | `data/Push.kt`, `supabase/nn-push.sql`, `supabase/nn-bot-notif.sql` |
| **Build** | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `.github/workflows/apk.yml`, `gradle.properties` |

**Boleh dikerjakan saat integrasi sumber:** `data/source/*` (kelas sumber baru, `SourceRegistry.sources`, `SourceHttp`), `data/Anime.kt` (`AnimeApi`, model), `data/Episodes.kt`, `data/Schedule.kt`, dan pemutar (`ui/player/*`) bila perlu menyesuaikan header/format stream, selalu dengan menjaga kontrak pada bagian 2.

### Daftar periksa audit keamanan (usulan)

1. WebView embed: uji `EmbedGuard` terhadap sumber asli (redirect, popup, skema aneh, iklan baru); tidak ada `@JavascriptInterface`.
2. Header stream (Referer/User-Agent) dan penyimpanan kredensial/token sumber: jangan ada di repo atau log.
3. Isolasi 18+ ujung ke ujung (bagian 4), termasuk cache gambar dan notifikasi bot (saat ini bot hanya mengambil kategori ANIME).
4. Webhook: tanda tangan Saweria wajib valid; Trakteer perlu verifikasi token/IP bila tersedia; idempotensi per transaksi; rate limit; kunci `SAWERIA_STREAM_KEY` pernah tampil di chat, jadi webhook Saweria kini juga wajib `?token=` (`SAWERIA_URL_TOKEN`); Trakteer tanpa `transaction_id` dibalas 400, bukan 200.
5. RPC `security definer`: tinjau tiap fungsi (cek `auth.uid()`, `search_path`, `grant`/`revoke`), terutama `nn_topup_credit`, `nn_bot_*`, `nn_wallet_*`, fungsi panel developer.
6. Egress Supabase Cloud (paket gratis 5 GB/bulan) dan kebijakan polling (`TopUpWatch`, `Updater`).
7. Uji yang belum dilakukan: Trakteer `quantity` pecahan (apakah `price` total atau satuan), top up >= Rp20.000 membuka bingkai premium 30 hari, build `main` memakai App ID FCM `com.ninonime.app`.

---

## 7. Aturan tampilan

### 7.1 Ikon Baca

Berlaku untuk semua layar Ninokuu di HP dan tablet, termasuk yang dibuat nanti.

- **Yang dipakai:** buku terbuka dua nada, `KomikIcons.get(KomikIcons.READ)`: halaman kiri terisi, kanan bergaris. Bentuknya sama dengan tombol Mulai baca di PC (`PcIcons` "read"), jadi keduanya diubah bersama. Untuk Baca, Mulai baca, Lanjut baca, Lanjut ke chapter berikutnya, dan penanda bacaan (riwayat EXP, notifikasi, unduhan).
- **Jangan dipakai lagi:** ikon `book` (kotak mirip penanda buku) di mana pun, dan segitiga putar (`play`) untuk tombol membaca.
- **Segitiga putar** hanya untuk yang benar-benar diputar: Tonton, trailer, musik, gulir otomatis, dan melanjutkan unduhan.
- Tombol yang tulisannya bisa Tonton atau Baca memilih ikonnya lewat `KomikIcons.action(tulisan)`.
- Dijaga tes `ReadIconTest`: build gagal bila ikon `book` muncul lagi di `ui/`.
