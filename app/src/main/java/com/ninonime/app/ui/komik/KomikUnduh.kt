package com.ninonime.app.ui.komik

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.download.DownloadStorage
import com.ninonime.app.data.komik.DlChapterReq
import com.ninonime.app.data.komik.DlJob
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private const val MB_PER_CHAPTER = 9
private val QUICK = listOf("own" to "Pilih sendiri", "all" to "Semua", "unread" to "Belum dibaca", "ten" to "10 terbaru", "range" to "Rentang")
private val FORMATS = listOf("CBZ" to "CBZ", "ZIP" to "ZIP", "DIR" to "Folder gambar")

/** Layar "Unduh chapter" (UI mengikuti Ninokuu). Unduhan nyata disambungkan di Tahap 2 (lihat [KomikDownloads]). */
@Composable
fun KomikUnduhScreen(src: String, id: String, onBack: () -> Unit) {
    var d by remember { mutableStateOf<KomikDetail?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(src, id, tick) {
        d = null; err = null
        try { d = KomikApi.detail(src, id) } catch (e: KomikError) { err = e.message } catch (e: Exception) { err = "Gagal memuat komik." }
    }
    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart)) { RoundBtn("back", "Kembali", 42.dp, onClick = onBack) }
            Text("Unduh chapter", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        val x = d
        when {
            err != null -> KomikMessage(err!!, retry = { tick++ })
            x == null -> KomikLoading()
            else -> UnduhBody(x)
        }
    }
}

@Composable
private fun UnduhBody(x: KomikDetail) {
    val chapters = x.chapters                                   // terbaru di atas
    val saved = remember(KomikDownloads.saved.size) { KomikDownloads.savedChapters(x.src, x.id) }
    val queued = KomikDownloads.queuedChapters(x.src, x.id)
    val picked = remember { mutableStateListOf<String>() }      // id chapter terpilih
    var mode by rememberSaveable { mutableStateOf("own") }
    var q by rememberSaveable { mutableStateOf("") }
    var fmt by rememberSaveable { mutableStateOf("CBZ") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    fun free(c: KomikChapter) = c.ch !in saved && c.ch !in queued
    fun applyMode(m: String) {
        mode = m; picked.clear()
        when (m) {
            "all", "unread" -> picked += chapters.filter(::free).map { it.id }     // riwayat baca tersambung di Tahap 2: "Belum dibaca" = semua yang belum diunduh
            "ten" -> picked += chapters.filter(::free).take(10).map { it.id }
        }
    }
    fun applyRange() {
        val a = from.toDoubleOrNull(); val b = to.toDoubleOrNull()
        picked.clear()
        if (a != null && b != null) picked += chapters.filter { c -> free(c) && c.ch.toDoubleOrNull()?.let { it >= minOf(a, b) && it <= maxOf(a, b) } == true }.map { it.id }
    }
    val shown = chapters.filter { q.isBlank() || it.ch.contains(q.trim(), true) || it.title.contains(q.trim(), true) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 110.dp)) {
            item(key = "hdr") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    KomikCover(x.cover, x.src, x.title, Modifier.size(width = 50.dp, height = 70.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2))
                    Column {
                        Text(x.title, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                        Text("${chapters.size} chapter · ${saved.size} sudah diunduh", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
                LazyRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QUICK, key = { it.first }) { (k, n) -> KomikChip(n, mode == k) { applyMode(k) } }
                }
                if (mode == "range") Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumBox(from, "dari Ch.", Modifier.weight(1f)) { from = it; applyRange() }
                    Text("–", color = Nn.Mu)
                    NumBox(to, "sampai Ch.", Modifier.weight(1f)) { to = it; applyRange() }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(17.dp))
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 14.sp), cursorBrush = SolidColor(Nn.Gold), modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner -> com.ninonime.app.ui.common.FieldBox { if (q.isEmpty()) Text("Cari chapter, mis. 120", color = Nn.Mu, fontSize = 14.sp); inner() } })
                }
                Label("FORMAT", Modifier.padding(top = 18.dp, bottom = 8.dp))
                Segmented(FORMATS, fmt) { fmt = it }
                Text("Satu file per chapter. Bisa dibuka juga di Mihon atau Tachiyomi.", color = Nn.Mu, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(KomikIcons.get("folder"), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Simpan ke", color = Nn.Mu, fontSize = 10.5.sp)
                        Text("${DownloadStorage.mangaFolderLabel()} / ${x.title}", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Label("PILIH CHAPTER")
                    Text("Hapus pilihan", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { picked.clear(); mode = "own" }.padding(4.dp))
                }
            }
            items(shown.size, key = { i -> "${shown[i].id}_$i" }) { idx ->
                val c = shown[idx]
                val st = when { c.ch in saved -> 2; c.ch in queued -> 1; else -> 0 }
                CheckRow(c, idx = chapters.indexOf(c), on = c.id in picked || st == 1, locked = st != 0, status = st) {
                    if (c.id in picked) picked.remove(c.id) else picked.add(c.id); mode = "own"
                }
            }
        }
        // bar bawah
        val n = picked.size
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xF20B1018)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("$n chapter dipilih", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Perkiraan ${n * MB_PER_CHAPTER} MB", color = Nn.Mu, fontSize = 11.sp)
            }
            val bg by animateColorAsState(if (n > 0) Nn.Red else Nn.S2, tween(200), label = "dlBtn")
            Row(
                Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(bg).clickable(enabled = n > 0) {
                    val ch = chapters.filter { it.id in picked }
                    KomikDownloads.enqueue(DlJob(x.src, x.id, x.title, x.cover, ch.map { DlChapterReq(it.id, it.ch.ifEmpty { "?" }) }, fmt))
                    if (!com.ninonime.app.data.download.DownloadPop.speaks) NnToast.show("$n chapter masuk antrean"); picked.clear(); mode = "own"
                }.padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(KomikIcons.get("download"), null, tint = if (n > 0) Color.White else Nn.Mu, modifier = Modifier.size(17.dp))
                Text("Unduh", color = if (n > 0) Color.White else Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NumBox(v: String, hint: String, modifier: Modifier, onChange: (String) -> Unit) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 11.dp)) {
        BasicTextField(v, { onChange(it.filter { c -> c.isDigit() || c == '.' }.take(7)) }, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 14.sp), cursorBrush = SolidColor(Nn.Gold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner -> com.ninonime.app.ui.common.FieldBox { if (v.isEmpty()) Text(hint, color = Nn.Mu, fontSize = 14.sp); inner() } })
    }
}

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Nn.Mu, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = modifier)
}

