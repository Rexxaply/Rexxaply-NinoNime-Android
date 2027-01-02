package com.ninonime.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ninonime.app.ui.nav.BottomBar
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.graphicsLayer
import com.ninonime.app.ui.screens.TwoPane
import com.ninonime.app.ui.screens.isWideWindow
import com.ninonime.app.ui.screens.paneOpen
import androidx.compose.ui.platform.LocalConfiguration
import com.ninonime.app.ui.nav.NavPos
import com.ninonime.app.ui.nav.NavPrefs
import com.ninonime.app.ui.nav.SideRail
import com.ninonime.app.ui.nav.Tab
import com.ninonime.app.data.AppMode
import com.ninonime.app.data.komik.KomikConfig
import com.ninonime.app.data.komik.KomikGate
import com.ninonime.app.data.komik.KomikRoute
import com.ninonime.app.ui.komik.KomikDetailScreen
import com.ninonime.app.ui.komik.KomikHome
import com.ninonime.app.ui.komik.KomikSearch
import com.ninonime.app.ui.komik.KomikFavorit
import com.ninonime.app.ui.komik.KomikUnduhScreen
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.auth.AuthScreen
import com.ninonime.app.ui.auth.GateScreen
import com.ninonime.app.ui.auth.NameGateScreen
import com.ninonime.app.ui.screens.AdminScreen
import com.ninonime.app.ui.screens.AkunScreen
import com.ninonime.app.ui.screens.AkunStore
import com.ninonime.app.ui.screens.DetailScreen
import com.ninonime.app.ui.screens.ChatScreen
import com.ninonime.app.ui.screens.DiscussListScreen
import com.ninonime.app.ui.screens.ThreadScreen
import com.ninonime.app.ui.screens.HomeScreen
import com.ninonime.app.ui.screens.CariScreen
import com.ninonime.app.ui.screens.JadwalScreen
import com.ninonime.app.ui.screens.FavoritScreen
import com.ninonime.app.ui.screens.PlaceholderScreen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.ui.common.LocalAnimScope
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.LocalSharedScope
import com.ninonime.app.ui.common.LocalOpenCategory
import com.ninonime.app.ui.common.OpenedFrom
import com.ninonime.app.ui.screens.CategoryScreen
import android.net.Uri
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.theme.NinoNimeTheme
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.common.dismissKeyboardOnTap

