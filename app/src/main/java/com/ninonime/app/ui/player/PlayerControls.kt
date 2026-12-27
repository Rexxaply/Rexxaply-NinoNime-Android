package com.ninonime.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.animateFloat
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay

/** Ikon khusus pemutar (garis 24×24, gaya sama dengan NnIcons). */
internal object PIcons {
    private val PATHS = mapOf(
        "full" to listOf("M4 9V4h5", "M20 9V4h-5", "M4 15v5h5", "M20 15v5h-5"),
        "unfull" to listOf("M9 4v5H4", "M15 4v5h5", "M9 20v-5H4", "M15 20v-5h5"),
        "pip" to listOf("M21 11V6a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h5", "M14 14h7v6h-7z"),
        "next" to listOf("M6 5l9 7-9 7z", "M18 5v14"),
        "rew" to listOf("M4 12a8 8 0 1 0 2.3-5.6", "M4 4v4h4"),
        "server" to listOf("M4 5h16v5H4z", "M4 14h16v5H4z", "M7.5 7.5h.01", "M7.5 16.5h.01"),
        "speed" to listOf("M12 13l4-4", "M4.2 17a8 8 0 1 1 15.6 0"),
        "res" to listOf("M3 6h18v12H3z", "M7 10v4", "M7 12h3", "M10 10v4", "M14 10v4h1a2 2 0 0 0 2-2a2 2 0 0 0-2-2z"),
        "clip" to listOf("M6 9a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", "M6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", "M20 4 8.12 15.88", "M14.47 14.48 20 20", "M8.12 8.12 12 12"),
        "cc" to listOf("M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M10.5 10.2a2.2 2.2 0 1 0 0 3.6", "M17.5 10.2a2.2 2.2 0 1 0 0 3.6"),
        "audio" to listOf("M4 15v-3a8 8 0 0 1 16 0v3", "M4 14h3v6H4z", "M17 14h3v6h-3z"),
        "download" to listOf("M12 4v11", "m7 11 5 5 5-5", "M5 20h14"),
        "cast" to listOf("M3 8V6a1 1 0 0 1 1-1h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-6", "M3 12a7 7 0 0 1 7 7", "M3 16a3 3 0 0 1 3 3", "M3 19.4v.1"),
        "pin" to listOf("M9 4h6l-1 6 3.5 3v2h-11v-2L10 10z", "M12 15v6"),
        "flag" to listOf("M5 21V4", "M5 4h12l-2 4 2 4H5"),
        "tune" to listOf("M4 7h9", "M17 7h3", "M15 5v4", "M4 17h3", "M11 17h9", "M9 15v4"),
        "vol" to listOf("M11 5L6 9H2v6h4l5 4z", "M15.5 8.5a5 5 0 0 1 0 7", "M18.5 5.5a9 9 0 0 1 0 13"),
        "mute" to listOf("M11 5L6 9H2v6h4l5 4z", "M16 9l6 6", "M22 9l-6 6"),
        "sun" to listOf("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z", "M12 2v2", "M12 20v2", "M4.9 4.9l1.4 1.4", "M17.7 17.7l1.4 1.4", "M2 12h2", "M20 12h2", "M4.9 19.1l1.4-1.4", "M17.7 6.3l1.4-1.4"),
    )
    private val cache = HashMap<String, ImageVector>()
    fun get(name: String, w: Float = 2f): ImageVector = cache.getOrPut("$name/$w") {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        PATHS[name].orEmpty().forEach { d ->
            b.addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        b.build()
    }
}

internal fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0); val h = s / 3600; val m = (s % 3600) / 60; val ss = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%02d:%02d".format(m, ss)
}

private val noRipple = MutableInteractionSource()

@Composable
private fun CtlBtn(icon: ImageVector, desc: String, size: Int = 40, iconSize: Int = 22, tint: Color = Color.White, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(iconSize.dp))
    }

