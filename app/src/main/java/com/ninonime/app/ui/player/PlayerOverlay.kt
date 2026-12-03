package com.ninonime.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.ui.screens.isWideWindow
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }
private val noRipple = MutableInteractionSource()

/**
 * Pemutar yang melayang di atas semua layar (dipasang sekali di App). Satu permukaan video dipakai di semua mode
 * (halaman pemutar, mini melayang, layar penuh, PiP) supaya video & halaman embed tidak dimuat ulang saat berpindah mode:
 * hanya letak & ukurannya yang beranimasi.
 */
@Composable
fun PlayerOverlay() {
    val mode = PlayerHost.mode
    if (mode == PlayerHost.Mode.HIDDEN) return
    val a = PlayerHost.anime ?: return
    val ctx = LocalContext.current
    remember { PlayerHost.init(ctx) }
    // sakelar 18+ dimatikan selagi memutar judul 18+ → pemutar ditutup seketika
    LaunchedEffect(MatureMode.show) { if (a.category == ContentCategory.MATURE && !MatureMode.show) PlayerHost.close() }
    FullscreenEffect(ctx.activity())
    BackHandler(enabled = mode == PlayerHost.Mode.FULL || PlayerHost.fullscreen) {
        when {
            PlayerHost.webCustom != null -> PlayerHost.webCustomHide?.invoke()
            PlayerHost.fullscreen -> PlayerHost.fullscreen = false
            else -> PlayerHost.minimize()
        }
    }
    var serverSheet by remember { mutableStateOf(false) }
    var speedSheet by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pip = PlayerHost.inPip
        val full = PlayerHost.fullscreen || pip
        val wide = isWideWindow()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navB = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val miniW = min(260.dp, maxWidth * 0.56f)
        val tx: Dp; val ty: Dp; val tw: Dp; val th: Dp
        when {
            full -> { tx = 0.dp; ty = 0.dp; tw = maxWidth; th = maxHeight }
            mode == PlayerHost.Mode.FULL && wide -> { tw = maxWidth * 0.62f; th = tw * 9f / 16f; tx = 20.dp; ty = top + 16.dp }
            mode == PlayerHost.Mode.FULL -> { tw = maxWidth; th = maxWidth * 9f / 16f; tx = 0.dp; ty = top }
            else -> { tw = miniW; th = miniW * 9f / 16f; tx = maxWidth - miniW - 12.dp; ty = maxHeight - th - MINI_BAR - 104.dp - navB }
        }
        val spec = if (full) snap<Dp>() else spring<Dp>(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)
        val x by animateDpAsState(tx, spec, label = "px"); val y by animateDpAsState(ty, spec, label = "py")
        val w by animateDpAsState(tw, spec, label = "pw"); val h by animateDpAsState(th, spec, label = "ph")
        val mini = mode == PlayerHost.Mode.MINI && !full
        val mw = maxWidth; val mh = maxHeight

        // mini-player bisa digeser: offset relatif terhadap posisi bawaan (kanan-bawah), ditahan di dalam layar & menempel ke sisi terdekat saat dilepas
        val dens = LocalDensity.current
        val scope = rememberCoroutineScope()
        val dxA = remember { Animatable(0f) }; val dyA = remember { Animatable(0f) }
        val edge = with(dens) { 8.dp.toPx() }
        val minDx = edge - with(dens) { tx.toPx() }; val maxDx = with(dens) { (mw - tw).toPx() } - edge - with(dens) { tx.toPx() }
        val minDy = with(dens) { top.toPx() } - with(dens) { ty.toPx() }
        val maxDy = with(dens) { (mh - th - MINI_BAR - navB).toPx() } - edge - with(dens) { ty.toPx() }
        val dragMod = Modifier.pointerInput(minDx, maxDx, minDy, maxDy) {
            detectDragGestures(
                onDrag = { c, d ->
                    c.consume()
                    scope.launch { dxA.snapTo((dxA.value + d.x).coerceIn(minDx, maxDx)); dyA.snapTo((dyA.value + d.y).coerceIn(minDy, maxDy)) }
                },
                onDragEnd = {
                    scope.launch { dxA.animateTo(if (dxA.value > (minDx + maxDx) / 2f) maxDx else minDx, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)) }
                },
            )
        }
        val ox = if (mini) with(dens) { dxA.value.toDp() } else 0.dp
        val oy = if (mini) with(dens) { dyA.value.toDp() } else 0.dp

        // halaman pemutar (di bawah video); menahan sentuhan supaya layar di belakangnya tidak ikut tersentuh
        if (mode == PlayerHost.Mode.FULL && !full) Box(Modifier.fillMaxSize().background(Nn.Bg).clickable(noRipple, null) {}) {
            if (wide) InfoPanel(Modifier.offset(x = tx + tw + 20.dp, y = top + 16.dp).width(mw - tw - 60.dp).height(mh - top - 16.dp - navB))
            else InfoPanel(Modifier.offset(y = ty + th).fillMaxWidth().height(mh - ty - th))
        }
        if (full) Box(Modifier.fillMaxSize().background(Color.Black).clickable(noRipple, null) {})

        // permukaan video (selalu di posisi komposisi yang sama)
        Box(
            Modifier.offset(x + ox, y + oy).size(w, h)
                .then(if (mini) Modifier.shadow(14.dp, RoundedCornerShape(14.dp, 14.dp, 0.dp, 0.dp)).clip(RoundedCornerShape(14.dp, 14.dp, 0.dp, 0.dp)) else Modifier)
                .background(Color.Black),
        ) {
            VideoSurface()
            val err = PlayerHost.error
            when {
                pip -> Unit
                mini -> Box(Modifier.fillMaxSize().clickable(noRipple, null) { PlayerHost.expand() }.then(dragMod))
                else -> {
                    PlayerControls(onServer = { serverSheet = true }, onSpeed = { speedSheet = true })
                    if (err != null) PlayerError(err) { serverSheet = true }
                }
            }
            if (PlayerHost.loading && !pip) CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp), color = Nn.Red, strokeWidth = 3.dp)
        }
        if (mini) MiniBar(Modifier.offset(x + ox, y + oy + h).width(w), dragMod)

        // layar penuh milik halaman embed (video HTML5 di WebView)
        PlayerHost.webCustom?.let { v -> AndroidView(factory = { v }, modifier = Modifier.fillMaxSize().background(Color.Black)) }
    }
    if (serverSheet) ServerSheet { serverSheet = false }
    if (speedSheet) SpeedSheet { speedSheet = false }
}

