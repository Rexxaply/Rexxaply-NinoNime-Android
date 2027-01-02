package com.ninonime.app.ui.screens

import androidx.compose.ui.draw.clipToBounds
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ItunesTrack
import com.ninonime.app.data.PickedAudio
import com.ninonime.app.data.ProfileMusic
import com.ninonime.app.data.ProfileSong
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pemutar sebuah klip: dari [startMs] sampai maks 30 dtk, diulang terus. Dilepas saat keluar dari layar, dijeda saat aplikasi ke latar. */
@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun rememberClipPlayer(url: String?, startMs: Int, autoPlay: Boolean, loop: Boolean, tap: com.ninonime.app.data.SpectrumTap? = null): ExoPlayer? {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val player = remember(url, startMs) {
        if (url.isNullOrBlank()) null else runCatching {
            val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs.toLong()).setEndPositionMs(startMs + ProfileMusic.CLIP_MS.toLong()).build()
            val builder = if (tap == null) ExoPlayer.Builder(ctx) else ExoPlayer.Builder(ctx, object : androidx.media3.exoplayer.DefaultRenderersFactory(ctx) {
                override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): androidx.media3.exoplayer.audio.AudioSink =
                    androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(androidx.media3.exoplayer.audio.TeeAudioProcessor(tap.sink))).build()
            })
            builder.build().apply {
                setMediaItem(MediaItem.Builder().setUri(url).setClippingConfiguration(clip).build())
                repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                prepare(); playWhenReady = autoPlay
            }
        }.getOrNull()
    }
    DisposableEffect(player, owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) player?.pause() }
        owner.lifecycle.addObserver(obs)
        // lagu di sini berbunyi: Radio anime mengalah
        player?.addListener(object : Player.Listener { override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) com.ninonime.app.ui.player.RadioHost.pause() } })
        onDispose { owner.lifecycle.removeObserver(obs); player?.release() }
    }
    return player
}

@Composable
private fun rememberIsPlaying(p: ExoPlayer?): Boolean {
    var on by remember(p) { mutableStateOf(p?.isPlaying == true) }
    DisposableEffect(p) {
        val l = object : Player.Listener { override fun onIsPlayingChanged(isPlaying: Boolean) { on = isPlaying } }
        p?.addListener(l)
        onDispose { p?.removeListener(l) }
    }
    return on
}

@Composable
private fun PlayDot(playing: Boolean, size: androidx.compose.ui.unit.Dp = 38.dp, onClick: () -> Unit) {
    val k = com.ninonime.app.ui.screens.profile.LocalProfileSkin.current
    Box(Modifier.size(size).clip(CircleShape).background(k.button).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(if (playing) "pause" else "play", 2f), if (playing) "Jeda" else "Putar", tint = k.onButton, modifier = Modifier.size(size * .5f))
    }
}