/** Tombol mundur/maju 5 detik: panah melingkar + angka 5 (maju = dicerminkan). */
@Composable
private fun Seek5(forward: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(PIcons.get("rew"), if (forward) "Maju 5 detik" else "Mundur 5 detik", tint = Color.White,
            modifier = Modifier.size(30.dp).graphicsLayer { scaleX = if (forward) -1f else 1f })
        Text("5", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }

/**
 * Kendali di atas video (mode FULL & layar penuh). Ketuk video = tampil/sembunyi; hilang sendiri 3,5 dtk saat diputar.
 * Stream embed hanya mendapat bilah atas (pemutar web punya kendalinya sendiri; layar di bawahnya tetap bisa disentuh).
 */
/** Lepas pengaturan kecerahan khusus jendela (nilai -1 = ikuti sistem) supaya bilah status/pengaturan cepat bisa mengubahnya lagi. */
private fun releaseBrightness(act: android.app.Activity?) {
    val w = act?.window ?: return
    if (w.attributes.screenBrightness != android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        w.attributes = w.attributes.also { it.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
}

@Composable
internal fun PlayerControls(onServer: () -> Unit, onSpeed: () -> Unit, onRes: () -> Unit = onServer, onCc: () -> Unit = {}, onAudio: () -> Unit = {}, onSettings: () -> Unit = {}) {
    val embed = PlayerHost.isEmbed
    val shown = PlayerHost.controlsShown
    fun setShown(v: Boolean) { PlayerHost.controlsShown = v }
    LaunchedEffect(Unit) { PlayerHost.controlsShown = true }
    var poke by remember { mutableIntStateOf(0) }
    LaunchedEffect(shown, poke, PlayerHost.playing, PlayerHost.casting) { if (shown && PlayerHost.playing && !PlayerHost.casting) { delay(3500); setShown(false) } }
    val full = PlayerHost.fullscreen
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val act = remember(ctx) { var c = ctx; while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext; c as? android.app.Activity }
    val am = remember(ctx) { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
    var dimmed by remember { mutableStateOf(false) }
    // kembalikan kecerahan ke kendali sistem (bilah status bisa mengatur lagi) saat keluar layar penuh / pemutar ditutup
    LaunchedEffect(full) { if (!full) releaseBrightness(act) }
    androidx.compose.runtime.DisposableEffect(full, act) {
        onDispose { releaseBrightness(act); dimmed = false }
    }

    if (embed) {
        TopRow(full, onServer, onRes, onCc, onAudio, onSettings, Modifier.background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))))
        return
    }
    if (full && PlayerHost.locked) { LockedLayer(); return }
    // gestur geser-waktu & tahan-2x (hanya Direct yang sudah punya durasi; embed & layar terkunci sudah keluar di atas)
    val haptic = LocalHapticFeedback.current
    var seekPrev by remember { mutableStateOf<Pair<Long, Long>?>(null) }      // (posisi tujuan, posisi awal) selama menggeser
    val used = remember { booleanArrayOf(false) }                              // gestur ini sudah dipakai: lepas jari tidak boleh jadi ketukan
    val gesturesOn = PlayerHost.durMs > 0 && PlayerHost.error == null
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { PlayerHost.holdSpeedEnd() } }
    // rangkaian lompat ±5 dtk (ketuk ganda lalu ketuk lagi di sisi yang sama); aturannya di SkipFlow
    var run by PlayerHost::skipRun
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { PlayerHost.skipRun = SkipRun() } }
    var skipLast by remember { mutableStateOf(SkipStack.State(true, 1, 0)) }       // isi overlay selagi animasi keluar
    val tapScope = androidx.compose.runtime.rememberCoroutineScope()
    val tapPending = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }          // toggle kendali yang menunggu: batal bila ternyata ketuk ganda
    // layar penuh: geser vertikal separuh kiri = kecerahan, separuh kanan = volume (HUD di sisi yang digeser)
    var hud by remember { mutableStateOf<Pair<Int, Float>?>(null) }   // (-1 kecerahan | 1 volume, nilai 0..1)
    var hudTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(hudTick) { if (hud != null) { delay(900); hud = null } }
    LaunchedEffect(run.stack) {
        if (run.stack != null) { delay(SkipStack.WINDOW_MS); run = SkipFlow.fade(run) }
        else if (run.running) {
            delay(SkipFlow.FADE_MS)
            if (run.restoreControlsOnEnd) { setShown(true); poke++ }      // waktu sembunyi otomatisnya mulai dari awal
            run = SkipFlow.end(run)
        }
    }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // ketuk ditangani sendiri (tanpa tunda detectTapGestures): 1× = toggle kendali (ditunda sebentar), 2× cepat = lompat ±5 dtk,
            // ketukan berikutnya selagi jendela terbuka = menumpuk. Lepas tahan-2x / selesai geser ditandai [used] dan tidak dihitung.
            detectTapGestures(
                onTap = { o ->
                    if (used[0]) { used[0] = false; return@detectTapGestures }
                    val fwd = o.x > size.width / 2f
                    tapPending[0]?.cancel()
                    run = SkipFlow.tap(run, fwd, android.os.SystemClock.uptimeMillis(), PlayerHost.controlsShown)
                    if (run.first != null) tapPending[0] = tapScope.launch {
                        delay(SkipStack.DOUBLE_TAP_MS)
                        val show = SkipFlow.showAfterSingle(run)
                        run = SkipFlow.single(run); setShown(show); poke++
                    } else {
                        run.stack?.let { skipLast = it }
                        setShown(false)      // selama animasinya hanya bilah waktu dan tulisan detiknya yang tampil
                        PlayerHost.seekBy(if (fwd) SkipStack.STEP_MS else -SkipStack.STEP_MS)
                    }
                },
            )
        }.pointerInput(gesturesOn) {
            if (!gesturesOn) { used[0] = false; return@pointerInput }
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                used[0] = false
                // fase 1: tunggu sampai bergeser melewati ambang, lepas, atau 350 ms lewat (= tahan)
                var moved: androidx.compose.ui.input.pointer.PointerInputChange? = null; var ended = false
                val held = withTimeoutOrNull(SeekGesture.HOLD_MS) {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || c.isConsumed || ev.changes.size > 1 || !c.pressed) { ended = true; return@withTimeoutOrNull Unit }
                        val d = c.position - down.position
                        if (kotlin.math.abs(d.x) > slop || kotlin.math.abs(d.y) > slop) { moved = c; return@withTimeoutOrNull Unit }
                    }
                }
                if (held == null) {
                    // TAHAN: 2x selama jari menempel; selesai/batal/komposisi berganti → kecepatan kembali (finally)
                    if (!PlayerHost.holdSpeedStart()) return@awaitEachGesture
                    used[0] = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id }
                            if (c == null || !c.pressed) break
                            c.consume()
                        }
                    } finally { PlayerHost.holdSpeedEnd() }
                    return@awaitEachGesture
                }
                val first = moved
                if (ended || first == null) return@awaitEachGesture
                // GESER: hanya bila dominan horizontal & tidak mulai dari tepi (area gestur kembali sistem)
                val w = size.width.toFloat()
                val dx0 = first.position.x - down.position.x; val dy0 = first.position.y - down.position.y
                if (kotlin.math.abs(dx0) <= kotlin.math.abs(dy0) || SeekGesture.isEdgeStart(down.position.x, w, 24.dp.toPx())) return@awaitEachGesture
                val start = PlayerHost.posMs; val dur = PlayerHost.durMs
                var commit = false
                if (!PlayerHost.scrubStart()) return@awaitEachGesture
                try {
                    used[0] = true
                    var cur: androidx.compose.ui.input.pointer.PointerInputChange = first
                    while (true) {
                        if (cur.isConsumed) break                               // gestur lain (mis. geser vertikal) mengambil alih
                        cur.consume()
                        val t = SeekGesture.preview(start, cur.position.x - down.position.x, w, dur)
                        seekPrev = t to start; PlayerHost.scrubTo(t)
                        val ev = awaitPointerEvent()
                        cur = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!cur.pressed) { commit = true; break }
                    }
                } finally {
                    seekPrev = null
                    PlayerHost.scrubEnd(commit)                                    // seek akhir saat jari dilepas; batal = tanpa seek
                }
            }
        }.pointerInput(full) {
            if (!full) return@pointerInput
            var side = 1; var v = 0f
            detectVerticalDragGestures(
                onDragStart = { o ->
                    // batas aman: tarikan dari tepi atas (bilah status) atau tepi bawah (navigasi) tidak mengubah kecerahan/volume
                    side = if (o.y < 56.dp.toPx() || o.y > size.height - 32.dp.toPx()) 0 else if (o.x < size.width / 2f) -1 else 1
                    v = if (side == 0) 0f else if (side < 0) {
                        val cur = act?.window?.attributes?.screenBrightness ?: -1f
                        if (cur >= 0f) cur else (android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
                    } else am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                },
                onDragEnd = { hudTick++ }, onDragCancel = { hudTick++ },
                onVerticalDrag = { change, dy ->
                    if (side == 0) return@detectVerticalDragGestures
                    change.consume()
                    v = (v - dy / (size.height * 0.75f)).coerceIn(0f, 1f)
                    if (side < 0) {
                        act?.window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = v.coerceAtLeast(0.01f) } }; dimmed = true
                    } else {
                        val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                        am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, kotlin.math.round(v * max).toInt(), 0)
                        if (PlayerHost.muted && v > 0f) PlayerHost.mute(false)
                    }
                    hud = side to v; hudTick++
                },
            )
        },
    ) {
        AnimatedVisibility(shown, enter = fadeIn(), exit = if (run.running) fadeOut(androidx.compose.animation.core.tween(90)) else fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color(0x73000000))
                    // layar penuh (tablet/HP berponi): kendali tidak masuk ke area poni kamera dan diberi tepi supaya tidak terpotong
                    .then(controlInsets(full)),
            ) {
                TopRow(full, onServer, onRes, onCc, onAudio, onSettings, Modifier.align(Alignment.TopCenter))
                // memuat awal / "Memuat audio…" / "Menyiapkan stream…": tombol tengah disembunyikan, spinner tunggal milik overlay yang tampil
                if (!PlayerHost.busyBlocking) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Seek5(false) { PlayerHost.seekBy(-5_000); poke++ }
                    Box(Modifier.size(62.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { PlayerHost.toggle(); poke++ }, contentAlignment = Alignment.Center) {
                        Icon(NnIcons.get(if (PlayerHost.playing) "pause" else "play", 2.2f), if (PlayerHost.playing) "Jeda" else "Putar", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Seek5(true) { PlayerHost.seekBy(5_000); poke++ }
                }
                BottomButtons(full, onSpeed, { poke++ }, Modifier.align(Alignment.BottomCenter))
                if (full) Box(Modifier.align(Alignment.CenterStart).padding(start = 22.dp)) {
                    CtlBtn(NnIcons.get("lock", 2.2f), "Kunci layar") { PlayerHost.locked = true; PlayerHost.controlsShown = false }
                }
            }
        }
        // bilah waktu berdiri sendiri: ketuk ganda dan geser waktu tetap menampilkannya selagi kendali tersembunyi, tanpa berkedip saat berpindah
        val bar = SkipFlow.seekBar(run, shown, seekPrev != null)
        AnimatedVisibility(bar, enter = fadeIn(androidx.compose.animation.core.tween(120)), exit = fadeOut(androidx.compose.animation.core.tween(220))) {
            Box(Modifier.fillMaxSize()) {
                // tanpa latar gelap kendali, bayangan tipis di dasar menjaga waktunya terbaca di adegan terang
                val shade by androidx.compose.animation.core.animateFloatAsState(if (bar && !shown) 1f else 0f, androidx.compose.animation.core.tween(200), label = "bayangBilah")
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp).graphicsLayer { alpha = shade }
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x80000000)))),
                )
                Box(Modifier.fillMaxSize().then(controlInsets(full))) { SeekRow(full, enabled = shown, { poke++ }, Modifier.align(Alignment.BottomCenter)) }
            }
        }
        SkipPill(full, lifted = bar, Modifier.align(Alignment.BottomStart).then(controlInsets(full))) { poke++ }
        hud?.let { (side, v) ->
            Column(
                Modifier.align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 32.dp).width(38.dp).clip(RoundedCornerShape(12.dp))
                    // warna tidak hitam murni + garis tipis: tetap terlihat di atas bilah hitam (letterbox) di tepi video, jadi isinya tak tampak keluar dari latar
                    .background(Color(0xE61B2030)).border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(12.dp)).padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(PIcons.get(if (side < 0) "sun" else if (v <= 0f || PlayerHost.muted) "mute" else "vol"), null, tint = Color.White, modifier = Modifier.size(17.dp))
                Box(Modifier.width(5.dp).height(76.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44FFFFFF)), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(v).background(Nn.Gold))
                }
                Text(
                    "${kotlin.math.round(v * 100).toInt()}%", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        // geser-waktu (kendali tertutup): pil tujuan di atas-tengah; bilah merah bawaan ikut bergerak (lihat SeekRow)
        if (!shown) seekPrev?.let { (target, start) ->
            val dur = PlayerHost.durMs
            Column(Modifier.align(Alignment.TopCenter).padding(top = if (full) 22.dp else 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color(0xB3000000)).padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(SeekGesture.label(target, dur), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
                    Text(SeekGesture.deltaLabel(target - start), color = if (target >= start) Nn.Gold else Color(0xFFFFB4B4), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
        }
        // tahan-2x: badge "2x" + chevron vektor mengalir, pop-up masuk/keluar
        AnimatedVisibility(
            PlayerHost.holdBoost, modifier = Modifier.align(Alignment.TopCenter).padding(top = if (full) 22.dp else 14.dp),
            enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(0.6f, 600f), initialScale = .6f) + fadeIn(androidx.compose.animation.core.tween(120)),
            exit = androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(140), targetScale = .7f) + fadeOut(androidx.compose.animation.core.tween(140)),
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color(0xB3000000)).padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("2x", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                FlowChevrons(fwd = true, count = 2, size = 16.dp, period = 700)
            }
        }
        // umpan balik lompat bertumpuk: di ATAS kendali supaya tidak tertutup ikon ±5; pop-up masuk/keluar, angka memantul tiap bertambah
        val sk = skipLast
        AnimatedVisibility(
            run.stack != null, modifier = Modifier.align(if (sk.fwd) Alignment.CenterEnd else Alignment.CenterStart),
            enter = fadeIn(androidx.compose.animation.core.tween(100)), exit = fadeOut(androidx.compose.animation.core.tween(SkipFlow.FADE_MS.toInt())),
        ) { SkipOverlay(sk) }
    }
}