private val MINI_BAR = 46.dp

@OptIn(UnstableApi::class)
@Composable
private fun VideoSurface() {
    val s = PlayerHost.stream
    if (s?.isEmbed == true) { WebEmbed(s, Modifier.fillMaxSize()); return }
    AndroidView(
        factory = { c ->
            PlayerView(c).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                keepScreenOn = true
            }
        },
        update = { v -> PlayerHost.current; v.player = PlayerHost.player() },
        onRelease = { v -> v.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Bilah di bawah mini-player: judul, putar/jeda, tutup. Ketuk judul = buka lagi halaman pemutar. */
@Composable
private fun MiniBar(modifier: Modifier, drag: Modifier = Modifier) {
    val a = PlayerHost.anime ?: return
    Row(
        modifier.height(MINI_BAR).shadow(14.dp, RoundedCornerShape(0.dp, 0.dp, 14.dp, 14.dp)).clip(RoundedCornerShape(0.dp, 0.dp, 14.dp, 14.dp))
            .background(Nn.S2).clickable { PlayerHost.expand() }.then(drag).padding(start = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(a.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Episode ${PlayerHost.episode}", fontSize = 10.5.sp, color = Nn.Mu, maxLines = 1)
        }
        if (!PlayerHost.isEmbed) Box(Modifier.size(38.dp).clip(CircleShape).clickable { PlayerHost.toggle() }, contentAlignment = Alignment.Center) {
            Icon(NnIcons.get(if (PlayerHost.playing) "pause" else "play", 2.2f), if (PlayerHost.playing) "Jeda" else "Putar", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.size(38.dp).clip(CircleShape).clickable { PlayerHost.close() }, contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("x", 2.2f), "Tutup pemutar", tint = Nn.Tx, modifier = Modifier.size(19.dp))
        }
    }
}

/** Isi halaman pemutar di bawah video (HP) atau di samping video (tablet): judul, pengaturan, daftar episode. */
@Composable
private fun InfoPanel(modifier: Modifier) {
    val a = PlayerHost.anime ?: return
    var serverSheet by remember { mutableStateOf(false) }
    var speedSheet by remember { mutableStateOf(false) }
    Column(modifier.padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(a.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "Episode ${PlayerHost.episode}" + (PlayerHost.stream?.let { " · ${it.serverName} · ${it.quality}" } ?: ""),
                    fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.padding(top = 2.dp),
                )
            }
            RoundBtn("down", "Perkecil") { PlayerHost.minimize() }
            RoundBtn("x", "Tutup pemutar") { PlayerHost.close() }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EpisodeLike(a, PlayerHost.episode)
            Chip(PIcons.get("server"), PlayerHost.stream?.serverName ?: "Server", Modifier.weight(1f)) { serverSheet = true }
            Chip(PIcons.get("speed"), if (PlayerHost.speed == 1f) "Normal" else "${PlayerHost.speed}x", Modifier.weight(0.7f)) { speedSheet = true }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                .clickable { PlayerHost.setAuto(!PlayerHost.autoNext) }.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Lanjut otomatis", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                Text("Putar episode berikutnya saat selesai", fontSize = 11.5.sp, color = Nn.Mu)
            }
            Switch(
                PlayerHost.autoNext, { PlayerHost.setAuto(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedBorderColor = Nn.Line),
            )
        }
        var tab by remember(a.id) { mutableStateOf(0) }
        PlayerTabs(tab, { tab = it }, Modifier.padding(top = 16.dp, bottom = 10.dp))
        if (tab == 1) PlayerComments(a, Modifier.fillMaxWidth().weight(1f)) else {
            WatchHistory.ensure()
            LazyVerticalGrid(
                GridCells.Adaptive(58.dp), Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items((1..PlayerHost.total).toList(), key = { it }) { n ->
                    val on = n == PlayerHost.episode
                    val seen = WatchHistory.watched(a.id, n)
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier.height(44.dp).clip(shape).background(if (on) Nn.Red else Nn.S1)
                            .border(1.dp, if (on) Nn.Red else if (seen) Nn.RedT.copy(alpha = .35f) else Nn.Line, shape)
                            .clickable(enabled = !on) { PlayerHost.open(a, n) },
                        contentAlignment = Alignment.Center,
                    ) { Text("$n", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else if (seen) Nn.RedT else Nn.Tx) }
                }
            }
        }
    }
    if (serverSheet) ServerSheet { serverSheet = false }
    if (speedSheet) SpeedSheet { speedSheet = false }
}

