package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.ChatShare
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaConfig
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/* Merekomendasikan anime di Chat Publik: kartu di dalam pesan, kartu yang akan dikirim, dan pemilih judulnya. Dipakai juga oleh PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

/** Menggambar sampul [url] memenuhi modifier-nya; HP dan PC memakai pemuat gambar masing-masing. */
internal typealias CoverArt = @Composable (url: String, title: String, modifier: Modifier) -> Unit

private val Well = Color(0xFF0F121C)
private val Raised = Color(0xFF232A3B)
private val Line = Color(0xFF2B3142)
private val Bright = Color(0xFFF2F4F8)
private val Faint = Color(0xFFA3ACBD)
private val Gold = Color(0xFFF2B33D)
private val Red = Color(0xFFE0242B)

/** Kartu anime di dalam pesan. Diketuk = halaman Info; bila kartunya sebuah episode, tombol putarnya langsung menonton. [paper] = bubble kertas terang. */
@Composable
internal fun ShareCard(s: ChatShare, paper: Boolean, art: CoverArt, modifier: Modifier = Modifier, onPlay: () -> Unit, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(14.dp); val ink = if (paper) Paper.INK else Bright
    Row(
        modifier.clip(shape).background(if (paper) Color(0x0F000000) else Color(0x4D05080F)).border(1.dp, if (paper) Color(0x24000000) else Color(0x29FFFFFF), shape).clickable(onClick = onOpen).padding(8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        art(s.cover, s.title, Modifier.size(50.dp, 70.dp).clip(RoundedCornerShape(9.dp)))
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(s.label.uppercase(), color = if (paper) Paper.NAME else Gold, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = .6.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(s.title, color = ink, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (s.episode > 0) "Putar untuk menonton" else "Ketuk untuk melihat", color = ink.copy(alpha = .62f), fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
        }
        if (s.episode > 0) Box(Modifier.size(36.dp).clip(CircleShape).background(Red).clickable(onClick = onPlay), Alignment.Center) { Icon(NnIcons.get("play", 2f), "Tonton ${s.label}", tint = Color.White, modifier = Modifier.size(17.dp)) }
        else Box(Modifier.size(32.dp).clip(CircleShape).background(if (paper) Color(0x14000000) else Color(0x24FFFFFF)), Alignment.Center) { Icon(NnIcons.get("chev", 2.2f), null, tint = ink, modifier = Modifier.size(16.dp)) }
    }
}

/** Kartu yang akan dikirim, di atas kolom tulis. */
@Composable
internal fun SharePending(s: ChatShare, art: CoverArt, modifier: Modifier = Modifier, onDrop: () -> Unit) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
    art(s.cover, s.title, Modifier.size(36.dp, 50.dp).clip(RoundedCornerShape(8.dp)))
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(s.label.uppercase(), color = Gold, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = .6.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(s.title, color = Bright, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onDrop), Alignment.Center) { Icon(NnIcons.get("x", 2.2f), "Batal mengirim kartu", tint = Faint, modifier = Modifier.size(15.dp)) }
}

private fun card(a: Anime, episode: Int = 0): ChatShare? = ChatShare.of(a, SourceRegistry.keyOf(a), episode)
/** Judul yang tidak bisa dikirim (sumber contoh, 18+, kuncinya belum ada) tidak ditawarkan. */
private fun List<Anime>.fit() = distinctBy { it.id }.filter { card(it) != null }.onEach(AnimeCache::put)
private val cats get() = listOfNotNull(ContentCategory.ANIME to "Anime", ContentCategory.DONGHUA to "Donghua", (ContentCategory.DRAMA to "Drama & Film").takeIf { DramaConfig.open })

/** Memilih anime untuk dikirim ke chat: cari judulnya, lalu kirim judulnya saja atau satu episode. [start] = judul yang langsung dibuka. */
@Composable
internal fun SharePicker(art: CoverArt, modifier: Modifier = Modifier, start: Anime? = null, onPick: (ChatShare) -> Unit) {
    var title by remember { mutableStateOf(start) }; var cat by remember { mutableStateOf(start?.category ?: ContentCategory.ANIME) }; var typed by remember { mutableStateOf("") }
    val t = title
    if (t != null) EpisodePick(t, art, modifier, { title = null }, onPick) else TitlePick(cat, typed, { cat = it }, { typed = it }, art, modifier) { title = it }
}

@Composable
private fun TitlePick(cat: ContentCategory, typed: String, onCat: (ContentCategory) -> Unit, onTyped: (String) -> Unit, art: CoverArt, modifier: Modifier, onPick: (Anime) -> Unit) = Column(modifier, Arrangement.spacedBy(12.dp)) {
    var found by remember { mutableStateOf<List<Anime>?>(null) }; var failed by remember { mutableStateOf(false) }; var kick by remember { mutableIntStateOf(0) }
    val q = typed.trim()
    val seen = remember(cat, WatchHistory.entries) { WatchHistory.ensure(); WatchHistory.entries.filter { it.category == cat }.take(30).map { it.anime }.fit().take(8) }
    LaunchedEffect(cat, q, kick) {
        found = null; failed = false
        if (q.isNotEmpty()) delay(450)
        try { found = (if (q.isEmpty()) SourceRegistry.forCategory(cat)?.getLatest(1).orEmpty() else SourceRegistry.searchIn(cat, q, "", 1).items).fit().take(30) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }
    Row(Modifier.fillMaxWidth().height(48.dp).background(Well, CircleShape).border(1.dp, Line, CircleShape).padding(start = 16.dp, end = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Icon(NnIcons.get("search", 2f), null, tint = Faint, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f), Alignment.CenterStart) {
            if (typed.isEmpty()) Text("Cari judul", color = Faint, fontSize = 14.5.sp, maxLines = 1)
            BasicTextField(typed, { onTyped(it.take(80)) }, Modifier.fillMaxWidth().semantics { contentDescription = "Cari judul" }, singleLine = true, textStyle = LocalTextStyle.current.copy(color = Bright, fontSize = 14.5.sp), cursorBrush = SolidColor(Gold))
        }
        if (typed.isNotEmpty()) Box(Modifier.size(36.dp).clip(CircleShape).clickable { onTyped("") }, Alignment.Center) { Icon(NnIcons.get("x", 2.2f), "Hapus pencarian", tint = Faint, modifier = Modifier.size(14.dp)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cats.forEach { (c, name) -> val on = c == cat; Box(Modifier.height(36.dp).semantics { selected = on }.clip(CircleShape).background(if (on) Gold else Raised).clickable { onCat(c) }.padding(horizontal = 15.dp), Alignment.Center) { Text(name, color = if (on) Color(0xFF14100A) else Bright, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) } }
    }
    LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val l = found
        if (q.isEmpty() && seen.isNotEmpty()) { item("h1") { Head("Terakhir kamu tonton") }; items(seen, key = { "s${it.id}" }) { a -> TitleRow(a, art) { onPick(a) } } }
        if (q.isEmpty()) item("h2") { Head("Baru diperbarui") }
        when {
            failed -> item("err") { Note("Daftarnya belum bisa dimuat.", "Coba lagi") { kick++ } }
            l == null -> item("wait") { Wait() }
            l.isEmpty() -> item("none") { Note(if (q.isEmpty()) "Belum ada judul di sini." else "Tidak ada judul \"$q\". Coba kata lain.") }
            else -> items(l, key = { "l${it.id}" }) { a -> TitleRow(a, art) { onPick(a) } }
        }
    }
}

@Composable
private fun TitleRow(a: Anime, art: CoverArt, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    art(a.cover, a.title, Modifier.size(42.dp, 58.dp).clip(RoundedCornerShape(9.dp)))
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(a.title, color = Bright, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val more = listOfNotNull(a.type.ifEmpty { null }, a.year?.toString(), a.eps?.takeIf { it > 0 }?.let { "$it episode" }).joinToString(" · "); if (more.isNotEmpty()) Text(more, color = Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Icon(NnIcons.get("chev", 2f), null, tint = Faint, modifier = Modifier.size(16.dp))
}

@Composable
private fun EpisodePick(a: Anime, art: CoverArt, modifier: Modifier, onBack: () -> Unit, onPick: (ChatShare) -> Unit) = Column(modifier, Arrangement.spacedBy(14.dp)) {
    var eps by remember(a.id) { mutableStateOf<List<EpInfo>?>(null) }; var failed by remember(a.id) { mutableStateOf(false) }; var kick by remember { mutableIntStateOf(0) }
    LaunchedEffect(a.id, kick) { failed = false; try { eps = SourceRegistry.episodes(a).distinctBy { it.n }.filter { it.n in 1..ChatShare.MAX_EPISODE }.sortedByDescending { it.n } } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true } }
    fun send(n: Int) { card(a, n)?.let(onPick) ?: NnToast.show("Judul ini tidak bisa dikirim") }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Raised).clickable(onClick = onBack), Alignment.Center) { Icon(NnIcons.get("back", 2f), "Kembali", tint = Bright, modifier = Modifier.size(19.dp)) }
        art(a.cover, a.title, Modifier.size(40.dp, 56.dp).clip(RoundedCornerShape(9.dp)))
        Text(a.title, color = Bright, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
    Box(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Red).clickable { send(0) }, Alignment.Center) { Text("Pilih judulnya saja", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) }
    val l = eps
    if (failed) Note("Daftar episodenya belum bisa dimuat.", "Coba lagi") { kick++ } else if (l == null) Wait() else if (l.isNotEmpty()) {
        Head("Atau pilih episodenya")
        LazyVerticalGrid(GridCells.Adaptive(if (a.category == ContentCategory.DRAMA) 84.dp else 62.dp), Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(l, key = { it.n }) { e -> Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(Raised).clickable { send(e.n) }.semantics { contentDescription = EpCode.label(a.category.name, e.n) }, Alignment.Center) { Text(EpCode.short(a.category.name, e.n), color = Bright, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) } }
        }
    }
}

@Composable
private fun Head(text: String) = Text(text, color = Faint, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp))
@Composable
private fun Wait() = Box(Modifier.fillMaxWidth().height(96.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = Gold, strokeWidth = 2.5.dp) }
@Composable
private fun Note(text: String, action: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    Text(text, color = Faint, fontSize = 13.5.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
    if (action != null) Box(Modifier.height(38.dp).clip(CircleShape).background(Raised).clickable(onClick = onClick).padding(horizontal = 18.dp), Alignment.Center) { Text(action, color = Bright, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}
