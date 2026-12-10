package com.ninonime.app.ui.komik

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

/**
 * Detail komik (mengikuti Ninokuu): hero blur, baris aksi, "Cari di sumber lain", genre, sinopsis, daftar chapter
 * (BARU / TERAKHIR DIBACA / ikon unduh), "Mirip ini", Komentar, dan bar bawah. Pembaca chapter, favorit, notifikasi & komentar
 * disambungkan di Tahap 2; tombolnya sudah ada dan hanya mengubah tampilan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KomikDetailScreen(src: String, id: String, onBack: () -> Unit, onDownload: () -> Unit, onOpen: (String, String) -> Unit) {
    var d by remember { mutableStateOf<KomikDetail?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var chapters by remember { mutableStateOf<List<KomikChapter>>(emptyList()) }
    var more by remember { mutableStateOf<Int?>(null) }
    var loadingMore by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var fav by rememberSaveable { mutableStateOf(false) }
    var bell by rememberSaveable { mutableStateOf(false) }
    var similar by remember { mutableStateOf<List<KomikItem>>(emptyList()) }
    var otherSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val now = remember { System.currentTimeMillis() }

    LaunchedEffect(src, id, tick) {
        d = null; err = null
        try { KomikApi.detail(src, id).also { d = it; chapters = it.chapters; more = it.moreOffset } }
        catch (e: KomikError) { err = e.message } catch (e: Exception) { err = "Gagal memuat komik." }
    }
    LaunchedEffect(src, id) {
        similar = runCatching { KomikApi.browse(src, sort = "popular", limit = 14).items.filter { it.id != id }.take(12) }.getOrDefault(emptyList())
    }
    fun loadMore() {
        val off = more ?: return
        if (loadingMore) return
        loadingMore = true
        scope.launch {
            try { val (c, next) = KomikApi.moreChapters(src, id, off); val seen = chapters.mapTo(HashSet()) { it.id }; chapters = chapters + c.filter { seen.add(it.id) }; more = next }
            catch (e: Exception) { NnToast.show("Gagal memuat chapter berikutnya.") }
            loadingMore = false
        }
    }
    val readSoon = { NnToast.show("Pembaca chapter hadir di tahap berikutnya.") }
    val x = d
    val first = chapters.lastOrNull()      // chapter paling awal (daftar dari server: terbaru di atas)
    val saved = remember(src, id, KomikDownloads.saved.size) { KomikDownloads.savedChapters(src, id) }

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        // hero: sampul diburamkan sebagai latar
        if (x != null) Box(Modifier.fillMaxWidth().height(330.dp)) {
            KomikCover(x.cover, x.src, x.title, Modifier.fillMaxSize().blur(26.dp).alpha(.55f))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x660B1018), Nn.Bg))))
        }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                RoundBtn("back", "Kembali", 42.dp, onClick = onBack)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundBtn("down", "Unduh chapter", 42.dp) { if (x != null) onDownload() }
                    Row(
                        Modifier.height(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0x99141B27)).border(1.dp, Nn.Line, RoundedCornerShape(21.dp))
                            .clickable { NnToast.show("Laporan komik hadir di tahap berikutnya.") }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) { Icon(NnIcons.get("info", 2f), null, tint = Nn.Tx, modifier = Modifier.size(15.dp)); Text("Laporkan", color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
            when {
                err != null -> KomikMessage(err!!, retry = { tick++ })
                x == null -> KomikLoading()
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 130.dp)) {
                    item(key = "top") {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            KomikCover(x.cover, x.src, x.title, Modifier.width(126.dp).aspectRatio(0.72f).clip(RoundedCornerShape(14.dp)).background(Nn.S2))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    KOMIK_SOURCES.firstOrNull { it.id == src }?.name.orEmpty(), color = Nn.Mu, fontSize = 10.5.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x66141B27)).padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                                Text(x.title, color = Nn.Tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (x.score.isNotEmpty()) Text("★ ${x.score}", color = Nn.Gold, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    val (st, col) = when (x.status) { "ongoing" -> "Berlanjut" to Nn.Ok; "completed" -> "Tamat" to Nn.Mu; "hiatus" -> "Hiatus" to Nn.Gold; else -> x.status.replaceFirstChar { it.uppercase() } to Nn.Mu }
                                    if (st.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Box(Modifier.size(7.dp).clip(CircleShape).background(col)); Text(st, color = col, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                val sub = listOf(if (x.views.isNotEmpty()) "${x.views} dibaca" else "", x.tags.firstOrNull { it.lowercase() in listOf("manga", "manhwa", "manhua") }.orEmpty()).filter { it.isNotEmpty() }.joinToString("  ·  ")
                                if (sub.isNotEmpty()) Text(sub, color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                                if (x.author.isNotEmpty()) Text(x.author, color = Nn.Mu, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                                val upd = chapters.firstOrNull()?.at?.let { KomikTime.ago(it, now) }.orEmpty()
                                Text("${chapters.size} chapter" + if (upd.isNotEmpty()) " · update $upd" else "", color = Nn.Mu, fontSize = 11.5.sp, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                        // baris aksi
                        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(Nn.Red).clickable(onClick = readSoon),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(NnIcons.get("play", 2f), null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("  Mulai baca", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            RoundBtn("heart", "Favorit", 48.dp, on = fav) { fav = !fav; NnToast.show(if (fav) "Ditambahkan ke Favorit" else "Dihapus dari Favorit") }
                            RoundBtn("bell", "Notifikasi chapter baru", 48.dp, on = bell) { bell = !bell; NnToast.show(if (bell) "Notifikasi chapter baru aktif" else "Notifikasi dimatikan") }
                            RoundBtn("send", "Bagikan", 48.dp) {
                                val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${x.title}\n${x.url}") }
                                ctx.startActivity(Intent.createChooser(i, null))
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp).height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).clickable { otherSheet = true },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) { Icon(NnIcons.get("updown", 2f), null, tint = Nn.Tx, modifier = Modifier.size(15.dp)); Text("  Cari di sumber lain", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        if (x.tags.isNotEmpty()) FlowChips(x.tags, Modifier.padding(top = 14.dp))
                        if (x.desc.isNotEmpty()) Text(
                            buildAnn("Sinopsis ", x.title, x.desc), color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 14.dp).clickable { expanded = !expanded },
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Chapter")
                            Text(
                                if (showAll) "Ringkas" else "Lihat semua (${chapters.size})", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { showAll = !showAll }.padding(4.dp),
                            )
                        }
                    }
                    val shown = if (showAll) chapters else chapters.take(3)
                    items(shown, key = { it.id }) { c -> ChapterRow(c, now, saved, readSoon) }
                    if (showAll && more != null) item(key = "more") {
                        Text(if (loadingMore) "Memuat…" else "Muat chapter lainnya", color = Nn.Gold, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clickable(enabled = !loadingMore) { loadMore() }.padding(16.dp))
                    }
                    if (similar.isNotEmpty()) item(key = "similar") {
                        Column {
                            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                SectionTitle("Mirip ini")
                                Text("${KOMIK_SOURCES.firstOrNull { it.id == src }?.name.orEmpty()} · populer", color = Nn.Mu, fontSize = 11.5.sp)
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(similar, key = { it.id }) { it2 ->
                                    Column(Modifier.width(108.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpen(it2.src, it2.id) }) {
                                        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
                                            KomikCover(it2.cover, it2.src, it2.title, Modifier.fillMaxSize())
                                            if (it2.score.isNotEmpty()) Text("★ ${it2.score}", color = Nn.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).clip(RoundedCornerShape(50)).background(Color(0xAA000000)).padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                        Text(it2.title, color = Nn.Tx, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                    item(key = "comments") {
                        Column(Modifier.fillMaxWidth()) {
                            SectionTitle("Komentar", Modifier.padding(top = 24.dp, bottom = 10.dp))
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(NnIcons.get("msg", 2f), null, tint = Nn.Mu, modifier = Modifier.size(22.dp))
                                Text("Belum ada komentar", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                                Text("Komentar seri hadir di tahap berikutnya.", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
        }
        // bar bawah lengket
        if (x != null) {
            val shape = RoundedCornerShape(22.dp)
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 14.dp).fillMaxWidth().height(58.dp)
                    .clip(shape).background(Color(0xF2141B27)).border(1.dp, Nn.Line, shape).clickable(onClick = readSoon).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x29E0242B)), contentAlignment = Alignment.Center) { Icon(NnIcons.get("play", 2f), null, tint = Nn.RedT, modifier = Modifier.size(16.dp)) }
                Text("Mulai baca", color = Nn.RedT, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Chapter ${first?.ch.orEmpty().ifEmpty { "1" }}", color = Nn.Tx, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Icon(NnIcons.get("chev", 2f), null, tint = Nn.RedT, modifier = Modifier.size(18.dp))
            }
        }
    }

    if (otherSheet && x != null) OtherSourcesSheet(x, onClose = { otherSheet = false }, onOpen = { s, i -> otherSheet = false; onOpen(s, i) })
}

private fun buildAnn(label: String, title: String, desc: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    withStyle(androidx.compose.ui.text.SpanStyle(color = Nn.Mu)) { append(label) }
    withStyle(androidx.compose.ui.text.SpanStyle(color = Nn.Tx, fontWeight = FontWeight.Bold)) { append(title) }
    append("\n"); append(desc)
}

@Composable
internal fun RoundBtn(icon: String, desc: String, size: androidx.compose.ui.unit.Dp, on: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(if (on) Color(0x33E0242B) else Color(0x99141B27)).border(1.dp, if (on) Color(0x66E0242B) else Nn.Line, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2f), desc, tint = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.size(if (size > 44.dp) 20.dp else 19.dp)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(tags: List<String>, modifier: Modifier) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { Text(it, color = Nn.Soft, fontSize = 11.5.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp)) }
    }
}

@Composable
private fun ChapterRow(c: KomikChapter, now: Long, saved: Set<String>, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val isNew = KomikTime.isNew(c.at, now)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                buildString { append(if (c.ch.isNotEmpty()) "Chapter ${c.ch}" else "Chapter"); if (c.title.isNotEmpty()) append(" · ").append(c.title) },
                color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val ago = KomikTime.ago(c.at, now)
            if (ago.isNotEmpty()) Text(ago, color = Nn.Mu, fontSize = 11.sp)
        }
        if (isNew) Text("BARU", color = Nn.Gold, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x26F2B33D)).padding(horizontal = 8.dp, vertical = 3.dp))
        if (c.ch in saved) Icon(NnIcons.get("check", 2.4f), "Tersimpan", tint = Nn.Ok, modifier = Modifier.size(16.dp))
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
    }
}

/** "Cari di sumber lain": mencari judul yang sama di sumber lain yang siap, lalu membukanya. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OtherSourcesSheet(x: KomikDetail, onClose: () -> Unit, onOpen: (String, String) -> Unit) {
    var res by remember { mutableStateOf<List<Pair<String, KomikItem?>>?>(null) }
    LaunchedEffect(x.id) {
        res = kotlinx.coroutines.coroutineScope {
            KOMIK_SOURCES.filter { it.ready && it.id != x.src }.map { s ->
                async { s.name to runCatching { KomikApi.browse(s.id, q = x.title, limit = 3).items.firstOrNull() }.getOrNull() }
            }.awaitAll()
        }
    }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), dragHandle = null, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 20.dp)) {
            Text("Cari di sumber lain", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(x.title, color = Nn.Mu, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(bottom = 12.dp))
            val r = res
            if (r == null) KomikLoading()
            else r.forEach { (name, it) ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).clickable(enabled = it != null) { it?.let { m -> onOpen(m.src, m.id) } }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(name, color = Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(84.dp))
                    Text(it?.title ?: "Tidak ditemukan", color = if (it != null) Nn.Tx else Nn.Mu, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