/**
 * Inset kotak kendali. Layar penuh: menghindari poni kamera + tepi 16/6 dp. Dipakai bersama oleh kendali dan spinner di overlay
 * supaya titik tengah keduanya identik (spinner konsentris dengan tombol Play/Pause, juga di landscape berponi).
 */
@Composable
internal fun controlInsets(full: Boolean): Modifier =
    if (full) Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 16.dp, vertical = 6.dp) else Modifier

/**
 * Chevron vektor yang menyala berurutan sambil bergeser sedikit ke arah [fwd] (berulang selama dipasang). Dipakai badge tahan-2x, overlay lompat, dan tombol lewati.
 */
@Composable
private fun FlowChevrons(fwd: Boolean, count: Int, size: androidx.compose.ui.unit.Dp, period: Int, modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "chev")
    val p by t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(period, easing = androidx.compose.animation.core.LinearEasing)), label = "p")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(-(size.value * .3f).dp)) {
        repeat(count) { i ->
            val k = if (fwd) i else count - 1 - i
            // gelombang menyapu dari chevron pertama ke terakhir menurut arah; tiap chevron: naik lalu turun dalam satu siklus
            Icon(
                NnIcons.get("chev", 2.6f), null, tint = Color.White,
                modifier = Modifier.size(size).graphicsLayer {      // dibaca saat menggambar saja: tidak menyusun ulang tampilan tiap bingkai
                    val ph = ((p - k * .22f) % 1f + 1f) % 1f
                    val w = if (ph < .5f) ph * 2f else (1f - ph) * 2f
                    alpha = .3f + .7f * w; rotationZ = if (fwd) 0f else 180f; translationX = (if (fwd) 1 else -1) * 3.dp.toPx() * w
                },
            )
        }
    }
}