/** Segmented merah (CBZ | ZIP | …, Jangan | Langsung | …): penanda aktif memudar halus. */
@Composable
internal fun Segmented(items: List<Pair<String, String>>, cur: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val track = rememberMorphTrack()
    val sel = items.indexOfFirst { it.first == cur }.coerceAtLeast(0)
    Box(modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(4.dp)) {
        MorphPill(track, sel, Nn.Red, 11.dp, Modifier.height(38.dp))
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { i, (k, n) ->
                val on = k == cur
                val tx = androidx.compose.ui.graphics.lerp(Nn.Mu, Color.White, track.cover(i))
                Box(Modifier.weight(1f).track(track, i).height(38.dp).clip(RoundedCornerShape(11.dp)).clickable(remember { MutableInteractionSource() }, null) { onPick(k) }, contentAlignment = Alignment.Center) {
                    Text(n, color = tx, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CheckRow(c: KomikChapter, idx: Int, on: Boolean, locked: Boolean, status: Int, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val pop by animateFloatAsState(if (on) 1f else 0f, tween(160), label = "chk")
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(enabled = !locked, onClick = onToggle).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (on) (if (locked) Nn.Mu.copy(alpha = .5f) else Nn.Red) else Color.Transparent).border(1.5.dp, if (on) Color.Transparent else Nn.Mu, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(NnIcons.get("check", 2.6f), null, tint = Color.White, modifier = Modifier.size(14.dp).scale(0.6f + 0.4f * pop)) }
        Column(Modifier.weight(1f)) {
            Text(if (c.ch.isNotEmpty()) "Chapter ${c.ch}" else "Chapter", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(if (idx == 0) "Terbaru" else "Belum dibaca", color = Nn.Mu, fontSize = 11.sp)
        }
        when (status) {
            1 -> Text("Di antrean", color = Nn.Gold, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            2 -> Text("✓ Tersimpan", color = Nn.Ok, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