/**
 * Equalizer ringkas di sebelah tombol putar/jeda: 9 batang tipis keabu-abuan, mengikuti spektrum lagu yang benar-benar diputar ([tap], FFT dari PCM).
 * Bila data belum mengalir (mis. format audio tidak didukung) kembali ke gerak tiruan. Mengecil saat dijeda.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun EqualizerBars(
    active: Boolean, tap: com.ninonime.app.data.SpectrumTap?, modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 54.dp, height: androidx.compose.ui.unit.Dp = 38.dp, color: Color? = null,
) {
    var frame by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) androidx.compose.runtime.withFrameNanos { frame = it } }
    val n = 9
    val disp = remember { FloatArray(n) }
    val amp by androidx.compose.animation.core.animateFloatAsState(if (active) 1f else 0.12f, androidx.compose.animation.core.tween(400), label = "eqAmp")
    val k = com.ninonime.app.ui.screens.profile.LocalProfileSkin.current
    val plain = k === com.ninonime.app.ui.screens.profile.ProfileSkin.Plain
    val tint by androidx.compose.animation.animateColorAsState(if (active) (if (plain) Color(0xFFC3C8D2) else k.soft) else (if (plain) Color(0xFF6B7280) else k.mute.copy(alpha = .6f)), androidx.compose.animation.core.tween(400), label = "eqTint")
    androidx.compose.foundation.Canvas(modifier.width(width).height(height)) {
        val t = ((frame / 1e9f) / 2.4f) % 1f
        val gap = 3.dp.toPx(); val bw = (size.width - gap * (n - 1)) / n
        val nb = com.ninonime.app.data.SpectrumTap.BANDS
        val live = active && tap != null && System.nanoTime() - tap.lastAt < 600_000_000L
        val src = tap?.let { it.bandsAt(System.nanoTime()) ?: FloatArray(nb) }   // sebelum suara terdengar (jeda buffer) batang tetap rendah
        val mid = (n - 1) / 2f
        for (i in 0 until n) {
            val edge = kotlin.math.abs(i - mid) / mid          // 0 = tengah, 1 = tepi kiri/kanan (simetris, bass di tengah)
            val target = when {
                live && src != null -> {
                    val pos = edge * (nb - 1f)                 // tengah = bass (pita 0), makin ke tepi makin treble
                    val lo = pos.toInt().coerceIn(0, nb - 1); val hi = (lo + 1).coerceAtMost(nb - 1)
                    src[lo] + (src[hi] - src[lo]) * (pos - lo)
                }
                active -> 0.18f + 0.82f * kotlin.math.abs(kotlin.math.sin(2 * Math.PI * (t * (1 + (minOf(i, n - 1 - i) * 7) % 3) + (minOf(i, n - 1 - i) * 0.173f) % 1f))).toFloat()
                else -> 0f
            }
            // naik cepat, turun pelan: gerak terasa mengikuti ketukan
            val calm = target
            disp[i] += (calm - disp[i]) * (if (calm > disp[i]) 0.85f else 0.20f)
            val v = (disp[i] * (if (live) 1f else amp)).coerceIn(0f, 1f)
            val h = size.height * (0.10f + 0.90f * v).coerceIn(0.10f, 1f)
            val x = i * (bw + gap); val y = (size.height - h) / 2
            // bar yang tinggi menyala keemasan (tanpa outline/cahaya di belakang)
            // [color] diisi (radio, lagu di halaman Info): batang rendah redup, yang tinggi menyala lebih terang, semuanya dari warna itu
            val hot = if (color != null) androidx.compose.ui.graphics.lerp(color.copy(alpha = .5f), androidx.compose.ui.graphics.lerp(color, Color.White, .3f), v)
                else androidx.compose.ui.graphics.lerp(tint, k.tint, (v * v).coerceIn(0f, 1f))
            drawRoundRect(hot, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(bw, h), androidx.compose.ui.geometry.CornerRadius(bw / 2))
        }
    }
}

/** Baris hari bergabung: ikon kalender + tanggal + jumlah hari. Dipakai di kartu Musik Profil dan kartu sendiri bila belum ada lagu. */
@Composable
private fun JoinRow(days: Long, modifier: Modifier = Modifier) {
    val k = com.ninonime.app.ui.screens.profile.LocalProfileSkin.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatIcon("join", 16.dp)
        Text("Bergabung ${joinDateText(days)}", color = k.soft, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        Text("· $days hari", color = k.soft, fontSize = 12.sp, maxLines = 1, softWrap = false)
    }
}

/** Kartu hari bergabung tersendiri (dipakai di profil yang belum punya Musik Profil). */
@Composable
fun JoinCard(days: Long, modifier: Modifier = Modifier) {
    val k = com.ninonime.app.ui.screens.profile.LocalProfileSkin.current
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(k.panel).padding(horizontal = 14.dp, vertical = 12.dp)) { JoinRow(days) }
}

/** Kartu Musik Profil di halaman profil: otomatis diputar berulang (maks 30 dtk) selama halaman terlihat; bisa dijeda. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ProfileMusicCard(song: ProfileSong, modifier: Modifier = Modifier, days: Long? = null) {
    var paused by remember(song.url) { mutableStateOf(false) }
    val tap = remember(song.url) { com.ninonime.app.data.SpectrumTap() }
    val player = rememberClipPlayer(song.url, song.startMs, autoPlay = true, loop = true, tap = tap)
    val playing = rememberIsPlaying(player)
    LaunchedEffect(paused, player) { if (paused) player?.pause() else player?.play() }
    MusicCardBody(song, modifier, days) {
        EqualizerBars(playing && !paused, tap)
        PlayDot(playing && !paused) { paused = !paused }
    }
}

/** Tampilan yang sama dengan [ProfileMusicCard] tanpa pemutar (kartu Bagikan profil yang direkam jadi gambar). */
@Composable
fun ProfileMusicCardStatic(song: ProfileSong, modifier: Modifier = Modifier, days: Long? = null) {
    MusicCardBody(song, modifier, days) {
        EqualizerBars(false, null)
        PlayDot(false) {}
    }
}

