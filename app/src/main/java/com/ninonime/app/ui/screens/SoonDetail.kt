package com.ninonime.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.Anime
import com.ninonime.app.data.DetailExtras
import com.ninonime.app.data.MangaNext
import com.ninonime.app.data.SavedState
import com.ninonime.app.data.Social
import com.ninonime.app.data.SoonAnime
import com.ninonime.app.data.SoonLogic
import com.ninonime.app.data.SoonReminder
import com.ninonime.app.data.SoonStore
import com.ninonime.app.data.TitleShare
import com.ninonime.app.data.TrailerPage
import com.ninonime.app.data.toAnime
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.player.TrailerFrame
import com.ninonime.app.ui.player.openTrailer
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SIDE = 20.dp

/** Asal yang selalu memicu pencarian di sumber streaming, walau tanggal tayangnya belum tiba: Favorit, notifikasi pengingat, dan tautan. */
private val ASK_FROM = setOf("fav", "push", "link")

/**
 * Info anime yang belum tayang. Begitu judulnya ditemukan di sumber streaming (dicari saat tanggalnya sudah tiba, atau saat dibuka dari Favorit dan
 * notifikasi), halaman ini berganti sendiri menjadi [DetailScreen] versi tetapnya dan simpanannya ikut dipindahkan.
 */
@Composable
internal fun SoonDetail(id: Int, from: String, onBack: () -> Unit) {
    var real by remember(id) { mutableStateOf(SoonStore.linkOf(id)) }
    val r = real
    if (r != null) {
        LaunchedEffect(r.id) { SoonStore.moveSaved(id, r) }
        key(r.id) { DetailScreen(r.id, "soon", r.category, r.sourceId, onBack = onBack, preset = r) }
        return
    }
    var s by remember(id) { mutableStateOf(SoonStore.cached(id)) }
    var err by remember(id) { mutableStateOf(false) }
    var kick by remember(id) { mutableIntStateOf(0) }
    var looking by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, kick) {
        err = false
        val now = System.currentTimeMillis()
        val got = SoonStore.info(id, force = kick > 0 || s?.let { SoonLogic.due(it, now) } == true)
        if (got == null) { err = s == null; return@LaunchedEffect }
        s = got
        SoonReminder.refresh(listOf(got))
        if (kick == 0 && from !in ASK_FROM && !SoonLogic.due(got, now)) return@LaunchedEffect
        looking = true
        try { val hit = SoonStore.find(got, force = kick > 0); if (hit != null) real = hit else if (kick > 0) NnToast.show("Belum ada di sumber mana pun. Coba lagi nanti.") } finally { looking = false }
    }

    val list = rememberLazyListState()
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val off = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 100_000f }
    val solid by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 260.dp.toPx() } } }
    val barA = animateFloatAsState(if (solid) 1f else 0f, tween(250), label = "soonBar")
    var intro by remember(id) { mutableStateOf(true) }
    LaunchedEffect(id) { delay(1500); intro = false }

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        val cur = s
        when {
            cur == null && err -> ErrorBox("Info anime ini belum bisa dimuat.") { kick++ }
            cur == null -> HeroSkeleton(top)
            else -> LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item(key = "hero") { Hero(remember(cur) { cur.toAnime() }, coverKey(id, from), top, off, intro) }
                item(key = "cta") { SoonActions(cur, looking, Modifier.padding(horizontal = SIDE)) { kick++ } }
                if (cur.trailer.isNotEmpty()) item(key = "trailer") { TrailerCard(cur.trailer, Modifier.padding(horizontal = SIDE)) }
                item(key = "facts") { SoonFacts(cur, Modifier.padding(horizontal = SIDE)) }
            }
        }
        TopBar(s?.title.orEmpty(), barA, onBack) { s?.let { ShareTool(TitleShare.of(it.toAnime()), it.title, it.cover, barA) } }
    }
}

@Composable
private fun SoonActions(s: SoonAnime, looking: Boolean, modifier: Modifier, onRetry: () -> Unit) {
    val a = remember(s) { s.toAnime() }
    val scope = rememberCoroutineScope()
    val now = System.currentTimeMillis()
    val due = SoonLogic.due(s, now)
    val save = rememberSaveState(s.id)
    val on = SoonReminder.isOn(s.id)
    val manga = remember(s.id) { MangaNext() }
    val extras = remember(s.id) { DetailExtras() }
    LaunchedEffect(s.id) { if (com.ninonime.app.data.komik.KomikConfig.open) { delay(700); extras.loadRelations(a); manga.load(a, extras) } }
    var open by rememberSaveable(s.id) { mutableStateOf(false) }

    Column(modifier, Arrangement.spacedBy(12.dp)) {
        // jadwal tayang perdana: selalu terlihat tepat di atas tombolnya
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            if (looking) CircularProgressIndicator(Modifier.size(16.dp), color = Nn.Gold, strokeWidth = 2.dp) else Icon(NnIcons.get("clock", 2f), null, Modifier.size(18.dp), Nn.Gold)
            Text(
                when { looking -> "Memeriksa sumber streaming…"; due -> "Menunggu rilis episode · ${SoonLogic.dateText(s)}"; s.y > 0 || s.season.isNotEmpty() -> "Tayang ${SoonLogic.dateText(s)}"; else -> "Tanggal tayang belum diumumkan" },
                Modifier.weight(1f), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx,
            )
            if (!due) SoonLogic.countdown(s, now).takeIf { it.isNotEmpty() }?.let {
                Text(it, Modifier.clip(CircleShape).background(Nn.Gold.copy(alpha = .14f)).padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1)
            }
        }
        if (due) SoonButton("refresh", "Cek episodenya lagi", on = false, enabled = !looking, onClick = onRetry)
        else SoonButton("bell", if (on) "Pengingat aktif" else "Beri tahu saya saat tayang", on = on, enabled = true) {
            if (on) { SoonReminder.off(s.id); NnToast.show("Pengingat dimatikan") }
            else {
                val dated = SoonReminder.on(s)
                NnToast.show(if (dated) "Kamu diingatkan pada ${SoonLogic.shortDate(s, now)}" else "Tanggalnya belum diumumkan. Pengingatnya menyusul begitu ada tanggal")
                // sama dengan lonceng di Info biasa: judulnya ikut tersimpan di Favorit
                if (!save.st.saved) scope.launch { try { save.st = Social.save(a) } catch (e: CancellationException) { throw e } catch (_: Exception) { } }
            }
        }
        val actions = listOfNotNull(saveAction(save, a), if (manga.rel != null) mangaAction(manga) else null)
        InfoActionRow(actions)
        PlainSynopsis(s.synopsis, open) { open = !open }
    }
}

