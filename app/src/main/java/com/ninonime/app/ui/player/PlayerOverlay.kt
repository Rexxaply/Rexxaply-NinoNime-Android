package com.ninonime.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.lerp as dpLerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.SeasonLogic
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.Anime
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.ui.screens.AlqanimeBatchSheet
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
    CastRestore()
    val mode = PlayerHost.mode
    if (mode == PlayerHost.Mode.HIDDEN) return
    val a = PlayerHost.anime ?: return
    val ctx = LocalContext.current
    remember { PlayerHost.init(ctx) }
    // sakelar 18+ dimatikan selagi memutar judul 18+ → pemutar ditutup seketika
    LaunchedEffect(MatureMode.show) { if (a.category == ContentCategory.MATURE && !MatureMode.show) PlayerHost.close() }
    FullscreenEffect(ctx.activity())
    LaunchedEffect(PlayerHost.fullscreen) { if (!PlayerHost.fullscreen) PlayerHost.locked = false }
    BackHandler(enabled = mode == PlayerHost.Mode.FULL || PlayerHost.fullscreen) {
        when {
            PlayerHost.locked -> Unit
            PlayerHost.webCustom != null -> PlayerHost.webCustomHide?.invoke()
            PlayerHost.fullscreen -> PlayerHost.fullscreen = false
            else -> PlayerHost.minimize()
        }
    }
    var serverSheet by remember { mutableStateOf(false) }
    var resSheet by remember { mutableStateOf(false) }
    var speedSheet by remember { mutableStateOf(false) }
    var ccSheet by remember { mutableStateOf(false) }
    var audioSheet by remember { mutableStateOf(false) }
    var settingsSheet by remember { mutableStateOf(false) }
    var batchSheet by remember { mutableStateOf(false) }
    var reportFirst by remember { mutableStateOf(false) }      // dibuka dari layar galat: langsung ke halaman Lapor rusak
    val n5Batch = a.takeIf { it.sourceId == AlqanimeSource.sourceId && it.category != ContentCategory.MATURE }
    // trek subtitle hilang (video/server berganti) selagi sheet terbuka: tutup, supaya tidak muncul sendiri saat trek ada lagi
    LaunchedEffect(PlayerHost.subtitleTracks.isEmpty()) { if (PlayerHost.subtitleTracks.isEmpty()) ccSheet = false }
    LaunchedEffect(PlayerHost.audioOptions.size > 1) { if (PlayerHost.audioOptions.size <= 1) audioSheet = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pip = PlayerHost.inPip
        val full = PlayerHost.fullscreen || pip
        val wide = isWideWindow()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navB = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val mw = maxWidth; val mh = maxHeight
        val miniW = min(260.dp, mw * 0.56f); val miniH = miniW * 9f / 16f
        // dua persegi tujuan: halaman pemutar (F) dan mini (M). p = 0 → F, p = 1 → M; saat diseret, p mengikuti jari (lihat pullToMinimize)
        val fx: Dp; val fy: Dp; val fw: Dp; val fh: Dp
        if (wide) { fy = top + 16.dp; fh = min(mw * 0.62f * 9f / 16f, (mh - fy - navB - 150.dp).coerceAtLeast(180.dp)); fw = fh * 16f / 9f; fx = 20.dp } else { fw = mw; fh = mw * 9f / 16f; fx = 0.dp; fy = top }
        val mx = mw - miniW - 12.dp; val my = mh - miniH - MINI_BAR - 104.dp - navB
        val prog = remember { Animatable(if (mode == PlayerHost.Mode.MINI) 1f else 0f) }
        LaunchedEffect(mode) { prog.animateTo(if (mode == PlayerHost.Mode.MINI) 1f else 0f, spring(1f, Spring.StiffnessMediumLow)) }
        val fsA = remember { Animatable(if (full) 1f else 0f) }
        LaunchedEffect(full) { if (full) fsA.snapTo(1f) else fsA.animateTo(0f, spring(1f, Spring.StiffnessMediumLow)) }
        val p = prog.value; val fs = fsA.value
        val x = dpLerp(dpLerp(fx, mx, p), 0.dp, fs); val y = dpLerp(dpLerp(fy, my, p), 0.dp, fs)
        val w = dpLerp(dpLerp(fw, miniW, p), mw, fs); val h = dpLerp(dpLerp(fh, miniH, p), mh, fs)
        val mini = mode == PlayerHost.Mode.MINI && !full

        // mini-player bisa digeser: offset relatif terhadap posisi bawaan (kanan-bawah); menempel ke sisi terdekat, atau menyelip ke samping
        val dens = LocalDensity.current
        val scope = rememberCoroutineScope()
        val dxA = remember { Animatable(0f) }; val dyA = remember { Animatable(0f) }
        val edge = with(dens) { 8.dp.toPx() }; val tab = 28.dp
        val mxPx = with(dens) { mx.toPx() }; val myPx = with(dens) { my.toPx() }
        val bounds = MiniBounds(
            minDx = edge - mxPx, maxDx = with(dens) { (mw - miniW).toPx() } - edge - mxPx,
            minDy = with(dens) { top.toPx() } - myPx, maxDy = with(dens) { (mh - miniH - MINI_BAR - navB).toPx() } - edge - myPx,
            w = with(dens) { miniW.toPx() },
        )
        fun dockDx(side: Int) = with(dens) { if (side > 0) (mw - tab).toPx() - mxPx else (tab - miniW).toPx() - mxPx }
        val dock = PlayerHost.docked
        // halaman pemutar dibuka lagi dari kondisi menyelip → kembalikan ke dalam layar agar mini berikutnya tidak di luar
        LaunchedEffect(mode) { if (mode == PlayerHost.Mode.FULL) dxA.snapTo(dxA.value.coerceIn(bounds.minDx, bounds.maxDx)) }
        val dragMod = Modifier.miniDrag(
            bounds, dxA, dyA, scope,
            onDock = { side -> PlayerHost.docked = side; scope.launch { dxA.animateTo(dockDx(side), spring(1f, Spring.StiffnessMediumLow)) } },
            onExpand = { PlayerHost.expand() },
        )
        val ox = with(dens) { dxA.value.toDp() } * p
        val oy = with(dens) { dyA.value.toDp() } * p

        // seret turun di video / judul (HP) atau di video (tablet) = mengecil ke mini mengikuti jari
        val pull = if (mode == PlayerHost.Mode.FULL && !full) Modifier.pullToMinimize(
            startArea = { o ->
                val fyPx = with(dens) { fy.toPx() }; val fxPx = with(dens) { fx.toPx() }
                val bottom = fyPx + with(dens) { fh.toPx() } + if (wide) 0f else with(dens) { 76.dp.toPx() }
                o.y in fyPx..bottom && o.x >= fxPx && o.x <= fxPx + with(dens) { fw.toPx() }
            },
            travelPx = (myPx - with(dens) { fy.toPx() }) * 0.75f, prog = prog, scope = scope, onMinimize = { PlayerHost.minimize() },
        ) else Modifier

        Box(Modifier.fillMaxSize().then(pull)) {
        // halaman pemutar (di bawah video); menahan sentuhan supaya layar di belakangnya tidak ikut tersentuh; memudar saat mengecil
        // Hanya ada di komposisi saat FULL atau selama masih terlihat memudar (alpha > 0 ⇒ p < 1/1.3). Dulu syaratnya p > 0.001, sehingga saat MINI (p = 1)
        // seluruh halaman pemutar tetap terpasang dengan alpha 0: tak terlihat, tapi tombol Episode di dalamnya masih menangkap ketukan di atas navbar.
        if ((mode == PlayerHost.Mode.FULL || (p > 0.001f && p < 0.76f)) && !full) Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = (1f - p * 1.3f).coerceIn(0f, 1f); translationY = p * 40.dp.toPx() }.background(Nn.Bg)
                .then(if (mode == PlayerHost.Mode.FULL) Modifier.clickable(noRipple, null) {} else Modifier),
        ) {
            if (wide) {
                // tablet: kiri = video + judul, tombol & lanjut otomatis di bawahnya; kanan = Episode / Komentar setinggi layar
                InfoPanel(Modifier.offset(x = fx, y = fy + fh).width(fw).height(mh - fy - fh - navB), header = true, list = false)
                InfoPanel(Modifier.offset(x = fx + fw + 24.dp, y = top).width(mw - fw - fx - 24.dp - 24.dp).height(mh - top - navB), header = false, list = true)
            } else InfoPanel(Modifier.offset(y = fy + fh).fillMaxWidth().height(mh - fy - fh), flat = true)
        }
        if (full) Box(Modifier.fillMaxSize().background(Color.Black).clickable(noRipple, null) {})

        // permukaan video (selalu di posisi komposisi yang sama)
        val corner = 14.dp * p * (1f - fs)
        val vShape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomStart = 0.dp, bottomEnd = 0.dp)
        Box(
            Modifier.offset(x + ox, y + oy).size(w, h).shadow(14.dp * p * (1f - fs), vShape).clip(vShape).background(Color.Black),
        ) {
            VideoSurface()
            if (PlayerHost.casting) CastBackdrop(a, mini)
            val err = PlayerHost.error
            when {
                pip -> Unit
                mini -> Box(Modifier.fillMaxSize().clickable(noRipple, null) { PlayerHost.expand() }.then(dragMod))
                else -> {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - p * 3f).coerceIn(0f, 1f) }) {
                        PlayerControls(onServer = { serverSheet = true }, onSpeed = { speedSheet = true }, onRes = { resSheet = true }, onCc = { ccSheet = true }, onAudio = { audioSheet = true }, onSettings = { settingsSheet = true })
                    }
                    if (err != null && p < 0.05f) PlayerError(err, onReport = { settingsSheet = true; reportFirst = true }, onServer = { serverSheet = true },
                        onBatch = if (n5Batch != null) ({ batchSheet = true }) else null)
                }
            }
            // spinner selama memuat daftar server, dan selama halaman embed drama disiapkan (teks status menyertainya)
            // satu-satunya spinner: kotak ber-inset sama dengan kendali, jadi pusatnya konsentris dengan tombol Play/Pause; teks status
            // dilepas ke bawah pusat (offset) sehingga tidak menggeser lingkaran. Buffering biasa hanya di mode halaman/layar penuh ExoPlayer.
            val blocking = PlayerHost.busyBlocking
            // menunggu server tanpa keterangan dari aksi lain: teks bertahap menurut lama menunggu (bergulir sendiri; berhenti saat tidak menunggu)
            val waiting = (PlayerHost.loading || PlayerHost.embedLoading) && PlayerHost.statusText == null && PlayerHost.error == null && !mini
            var waitStage by remember { mutableIntStateOf(0) }
            LaunchedEffect(waiting) {
                waitStage = 0
                if (waiting) { kotlinx.coroutines.delay(3_000); waitStage = 1; kotlinx.coroutines.delay(4_000); waitStage = 2 }
            }
            val embedWait = PlayerHost.embedLoading && !PlayerHost.loading
            val waitText = if (waiting) when (waitStage) {
                0 -> "Mencari server terbaik…"
                1 -> if (embedWait) "Menyiapkan stream HLS…" else "Menghubungkan ke server…"
                else -> if (embedWait) "Masih memuat, mohon tunggu…" else "Masih mencari, mohon tunggu…"
            } else null
            val statusLine = PlayerHost.statusText ?: waitText
            val buffering = PlayerHost.buffering && !PlayerHost.isEmbed && !mini && PlayerHost.error == null
            if ((blocking || buffering) && !pip) Box(Modifier.fillMaxSize().then(if (mini) Modifier else controlInsets(full)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(if (blocking) 36.dp else 40.dp), color = Nn.Red, strokeWidth = 3.dp)
                if (blocking) Crossfade(statusLine, animationSpec = tween(180), label = "status", modifier = Modifier.offset(y = 36.dp)) { t ->
                    if (t != null) Text(t, color = Nn.Mu, fontSize = 12.sp)
                }
            }
        }
        if (!full && (mini || p > 0.35f)) MiniBar(
            Modifier.offset(x + ox, y + oy + h).width(w).graphicsLayer { alpha = ((p - 0.4f) * 1.7f).coerceIn(0f, 1f) }, dragMod,
        )
        // menyelip ke samping: hanya gagang kecil yang terlihat; ketuk = keluar lagi, video tetap berjalan
        if (mini && dock != 0) Box(
            Modifier.offset(x + ox, y + oy).size(w, h + MINI_BAR).clip(RoundedCornerShape(14.dp)).background(Nn.S2.copy(alpha = .82f))
                .clickable(noRipple, null) {
                    PlayerHost.docked = 0
                    scope.launch { dxA.animateTo(if (dock > 0) bounds.maxDx else bounds.minDx, spring(0.8f, Spring.StiffnessMediumLow)) }
                },
        ) {
            Box(Modifier.align(if (dock > 0) Alignment.CenterStart else Alignment.CenterEnd).width(tab).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("down", 2.6f), "Tampilkan pemutar", tint = Nn.Tx, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (dock > 0) 90f else -90f })
            }
        }

        // layar penuh milik halaman embed (video HTML5 di WebView)
        PlayerHost.webCustom?.let { v -> AndroidView(factory = { v }, modifier = Modifier.fillMaxSize().background(Color.Black)) }
        }
    }
    if (CastHost.sheet) CastSheet { CastHost.sheet = false }
    if (serverSheet) ServerSheet { serverSheet = false }
    if (batchSheet && n5Batch != null) AlqanimeBatchSheet(n5Batch) { batchSheet = false }
    if (resSheet) ResolusiSheet { resSheet = false }
    if (speedSheet) SpeedSheet { speedSheet = false }
    if (settingsSheet) PlayerSettingsSheet(reportFirst) { settingsSheet = false; reportFirst = false }
    // video berganti / trek hilang selagi sheet terbuka: tutup, jangan tampilkan daftar kosong
    if (ccSheet && PlayerHost.subtitleTracks.isNotEmpty()) SubtitleSheet { ccSheet = false }
    // pilihan audio hilang (server/episode berganti) selagi sheet terbuka: tutup, jangan tampilkan daftar kosong
    if (audioSheet && PlayerHost.audioOptions.size > 1) AudioSheet { audioSheet = false }
    PlayerHost.clipSrc?.let { src ->
        com.ninonime.app.ui.screens.ClipEditorScreen(src, PlayerHost.clipStartMs, PlayerHost.clipEndMs) { PlayerHost.closeClip() }
    }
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
            }
        },
        update = { v ->
            PlayerHost.current; v.player = PlayerHost.player()
            v.keepScreenOn = !PlayerHost.sleepHold && !PlayerHost.casting      // setelah timer tidur berbunyi, layar boleh mati sendiri
            val style = PlayerHost.subStyle
            v.subtitleView?.let { if (it.tag != style) { it.applyStyle(style); it.tag = style } }
            // kendali bawah (seekbar + tombol) menutupi tepi bawah video saat tampil: subtitle diangkat setinggi bilah itu, lalu turun lagi saat kendali hilang
            val lift = if (PlayerHost.controlsShown && PlayerHost.mode == PlayerHost.Mode.FULL && !PlayerHost.inPip) (68 * v.resources.displayMetrics.density).toInt() else 0
            v.subtitleView?.let { if (it.paddingBottom != lift) it.setPadding(0, 0, 0, lift) }
        },
        onRelease = { v -> v.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * Subtitle tanam: tebal + garis tepi hitam (terbaca di adegan terang maupun gelap), ukuran/warna/latar/posisi sesuai pilihan
 * pengguna. Ukuran font bawaan berkas (ASS/SSA bisa sangat besar) diabaikan supaya ukurannya seragam.
 */
@OptIn(UnstableApi::class)
private fun SubtitleView.applyStyle(s: SubStyle) {
    setStyle(CaptionStyleCompat(s.textArgb, s.backgroundArgb, android.graphics.Color.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)))
    setApplyEmbeddedStyles(!s.overridesEmbedded)
    setApplyEmbeddedFontSizes(false)
    setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * s.scale)
    setBottomPaddingFraction(s.bottomFraction)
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
            Text(if (PlayerHost.isLocal) "Folder Lokal" else com.ninonime.app.data.EpCode.label(a.category, PlayerHost.episode), fontSize = 10.5.sp, color = Nn.Mu, maxLines = 1)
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
private fun InfoPanel(modifier: Modifier, header: Boolean = true, list: Boolean = true, flat: Boolean = false) {
    val a = PlayerHost.anime ?: return
    var serverSheet by remember { mutableStateOf(false) }
    var resSheet by remember { mutableStateOf(false) }
    // tablet memecahnya jadi dua: header (kiri, di bawah video) dan list (kanan); HP memakai keduanya dalam satu kolom
    // tablet: kolom kiri (header saja, di bawah video) digulir penuh; HP tetap, karena daftar episode di bawahnya yang menggulir
    // HP (flat): seluruh isi (info, tab, episode / komentar) satu kolom yang menggulir bebas; video tetap di atas layar sebagai pemutar yang menempel
    val scrollAll = (header && !list) || flat
    Column(
        modifier
            .then(if (flat) Modifier.imePadding() else Modifier)
            .then(if (scrollAll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(start = if (header && list) 18.dp else 0.dp, end = if (header && list) 18.dp else 0.dp, bottom = if (scrollAll) 24.dp else 0.dp),
    ) {
        if (header) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(a.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (PlayerHost.isLocal) "Folder Lokal · ${PlayerHost.localIdx + 1}/${PlayerHost.localList.size}"
                    else com.ninonime.app.data.EpCode.label(a.category, PlayerHost.episode) + (PlayerHost.stream?.let { s ->
                        // resolusi mengikuti varian yang SEDANG dimuat atau resolusi asli yang terdeteksi ExoPlayer
                        " · ${serverDisplayName(s.serverName)} · ${PlayerHost.qualityText()}"
                    } ?: ""),
                    fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (PlayerHost.canClip) Box(Modifier.size(40.dp).clip(CircleShape).clickable { PlayerHost.openClip() }, contentAlignment = Alignment.Center) {
                Icon(PIcons.get("clip", 2.2f), "Clip", tint = Nn.Tx, modifier = Modifier.size(20.dp))
            }
            if (!PlayerHost.isLocal) com.ninonime.app.ui.screens.EpDownloadButton(a, PlayerHost.episode, PlayerHost.epInfos[PlayerHost.episode], size = 36.dp)
            RoundBtn("down", "Perkecil") { PlayerHost.minimize() }
            RoundBtn("x", "Tutup pemutar") { PlayerHost.close() }
        }
        val syn = a.synopsis.ifBlank { com.ninonime.app.data.AnimeCache.get(a.id)?.synopsis.orEmpty() }.trim()
        if (syn.isNotEmpty()) PlayerSynopsis(syn, a.id, if (scrollAll) null else 170.dp)
        // Server + Resolusi bersebelahan (Resolusi selebar isinya, Server memakai sisa lebar); Kecepatan ada di kendali pemutar
        if (!PlayerHost.isLocal) Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EpisodeLike(a, PlayerHost.episode)
            Chip(PIcons.get("server"), serverLabel(), Modifier.weight(1f)) { serverSheet = true }
            Chip(PIcons.get("res"), resLabel(), Modifier.widthIn(min = 96.dp)) { resSheet = true }
        }
        if (!PlayerHost.isLocal) CastCard(Modifier.padding(top = 10.dp))
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                .clickable { PlayerHost.setAuto(!PlayerHost.autoNext) }.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Lanjut otomatis", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                Text(if (PlayerHost.isLocal) "Putar video berikutnya di folder saat selesai" else "Putar episode berikutnya saat selesai", fontSize = 11.5.sp, color = Nn.Mu)
            }
            Switch(
                PlayerHost.autoNext, { PlayerHost.setAuto(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedBorderColor = Nn.Line),
            )
        }
        }
        if (list && PlayerHost.isLocal) {
            LocalPlaylist(flat, Modifier.padding(top = 16.dp).then(if (flat) Modifier else Modifier.weight(1f)))
        } else if (list) {
        var tab by remember(a.id) { mutableStateOf(0) }
        PlayerTabs(tab, { tab = it }, Modifier.padding(top = 16.dp, bottom = 10.dp))
        // DRAMA bersesi: chip Season di atas daftar; season yang sedang diputar dibuka otomatis (juga saat lanjut ke season berikutnya)
        val codes = PlayerHost.codes
        val groups = remember(codes) { if (a.category == ContentCategory.DRAMA) SeasonLogic.group(codes) else emptyList() }
        var season by remember(a.id) { mutableStateOf(EpCode.season(PlayerHost.episode)) }
        LaunchedEffect(PlayerHost.episode) { if (a.category == ContentCategory.DRAMA) season = EpCode.season(PlayerHost.episode) }
        val shown = if (SeasonLogic.isFlat(groups)) codes else codes.filter { EpCode.season(it) == season }
        if (tab == 1) PlayerComments(a, Modifier.fillMaxWidth().then(if (flat) Modifier else Modifier.weight(1f)), flat) else if (flat) {
            WatchHistory.ensure()
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.ninonime.app.ui.common.SeasonChips(groups, season, { season = it })
                shown.chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (n in row) EpCell(a, n, Modifier.weight(1f))
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        } else {
            WatchHistory.ensure()
            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.ninonime.app.ui.common.SeasonChips(groups, season, { season = it })
                LazyVerticalGrid(
                    GridCells.Adaptive(58.dp), Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(shown.size, key = { i -> "${shown[i]}_$i" }) { idx -> val n = shown[idx]; EpCell(a, n, Modifier) }
                }
            }
        }
        }
    }
    if (serverSheet) ServerSheet { serverSheet = false }
    if (resSheet) ResolusiSheet { resSheet = false }
}