/**
 * Overlay lompat bertumpuk: setengah lingkaran yang menempel di tepi video, riak tiap ketukan, chevron mengalir, dan total "+10s" tepat di
 * tengah tingginya. Lebarnya dibatasi supaya tidak menyentuh bagian tengah video, tegak maupun miring.
 */
@Composable
private fun SkipOverlay(sk: SkipStack.State) {
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    val ripple = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(sk.count, sk.fwd) {
        pop.snapTo(.82f)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.32f, stiffness = 700f))
    }
    LaunchedEffect(sk) { ripple.snapTo(0f); ripple.animateTo(1f, androidx.compose.animation.core.tween(420)) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = if (sk.fwd) Alignment.CenterEnd else Alignment.CenterStart) {
        val w = minOf(maxWidth * .36f, maxHeight * .62f)
        Box(
            Modifier.width(w).fillMaxHeight().drawBehind {
                // lingkaran yang melewati kedua sudut di tepi video dan menjorok sejauh lebar bidang ini
                val half = size.height / 2f; val r = (size.width * size.width + half * half) / (2f * size.width)
                val arc = androidx.compose.ui.graphics.Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset(if (sk.fwd) r else size.width - r, half), r))
                }
                clipRect {
                    clipPath(arc) {
                        drawRect(Color.White.copy(alpha = .16f))
                        val t = ripple.value
                        drawCircle(Color.White.copy(alpha = .16f * (1f - t)), size.width * (.3f + .9f * t), androidx.compose.ui.geometry.Offset(size.width / 2f, half))
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FlowChevrons(fwd = sk.fwd, count = 3, size = 22.dp, period = 800)
                Text(SkipStack.label(sk), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
            }
        }
    }
}