@Composable
private fun MusicCardBody(song: ProfileSong, modifier: Modifier, days: Long?, trailing: @Composable () -> Unit) {
    val k = com.ninonime.app.ui.screens.profile.LocalProfileSkin.current
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(k.panel).then(if (k === com.ninonime.app.ui.screens.profile.ProfileSkin.Plain) Modifier.border(1.dp, Nn.Line, RoundedCornerShape(18.dp)) else Modifier)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(k.panel), contentAlignment = Alignment.Center) {
                    Icon(NnIcons.get("play", 1.8f), null, tint = k.mute, modifier = Modifier.size(20.dp))
                    if (song.artwork.isNotBlank()) AsyncImage(song.artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Column(Modifier.weight(1f)) {
                    Text("Musik Profil", color = k.tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(song.title.ifBlank { "Lagu tanpa judul" }, color = k.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (song.artist.isNotBlank()) Text(song.artist, color = k.soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                trailing()
            }
            if (days != null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(k.line))
                JoinRow(days)
            }
        }
    }
}

private fun fmtClock(ms: Long): String { val s = (ms / 1000).toInt(); return "%d:%02d".format(s / 60, s % 60) }

/**
 * Pilih Musik Profil: A) cari lagu di iTunes (preview 30 dtk), B) unggah lagu sendiri (maks 8 MB, klip ≤ 30 dtk).
 * [current] = lagu sekarang (untuk tombol Hapus Lagu). [onChanged] dipanggil setelah tersimpan/terhapus.
 */
@Composable
fun MusicPickerScreen(current: ProfileSong?, onBack: () -> Unit, onChanged: () -> Unit) {
    val appCtx = LocalContext.current.applicationContext
    var tab by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run(ok: String, f: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { f(); NnToast.show(ok); onChanged() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { NnToast.show((e as? ApiError)?.message ?: e.message ?: "Gagal.") }
            busy = false
        }
    }
    PageFrameFixed("Musik Profil", onBack) {
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Nn.S1).padding(4.dp)) {
            for ((i, t) in listOf("Cari di iTunes", "Unggah lagu").withIndex()) {
                Text(
                    t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (tab == i) Color(0xFF0B1018) else Nn.Soft, maxLines = 1,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(CircleShape).background(if (tab == i) Nn.Gold else Color.Transparent).clickable { tab = i }.padding(vertical = 9.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (tab == 0) ItunesTab(busy) { t -> run("Lagu profil disimpan") { ProfileMusic.setItunes(t, current?.artwork) } }
        else UploadTab(busy, current?.url) { a, title, artist, start, cover -> run("Lagu profil disimpan") { ProfileMusic.setUpload(appCtx, a, title, artist, start, cover, current) } }
        if (current != null && !current.url.contains("apple.com") && !current.url.contains("mzstatic")) {
            Spacer(Modifier.height(18.dp))
            SongStartEditor(current, busy) { st -> run("Bagian lagu disimpan") { ProfileMusic.setStart(current, st) } }
            Spacer(Modifier.height(12.dp))
            SongCoverEditor(current.artwork, busy,
                onPick = { uri -> run("Foto single disimpan") { ProfileMusic.setCover(appCtx, current, uri) } },
                onRemove = { run("Foto single dihapus") { ProfileMusic.setCover(appCtx, current, null) } })
        }
        if (current != null) {
            Spacer(Modifier.height(18.dp))
            Text(
                if (busy) "Memproses…" else "Hapus Lagu", color = Color(0xFFFF6B70), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0x55FF6B70), RoundedCornerShape(14.dp))
                    .clickable(enabled = !busy) { run("Lagu profil dihapus") { ProfileMusic.clear(current.artwork) } }.padding(vertical = 12.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** Atur ulang bagian (titik mulai 30 dtk) dari lagu unggahan yang sudah jadi Musik Profil. Lagu iTunes cuma punya preview 30 dtk tetap. */
@Composable
private fun SongStartEditor(song: ProfileSong, busy: Boolean, onSave: (Int) -> Unit) {
    val ctx = LocalContext.current
    var dur by remember(song.url) { mutableStateOf(0L) }
    LaunchedEffect(song.url) {
        val p = runCatching { ExoPlayer.Builder(ctx).build().apply { setMediaItem(MediaItem.fromUri(song.url)); prepare() } }.getOrNull() ?: return@LaunchedEffect
        try {
            for (i in 0 until 50) { val d = p.duration; if (d > 0) { dur = d; break }; delay(200) }
        } finally { p.release() }
    }
    val maxStart = (dur - ProfileMusic.CLIP_MS).coerceAtLeast(0L)
    var start by remember(song.url) { mutableStateOf(song.startMs.toFloat()) }
    var committed by remember(song.url) { mutableStateOf(song.startMs) }
    val player = rememberClipPlayer(if (maxStart > 0) song.url else null, committed, autoPlay = false, loop = true)
    val playing = rememberIsPlaying(player)
    if (maxStart <= 0) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S1).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Atur bagian lagu", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlayDot(playing) { if (playing) player?.pause() else player?.play() }
            Text("Mulai ${fmtClock(start.toLong())} sampai ${fmtClock(start.toLong() + ProfileMusic.CLIP_MS)} dari ${fmtClock(dur)}", color = Nn.Soft, fontSize = 12.sp)
        }
        Slider(
            value = start.coerceIn(0f, maxStart.toFloat()), onValueChange = { start = it }, onValueChangeFinished = { committed = start.toInt() }, valueRange = 0f..maxStart.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
        )
        Text(
            if (busy) "Menyimpan…" else "Simpan bagian ini", color = Color(0xFF0B1018), fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.Gold).clickable(enabled = !busy && start.toInt() != song.startMs) { player?.pause(); onSave(start.toInt()) }.padding(vertical = 11.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun ItunesTab(busy: Boolean, onPick: (ItunesTrack) -> Unit) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<ItunesTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var previewUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(q) {
        val s = q.trim()
        if (s.length < 2) {
            // kolom kosong → tampilkan lagu trending minggu ini
            loading = true; note = ""
            try { results = ProfileMusic.trending() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { results = emptyList() }
            loading = false
            return@LaunchedEffect
        }
        delay(400)     // debounce
        loading = true; note = ""
        try { results = ProfileMusic.search(s); if (results.isEmpty()) note = "Tidak ada lagu dengan preview untuk \"$s\"." }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { results = emptyList(); note = (e as? ApiError)?.message ?: "Pencarian gagal. Cek internetmu." }
        loading = false
    }
    val player = rememberClipPlayer(previewUrl, 0, autoPlay = true, loop = false)
    val playing = rememberIsPlaying(player)
    NnField("Cari lagu atau artis", q, { q = it }, placeholder = "Contoh: Lemon Kenshi Yonezu")
    Spacer(Modifier.height(10.dp))
    if (q.trim().length < 2 && results.isNotEmpty()) Text("Trending minggu ini", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    if (loading) Text(if (q.trim().length < 2) "Memuat lagu trending…" else "Mencari…", color = Nn.Mu, fontSize = 12.sp)
    if (note.isNotEmpty()) Text(note, color = Nn.Mu, fontSize = 12.sp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (t in results) {
            val on = previewUrl == t.previewUrl
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S1).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsyncImage(t.artwork, null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f)) {
                    Text(t.title, color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.artist, color = Nn.Mu, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                PlayDot(on && playing, 34.dp) { if (on && playing) player?.pause() else if (on) player?.play() else previewUrl = t.previewUrl }
                Text(
                    "Pilih", color = Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).border(1.dp, Nn.Gold, CircleShape).clickable(enabled = !busy) { onPick(t) }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
    if (results.isNotEmpty()) Text(if (q.trim().length < 2) "Tangga lagu iTunes Indonesia. Pratinjau 30 detik." else "Pratinjau 30 detik dari iTunes.", color = Nn.Mu, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun UploadTab(busy: Boolean, savedUrl: String?, onSave: (PickedAudio, String, String, Int, Uri?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<PickedAudio?>(null) }
    var checking by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf(0f) }
    var committed by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var cover by remember { mutableStateOf<Uri?>(null) }
    val coverPick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? -> if (uri != null) cover = uri }
    // setelah lagu tersimpan (alamat lagu profil berubah), kosongkan formulir: lagu, judul, artis dan foto pindah ke kotak "Atur bagian lagu" & "Foto single" di bawah
    LaunchedEffect(savedUrl) { if (picked != null) { picked = null; cover = null; title = ""; artist = ""; start = 0f; committed = 0 } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        checking = true
        scope.launch {
            try { val a = ProfileMusic.check(ctx, uri); picked = a; start = 0f; committed = 0 }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { NnToast.show((e as? ApiError)?.message ?: "Lagu tidak bisa dibuka."); picked = null }
            checking = false
        }
    }
    val a = picked
    val maxStart = ((a?.durationMs ?: 0L) - ProfileMusic.CLIP_MS).coerceAtLeast(0L)
    val player = rememberClipPlayer(a?.uri?.toString(), committed, autoPlay = false, loop = true)
    val playing = rememberIsPlaying(player)
    Text(
        if (checking) "Memeriksa…" else if (a == null) "Pilih lagu dari HP" else "Ganti lagu", color = Nn.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, Nn.Gold, RoundedCornerShape(14.dp))
            .clickable(enabled = !checking && !busy) { launcher.launch("audio/*") }.padding(vertical = 12.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
    Text("MP3, M4A, OGG atau WAV · maksimal 8 MB.", color = Nn.Mu, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    if (a != null) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlayDot(playing) { if (playing) player?.pause() else player?.play() }
            Column(Modifier.weight(1f)) {
                Text("Durasi ${fmtClock(a.durationMs)} · ${"%.1f".format(a.bytes / 1_000_000f)} MB", color = Nn.Tx, fontSize = 13.sp)
                Text(if (a.durationMs > ProfileMusic.CLIP_MS) "Lagu akan diputar 30 detik dari titik yang kamu pilih." else "Lagu diputar penuh, berulang.", color = Nn.Mu, fontSize = 11.sp)
            }
        }
        if (maxStart > 0) {
            Text("Mulai dari ${fmtClock(start.toLong())} sampai ${fmtClock(start.toLong() + ProfileMusic.CLIP_MS)}", color = Nn.Soft, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            Slider(
                value = start, onValueChange = { start = it }, onValueChangeFinished = { committed = start.toInt() }, valueRange = 0f..maxStart.toFloat(),
                colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.S2),
            )
        }
        Spacer(Modifier.height(8.dp))
        NnField("Judul (opsional)", title, { title = it.take(80) })
        Spacer(Modifier.height(8.dp))
        NnField("Artis (opsional)", artist, { artist = it.take(80) })
        Spacer(Modifier.height(10.dp))
        CoverPickerRow(cover?.toString().orEmpty(), enabled = !busy, onPick = { coverPick.launch("image/*") }, onRemove = { cover = null })
        Spacer(Modifier.height(14.dp))
        Text(
            if (busy) "Mengunggah…" else "Simpan sebagai Musik Profil", color = Color(0xFF0B1018), fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.Gold)
                .clickable(enabled = !busy) { player?.pause(); onSave(a, title.trim(), artist.trim(), if (maxStart > 0) start.toInt() else 0, cover) }.padding(vertical = 13.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * Pintu hemat data untuk video banner: di jaringan tidak terukur (WiFi) langsung diputar; di data seluler / jaringan berbayar
 * banner tetap statis (gambar banner) dan video baru diunduh & diputar setelah pengguna mengetuk "Putar banner".
 * Hanya banner; avatar tidak terpengaruh.
 */
@Composable
fun BannerVideoGate(url: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    // WiFi / LAN dianggap gratis walau Android menandainya "berbayar" (sebagian WiFi/ROM menandai begitu); selain itu ikut tanda jaringan
    val metered = remember {
        runCatching {
            val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val wifi = caps != null && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
            !wifi && cm.isActiveNetworkMetered
        }.getOrDefault(false)
    }
    var play by remember(url) { mutableStateOf(!metered) }
    Box(modifier) {
        if (play) BannerVideo(url, Modifier.fillMaxSize())
        else Row(
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars).padding(top = 10.dp).clip(RoundedCornerShape(50))
                .background(Color(0x99000000)).clickable { play = true }.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(NnIcons.get("play", 2.4f), null, tint = Color.White, modifier = Modifier.size(13.dp))
            Text("Putar banner (pakai data)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

/** Banner video: diputar berulang tanpa suara selama terlihat; dijeda saat aplikasi ke latar, dilepas saat keluar dari halaman. */
@OptIn(UnstableApi::class)
@Composable
fun BannerVideo(url: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val player = remember(url) {
        runCatching {
            // video banner di-cache ke disk (maks 60 MB, LRU): diunduh sekali, putaran & kunjungan berikutnya dibaca dari cache
            ExoPlayer.Builder(ctx).setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(BannerCache.factory(ctx))).build().apply {
                setMediaItem(MediaItem.fromUri(url)); volume = 0f; repeatMode = Player.REPEAT_MODE_ONE
                prepare(); playWhenReady = true
            }
        }.getOrNull()
    }
    DisposableEffect(player, owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) player?.pause() else if (e == Lifecycle.Event.ON_START) player?.play() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); player?.release() }
    }
    if (player == null) return
    AndroidView(
        modifier = modifier.clipToBounds(),
        factory = { c ->
            // TextureView (bukan SurfaceView) supaya gradasi/overlay Compose menyatu mulus dengan video
            (android.view.LayoutInflater.from(c).inflate(com.ninonime.app.R.layout.nn_banner_player, null) as PlayerView).apply { this.player = player }
        },
        update = { it.player = player },
    )
}


/** Baris foto single: pratinjau persegi + tombol pilih/hapus. [url] boleh alamat internet atau uri lokal; kosong = belum ada. */
@Composable
private fun CoverPickerRow(url: String, enabled: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2), contentAlignment = Alignment.Center) {
            if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text("♪", color = Nn.Mu, fontSize = 22.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Foto single (opsional)", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (url.isBlank()) "Pilih foto" else "Ganti foto", color = Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).border(1.dp, Nn.Gold, CircleShape).clickable(enabled = enabled, onClick = onPick).padding(horizontal = 14.dp, vertical = 7.dp),
                )
                if (url.isNotBlank()) Text(
                    "Hapus", color = Color(0xFFFF6B70), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).border(1.dp, Color(0x55FF6B70), CircleShape).clickable(enabled = enabled, onClick = onRemove).padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** Foto single dari lagu unggahan yang sudah tersimpan: ganti atau hapus tanpa mengunggah ulang lagunya. */
@Composable
private fun SongCoverEditor(artwork: String, busy: Boolean, onPick: (Uri) -> Unit, onRemove: () -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? -> if (uri != null) onPick(uri) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S1).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Foto single", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        CoverPickerRow(artwork, enabled = !busy, onPick = { pick.launch("image/*") }, onRemove = onRemove)
    }
}

/** Cache disk video banner profil (satu instance per proses; SimpleCache tidak boleh dibuka dua kali pada folder yang sama). */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object BannerCache {
    private var cache: androidx.media3.datasource.cache.SimpleCache? = null

    @Synchronized
    private fun get(ctx: android.content.Context): androidx.media3.datasource.cache.SimpleCache = cache ?: androidx.media3.datasource.cache.SimpleCache(
        java.io.File(ctx.applicationContext.cacheDir, "banner_video"),
        androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor(60L * 1024 * 1024),
        androidx.media3.database.StandaloneDatabaseProvider(ctx.applicationContext),
    ).also { cache = it }

    fun factory(ctx: android.content.Context): androidx.media3.datasource.DataSource.Factory =
        androidx.media3.datasource.cache.CacheDataSource.Factory().setCache(get(ctx))
            .setUpstreamDataSourceFactory(androidx.media3.datasource.DefaultHttpDataSource.Factory())
            .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}