/** Daftar video satu folder (mode Folder Lokal) sebagai pengganti tab Episode/Komentar; ketuk = putar. */
@Composable
private fun LocalPlaylist(flat: Boolean, modifier: Modifier) {
    val l = PlayerHost.localList
    @Composable
    fun RowItem(i: Int) {
        val on = i == PlayerHost.localIdx
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier.fillMaxWidth().clip(shape).background(if (on) Nn.Red.copy(alpha = .16f) else Nn.S1).border(1.dp, if (on) Nn.RedT.copy(alpha = .5f) else Nn.Line, shape)
                .clickable(enabled = !on) { PlayerHost.openLocal(l, i) }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.RedT else Nn.Mu, modifier = Modifier.widthIn(min = 22.dp))
            Text(l[i].title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
    Column(modifier.fillMaxWidth()) {
        Text("Video di folder ini (${l.size})", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, modifier = Modifier.padding(bottom = 8.dp))
        if (flat) Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { l.indices.forEach { RowItem(it) } }
        else LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(l.indices.toList(), key = { it }) { RowItem(it) }
        }
    }
}

@Composable
private fun EpCell(a: Anime, n: Int, mod: Modifier) {
    val on = n == PlayerHost.episode
    val seen = WatchHistory.watched(a.id, n)
    val shape = RoundedCornerShape(12.dp)
    Box(
        mod.height(44.dp).clip(shape).background(if (on) Nn.Red else Nn.S1)
            .border(1.dp, if (on) Nn.Red else if (seen) Nn.RedT.copy(alpha = .35f) else Nn.Line, shape)
            .clickable(enabled = !on) { PlayerHost.open(a, n) },
        contentAlignment = Alignment.Center,
    ) { Text(com.ninonime.app.data.EpCode.cell(a.category, n), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else if (seen) Nn.RedT else Nn.Tx) }
}