@Composable
private fun RoundBtn(icon: String, desc: String, onClick: () -> Unit) =
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(icon, 2.2f), desc, tint = Nn.Tx, modifier = Modifier.size(20.dp))
    }

@Composable
private fun Chip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Icon(icon, null, tint = Nn.Gold, modifier = Modifier.size(17.dp))
    Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * Layar penuh: aplikasi diputar miring dan bilah sistem disembunyikan; keluar = kembali ke orientasi bawaan aplikasi.
 * Bilah status muncul lagi selama kendali pemutar tampil (ketuk layar) dan hilang bersama kendali; bilah navigasi tetap tersembunyi.
 */
@Composable
private fun FullscreenEffect(act: Activity?) {
    val fs = PlayerHost.fullscreen && PlayerHost.mode == PlayerHost.Mode.FULL
    val showBar = fs && PlayerHost.controlsShown && !PlayerHost.isEmbed
    DisposableEffect(fs, act) {
        if (act == null) return@DisposableEffect onDispose { }
        val ctl = WindowCompat.getInsetsController(act.window, act.window.decorView)
        fun restore() {
            act.requestedOrientation = if (act.resources.configuration.smallestScreenWidthDp >= 600) ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            else ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            ctl.show(WindowInsetsCompat.Type.systemBars())
        }
        if (fs) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose { if (fs) restore() }
    }
    // sinkron bilah dengan kendali; diulang tiap jendela kembali fokus karena sistem kadang menampilkan bilah lagi sendiri
    DisposableEffect(fs, showBar, act) {
        if (act == null || !fs) return@DisposableEffect onDispose { }
        val view = act.window.decorView
        val ctl = WindowCompat.getInsetsController(act.window, view)
        fun apply() {
            ctl.hide(WindowInsetsCompat.Type.navigationBars())
            if (showBar) ctl.show(WindowInsetsCompat.Type.statusBars()) else ctl.hide(WindowInsetsCompat.Type.statusBars())
        }
        apply()
        val l = android.view.ViewTreeObserver.OnWindowFocusChangeListener { has -> if (has) apply() }
        view.viewTreeObserver.addOnWindowFocusChangeListener(l)
        onDispose { if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(l) }
    }
}
