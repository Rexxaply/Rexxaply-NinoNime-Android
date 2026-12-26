package com.ninonime.app.ui.download

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.ninonime.app.data.AppMode
import com.ninonime.app.data.Push
import com.ninonime.app.data.Supa
import com.ninonime.app.data.download.CustomCovers
import com.ninonime.app.data.download.DlSnap
import com.ninonime.app.data.download.DownloadPop
import com.ninonime.app.data.download.PopState
import com.ninonime.app.data.komik.KomikConfig
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikPop
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.komik.KomikCover
import com.ninonime.app.ui.komik.KomikFavState
import com.ninonime.app.ui.nav.Tab
import com.ninonime.app.ui.nav.glassEffect
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.screens.FavStore
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/** Ruang yang dipakai kartu mini di bawah layar, supaya pesan singkat muncul di atasnya. */
object PopSpace { var used by mutableStateOf(false) }

/**
 * Pop-up unduhan anime dan komik di atas semua layar. Aturan tampilnya di [PopState]; di sini hanya letak dan perpindahan halamannya.
 * [onTab] membuka tab di dasar tumpukan. [barHidden] = bilah bawah tidak ada, jadi kartunya boleh turun.
 */
@Composable
fun DownloadPopHost(route: String?, barHidden: Boolean, railLeft: Boolean, backdrop: GraphicsLayer, origin: Offset, onTab: (Tab) -> Unit) {
    val read = AppMode.read
    var last by remember { mutableStateOf<DlSnap?>(null) }
    LaunchedEffect(Unit) { KomikDownloads.autoHideDone() }
    LaunchedEffect(Unit) {
        snapshotFlow { DownloadPop.animeLive() + KomikPop.live() }.collect { live ->
            DownloadPop.seen(live, last?.takeIf { live.isEmpty() }?.let { if (it.comic) KomikPop.ended(it) else DownloadPop.ended(it) })
        }
    }
    val st = DownloadPop.state
    LaunchedEffect(st.turn, st.expanded) { if (st.expanded) { delay(PopState.OPEN_MS); DownloadPop.collapse() } }
    LaunchedEffect(DownloadPop.ending) { if (DownloadPop.ending != null) { delay(PopState.END_MS); DownloadPop.endingShown() } }
    AskNotif(st.turn)
    OpenPage(route, onTab)

    // di halaman Unduhan yang bersangkutan progresnya sudah terlihat; unduhan jenis lain tetap ditampilkan
    val covered = PlayerHost.mode == PlayerHost.Mode.FULL
    val atAnime = !covered && route == Tab.Favorit.route && FavStore.tab == 2
    val atComic = !covered && route == Tab.KFavorit.route && KomikFavState.sub == "unduhan"
    val anime = if (atAnime) null else DownloadPop.anime()
    val comic = if (atComic) null else KomikPop.now()
    val now = (if (read) comic ?: anime else anime ?: comic) ?: DownloadPop.ending?.takeIf { if (it.comic) !atComic else !atAnime }
    // membaca dan menonton layar penuh tidak diganggu
    val quiet = st.dismissed || PlayerHost.fullscreen || PlayerHost.inPip || route?.startsWith("k-read/") == true || AppMode.switchingTo != null
    val show = now != null && !quiet
    if (now != null) last = now
    DisposableEffect(show) { PopSpace.used = show; onDispose { PopSpace.used = false } }

    BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 14.dp)) {
        val mini = PlayerHost.mode == PlayerHost.Mode.MINI && PlayerHost.docked == 0
        val videoW = min(260.dp, maxWidth * .56f)
        // pemutar mini ada di kanan bawah: di layar sempit kartunya naik ke atasnya
        val overVideo = mini && maxWidth < PopSize.miniW + videoW + 24.dp
        val foot by animateDpAsState(
            when { overVideo -> 104.dp + 46.dp + videoW * 9f / 16f + 12.dp; route?.startsWith("k-unduh/") == true -> 84.dp; barHidden || covered -> 18.dp; else -> 96.dp },
            spring(.9f, 300f), label = "popFoot",
        )
        val end = railLeft && !mini
        AnimatedVisibility(
            show, Modifier.align(if (end) Alignment.BottomEnd else Alignment.BottomStart).padding(bottom = foot),
            enter = fadeIn(spring(stiffness = 420f)) + slideInVertically(spring(.82f, 320f)) { it / 2 } + scaleIn(spring(.82f, 320f), .9f, TransformOrigin(if (end) 1f else 0f, 1f)),
            exit = fadeOut(spring(stiffness = 520f)) + slideOutVertically(spring(1f, 420f)) { it / 2 } + scaleOut(spring(1f, 420f), .94f, TransformOrigin(if (end) 1f else 0f, 1f)),
        ) {
            val s = now ?: last ?: return@AnimatedVisibility
            // salinan isi layar untuk latar kaca tidak memuat halaman pemutar, jadi di atasnya kartunya dibuat pekat
            val blur = Build.VERSION.SDK_INT >= 31 && !covered
            var at by remember { mutableStateOf(Offset.Zero) }
            DownloadPopCard(
                s, st.expanded, maxWidth, onOpen = { DownloadPop.collapse(); DownloadPop.open = s.comic }, onClose = { DownloadPop.dismiss() },
                modifier = Modifier.onGloballyPositioned { at = it.positionInRoot() }, solid = !blur,
                glass = {
                    if (Build.VERSION.SDK_INT >= 31) {
                        val px = with(LocalDensity.current) { 14.dp.toPx() }
                        val fx = remember(px) { glassEffect(px) }
                        Box(Modifier.matchParentSize().graphicsLayer { renderEffect = fx }.drawBehind { translate(origin.x - at.x, origin.y - at.y) { drawLayer(backdrop) } })
                    }
                },
            ) { m ->
                if (s.comic) KomikCover(s.cover, s.src, s.title, m.background(Nn.S2))
                else Box(m.background(Nn.S2)) { PosterImage(CustomCovers.coverOf(CustomCovers.videoKey(s.animeId), s.cover), s.title, Modifier.fillMaxSize()) }
            }
        }
    }
}