/** Layar penuh terkunci: sentuhan apa pun tidak berefek selain memunculkan gembok sebentar; ketuk gembok = buka kunci. */
@Composable
private fun LockedLayer() {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(show) { if (show) { delay(2500); show = false } }
    Box(Modifier.fillMaxSize().clickable(noRipple, null) { show = true }) {
        AnimatedVisibility(show, modifier = Modifier.align(Alignment.CenterStart).padding(start = 22.dp), enter = fadeIn(), exit = fadeOut()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0x99000000)).clickable { PlayerHost.locked = false }, contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("lock", 2.4f), "Buka kunci", tint = Nn.Gold, modifier = Modifier.size(24.dp))
                }
                Text("Buka kunci", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun TopRow(full: Boolean, onServer: () -> Unit, onRes: () -> Unit, onCc: () -> Unit, onAudio: () -> Unit, onSettings: () -> Unit, modifier: Modifier) {
    val a = PlayerHost.anime
    Row(
        modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (full) Arrangement.Start else Arrangement.spacedBy(6.dp),      // portrait: ikon lebih sedikit, jarak lebih lega
    ) {
        CtlBtn(NnIcons.get(if (full) "back" else "down", 2.2f), if (full) "Keluar layar penuh" else "Perkecil") {
            if (full) { PlayerHost.webCustomHide?.invoke(); PlayerHost.fullscreen = false } else PlayerHost.minimize()
        }
        if (full && a != null) Text(
            if (PlayerHost.isLocal) a.title else "${a.title} · ${com.ninonime.app.data.EpCode.ep(a.category, PlayerHost.episode)}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
        ) else Spacer(Modifier.weight(1f))
        if (!PlayerHost.isEmbed && !PlayerHost.casting) CtlBtn(PIcons.get(if (PlayerHost.muted) "mute" else "vol"), if (PlayerHost.muted) "Aktifkan suara" else "Senyapkan") { PlayerHost.mute(!PlayerHost.muted) }
        // CC hanya muncul bila ExoPlayer melaporkan trek subtitle tanam; MP4 hardsub (0 trek) dan halaman embed tidak menampilkannya
        if (!PlayerHost.isEmbed && PlayerHost.subtitleTracks.isNotEmpty())
            CtlBtn(PIcons.get("cc"), if (PlayerHost.subtitle >= 0) "Subtitle (aktif)" else "Subtitle (mati)", tint = if (PlayerHost.subtitle >= 0) Nn.Gold else Color.White, onClick = onCc)
        // Audio hanya muncul bila ada lebih dari satu pilihan (trek tanam ExoPlayer dan/atau varian audio dari sumber)
        if (!PlayerHost.isEmbed && !PlayerHost.casting && PlayerHost.audioOptions.size > 1)
            CtlBtn(PIcons.get("audio"), "Audio", onClick = onAudio)
        // Server, Resolusi, dan Clip hanya di layar penuh: mode halaman (portrait) sudah punya ketiganya di panel tepat di bawah video.
        // Folder Lokal: Server/Resolusi online tidak relevan
        if (full && !PlayerHost.isLocal) {
            CtlBtn(PIcons.get("server"), "Server", onClick = onServer)
            CtlBtn(PIcons.get("res"), "Resolusi", onClick = onRes)
        }
        if (full && !PlayerHost.isLocal && !PlayerHost.isEmbed) CtlBtn(PIcons.get("cast"), "Putar di PC") { CastHost.start() }
        if (full && PlayerHost.canClip) CtlBtn(PIcons.get("clip"), "Clip") { PlayerHost.openClip() }
        // portrait: sisa waktu tidak muat bersama CC & Audio di layar 360dp; ikon emas sudah menandai timer aktif
        if (full) SleepBadge(onSettings)
        val sleeping by remember { derivedStateOf { (PlayerHost.sleepAtEnd && !PlayerHost.isEmbed) || PlayerHost.sleepLeftMs > 0 } }      // tidak menggambar ulang bilah tiap detik
        CtlBtn(PIcons.get("tune"), "Pengaturan pemutar", tint = if (sleeping) Nn.Gold else Color.White, onClick = onSettings)
        // video ada di PC: tidak ada PiP / layar penuh di HP
        if (Pip.supported && !PlayerHost.casting) CtlBtn(PIcons.get("pip"), "Gambar dalam gambar") { Pip.enter() }
        if (!PlayerHost.casting) CtlBtn(PIcons.get(if (full) "unfull" else "full"), if (full) "Keluar layar penuh" else "Layar penuh") {
            if (full) PlayerHost.webCustomHide?.invoke()
            PlayerHost.fullscreen = !full
        }
    }
}

/**
 * Letak bilah waktu dari dasar video. Mode tegak: videonya pendek dan subtitle yang menyatu dengan gambarnya (tidak bisa digeser) mulai sekitar
 * 15 dp dari dasar, jadi bilahnya ditaruh di bawahnya (titik merah 0-14 dp) dan tombol di atas dua baris subtitle. [mid] = pusat garisnya,
 * [touch] = tinggi daerah sentuhnya, [above] = tempat tombol di atasnya.
 */
private class BarPlace(val mid: androidx.compose.ui.unit.Dp, val touch: androidx.compose.ui.unit.Dp, val above: androidx.compose.ui.unit.Dp)
private val BAR_FULL = BarPlace(18.dp, 28.dp, 32.dp)
private val BAR_PAGE = BarPlace(7.dp, 44.dp, 48.dp)
private fun barPlace(full: Boolean) = if (full) BAR_FULL else BAR_PAGE

/** Tombol kanan bawah (kecepatan, episode sebelum/berikut), tepat di atas [SeekRow]. */
@Composable
private fun BottomButtons(full: Boolean, onSpeed: () -> Unit, poke: () -> Unit, modifier: Modifier) =
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = barPlace(full).above), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.weight(1f))
        Pill(PIcons.get("speed"), if (PlayerHost.speed == 1f) "1x" else "${PlayerHost.speed}x".replace(".0x", "x"), onSpeed)
        if (PlayerHost.hasPrev) Pill(NnIcons.get("back", 2.2f), "Sebelumnya") { PlayerHost.prev(); poke() }
        if (PlayerHost.hasNext) Pill(PIcons.get("next"), if (PlayerHost.isLocal) "Berikutnya" else PlayerHost.nextLabel) { PlayerHost.next(); poke() }
    }