@Composable
private fun SoonButton(icon: String, label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (on) Nn.Red.copy(alpha = .16f) else if (enabled) Nn.Red else Nn.S2).then(if (on) Modifier.border(1.dp, Nn.RedT.copy(alpha = .5f), shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 14.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        val c = if (on) Nn.RedT else Color.White
        Icon(NnIcons.get(icon, 2f), null, Modifier.size(18.dp), c)
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c, maxLines = 1)
    }
}

/** Trailer YouTube: gambar kecilnya dulu, pemutarnya baru dibuat setelah diketuk. Yang ditolak YouTube atau tidak kunjung termuat dibuka di YouTube. */
@Composable
private fun TrailerCard(id: String, modifier: Modifier) {
    val ctx = LocalContext.current
    var play by rememberSaveable(id) { mutableStateOf(false) }
    var ready by remember(id) { mutableStateOf(false) }
    var fail by rememberSaveable(id) { mutableStateOf<Int?>(null) }
    val out = { if (!openTrailer(ctx, id)) NnToast.show("Trailernya tidak bisa dibuka.") }
    val start = { PlayerHost.close(); ready = false; fail = null; play = true }
    val live = play && fail == null
    // YouTube tidak menjawab sama sekali: jangan memuat tanpa akhir
    LaunchedEffect(live, ready) { if (live && !ready) { delay(20_000); fail = -1 } }
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Trailer", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
            Text("Buka di YouTube", Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = out).padding(horizontal = 6.dp, vertical = 6.dp), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
        }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(Color.Black), Alignment.Center) {
            if (live) TrailerFrame(id, Modifier.fillMaxSize(), onReady = { ready = true }) { fail = it }
            // gambar kecilnya menutupi pemutar sampai benar-benar tampil, jadi tidak pernah ada kotak hitam kosong
            if (!live || !ready) {
                AsyncImage("https://i.ytimg.com/vi/$id/hqdefault.jpg", null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(if (fail != null) Color(0xB3000000) else Color(0x66000000)))
            }
            val code = fail
            when {
                live && !ready -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(30.dp), color = Color.White, strokeWidth = 3.dp)
                    Text("Memuat trailer…", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                code != null -> Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text(TrailerPage.reason(code), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!TrailerPage.final(code)) TrailerButton("refresh", "Coba lagi", Color(0x33FFFFFF), start)
                        TrailerButton("play", "Buka di YouTube", Nn.Red, out)
                    }
                }
                !play -> TrailerButton("play", "Putar Trailer", Nn.Red, start)
            }
        }
    }
}

@Composable
private fun TrailerButton(icon: String, label: String, color: Color, onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).background(color).clickable(onClick = onClick).padding(start = 14.dp, end = 18.dp, top = 11.dp, bottom = 11.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Icon(NnIcons.get(icon, 2.2f), null, Modifier.size(16.dp), Color.White)
    Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
}

@Composable
private fun SoonFacts(s: SoonAnime, modifier: Modifier) {
    val none = "Belum diumumkan"
    val rows = listOf(
        "Judul asli" to s.native, "Judul Inggris" to s.english, "Studio" to s.studios.joinToString(", ").ifEmpty { none },
        "Format" to listOf(s.format, if (s.eps > 0) "${s.eps} episode" else if (s.format == "Movie") "" else "jumlah episode belum diumumkan", if (s.minutes > 0) "${s.minutes} menit" else "").filter { it.isNotEmpty() }.joinToString(" · "),
        "Tayang" to SoonLogic.dateText(s), "Musim" to s.season, "Sumber" to s.source.ifEmpty { none }, "Genre" to s.genres.joinToString(", ").ifEmpty { none },
    ).filter { it.second.isNotEmpty() }
    Column(modifier, Arrangement.spacedBy(9.dp)) {
        Text("Detail", Modifier.padding(bottom = 1.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Text(k, Modifier.width(92.dp), fontSize = 12.5.sp, lineHeight = 18.sp, color = Nn.Mu)
                Text(v, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp, color = Nn.Tx)
            }
        }
        Text("Komentar dan daftar episode terbuka setelah episode pertamanya tersedia di aplikasi.", Modifier.padding(top = 4.dp), fontSize = 12.sp, lineHeight = 17.sp, color = Nn.Mu)
    }
}