/**
 * Sinopsis di halaman pemutar, di atas tombol Like: tampil ±5 baris; sisanya terbuka dengan "Selengkapnya".
 * Saat terbuka, tinggi dibatasi [maxOpen] dan isinya bisa digulir, supaya daftar episode di bawahnya tidak terdorong habis.
 */
@Composable
private fun PlayerSynopsis(text: String, key: Any, maxOpen: Dp?) {
    var open by remember(key) { mutableStateOf(false) }
    var cut by remember(key, text) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).animateContentSize()) {
        Box(if (open && maxOpen != null) Modifier.heightIn(max = maxOpen).verticalScroll(rememberScrollState()) else Modifier) {
            Text(
                text, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu,
                maxLines = if (open) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!open) cut = it.hasVisualOverflow },
            )
        }
        if (cut || open) Row(
            Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(if (open) "Sembunyikan" else "Selengkapnya", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.RedT)
            Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.RedT, modifier = Modifier.size(14.dp).rotate(if (open) -90f else 90f))
        }
    }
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
    val showBar = false   // layar penuh: bilah status tetap tersembunyi saat layar diketuk (hanya muncul sementara bila ditarik dari atas)
    DisposableEffect(fs, act) {
        if (act == null) return@DisposableEffect onDispose { }
        val ctl = WindowCompat.getInsetsController(act.window, act.window.decorView)
        fun restore() {
            com.ninonime.app.ui.common.OrientationPolicy.apply(act)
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
        // beberapa HP (ROM) mengabaikan show() yang dipanggil di frame yang sama dengan ketukan; ulangi sebentar lagi
        val again = Runnable { apply() }
        view.postDelayed(again, 60); view.postDelayed(again, 250); view.postDelayed(again, 600)
        val l = android.view.ViewTreeObserver.OnWindowFocusChangeListener { has -> if (has) apply() }
        view.viewTreeObserver.addOnWindowFocusChangeListener(l)
        onDispose { view.removeCallbacks(again); if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(l) }
    }
}