/** Aktivitas tunggal. Di manifest nama `.MainActivity` dipakai alias ikon aslinya (lihat `AppIcon`). */
class NinoActivity : ComponentActivity() {
    private val askNotif = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    override fun onStart() {
        super.onStart(); com.ninonime.app.data.Updater.onForeground(); com.ninonime.app.data.WatchSync.onForeground()
        com.ninonime.app.data.SettingsSync.onForeground(); com.ninonime.app.data.komik.KomikLibrary.expire()
        com.ninonime.app.data.NinokuuPopup.check(this); com.ninonime.app.data.AppMood.entered(applicationContext)
    }
    /** Android 13+: izin notifikasi diminta sekali bila push aktif & sudah masuk akun. Dipanggil setelah splash selesai (bukan saat splash). */
    private fun askPush() {
        if (com.ninonime.app.data.Push.configured && com.ninonime.app.data.Supa.session != null && !com.ninonime.app.data.Push.canPost(this)) {
            val sp = com.ninonime.app.data.Supa.prefs()
            if (!sp.getBoolean("push_asked", false)) { sp.edit().putBoolean("push_asked", true).apply(); askNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // HP tetap tegak; tablet (lebar terkecil >= 600dp) boleh diputar miring
        // (tablet diukur dari layar fisik, bukan jendela; lihat OrientationPolicy).
        com.ninonime.app.ui.common.OrientationPolicy.apply(this)
        Supa.init(applicationContext)
        com.ninonime.app.data.ErrorLog.install(applicationContext)
        com.ninonime.app.data.AppIcons.load(); com.ninonime.app.data.AppMood.load(); com.ninonime.app.ui.common.ChimePlayer.install(applicationContext)
        // Gambar disimpan permanen di HP (abaikan header cache server): avatar/stiker/sampul tidak diunduh ulang → hemat egress server
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(applicationContext)
                .okHttpClient(com.ninonime.app.data.source.SourceHttp.imageClient)      // DoH Cloudflare + Referer/User-Agent untuk sampul sumber eksternal
                .respectCacheHeaders(false)
                .components {
                    add(com.ninonime.app.data.komik.CbzCoilFetcher.Factory()) // halaman & sampul arsip CBZ/ZIP offline
                    add(com.ninonime.app.data.AnimWebpDecoder.Factory())      // stiker WebP animasi
                    if (android.os.Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory()) else add(coil.decode.GifDecoder.Factory())      // GIF animasi (banner)
                }
                .diskCache { coil.disk.DiskCache.Builder().directory(applicationContext.cacheDir.resolve("img")).maxSizeBytes(200L * 1024 * 1024).build() }
                .memoryCache { coil.memory.MemoryCache.Builder(applicationContext).maxSizePercent(0.2).build() }
                .build(),
        )
        com.ninonime.app.data.AnimeApi.init(applicationContext)
        com.ninonime.app.data.HomeStore.init(applicationContext)
        com.ninonime.app.data.SoonStore.init(applicationContext)
        com.ninonime.app.data.source.MetadataCache.init(applicationContext)
        com.ninonime.app.data.source.animasu.AnimasuSource.init(applicationContext)
        com.ninonime.app.data.source.samehadaku.SamehadakuSource.init(applicationContext)
        // config jarak jauh: cache HP langsung dipakai, pembaruan dari server di latar belakang (tidak menahan Beranda)
        com.ninonime.app.data.config.RemoteConfig.init(applicationContext)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { com.ninonime.app.data.config.RemoteConfig.refresh(); runCatching { com.ninonime.app.data.komik.KomikSourceConfig.refresh() } }
        Account.loadCached()
        com.ninonime.app.data.MatureMode.load()
        com.ninonime.app.data.Push.init(applicationContext)
        com.ninonime.app.ui.player.PlayerHost.init(applicationContext)
        com.ninonime.app.data.download.Downloads.init(applicationContext)
        com.ninonime.app.data.komik.KomikDownloads.init(applicationContext)
        com.ninonime.app.ui.player.Pip.attach(this)
        // isi aplikasi digambar sampai ke balik bilah status & navigasi; bilah sistem transparan dengan ikon terang
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Nn.Bg.copy(alpha = 0f).toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Nn.Bg.copy(alpha = 0f).toArgb()),
        )
        takePush(intent, restored = savedInstanceState != null)
        setContent {
            NinoNimeTheme {
                App(); com.ninonime.app.ui.common.UpdatePrompt()
                val ready = com.ninonime.app.data.Updater.ready && com.ninonime.app.data.Updater.whatsNew == null
                androidx.compose.runtime.LaunchedEffect(ready, com.ninonime.app.data.Supa.session?.userId) { if (ready) askPush() }
                androidx.compose.runtime.LaunchedEffect(ready, com.ninonime.app.data.Supa.session?.userId) { if (ready) com.ninonime.app.data.ErrorLog.flush() }
                androidx.compose.runtime.LaunchedEffect(com.ninonime.app.data.Supa.session?.userId) { com.ninonime.app.data.MatureMode.syncAccess() }      // izin 18+ per akun; keluar akun → terkunci
            }
        }
    }
    // pemutar: Home selagi memutar → Picture-in-Picture; jendela PiP ditutup / ke latar tanpa PiP → jeda & simpan posisi
    override fun onUserLeaveHint() { super.onUserLeaveHint(); com.ninonime.app.ui.player.Pip.onUserLeave() }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.ninonime.app.ui.player.Pip.onModeChanged(isInPictureInPictureMode)
        // keluar dari PiP padahal aplikasi tidak tampil lagi = jendela PiP ditutup (tombol X) → jeda
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) com.ninonime.app.ui.player.PlayerHost.onBackground()
    }
    // onStop saat PiP aktif = jendela PiP ditutup (X) atau layar mati; masuk PiP / kembali dari PiP tidak pernah menghentikan aktivitas
    override fun onStop() { super.onStop(); com.ninonime.app.ui.player.PlayerHost.onBackground(); com.ninonime.app.data.WatchSync.flushNow(); com.ninonime.app.data.komik.KomikReader.flush(); com.ninonime.app.data.SettingsSync.flushNow(); com.ninonime.app.data.AppMood.left(applicationContext) }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) com.ninonime.app.ui.player.PlayerHost.release() }
    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); setIntent(intent); takePush(intent) }
    // ketukan notifikasi: App membuka halaman anime, donghua, atau komiknya
    private fun takePush(i: android.content.Intent?, restored: Boolean = false) {
        // MainActivity bisa dipanggil aplikasi lain: isinya disaring NotifLogic.link, yang janggal diabaikan. Dibuka lagi dari daftar aplikasi
        // terakhir membawa intent lama yang sama, jadi tidak dianggap ketukan baru.
        val old = i != null && i.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val link = if (i == null || old) null else runCatching {
            com.ninonime.app.data.NotifLogic.link { k -> i.getStringExtra(k) ?: i.getIntExtra(k, 0).takeIf { it > 0 }?.toString() }
        }.getOrNull()
        when (runCatching { i?.getStringExtra("push_kind") }.getOrNull()) {
            "update" -> com.ninonime.app.data.Updater.ask()
            com.ninonime.app.data.download.DownloadService.OPEN_ANIME -> com.ninonime.app.data.download.DownloadPop.open = false
            com.ninonime.app.data.download.DownloadService.OPEN_COMIC -> com.ninonime.app.data.download.DownloadPop.open = true
            com.ninonime.app.ui.player.RadioService.OPEN -> com.ninonime.app.data.PushOpen.radio.value = true
        }
        runCatching { for (k in listOf("push_anime", "push_title", "push_kind", "push_comic", "kind", "anime_id")) i?.removeExtra(k) }
        if (link != null) com.ninonime.app.data.PushOpen.link.value = link
        // tautan balik OAuth dari Custom Tab (tautkan Google): skema varian (BuildConfig.AUTH_SCHEME) + host auth-callback; diproses di Account (hanya bila ada permintaan menunggu)
        val cb = i?.data?.takeIf { it.scheme == com.ninonime.app.BuildConfig.AUTH_SCHEME && it.host == "auth-callback" }
        if (cb != null) {
            i?.data = null
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                val msg = runCatching { Account.handleAuthCallback(cb) }.getOrElse { "Gagal memproses tautan balik. Coba lagi." }
                com.ninonime.app.ui.common.NnToast.show(msg)
            }
            return
        }
        // tautan chapter komik (https://ninokuu.id/c/... atau ninonime://c/...): kode pendek ditanyakan ke server oleh App, token dibuka dan diperiksa ComicLink. Aplikasi yang dipulihkan Android atau dibuka
        // dari daftar terakhir membawa tautan lama yang sama, jadi tidak dibuka lagi
        val chLink = runCatching { i?.dataString }.getOrNull()
        if (com.ninonime.app.data.komik.ComicLink.isLink(chLink)) {
            i?.data = null
            if (old || restored) return
            val code = com.ninonime.app.data.komik.ComicLink.code(chLink)
            val t = if (code != null) null else com.ninonime.app.data.komik.ComicLink.parse(chLink, com.ninonime.app.data.komik.KOMIK_OPEN_IDS)
            com.ninonime.app.data.PushOpen.chapterCode.value = code; com.ninonime.app.data.PushOpen.chapter.value = t
            com.ninonime.app.data.PushOpen.chapterNote.value = if (code == null && t == null) com.ninonime.app.data.PushOpen.BAD_CHAPTER else null
            return
        }
        // tautan halaman Info (https://ninokuu.id/i/<kode> atau ninonime://i/<kode>): isinya ditanyakan ke server oleh App, aturannya sama dengan tautan chapter
        if (com.ninonime.app.data.TitleLink.isLink(chLink)) {
            i?.data = null
            if (old || restored) return
            val code = com.ninonime.app.data.TitleLink.code(chLink)
            com.ninonime.app.data.PushOpen.titleCode.value = code
            if (code == null) com.ninonime.app.data.PushOpen.chapterNote.value = com.ninonime.app.data.PushOpen.BAD_TITLE
            return
        }
        // tautan bagikan profil: hanya kode 12 heks yang diterima (https://ninokuu.id/ninonime/u/<kode>, domain lama ikut diterima, atau ninonime://u/<kode>), selain itu diabaikan
        val uid = runCatching {
            val d = i?.data ?: return@runCatching null
            val segs = d.pathSegments
            val ok = (d.scheme == "https" && com.ninonime.app.data.OwnDomain.isSite(d.host) && segs.size == 3 && segs[0] == "ninonime" && segs[1] == "u") ||
                (d.scheme == "ninonime" && d.host == "u" && segs.size == 1)
            (if (ok) segs.last().lowercase() else null)?.takeIf { com.ninonime.app.data.ShareLink.CODE.matches(it) }
        }.getOrNull()
        if (uid != null) { i?.data = null; com.ninonime.app.data.PushOpen.profile.value = uid }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun App() {
    val session = Supa.session
    // layar pembuka animasi: saat aplikasi benar-benar dibuka baru (dengan sesi, atau baru selesai login); keluar akun mengaktifkannya lagi.
    // rememberSaveable: kalau Android mematikan aplikasi saat di latar lalu memulihkannya, state "sudah tayang" ikut kembali → tidak diulang
    var intro by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var introReady by remember { mutableStateOf(false) }
    LaunchedEffect(session == null) { if (session == null) { intro = true; introReady = false } }
    // akses dicek ulang ke server tiap aplikasi dibuka / akun berganti (keypass bisa dicabut admin)
    LaunchedEffect(session?.userId) {
        if (session != null) { Account.loadCached(); Account.afterSignIn(); com.ninonime.app.data.Push.register() } else Account.clear()
    }
    // belum masuk → halaman masuk/daftar murni (tanpa bilah bawah)
    // Server utama sempat tidak terjangkau → layar pindah ke server cadangan yang belum punya sesimu. Jangan lempar ke halaman masuk:
    // tampilkan layar sambung ulang (kembali otomatis begitu server utama pulih). "Masuk di server cadangan" tetap tersedia.
    var useBackupLogin by remember { mutableStateOf(false) }
    if (session == null && Supa.onBackup && Supa.hasMainSession && !useBackupLogin) {
        ReconnectScreen(onLogin = { useBackupLogin = true })
        return
    }
    if (session == null) { AuthScreen(); return }
    // Mode Tonton/Baca dimuat per akun (Mode Baca hanya aktif bila gerbang KomikConfig terbuka; selain itu selalu Tonton)
    remember(session.userId) { AppMode.load() }
    val readMode = AppMode.read
    val homeTab = if (readMode) Tab.KHome else Tab.Home
    // online realtime (Supabase Realtime Presence): selagi aplikasi terlihat dan sudah masuk akun, seperti Ninokuu; ke latar → untrack + soket ditutup
    val presenceOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(presenceOwner, session.userId) {
        presenceOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { com.ninonime.app.data.ChatPresence.session() }
    }
    // pengaturan sama di semua perangkat akun ini: diambil saat masuk, perubahan dikirim selagi aplikasi terlihat
    LaunchedEffect(presenceOwner, session.userId) {
        com.ninonime.app.data.SettingsSync.onApplied = { com.ninonime.app.ui.player.PlayerHost.reloadPrefs(); com.ninonime.app.ui.komik.KomikSettings.reload(); com.ninonime.app.data.komik.KomikLibrary.readPrefs(true); com.ninonime.app.ui.common.ChatWalls.load() }
        com.ninonime.app.data.SettingsSync.sync()
        presenceOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { com.ninonime.app.data.SettingsSync.watch() }
    }
    val nav = rememberNavController()
    val readScope = rememberCoroutineScope()
    // "Lanjut baca": langsung berpindah seketika ke pembaca membawa metadata yang sudah ada (detail & halaman dimuat di dalam Reader)
    val readComic = { s: String, i: String, ch: String, p: Int ->
        // ketukan kedua saat pembacanya baru bergeser masuk tidak menumpuk pembaca lagi
        if (nav.currentBackStackEntry?.destination?.route?.startsWith("k-read/") != true) {
            val cid = com.ninonime.app.ui.komik.KomikResume.stage(s, i, ch, p)
            nav.navigate("k-read/" + KomikRoute.enc(s, i) + "/" + KomikRoute.enc("ch", cid))
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val openGenre: (String, String) -> Unit = { s, g ->
        // ketukan ganda saat halamannya masih bergeser diabaikan
        if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) nav.navigate("k-genre/" + KomikRoute.enc(s, g))
    }
    val tab = Tab.entries.firstOrNull { it.route == route }
    // rute tab komik (k-*) selalu berarti Mode Baca: bilah bawah mengikuti rute aktif, jadi isi & tab tidak pernah tidak sinkron
    val routeRead = route?.startsWith("k-") == true
    val barRead = readMode || (routeRead && KomikConfig.open)
    // komik yang dibuka dari halaman anime ("Lanjut ke Manga") ditumpuk di atas NinoNime: mode tersimpan tidak pernah berubah, jadi saat Kembali
    // tidak ada yang bisa tertinggal di Ninokuu. Beranda NinoNime di dasar tumpukan membedakannya dari sisa mode lain.
    val overWatch = remember(entry) { runCatching { nav.getBackStackEntry(Tab.Home.route) }.isSuccess }
    val visit = !readMode && routeRead && isInner(route) && overWatch
    val barTabs = if (barRead) Tab.READ else Tab.WATCH
    // pulang ke halaman komik: pemutar kecilnya ditutup, sama seperti saat Beralih
    LaunchedEffect(route) { if (route?.startsWith("k-detail/") == true && com.ninonime.app.ui.player.PlayerHost.mode != com.ninonime.app.ui.player.PlayerHost.Mode.HIDDEN) com.ninonime.app.ui.player.PlayerHost.close() }
    val inDetail = isInner(route)     // Info anime: bilah bawah meluncur keluar seperti di Panel developer

    // Tombol kembali (aturan sama dengan versi web): halaman dalam → mundur ke asalnya (diurus NavHost),
    // tab lain → Beranda, Beranda → tekan sekali lagi untuk keluar.
    val ctx = LocalContext.current
    val armed = remember { mutableLongStateOf(0L) }
    BackHandler(enabled = tab != null && tab != homeTab) { goTab(nav, homeTab) }
    BackHandler(enabled = tab == homeTab) {
        val now = System.currentTimeMillis()
        if (now - armed.longValue < 2000) (ctx as? ComponentActivity)?.finish()
        else { armed.longValue = now; com.ninonime.app.ui.common.NnToast.show("Tekan kembali sekali lagi untuk keluar") }
    }

    // Bilah bawah ringkas (seperti Ninokuu): gulir ke bawah ±48 dp → mengecil jadi 1 tombol; ketuk tombol, diam ±2,5 dtk,
    // gulir kembali sampai paling atas, atau pindah tab → terbuka lagi. Menggulir ke atas saja tidak membukanya.
    val navMin = remember { mutableStateOf(false) }
    val navTick = remember { mutableIntStateOf(0) }
    val thresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    val navScroll = remember(thresholdPx) {
        object : NestedScrollConnection {
            var acc = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < 0f) {
                    acc -= dy
                    if (acc > thresholdPx) navMin.value = true
                    if (navMin.value) navTick.intValue++            // masih menggulir → jam "diam" diulang
                } else if (dy > 0f) acc = 0f
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f) { acc = 0f; navMin.value = false }   // tarikan ke atas tersisa = sudah di paling atas
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(navTick.intValue, navMin.value) { if (navMin.value) { delay(2500); navScroll.acc = 0f; navMin.value = false } }
    LaunchedEffect(route) { navScroll.acc = 0f; navMin.value = false }

    // halaman dalam (Panel developer & Info anime): bilah meluncur turun lalu naik lagi saat kembali — pegas teredam kritis (damping 1,0, response ±0,4 dtk, ala Apple),
    // bisa dibalik di tengah jalan tanpa patah
    val barHide by animateFloatAsState(if (route == "admin" || route == "mature" || route == "k-mature" || inDetail || com.ninonime.app.ui.screens.paneOpen(route) || (route == Tab.Akun.route && AkunStore.page != null)) 1f else 0f, spring(dampingRatio = 1f, stiffness = 250f), label = "barHide")
    // mode berganti → ke Beranda mode itu (halaman dalam mode lama ikut ditutup; posisi tab tiap mode diingat)
    var lastRead by remember { mutableStateOf(readMode) }
    // tumpukan layar mode lama dibuang seluruhnya: Beranda mode baru jadi dasar tumpukan, jadi tombol kembali tidak pernah bisa menyeberang ke mode lain
    LaunchedEffect(readMode) { if (readMode != lastRead) { lastRead = readMode; resetHome(nav, homeTab) } }
    // mode tersimpan adalah satu-satunya penentu: tab mode lain yang muncul (sisa tumpukan/pemulihan state) dialihkan ke Beranda mode aktif,
    // tidak pernah mengubah mode. Mode hanya berganti lewat tombol Beralih.
    LaunchedEffect(route, readMode) {
        if (AppMode.switchingTo != null || route == null) return@LaunchedEffect
        val watchOnly = Tab.WATCH.any { it.route == route } && Tab.READ.none { it.route == route }
        if (readMode && watchOnly) resetHome(nav, Tab.KHome)
        else if (!readMode && routeRead && KomikConfig.open && !visit) resetHome(nav, Tab.Home)
    }
    // gerbang tertutup: rute komik tidak pernah boleh terbuka (mis. sisa rute dari tautan/pemulihan state) → Beranda Tonton
    LaunchedEffect(route) { if (!KomikGate.routeAllowed(route, KomikConfig.open)) goTab(nav, Tab.Home) }
    var contentPos by remember { mutableStateOf(Offset.Zero) }      // letak isi di layar: latar kaca rel diambil relatif ke sini
    val backdrop = rememberGraphicsLayer()      // salinan isi layar untuk latar kaca bilah bawah
    // layar lebar: bilah pindah ke rel samping dan isi dibatasi lebarnya (di tengah) supaya kartu tidak melar
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val side = NavPrefs.side(com.ninonime.app.ui.nav.isTablet())
    Box(Modifier.fillMaxSize().background(Nn.Bg).nestedScroll(navScroll).dismissKeyboardOnTap()) {
        // isi aplikasi baru disusun saat data siap (di bawah intro yang masih pekat), supaya animasi intro tidak berebut dengan penyusunan layar berat
        if (!intro || introReady) {
            val pushLink = com.ninonime.app.data.PushOpen.link.value
            val profId = com.ninonime.app.data.PushOpen.profile.value
            LaunchedEffect(profId, session != null) {
                if (profId.isNotEmpty() && session != null) {
                    // tukar kode dulu, baru kosongkan: mengosongkan lebih dulu memulai ulang efek ini dan membatalkan penukaran yang sedang jalan
                    val target = com.ninonime.app.data.ShareLink.resolve(profId)
                    com.ninonime.app.data.PushOpen.profile.value = ""
                    if (target != null) nav.navigate("profile/$target") else com.ninonime.app.ui.common.NnToast.show("Tautan profil tidak valid.")
                }
            }
            val chLink = com.ninonime.app.data.PushOpen.chapter.value
            val chNote = com.ninonime.app.data.PushOpen.chapterNote.value
            LaunchedEffect(chNote, intro) {
                if (chNote == null || intro) return@LaunchedEffect          // pesannya menunggu animasi pembuka selesai supaya sempat terbaca
                com.ninonime.app.ui.common.NnToast.show(chNote)
                com.ninonime.app.data.PushOpen.chapterNote.value = null
            }
            val chCode = com.ninonime.app.data.PushOpen.chapterCode.value
            LaunchedEffect(chCode) {
                val code = chCode ?: return@LaunchedEffect
                val slow = launch { delay(700); com.ninonime.app.data.PushOpen.chapterNote.value = "Membuka chapter…" }
                var note: String? = null
                try {
                    val t = com.ninonime.app.data.komik.ChapterShare.open(code, com.ninonime.app.data.komik.KOMIK_OPEN_IDS)
                    if (t != null) com.ninonime.app.data.PushOpen.chapter.value = t else note = com.ninonime.app.data.PushOpen.BAD_CHAPTER
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { note = "Chapternya belum bisa dibuka. Periksa koneksi, lalu ketuk tautannya lagi." }
                slow.cancel()
                com.ninonime.app.data.PushOpen.chapterNote.value = note
                com.ninonime.app.data.PushOpen.chapterCode.value = null      // terakhir: mengosongkannya membatalkan efek ini
            }
            val titleCode = com.ninonime.app.data.PushOpen.titleCode.value
            LaunchedEffect(titleCode) {
                val code = titleCode ?: return@LaunchedEffect
                val slow = launch { delay(700); com.ninonime.app.data.PushOpen.chapterNote.value = "Membuka halamannya…" }
                var note: String? = null
                try {
                    val t = com.ninonime.app.data.TitleShare.open(code)
                    if (t != null) com.ninonime.app.data.PushOpen.title.value = t else note = com.ninonime.app.data.PushOpen.BAD_TITLE
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { note = "Halamannya belum bisa dibuka. Periksa koneksi, lalu ketuk tautannya lagi." }
                slow.cancel()
                com.ninonime.app.data.PushOpen.chapterNote.value = note
                com.ninonime.app.data.PushOpen.titleCode.value = null
            }
            val titleTo = com.ninonime.app.data.PushOpen.title.value
            LaunchedEffect(titleTo, Account.access, Account.needName) {
                val t = titleTo ?: return@LaunchedEffect
                val to = when (t) {
                    is com.ninonime.app.data.TitleTarget.Comic -> if (KomikConfig.open) "k-detail/" + KomikRoute.enc(t.src, t.id) else null
                    is com.ninonime.app.data.TitleTarget.Watch -> {
                        if (Account.access == null) return@LaunchedEffect          // izin akunnya masih diperiksa; efek ini berjalan lagi setelah diketahui
                        // tanpa keypass (atau Nama Asli) gerbangnya tampil di Beranda, sama seperti membuka aplikasi biasa
                        if (Account.access == false || Account.needName) { com.ninonime.app.data.PushOpen.chapterNote.value = "Lengkapi akses NinoNime dulu, lalu buka tautannya lagi."; null }
                        else {
                            if (AnimeCache.get(t.id)?.sourceKey.isNullOrEmpty()) AnimeCache.put(Anime(id = t.id, title = t.title, cover = t.cover, category = t.category, sourceId = t.source, sourceKey = t.key))
                            "detail/${t.id}/link?cat=${t.category.name}&src=${Uri.encode(t.source)}"
                        }
                    }
                }
                if (to != null) { com.ninonime.app.ui.player.PlayerHost.minimize(); nav.navigate(to) }
                com.ninonime.app.data.PushOpen.title.value = null
            }
            LaunchedEffect(chLink) {
                val t = chLink ?: return@LaunchedEffect
                if (KomikConfig.open) {
                    com.ninonime.app.ui.player.PlayerHost.close()          // video berhenti sebelum membaca, sama dengan saat Beralih
                    val ch = com.ninonime.app.ui.komik.KomikResume.stageLink(t)
                    nav.navigate("k-detail/" + KomikRoute.enc(t.src, t.id))      // di bawah pembaca: Kembali = Info komik, bukan keluar aplikasi
                    nav.navigate("k-read/" + KomikRoute.enc(t.src, t.id) + "/" + KomikRoute.enc("ch", ch))
                }
                com.ninonime.app.data.PushOpen.chapter.value = null
            }
            // notifikasi Radio anime diketuk
            LaunchedEffect(com.ninonime.app.data.PushOpen.radio.value) {
                if (!com.ninonime.app.data.PushOpen.radio.value) return@LaunchedEffect
                com.ninonime.app.data.PushOpen.radio.value = false
                com.ninonime.app.ui.player.PlayerHost.minimize()
                if (nav.currentBackStackEntry?.destination?.route != "radio") nav.navigate("radio")
            }
            LaunchedEffect(pushLink) {
                // sama seperti kode profil: dikosongkan sesudah tujuannya ditemukan, karena mengosongkannya membatalkan efek ini
                val to = when (pushLink) {
                    null -> return@LaunchedEffect
                    is com.ninonime.app.data.NotifLink.Title -> com.ninonime.app.data.NotifOpen.title(pushLink)?.let { "detail/${it.id}/push?cat=${it.category.name}&src=${Uri.encode(it.sourceId)}" }
                    is com.ninonime.app.data.NotifLink.Comic -> (if (KomikConfig.open) com.ninonime.app.data.NotifOpen.comic(pushLink.ask) else null)?.let { "k-detail/" + KomikRoute.enc(it.first, it.second) }
                }
                if (to != null) { com.ninonime.app.ui.player.PlayerHost.minimize(); nav.navigate(to) }      // pemutar penuh menutupi halamannya
                else if (pushLink is com.ninonime.app.data.NotifLink.Comic) com.ninonime.app.data.PushOpen.notifs.value = true
                com.ninonime.app.data.PushOpen.link.value = null
            }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        SharedTransitionLayout(Modifier.fillMaxHeight().fillMaxWidth().widthIn(max = 900.dp)) {
        CompositionLocalProvider(
            LocalSharedScope provides this,
            LocalOpenAnime provides { a: Anime, from: String ->
                // abaikan ketukan ganda saat transisi masih berjalan (halaman teratas belum RESUMED); tanpa launchSingleTop supaya
                // membuka anime terkait menumpuk halaman baru dan tombol kembali kembali ke Info sebelumnya
                if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
                    AnimeCache.put(a)
                    if (from != "rel") OpenedFrom.key = coverKey(a.id, from)
                    // kategori & sumber ikut dibawa ke Info (item rintisan dari komentar/chat dilengkapi AnimeCache.put di atas)
                    val full = AnimeCache.get(a.id) ?: a
                    nav.navigate("detail/${a.id}/$from?cat=${full.category.name}&src=${Uri.encode(full.sourceId)}")
                }
            },
            // "Lanjut ke Manga": komiknya ditumpuk di atas halaman anime tanpa mengganti mode, jadi Kembali selalu pulang ke anime itu di NinoNime
            com.ninonime.app.ui.screens.LocalOpenManga provides { t, ask ->
                if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
                    com.ninonime.app.ui.player.PlayerHost.close()          // sama dengan saat Beralih: videonya berhenti sebelum membaca
                    val up = if (nav.currentBackStackEntry?.destination?.route?.startsWith("detail/") == true) "?up=1" else ""
                    nav.navigate(if (t != null) "k-detail/" + KomikRoute.enc(t.src, t.id) + up else "k-find/" + KomikRoute.enc(ask.near.joinToString(",").ifEmpty { "-" }, ask.words.joinToString("\n")))
                }
            },
            LocalOpenCategory provides { kind: String, genre: Int, name: String ->
                if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) nav.navigate("cat/$kind/$genre/${Uri.encode(name)}")
            },
            LocalOpenTab provides { r: String ->
                // halaman dalam: chat publik, daftar Diskusi ("discuss"), utas diskusi ("thread/<id>"), karakter dan pengisi suara ("person/c/<id>", "person/v/<id>"), koleksi buatan sendiri ("koleksi/<id>"), Radio anime ("radio")
                if (r == "chat" || r == "radio" || r == "discuss" || r == "mature" || r == "leader" || r == "profile-edit" || r.startsWith("profile/") || r.startsWith("thread/") || r.startsWith("person/") || r.startsWith("koleksi/") || r.startsWith("a-find/")) { if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) nav.navigate(r) }
                else Tab.entries.firstOrNull { it.route == r }?.let { goTab(nav, it) }
            },
        ) {
        NavHost(
            nav, startDestination = remember { if (AppMode.read) Tab.KHome.route else Tab.Home.route },
            modifier = Modifier.fillMaxSize().onGloballyPositioned { contentPos = it.positionInRoot() }.drawWithContent { backdrop.record { drawRect(Nn.Bg); this@drawWithContent.drawContent() }; drawLayer(backdrop) },
            enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
        ) {
            for (t in Tab.entries) composable(
                t.route,
                // tab ↔ tab: memudar singkat (bawaan fadeIn()/fadeOut() berupa pegas ±0,5 dtk, sehingga dua layar berat menumpuk lama selagi berpindah)
                enterTransition = { if (isTab(initialState.destination.route)) tabMorphIn else fadeIn() },
                exitTransition = { when { t == Tab.KHome && isComic(targetState.destination.route) -> comicUnder; isProfile(targetState.destination.route) -> stayUnder; isCat(targetState.destination.route) -> catUnderOut; isInner(targetState.destination.route) -> fadeOut(tween(FLY_FADE)); isTab(targetState.destination.route) -> ExitTransition.None; else -> fadeOut() } },
                popEnterTransition = { when { t == Tab.KHome && isComic(initialState.destination.route) -> EnterTransition.None; isProfile(initialState.destination.route) -> EnterTransition.None; isCat(initialState.destination.route) -> catUnderIn; isInner(initialState.destination.route) -> fadeIn(tween(FLY_FADE)); isTab(initialState.destination.route) -> EnterTransition.None; else -> fadeIn() } },
                popExitTransition = { if (isTab(targetState.destination.route)) tabMorphOut else fadeOut() },
            ) {
                CompositionLocalProvider(LocalAnimScope provides this) { Box(Modifier.fillMaxSize().background(Nn.Bg)) { when {
                    // Mode Baca terbuka untuk semua akun (tanpa keypass); hanya bila gerbang terbuka
                    t.isRead -> if (KomikConfig.open) when (t) {
                        Tab.KHome -> KomikHome(onOpen = { s, i ->
                            // ketukan ganda saat halamannya masih berganti diabaikan
                            if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) nav.navigate("k-detail/" + KomikRoute.enc(s, i))
                        }, onSearch = { goTab(nav, Tab.KCari) }, onGenre = openGenre, onRead = readComic, onOpenMature = { nav.navigate("k-mature") })
                        Tab.KCari -> KomikSearch(onRead = readComic) { s, i -> nav.navigate("k-detail/" + KomikRoute.enc(s, i)) }
                        else -> KomikFavorit({ s, i -> nav.navigate("k-detail/" + KomikRoute.enc(s, i)) }, readComic)
                    } else Box(Modifier.fillMaxSize())
                    t == Tab.Akun && readMode -> com.ninonime.app.ui.komik.KomikMore(onKeypass = { goTab(nav, homeTab) }, onAdmin = { nav.navigate("admin") })
                    t == Tab.Akun -> AkunScreen(onKeypass = { goTab(nav, homeTab) }, onAdmin = { nav.navigate("admin") })                                  // Akun selalu bisa dibuka (keluar, lihat keypass)
                    Account.access == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp)
                    }
                    Account.access == false -> GateScreen()                       // belum punya keypass
                    Account.needName -> NameGateScreen()                           // punya keypass, belum mengisi Nama Asli
                    // tab berisi daftar anime: di layar lebar mengetuk anime membuka Info di panel kanan (lihat TwoPane)
                    else -> TwoPane(t.route) { when (t) {
                        Tab.Home -> HomeScreen()
                        Tab.Jadwal -> JadwalScreen()
                        Tab.Cari -> CariScreen()
                        Tab.Favorit -> FavoritScreen()
                        else -> PlaceholderScreen(t)
                    } }
                } } }
            }
            composable("admin") { AdminScreen(onBack = { nav.popBackStack() }) }
            composable(
                "k-detail/{ref}?up={up}", arguments = listOf(navArgument("ref") { type = NavType.StringType }, navArgument("up") { type = NavType.StringType; defaultValue = "" }),
                enterTransition = { if (initialState.destination.route == Tab.KHome.route) comicIn else slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { if (targetState.destination.route?.startsWith("detail/") == true) slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) else comicOut },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e ->
                val ref = KomikRoute.dec(e.arguments?.getString("ref").orEmpty())
                if (ref != null && KomikConfig.open) CompositionLocalProvider(LocalAnimScope provides this) {
                    KomikDetailScreen(
                        ref.first, ref.second, onBack = { if (nav.currentBackStackEntry == e) nav.popBackStack() },
                        onDownload = { nav.navigate("k-unduh/" + KomikRoute.enc(ref.first, ref.second)) },
                        onOpen = { s, i -> nav.navigate("k-detail/" + KomikRoute.enc(s, i)) },
                        onChapters = { nav.navigate("k-chapters/" + KomikRoute.enc(ref.first, ref.second)) },
                        onRead = { ch -> nav.navigate("k-read/" + KomikRoute.enc(ref.first, ref.second) + "/" + KomikRoute.enc("ch", ch)) },
                        onGenre = { g -> openGenre(ref.first, g) },
                        // Ninokuu bisa dibuka tanpa keypass, NinoNime tidak
                        watch = if (Account.access != true || Account.needName) null else com.ninonime.app.ui.komik.WatchLink(
                            back = if (e.arguments?.getString("up") == "1") ({ if (nav.currentBackStackEntry == e) nav.popBackStack() }) else null,
                            open = { a, ask ->
                                if (nav.currentBackStackEntry == e) {
                                    if (a != null) {
                                        AnimeCache.put(a); val full = AnimeCache.get(a.id) ?: a
                                        nav.navigate("detail/${a.id}/manga?cat=${full.category.name}&src=${Uri.encode(full.sourceId)}")
                                    } else if (ask.words.isNotEmpty()) nav.navigate("a-find/" + KomikRoute.enc(ask.category.name, ask.words.joinToString("\n")))
                                }
                            },
                        ),
                    )
                }
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            composable(
                "k-find/{ref}", arguments = listOf(navArgument("ref") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e ->
                val ref = e.arguments?.getString("ref").orEmpty()
                val ask = remember(ref) { KomikRoute.dec(ref)?.let { (near, words) -> com.ninonime.app.data.MangaAsk(words.split('\n'), near.split(',').filter { it != "-" }) } }
                if (ask != null && KomikConfig.open) com.ninonime.app.ui.komik.KomikFind(ask, onBack = { nav.popBackStack() }) { s, i -> nav.navigate("k-detail/" + KomikRoute.enc(s, i)) }
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            // satu genre komik, terpisah dari tab Pencarian: dari chip di Info komik dan Genre Pilihan di Beranda Ninokuu
            composable(
                "k-genre/{ref}", arguments = listOf(navArgument("ref") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e ->
                val ref = KomikRoute.dec(e.arguments?.getString("ref").orEmpty())
                if (ref != null && KomikConfig.open) com.ninonime.app.ui.komik.KomikGenreScreen(ref.first, ref.second, onBack = { nav.popBackStack() }) { s, i -> nav.navigate("k-detail/" + KomikRoute.enc(s, i)) }
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            // pencarian NinoNime dari halaman komik; tab Cari sendiri milik Mode Tonton dan tidak bisa ditumpuk di atas Ninokuu
            composable(
                "a-find/{ref}", arguments = listOf(navArgument("ref") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e ->
                val ref = e.arguments?.getString("ref").orEmpty()
                val ask = remember(ref) { KomikRoute.dec(ref)?.let { (cat, words) -> com.ninonime.app.data.AnimeAsk(words.split('\n'), runCatching { ContentCategory.valueOf(cat) }.getOrDefault(ContentCategory.ANIME)) } }
                if (ask != null && Account.access == true) CompositionLocalProvider(LocalAnimScope provides this) { com.ninonime.app.ui.screens.AnimeFind(ask) { nav.popBackStack() } }
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            composable(
                "k-chapters/{ref}", arguments = listOf(navArgument("ref") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e ->
                val ref = KomikRoute.dec(e.arguments?.getString("ref").orEmpty())
                if (ref != null && KomikConfig.open) com.ninonime.app.ui.komik.KomikChapterList(ref.first, ref.second, onBack = { nav.popBackStack() },
                    onDownload = { nav.navigate("k-unduh/" + KomikRoute.enc(ref.first, ref.second)) },
                    onRead = { ch -> nav.navigate("k-read/" + KomikRoute.enc(ref.first, ref.second) + "/" + KomikRoute.enc("ch", ch)) })
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            // pembaca chapter: layar penuh, tanpa bilah bawah; masuk dengan memudar (bukan geser) supaya halaman tidak "terbang"
            composable(
                "k-read/{ref}/{ch}", arguments = listOf(navArgument("ref") { type = NavType.StringType }, navArgument("ch") { type = NavType.StringType }),
                enterTransition = { fadeIn(tween(220)) }, exitTransition = { fadeOut(tween(FLY_FADE)) },
                popEnterTransition = { fadeIn(tween(FLY_FADE)) }, popExitTransition = { fadeOut(tween(200)) },
            ) { e ->
                val ref = KomikRoute.dec(e.arguments?.getString("ref").orEmpty())
                val ch = KomikRoute.dec(e.arguments?.getString("ch").orEmpty())?.second
                if (ref != null && ch != null && KomikConfig.open) com.ninonime.app.ui.komik.KomikReaderScreen(ref.first, ref.second, ch, onBack = { nav.popBackStack() })
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            composable(
                "k-unduh/{ref}", arguments = listOf(navArgument("ref") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e ->
                val ref = KomikRoute.dec(e.arguments?.getString("ref").orEmpty())
                if (ref != null && KomikConfig.open) KomikUnduhScreen(ref.first, ref.second, onBack = { nav.popBackStack() })
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            composable(
                "k-mature",
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) {
                if (KomikConfig.open) com.ninonime.app.ui.komik.DoujinFolderScreen(
                    onBack = { nav.popBackStack() },
                    onRead = { slug, chId, page ->
                        val staged = com.ninonime.app.ui.komik.KomikResume.stage(com.ninonime.app.data.komik.DoujindesuSource.SOURCE_ID, slug, chId, page)
                        nav.navigate("k-read/" + KomikRoute.enc(com.ninonime.app.data.komik.DoujindesuSource.SOURCE_ID, slug) + "/" + KomikRoute.enc("ch", staged))
                    },
                )
                else LaunchedEffect(Unit) { nav.popBackStack() }
            }
            composable(
                "chat",
                // hanya bergerak saat masuk dari Beranda dan saat keluar ke Beranda; ketika profil/halaman lain dibuka di atasnya, chat diam
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { stayUnder }, popEnterTransition = { EnterTransition.None },
            ) { ChatScreen(onBack = { nav.popBackStack() }) }
            composable(
                "discuss",
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { DiscussListScreen(onBack = { nav.popBackStack() }) }
            composable(
                "radio",
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { com.ninonime.app.ui.screens.RadioScreen(onBack = { nav.popBackStack() }) }
            composable(
                "koleksi/{id}",
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e -> com.ninonime.app.ui.screens.MyListScreen(e.arguments?.getString("id")?.toLongOrNull() ?: 0L) { nav.popBackStack() } }
            composable(
                "mature",
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) {
                // Folder 18+: di layar lebar Info judul terbuka di panel kanan (dua panel), seperti "Lihat semua"
                CompositionLocalProvider(LocalAnimScope provides this) {
                    TwoPane("mature") { com.ninonime.app.ui.screens.MatureFolderScreen(onBack = { nav.popBackStack() }) }
                }
            }
            composable(
                "leader",
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { com.ninonime.app.ui.screens.leader.LeaderScreen(onBack = { nav.popBackStack() }) }
            composable(
                "profile/{uid}", arguments = listOf(navArgument("uid") { type = NavType.StringType }),
                // kartu profil naik dari bawah dan turun lagi saat ditutup; halaman di bawahnya diam
                enterTransition = { slideInVertically(tween(PAGE_MS, easing = PageEase)) { it } },
                popExitTransition = { slideOutVertically(tween(PAGE_MS, easing = PageEase)) { it } },
                exitTransition = { stayUnder }, popEnterTransition = { EnterTransition.None },
            ) { e ->
                // "me" = profil sendiri; selain itu uid pengguna (profil publik). Membuka uid sendiri juga ditampilkan sebagai profil sendiri.
                val id = e.arguments?.getString("uid")?.takeIf { it != "me" && it != com.ninonime.app.data.Supa.session?.userId }
                com.ninonime.app.ui.screens.profile.ProfileScreen(id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("profile-edit") })
            }
            composable(
                "profile-edit",
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } },
                exitTransition = { stayUnder }, popEnterTransition = { EnterTransition.None },
            ) { com.ninonime.app.ui.screens.EditProfileScreen(onBack = { nav.popBackStack() }) }
            composable(
                "person/{kind}/{id}", arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.IntType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e -> com.ninonime.app.ui.screens.PersonScreen(e.arguments?.getString("kind") == "v", e.arguments?.getInt("id") ?: 0, onBack = { nav.popBackStack() }) }
            composable(
                "thread/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e -> ThreadScreen(e.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() }) }
            composable(
                "detail/{id}/{from}?cat={cat}&src={src}",
                arguments = listOf(
                    navArgument("id") { type = NavType.IntType }, navArgument("from") { type = NavType.StringType },
                    navArgument("cat") { type = NavType.StringType; defaultValue = ContentCategory.ANIME.name },
                    navArgument("src") { type = NavType.StringType; defaultValue = "" },
                ),
                enterTransition = { fadeIn(tween(FLY_FADE)) }, exitTransition = { fadeOut(tween(FLY_FADE)) },
                popEnterTransition = { fadeIn(tween(FLY_FADE)) }, popExitTransition = { fadeOut(tween(FLY_FADE)) },
            ) { e ->
                // dibuka lewat "Tonton Animenya": halaman komiknya tepat di bawah, jadi "Lanjut ke Manga" cukup kembali
                val below: (() -> Unit)? = if (e.arguments?.getString("from") == "manga") ({ if (nav.currentBackStackEntry == e) nav.popBackStack() }) else null
                CompositionLocalProvider(LocalAnimScope provides this, com.ninonime.app.ui.screens.LocalMangaBelow provides below) {
                    DetailScreen(
                        e.arguments?.getInt("id") ?: 0, e.arguments?.getString("from").orEmpty(),
                        runCatching { ContentCategory.valueOf(e.arguments?.getString("cat").orEmpty()) }.getOrDefault(ContentCategory.ANIME),
                        Uri.decode(e.arguments?.getString("src").orEmpty()), onBack = { nav.popBackStack() },
                    )
                }
            }
            composable(
                "cat/{kind}/{genre}/{name}",
                arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("genre") { type = NavType.IntType }, navArgument("name") { type = NavType.StringType }),
                enterTransition = { slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeIn(tween(PAGE_MS / 2)) },
                popExitTransition = { slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { it } + fadeOut(tween(PAGE_MS, delayMillis = PAGE_MS / 3)) },
                exitTransition = { fadeOut(tween(FLY_FADE)) }, popEnterTransition = { fadeIn(tween(FLY_FADE)) },
            ) { e ->
                CompositionLocalProvider(LocalAnimScope provides this) {
                    // "Lihat semua": di layar lebar mengetuk anime membuka Info di panel kanan (dua panel), seperti tab utama
                    val kind = e.arguments?.getString("kind").orEmpty()
                    val genre = e.arguments?.getInt("genre") ?: 0
                    // tiap kunjungan punya ingatan sendiri: genre yang sama bisa dibuka lagi dari Info tanpa mengubah daftar di bawahnya
                    val visit = androidx.compose.runtime.saveable.rememberSaveable { java.util.UUID.randomUUID().toString() }
                    TwoPane("cat/$visit") {
                        CategoryScreen(kind, genre, Uri.decode(e.arguments?.getString("name").orEmpty()), visit, onBack = { nav.popBackStack() })
                    }
                }
            }
        }
        }
        }
        }
        // rel samping (tablet, dipilih di Akun): mekanisme sama dengan bilah bawah — mengecil saat digulir, meluncur keluar di halaman dalam
        if (side != null && barHide < 1f) SideRail(
            current = tab, onSelect = { goTab(nav, it) }, left = side == NavPos.LEFT,
            modifier = Modifier.align(if (side == NavPos.LEFT) Alignment.CenterStart else Alignment.CenterEnd),
            collapsed = navMin.value, onExpand = { navScroll.acc = 0f; navMin.value = false }, backdrop = backdrop, origin = contentPos, hide = barHide, tabs = barTabs,
        )
        // halaman dalam (Panel developer & Info anime) tanpa bilah bawah
        if (side == null && barHide < 1f) BottomBar(
            current = tab, onSelect = { goTab(nav, it) }, modifier = Modifier.align(Alignment.BottomCenter),
            // gulir ke bawah → bilah mengecil jadi 1 tombol (Mode Tonton & Mode Baca)
            collapsed = navMin.value, onExpand = { navScroll.acc = 0f; navMin.value = false }, backdrop = backdrop, origin = contentPos, hide = barHide,
            tabs = barTabs,
        )
        }
        // pemutar melayang di atas semua layar (halaman pemutar / mini / layar penuh / PiP)
        com.ninonime.app.ui.player.PlayerOverlay()
        if (!intro) com.ninonime.app.ui.screens.FinishHost { a ->
            com.ninonime.app.ui.player.PlayerHost.close(); AnimeCache.put(a)
            nav.navigate("detail/${a.id}/tamat?cat=${a.category.name}&src=${Uri.encode(a.sourceId)}")
        }
        com.ninonime.app.ui.screens.ChatChime()
        if (!intro) com.ninonime.app.ui.common.PlayerUpdateBar()      // pembaruan baru selagi menonton: bilah 10 detik di atas video
        // pop-up unduhan anime & komik; di atas pemutar karena unduhan juga dimulai dari sana
        if (!intro) com.ninonime.app.ui.download.DownloadPopHost(route, barHidden = barHide >= 0.5f, railLeft = side == NavPos.LEFT, backdrop = backdrop, origin = contentPos) { t ->
            // lewat goTab seperti bilah bawah, lalu halaman dalam yang ikut dipulihkan ditutup: yang dituju daftar unduhannya
            goTab(nav, t); nav.popBackStack(t.route, inclusive = false)
        }
        // login harian (popup otomatis saat belum diklaim / lewat 00.00 WIB)
        androidx.compose.runtime.SideEffect { com.ninonime.app.data.Updater.ready = !intro }
        com.ninonime.app.ui.common.ModeSplash()      // splash peralihan Tonton ↔ Baca (hanya bila gerbang Mode Baca terbuka)
        if (AppMode.soon) com.ninonime.app.ui.common.NnAlert(
            onDismissRequest = { AppMode.soon = false }, kicker = "Segera hadir",
            title = { Text("Ninokuu di NinoNime") },
            text = { Text("Mode Baca komik sedang disiapkan dan belum dibuka. Nantikan di pembaruan berikutnya.") },
            confirmButton = { com.ninonime.app.ui.common.NnTextButton(onClick = { AppMode.soon = false }) { Text("Oke") } },
        )
        com.ninonime.app.ui.screens.ExpGainHost(barHidden = barHide >= 0.5f)      // pil "+EXP" seperti Ninokuu PWA
        com.ninonime.app.ui.common.NnToastHost(if (com.ninonime.app.ui.download.PopSpace.used) 172.dp else 92.dp)
        com.ninonime.app.ui.common.WhatsNewHost(ready = !intro)
        com.ninonime.app.ui.screens.TopUpWatchHost(ready = !intro && com.ninonime.app.data.Updater.whatsNew == null)
        com.ninonime.app.ui.screens.DailyLoginHost(ready = !intro && com.ninonime.app.data.Updater.whatsNew == null)
        if (intro) com.ninonime.app.ui.common.IntroSplash(onReady = { introReady = true }) { intro = false; introReady = false }
    }
}

/** Ganti mode: kosongkan seluruh tumpukan lalu buka Beranda [t] sebagai satu-satunya dasar. */
private fun resetHome(nav: androidx.navigation.NavHostController, t: Tab) {
    nav.navigate(t.route) {
        popUpTo(nav.graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * Pindah tab tanpa menumpuk riwayat (seperti aplikasi Android pada umumnya); posisi tiap tab diingat. Semua perpindahan tab lewat sini.
 * Beranda selalu dituju dengan mundur, tidak pernah dengan restoreState: saat tab lain ditutup, Navigation bisa mencatat isi tab itu sebagai
 * "simpanan" Beranda, sehingga ketukan Beranda malah memunculkannya lagi (dulu terjadi setelah Favorit dibuka dari kartu unduhan).
 */
private fun goTab(nav: androidx.navigation.NavHostController, t: Tab) {
    // dasar tumpukan = Beranda mode aktif (bukan start destination awal NavHost, yang bisa milik mode lain)
    val home = if (AppMode.read) Tab.KHome.route else Tab.Home.route
    fun has(route: String) = runCatching { nav.getBackStackEntry(route) }.isSuccess
    // tabnya sudah ada di tumpukan (Beranda, atau tab yang sedang dibuka): halaman di atasnya ditutup; tab yang ditinggalkan demi Beranda disimpan
    if (has(t.route)) { nav.popBackStack(t.route, inclusive = false, saveState = t.route == home); return }
    if (t == Tab.Home || t == Tab.KHome) { resetHome(nav, t); return }
    nav.navigate(t.route) {
        if (has(home)) popUpTo(home) { saveState = true } else popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}


// Seperti versi web: halaman berganti hampir seketika, yang bergerak hanya poster yang terbang (400 ms, lihat SharedCover.kt).
private const val FLY_FADE = 140
/** Pindah tab: layar baru memudar masuk 120 ms, layar lama memudar keluar 80 ms (cukup untuk tidak "kedip", tanpa menumpuk dua layar berat lama-lama). */
/**
 * Pindah tab = morph tanpa kedipan: layar yang berada di atas memudar/membesar halus (300 ms, kurva lembut), layar di bawahnya
 * tetap utuh (opak) sampai tertutup sepenuhnya, jadi tidak pernah ada momen layar kosong/gelap di antara dua tab.
 * Maju/pindah: layar baru memudar masuk di atas. Kembali (pop): layar lama memudar keluar di atas layar tujuan.
 */
private val tabEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val tabMorphIn: EnterTransition = fadeIn(tween(300, easing = tabEase)) + scaleIn(tween(340, easing = tabEase), initialScale = .985f)
private val tabMorphOut: ExitTransition = fadeOut(tween(260, easing = tabEase)) + scaleOut(tween(300, easing = tabEase), targetScale = .985f)
private const val TAB_IN = 120
private const val TAB_OUT = 80
private fun isTab(route: String?) = route != null && Tab.entries.any { it.route == route }

/**
 * Pindah tab Mode Baca (Ninokuu, gaya iOS): layar baru meluncur pendek dari arah tab tujuan (kanan bila tab di kanan) dengan pegas
 * tanpa pantulan sambil memudar & sedikit membesar dari 98%; layar lama memudar cepat sambil bergeser sedikit ke arah berlawanan.
 * Isi tab disimpan (KomikCache), jadi yang bergerak sudah berisi, bukan kerangka kosong.
 */
private fun readIdx(route: String?) = Tab.READ.indexOfFirst { it.route == route }
private fun readDir(from: String?, to: String?): Int = if (readIdx(to) >= readIdx(from)) 1 else -1
private fun readTabIn(from: String?, to: String?): EnterTransition =
    // "fade through": layar lama lenyap dulu, baru layar baru memudar masuk dengan sedikit membesar dari 99%; tanpa geser samping & tanpa dua layar menumpuk (tidak bikin pusing)
    fadeIn(tween(240, delayMillis = 110, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) + scaleIn(tween(300, delayMillis = 110, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), initialScale = .99f)
private fun readTabOut(from: String?, to: String?): ExitTransition = fadeOut(tween(110, easing = LinearEasing))
/**
 * Halaman kategori ("Lihat semua", genre): didorong dari kanan dan ditarik kembali ke kanan, halaman di bawahnya bergeser sedikit
 * & meredup lalu kembali — gerak yang terlihat jelas, bukan tiba-tiba hilang. Kurva keluar-lembut ala iOS.
 */
private const val PAGE_MS = 440
private val PageEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
private val catUnderOut = slideOutHorizontally(tween(PAGE_MS, easing = PageEase)) { -it / 4 } + fadeOut(tween(PAGE_MS), targetAlpha = 0.35f)
private val catUnderIn = slideInHorizontally(tween(PAGE_MS, easing = PageEase)) { -it / 4 } + fadeIn(tween(PAGE_MS), initialAlpha = 0.35f)
/** Layar di bawah halaman yang meluncur di atasnya: tetap tampil (tanpa berubah) selama geser berlangsung, lalu dilepas. */
private val stayUnder = fadeOut(tween(PAGE_MS), targetAlpha = 1f)
/** Info komik dari Beranda Ninokuu: memudar di atas Beranda yang tetap tampil, sambil membesar sedikit. Menutupnya sama. */
private const val COMIC_MS = 300
private val comicUnder = fadeOut(tween(COMIC_MS), targetAlpha = 1f)
private val comicIn = fadeIn(tween(COMIC_MS)) + androidx.compose.animation.scaleIn(tween(COMIC_MS, easing = PageEase), initialScale = .96f)
private val comicOut = fadeOut(tween(COMIC_MS)) + androidx.compose.animation.scaleOut(tween(COMIC_MS, easing = PageEase), targetScale = .96f)
private fun isComic(route: String?) = route?.startsWith("k-detail/") == true
private fun isProfile(route: String?) = route?.startsWith("profile/") == true || route == "profile-edit"
private fun isCat(route: String?) = route?.startsWith("cat/") == true
private fun isInner(route: String?) = route?.startsWith("detail/") == true || route?.startsWith("k-detail/") == true || route?.startsWith("k-unduh/") == true || route?.startsWith("k-chapters/") == true || route?.startsWith("k-find/") == true || route?.startsWith("k-genre/") == true || route?.startsWith("a-find/") == true || route?.startsWith("k-read/") == true || route == "k-mature" || route?.startsWith("cat/") == true || route == "chat" ||
    route == "discuss" || route == "radio" || route == "leader" || route == "profile-edit" || route?.startsWith("profile/") == true || route?.startsWith("thread/") == true || route?.startsWith("person/") == true || route?.startsWith("koleksi/") == true


/** Layar tunggu saat server utama sedang tidak terjangkau tetapi kamu sudah masuk di sana. */
@Composable
private fun ReconnectScreen(onLogin: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(20.dp))
        Text("Menyambungkan ulang…", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Server utama sedang tidak terjangkau. Kamu tetap masuk; aplikasi akan terbuka sendiri begitu server pulih.",
            style = MaterialTheme.typography.bodySmall, color = Nn.Mu, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Text(
            if (busy) "Memeriksa…" else "Coba lagi sekarang", color = Nn.Gold, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = !busy) { busy = true; scope.launch { Supa.retryMain(); busy = false } }.padding(horizontal = 14.dp, vertical = 8.dp),
        )
        Text(
            "Masuk di server cadangan", color = Nn.Mu, fontSize = 12.5.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onLogin).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