/** Bilah waktu + tulisan waktu. [enabled] = bisa digeser (hanya saat kendali tampil; selain itu sentuhannya milik video di belakangnya). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekRow(full: Boolean, enabled: Boolean, poke: () -> Unit, modifier: Modifier) {
    val dur = PlayerHost.durMs
    var drag by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(enabled) { if (!enabled) drag = null }      // kendali tertutup selagi digeser: bilahnya kembali ke posisi putar
    val place = barPlace(full)
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp).offset(y = place.touch / 2 - place.mid).height(place.touch), verticalAlignment = Alignment.CenterVertically) {
        // posisi tampilan: geser Slider > pratinjau geser-layar > posisi putar
        val scrub = PlayerHost.seekPreview
        val pos = drag?.let { (it * dur).toLong() } ?: scrub ?: PlayerHost.posMs
        // lebar label tetap (angka rata, lebar mengikuti durasi total saja) supaya bilah tidak memanjang/memendek saat waktu berganti
        val lw = if (dur >= 3_600_000) 52.dp else 38.dp
        val tnum = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        Text(fmtTime(pos), color = Color.White, fontSize = 11.5.sp, style = tnum, maxLines = 1, softWrap = false, modifier = Modifier.width(lw))
        Slider(
            value = if (dur > 0) (drag ?: ((scrub ?: PlayerHost.posMs).toFloat() / dur)).coerceIn(0f, 1f) else 0f,
            onValueChange = { drag = it; poke() },
            onValueChangeFinished = { drag?.let { PlayerHost.seekTo((it * dur).toLong()) }; drag = null },
            enabled = dur > 0 && enabled,
            thumb = { Box(Modifier.size(14.dp).clip(CircleShape).background(Nn.Red)) },
            track = { st ->
                val f = ((st.value - st.valueRange.start) / (st.valueRange.endInclusive - st.valueRange.start)).coerceIn(0f, 1f)
                // bilah buffer putih transparan (pre-download di depan posisi putar), di antara latar dan progres merah
                val bf = com.ninonime.app.data.clip.ClipMath.bufferFrac(PlayerHost.bufMs, dur, f)
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(bf).fillMaxHeight().background(Color.White.copy(alpha = 0.45f)))
                    Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Nn.Red))
                }
            },
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp).height(place.touch),
        )
        Text(if (dur > 0) fmtTime(dur) else "--:--", color = Color.White, fontSize = 11.5.sp, style = tnum, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(lw))
    }
}

/**
 * Tombol "Lewati Intro (70s)" di pojok kiri bawah video. Tetap ada saat kendali tersembunyi; saat bilah waktu tampil ia naik ke atasnya.
 * Letak mendatarnya selalu sama, jadi tidak melompat saat layar diketuk.
 */
@Composable
private fun SkipPill(full: Boolean, lifted: Boolean, modifier: Modifier, poke: () -> Unit) {
    // posisi berdetak tiap 0,5 dtk: yang digambar ulang hanya saat tulisannya berganti
    val label by remember { derivedStateOf { PlayerHost.skipLabel } }
    var last by remember { mutableStateOf("") }      // isi tombol selagi memudar
    LaunchedEffect(label) { if (label.isNotEmpty()) last = label }
    val bottom by androidx.compose.animation.core.animateDpAsState(if (lifted) barPlace(full).above else 14.dp, androidx.compose.animation.core.tween(220), label = "lewatiNaik")
    val corner = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
    AnimatedVisibility(
        label.isNotEmpty(), modifier.padding(start = 12.dp, bottom = bottom),
        enter = fadeIn(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(260), .86f, corner),
        exit = fadeOut(androidx.compose.animation.core.tween(180)) + androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(180), .9f, corner),
    ) {
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.clip(shape).background(Color(0x8C0B1018)).border(1.dp, Color(0x40FFFFFF), shape).clickable { PlayerHost.skipSegment(); poke() }.padding(start = 12.dp, end = 9.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(label.ifEmpty { last }, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
            FlowChevrons(fwd = true, count = 2, size = 15.dp, period = 1100)
        }
    }
}

