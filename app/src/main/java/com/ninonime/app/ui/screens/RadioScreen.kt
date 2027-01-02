package com.ninonime.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Radio
import com.ninonime.app.data.RadioSong
import com.ninonime.app.data.RadioStation
import com.ninonime.app.data.TitleFind
import com.ninonime.app.data.YouTubeAudio
import com.ninonime.app.data.komik.KomikRoute
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.LocalPageTone
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.RadioHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val SLEEPS = listOf(0 to "Tidak dipasang", 15 to "15 menit", 30 to "30 menit", 60 to "1 jam")
private fun RadioSong.asAnime() = Anime(id = -ani.coerceAtLeast(1), title = anime, cover = cover)
private fun mmss(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

/** Stasiun saat pertama kali diputar: dari tontonan sendiri bila bahannya cukup. */
@Composable
private fun rememberFirst(): Pair<Boolean, RadioStation> = remember { Radio.ensure(); val n = Radio.mine().size; (n >= 3) to if (n >= 3) RadioStation.MINE else RadioStation.MIX }

/** Kartu Radio anime di Beranda: putar langsung dari sini, atau ketuk kartunya untuk membuka radionya. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun RadioHomeSection() = Column(Modifier.padding(top = 26.dp)) {
    val ctx = LocalContext.current; val go = LocalOpenTab.current; val (_, first) = rememberFirst()
    val s = RadioHost.now; val shape = RoundedCornerShape(20.dp)
    Text("Radio Anime", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp))
    Text("Lagu opening dan ending yang disambung terus", style = MaterialTheme.typography.bodySmall, color = Nn.Mu, modifier = Modifier.padding(bottom = 12.dp))
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { go("radio") }.padding(12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(62.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S2), Alignment.Center) {
            if (s != null) Crossfade(s.cover, animationSpec = tween(500), label = "radio") { CoverImage(it, s.anime, Modifier.fillMaxSize()) }
            else Icon(NnIcons.get("radio", 2f), null, Modifier.size(28.dp), Nn.RedT)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(s?.title ?: "Dengarkan sekarang", fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                RadioHost.error ?: s?.let { listOf(it.use, it.anime).filter { t -> t.isNotEmpty() }.joinToString(" · ") } ?: "Tetap jalan saat layar mati",
                fontSize = 12.sp, lineHeight = 17.sp, color = if (RadioHost.error != null) Nn.RedT else Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (RadioHost.playing) EqualizerBars(true, RadioHost.tap, width = 34.dp, height = 26.dp)
        RadioPlay(46.dp, Nn.Red, Color.White) { RadioHost.toggle(ctx, first) }
    }
}

@Composable
private fun RadioPlay(size: Dp, back: Color, ink: Color, onClick: () -> Unit) = Box(Modifier.size(size).clip(CircleShape).background(back).clickable(onClick = onClick), Alignment.Center) {
    if (RadioHost.loading) CircularProgressIndicator(Modifier.size(size * .44f), color = ink, strokeWidth = 2.5.dp)
    else Icon(NnIcons.get(if (RadioHost.playing) "pause" else "play", 2f), if (RadioHost.playing) "Jeda" else "Putar", Modifier.size(size * .46f), ink)
}

/** Layar Radio anime: pilihan stasiun, lagu yang sedang diputar, timer, dan lagu berikutnya. Warnanya mengikuti sampul animenya. */
@Composable
internal fun RadioScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val (hasMine, first) = rememberFirst()
    val s = RadioHost.now; val a = remember(s?.id) { s?.asAnime() }
    val tone = rememberPageTone(a)
    var timer by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalPageTone provides tone) {
        Box(Modifier.fillMaxSize().background(tone.back)) {
            Crossfade(a, animationSpec = tween(900), label = "latar") { if (it != null) Backdrop(it, Modifier.fillMaxWidth().height(520.dp).clipToBounds()) }      // blurnya melebar melewati kotaknya; tanpa potongan ini tampak garis di bawah
            Box(Modifier.fillMaxWidth().height(520.dp).background(tone.fade))
            Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Tool("back", "Kembali", false, onBack)
                    Column(Modifier.weight(1f)) {
                        Text("Radio Anime", fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                        SleepNote()
                    }
                    Tool("moon", "Timer berhenti", RadioHost.sleepAt > 0) { timer = !timer }
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedVisibility(timer) {
                        ChipRow(Modifier.padding(bottom = 12.dp)) { SLEEPS.forEach { (min, label) -> Chip(label, min == 0 && RadioHost.sleepAt == 0L) { RadioHost.setSleep(min); timer = false } } }
                    }
                    ChipRow { Radio.stations(hasMine).forEach { st -> Chip(st.label, st == RadioHost.station) { RadioHost.tune(ctx, st) } } }
                    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { NowPlaying(s, first) }
                    UpNext(Modifier.widthIn(max = 520.dp).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun SleepNote() {
    val at = RadioHost.sleepAt
    if (at <= 0) return
    var left by remember(at) { mutableLongStateOf(at - System.currentTimeMillis()) }
    LaunchedEffect(at) { while (true) { left = at - System.currentTimeMillis(); delay(5_000) } }
    Text(if (left < 60_000) "Sebentar lagi berhenti" else "Berhenti ${(left + 59_999) / 60_000} menit lagi", fontSize = 11.5.sp, lineHeight = 15.sp, color = Nn.Soft)
}

@Composable
private fun NowPlaying(s: RadioSong?, first: RadioStation) {
    val ctx = LocalContext.current; val tone = LocalPageTone.current; val shape = RoundedCornerShape(22.dp)
    Spacer(Modifier.height(26.dp))
    Box(Modifier.size(214.dp, 302.dp).shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black).clip(shape).background(tone.card).border(1.dp, Color(0x14FFFFFF), shape), Alignment.Center) {
        if (s == null) Icon(NnIcons.get("radio", 1.8f), null, Modifier.size(72.dp), Nn.Mu)
        else Crossfade(s.cover, animationSpec = tween(700), label = "sampul") { CoverImage(it, s.anime, Modifier.fillMaxSize()) }
    }
    Spacer(Modifier.height(20.dp))
    val err = RadioHost.error
    Text(
        when { s != null -> listOf(s.use, s.from).filter { it.isNotEmpty() }.joinToString(" · "); RadioHost.loading -> "Mencari lagu"; else -> "Pilih stasiun, atau langsung putar" },
        fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = tone.mark, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(5.dp))
    Text(s?.title ?: "Lagu anime tanpa henti", fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (s != null && s.artist.isNotEmpty()) Text(s.artist, fontSize = 13.5.sp, lineHeight = 19.sp, color = Nn.Soft, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    if (err != null) Text(err, fontSize = 12.5.sp, lineHeight = 18.sp, color = Nn.RedT, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(12.dp))
    Times(s)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val liked = s != null && Radio.liked(s)
        Tool(if (liked) "heartF" else "heart", if (liked) "Batal suka" else "Suka lagu ini", liked, enabled = s != null) { s?.let { Radio.toggleLike(it) } }
        Tool("skipB", "Lagu sebelumnya", false, enabled = s != null) { RadioHost.prev() }
        RadioPlay(66.dp, tone.button, tone.onButton) { RadioHost.toggle(ctx, first) }
        Tool("skipN", "Lagu berikutnya", false, enabled = s != null) { RadioHost.next() }
        OpenAnimeTool(s)
    }
    if (s != null) FullSong(s)
}

/** Versi penuh lagunya dibuka di YouTube Music (atau browser bila aplikasinya tidak ada); radionya dijeda. Radio sendiri hanya punya versi TV. */
@Composable
private fun FullSong(s: RadioSong) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val tone = LocalPageTone.current
    var busy by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(top = 14.dp).heightIn(min = 40.dp).clip(CircleShape).background(tone.card).border(1.dp, tone.line, CircleShape).clickable(enabled = !busy) {
            scope.launch {
                busy = true
                try {
                    // tanpa nama penyanyi, lagu berjudul sama mudah tertukar: pencariannya saja yang dibuka
                    val id = if (s.artist.isEmpty()) null else withTimeoutOrNull(6_000) { YouTubeAudio.video(s.title, s.artist, 0) }
                    val url = if (id != null) "https://music.youtube.com/watch?v=$id" else "https://music.youtube.com/search?q=" + Uri.encode("${s.title} ${s.artist.ifEmpty { s.anime }}")
                    RadioHost.pause()
                    if (runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) NnToast.show("YouTube Music belum bisa dibuka di HP ini.")
                } finally { busy = false }
            }
        }.padding(horizontal = 16.dp, vertical = 9.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Nn.Tx, strokeWidth = 2.dp) else Icon(NnIcons.get("play", 2f), null, Modifier.size(16.dp), Nn.Tx)
        Text("Versi penuh di YouTube Music", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1)
    }
}

/** Buka halaman anime asal lagunya; dicari di sumber lewat judulnya. */
@Composable
private fun OpenAnimeTool(s: RadioSong?) {
    val scope = rememberCoroutineScope(); val open = LocalOpenAnime.current; val go = LocalOpenTab.current
    var busy by remember { mutableStateOf(false) }
    if (busy) Box(Modifier.size(46.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), color = Nn.Tx, strokeWidth = 2.dp) }
    else Tool("info", "Buka animenya", false, enabled = s != null) {
        if (s != null) scope.launch {
            busy = true
            val names = listOf(s.anime, s.alt).filter { it.isNotBlank() }
            try {
                val hit = try { TitleFind.find(names, listOf(ContentCategory.ANIME, ContentCategory.DONGHUA)) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                if (hit != null) open(hit, "radio") else go("a-find/" + KomikRoute.enc(ContentCategory.ANIME.name, names.joinToString("\n")))
            } finally { busy = false }
        }
    }
}

/** Posisi lagunya dibaca di sini saja, jadi layar lainnya tidak disusun ulang tiap detik. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun Times(s: RadioSong?) {
    var pos by remember(s?.id) { mutableLongStateOf(RadioHost.positionMs()) }
    var dur by remember(s?.id) { mutableLongStateOf(RadioHost.durationMs()) }
    var drag by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(s?.id, RadioHost.playing, RadioHost.loading) {
        while (true) { if (drag < 0f) pos = RadioHost.positionMs(); dur = RadioHost.durationMs(); if (!RadioHost.playing) break; delay(300) }
    }
    val shown = if (drag >= 0f) (drag * dur).toLong() else pos
    ThemeProgress(if (dur > 0) (shown.toFloat() / dur).coerceIn(0f, 1f) else 0f, dur > 0, onSeek = { drag = it }) { if (drag >= 0f && dur > 0) { pos = (drag * dur).toLong(); RadioHost.seekTo(pos) }; drag = -1f }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(if (dur > 0) mmss(shown) else "", fontSize = 11.5.sp, color = Nn.Soft)
        Box(Modifier.height(24.dp), Alignment.Center) { if (RadioHost.playing) EqualizerBars(true, RadioHost.tap, width = 44.dp, height = 24.dp) }
        Text(if (dur > 0) mmss(dur) else "", fontSize = 11.5.sp, color = Nn.Soft)
    }
}

@Composable
private fun UpNext(modifier: Modifier) {
    val from = RadioHost.at + 1; val l = RadioHost.songs.drop(from).take(8)
    if (l.isEmpty()) return
    val tone = LocalPageTone.current
    Column(modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp), Arrangement.spacedBy(8.dp)) {
        Text("Berikutnya", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, modifier = Modifier.padding(bottom = 2.dp))
        l.forEachIndexed { i, s ->
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth().clip(shape).background(tone.card).border(1.dp, tone.line, shape).clickable { RadioHost.jump(from + i) }.padding(9.dp),
                Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
            ) {
                CoverImage(s.cover, s.anime, Modifier.size(44.dp, 58.dp).clip(RoundedCornerShape(9.dp)))
                Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                    Text(s.title, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(s.use, s.anime).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 11.5.sp, lineHeight = 16.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Tool(icon: String, label: String, on: Boolean, onClick: () -> Unit) = Tool(icon, label, on, true, onClick)

@Composable
private fun Tool(icon: String, label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(46.dp).clip(CircleShape).alpha(if (enabled) 1f else .4f).clickable(enabled = enabled, onClick = onClick), Alignment.Center) {
        Icon(NnIcons.get(icon, 2f), label, Modifier.size(23.dp), if (on) Nn.RedT else Nn.Tx)
    }

@Composable
private fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val tone = LocalPageTone.current
    Box(
        Modifier.heightIn(min = 38.dp).clip(CircleShape).background(if (on) tone.button else tone.card).border(1.dp, if (on) Color.Transparent else tone.line, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        Alignment.Center,
    ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) tone.onButton else Nn.Tx, maxLines = 1, softWrap = false) }
}