/** Membuka halaman Unduhan yang diminta. Anime ada di NinoNime dan komik di Ninokuu, jadi modenya dipindahkan dulu bila perlu. */
@Composable
private fun OpenPage(route: String?, onTab: (Tab) -> Unit) {
    val want = DownloadPop.open
    LaunchedEffect(want, AppMode.read, AppMode.switchingTo) {
        if (want == null || AppMode.switchingTo != null) return@LaunchedEffect
        if (want != AppMode.read) { if (KomikConfig.open) AppMode.requestSwitch() else DownloadPop.open = null; return@LaunchedEffect }
        if (PlayerHost.mode == PlayerHost.Mode.FULL) PlayerHost.minimize()
        // sudah di Favorit: cukup ganti bagiannya. Membuka ulang tabnya membuat Favorit Ninokuu kembali ke Koleksi
        if (want) { KomikFavState.sub = "unduhan"; if (route != Tab.KFavorit.route) onTab(Tab.KFavorit) }
        else { FavStore.tab = 2; if (route != Tab.Favorit.route) onTab(Tab.Favorit) }
        DownloadPop.open = null
    }
}

/** Tanpa izin ini progresnya tidak tampil di notifikasi (Android 13 ke atas). Ditanyakan sekali, saat unduhan pertama dimulai. */
@Composable
private fun AskNotif(turn: Int) {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(turn) {
        if (turn == 0 || Build.VERSION.SDK_INT < 33 || Push.canPost(ctx)) return@LaunchedEffect
        val sp = Supa.prefs()
        if (sp.getBoolean("dl_notif_asked", false)) return@LaunchedEffect
        sp.edit().putBoolean("dl_notif_asked", true).apply()
        runCatching { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