@Composable
private fun Pill(icon: ImageVector, label: String, onClick: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
) {
    Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

/** Galat pemutaran di atas video: coba lagi / pilih server lain / unduh batch (NinoNime 5). */
@Composable
internal fun PlayerError(msg: String, onReport: () -> Unit, onServer: () -> Unit, onBatch: (() -> Unit)? = null) = Column(
    Modifier.fillMaxSize().background(Color(0xCC000000)).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(msg, color = Color.White, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(NnIcons.get("refresh"), "Coba lagi") { PlayerHost.retry() }
        if (PlayerHost.streams.indices.any { it !in PlayerHost.failed && it != PlayerHost.current }) Pill(PIcons.get("server"), "Server lain", onServer)
        if (onBatch != null) Pill(PIcons.get("download"), "Unduh Batch", onBatch)
        if (PlayerHost.canReport) Pill(PIcons.get("flag"), "Lapor", onReport)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Lembar Server & Resolusi, Kecepatan
// ---------------------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NnSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
) { Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) { content() } }

@Composable
internal fun SheetTitle(t: String, sub: String) = Column(Modifier.padding(top = 6.dp, bottom = 12.dp)) {
    Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
    Text(sub, fontSize = 12.5.sp, color = Nn.Mu)
}

@Composable
internal fun Option(label: String, sub: String?, on: Boolean, tag: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(if (on) Nn.Red.copy(alpha = .16f) else Nn.S1)
            .border(1.dp, if (on) Nn.RedT.copy(alpha = .5f) else Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx)
            if (sub != null) Text(sub, fontSize = 12.sp, color = Nn.Mu)
        }
        if (tag != null) Text(tag, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Gold.copy(alpha = .14f)).padding(horizontal = 6.dp, vertical = 2.dp))
        if (on) Icon(NnIcons.get("check", 2.4f), null, tint = Nn.RedT, modifier = Modifier.size(18.dp))
    }
}

/** Satu server (nama + jenis Direct/WEB) beserta indeks stream-nya di [PlayerHost.streams], resolusi tertinggi dulu. */
internal data class ServerGroup(val name: String, val web: Boolean, val indices: List<Int>, val failed: Boolean = false)

private val DUP_SUFFIX = Regex("""\s+#\d+$""")
private val RES_NUM = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
private fun resNum(q: String): Int = RES_NUM.find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 0

/** Server yang masih hidup, dikelompokkan per nama + jenis. Penyaringannya di [listedServers]. */
internal fun serverGroups(): List<ServerGroup> {
    val st = PlayerHost.streams
    val map = LinkedHashMap<String, MutableList<Int>>()
    val web = st.map { it.isEmbed }
    val hidden = PlayerHost.hiddenWeb + spareWebServers(st.map { it.serverName }, web, PlayerHost.anime?.category, PlayerHost.failed)
    val listed = listedServers(web, PlayerHost.anime?.category, PlayerHost.current, PlayerHost.failed, hidden, PlayerHost.pairedWebIndices())
    serverOrder(listed, st.map { it.serverName }, web, PlayerHost.anime?.category).forEach { i ->
        val s = st[i]
        map.getOrPut(s.serverName.replace(DUP_SUFFIX, "") + "|" + s.isEmbed) { mutableListOf() }.add(i)
    }
    return map.values.map { v ->
        val s = st[v[0]]
        ServerGroup(
            serverDisplayName(s.serverName.replace(DUP_SUFFIX, "")), s.isEmbed, v.sortedByDescending { resNum(st[it].quality) },
            failed = v.all { it in PlayerHost.failed },
        )
    }
}

internal fun currentGroup(): ServerGroup? = serverGroups().firstOrNull { PlayerHost.current in it.indices }
internal fun serverLabel(): String = currentGroup()?.let { it.name + if (it.web) " · WEB" else " · Direct" } ?: (PlayerHost.stream?.serverName?.let(::serverDisplayName) ?: "Server")
internal fun resLabel(): String {
    val s = PlayerHost.stream ?: return "Resolusi"
    if (s.isEmbed) return "Web"
    // varian resolusi satu server atau resolusi yang terdeteksi pemutar: label mengikuti apa yang SEDANG dimuat
    return PlayerHost.qualityText()
}

/** Ganti server: resolusi yang sama dipertahankan bila ada, bila tidak resolusi tertinggi. Posisi tonton dibawa PlayerHost. */
private fun switchServer(g: ServerGroup) {
    val st = PlayerHost.streams
    val cur = st.getOrNull(PlayerHost.current)?.quality
    val target = g.indices.firstOrNull { st[it].quality == cur } ?: PlayerHost.preferredIndex(g.indices)
    PlayerHost.play(target)
}

/** Server: satu baris per server unik (badge Direct / WEB). */
@Composable
internal fun ServerSheet(onDismiss: () -> Unit) = NnSheet(onDismiss) {
    SheetTitle("Pilih Server", "Kalau server ini gagal, server berikutnya dicoba otomatis")
    val groups = serverGroups()
    val cg = currentGroup()
    LazyColumn(contentPadding = PaddingValues(bottom = 4.dp), modifier = Modifier.fillMaxWidth().height((groups.size * 64 + 20).coerceAtMost(460).dp)) {
        itemsIndexed(groups, key = { idx, g -> "${g.name}_${g.web}_$idx" }) { _, g ->
            // semua resolusi yang tersedia (bukan hanya default): server dengan varian MP4 (mis. Abyss 720p/1080p/480p)
            val sub = g.indices.flatMap { i ->
                val st = PlayerHost.streams[i]
                if (st.variants.size > 1) st.variants.map { it.quality } else listOf(st.quality)
            }.filter { it.isNotBlank() }.distinct().joinToString(" · ")
            val note = if (g.failed) "Gagal dimuat. Ketuk untuk coba lagi" else sub.ifEmpty { null }
            Option(g.name, note, g == cg, if (g.web) "WEB" else "Direct") { if (g != cg) switchServer(g); onDismiss() }
        }
    }
}

/** Resolusi: varian resolusi server aktif (mis. NinoNime 1), atau satu daftar dari [resolutionRows] (entri server / pilihan HLS adaptif). */
@Composable
internal fun ResolusiSheet(onDismiss: () -> Unit) = NnSheet(onDismiss) {
    // manifest adaptif bisa baru melaporkan semua variannya setelah READY; baca ulang saat lembar dibuka
    LaunchedEffect(Unit) { PlayerHost.refreshQualities() }
    val g = currentGroup()
    SheetTitle("Pilih Resolusi", g?.name ?: "Server aktif")
    // server dengan daftar varian MP4 per resolusi (mis. NinoNime 1): tampilkan langsung, tanpa baris server per resolusi
    val variants = if (PlayerHost.isEmbed || PlayerHost.isLocal) emptyList() else PlayerHost.variants
    val tracks = if (PlayerHost.isEmbed) emptyList() else PlayerHost.qualities
    val rows = resolutionRows(
        g?.indices.orEmpty().filter { it !in PlayerHost.failed || it == PlayerHost.current },
        { PlayerHost.streams[it].quality }, PlayerHost.current, tracks.map { it.height },
    )
    val count = (if (variants.isNotEmpty()) variants.size else rows.size).coerceAtLeast(1)
    LazyColumn(contentPadding = PaddingValues(bottom = 4.dp), modifier = Modifier.fillMaxWidth().height((count * 64 + 20).coerceAtMost(460).dp)) {
        if (variants.isNotEmpty()) {
            itemsIndexed(variants, key = { idx, v -> "${v.url}_$idx" }) { i, v ->
                Option(v.quality.ifBlank { "Auto" }, null, i == PlayerHost.variantIndex) {
                    if (i != PlayerHost.variantIndex) PlayerHost.playVariant(i); onDismiss()
                }
            }
        } else itemsIndexed(rows) { _, r ->
            when (r) {
                is ResRow.Stream -> {
                    val s = PlayerHost.streams[r.index]
                    Option(if (s.isEmbed) "Web" else s.quality.ifBlank { "Auto" }, null, r.index == PlayerHost.current) { if (r.index != PlayerHost.current) PlayerHost.play(r.index); onDismiss() }
                }
                is ResRow.Track -> {
                    val q = tracks[r.index]
                    Option(q.label, null, rows.size == 1 || q.height == PlayerHost.quality) { PlayerHost.setQuality(q); onDismiss() }
                }
            }
        }
    }
}

/** Pilihan trek subtitle tanam: "Nonaktif" + tiap trek. Dipilih lewat [PlayerHost.selectSubtitle] (TrackSelectionOverride / setTrackTypeDisabled). */
@Composable
internal fun SubtitleSheet(onDismiss: () -> Unit) = NnSheet(onDismiss) {
    SheetTitle("Subtitle", "Berlaku untuk video ini. Pilihan \"Nonaktif\" diingat sampai episode berikutnya")
    val tracks = PlayerHost.subtitleTracks
    LazyColumn(contentPadding = PaddingValues(bottom = 4.dp), modifier = Modifier.fillMaxWidth().height(((tracks.size + 1) * 64 + 20).coerceAtMost(460).dp)) {
        item { Option("Nonaktif", null, PlayerHost.subtitle < 0) { PlayerHost.selectSubtitle(-1); onDismiss() } }
        itemsIndexed(tracks) { i, t -> Option(t.label, null, PlayerHost.subtitle == i) { PlayerHost.selectSubtitle(i); onDismiss() } }
    }
}

/** Pilihan audio: trek tanam ExoPlayer dan varian audio sumber. Dipilih lewat [PlayerHost.selectAudio]. */
@Composable
internal fun AudioSheet(onDismiss: () -> Unit) = NnSheet(onDismiss) {
    SheetTitle("Audio", "Berlaku untuk video ini. Posisi dan subtitle tidak berubah")
    val opts = PlayerHost.audioOptions
    val mixed = opts.any { it.group >= 0 } && opts.any { it.ext >= 0 }
    LazyColumn(contentPadding = PaddingValues(bottom = 4.dp), modifier = Modifier.fillMaxWidth().height((opts.size * 64 + 20).coerceAtMost(460).dp)) {
        itemsIndexed(opts, key = { idx, o -> "${o.id}_$idx" }) { _, o ->
            Option(o.label, if (mixed) (if (o.group >= 0) "Trek video" else "Sulih suara") else null, o.id == PlayerHost.selectedAudioId) {
                PlayerHost.selectAudio(o); onDismiss()
            }
        }
    }
}

@Composable
internal fun SpeedSheet(onDismiss: () -> Unit) = NnSheet(onDismiss) {
    SheetTitle("Kecepatan putar", "Berlaku untuk semua episode")
    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
        Option(if (s == 1f) "Normal" else "${s}x", null, PlayerHost.speed == s) { PlayerHost.setSpeedTo(s); onDismiss() }
    }
}
