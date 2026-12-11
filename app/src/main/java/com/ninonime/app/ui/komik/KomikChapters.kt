package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Halaman "Daftar chapter" (Ninokuu): bilah atas (Kembali, judul, Unduh), info seri + jumlah chapter, daftar lengkap
 * (lingkaran status baca, bintang emas + BARU untuk rilis 7 hari terakhir, ✓ hijau bila tersimpan), cari nomor chapter & urutan di bawah.
 */
@Composable
fun KomikChapterList(src: String, id: String, onBack: () -> Unit, onDownload: () -> Unit) {
    var d by remember { mutableStateOf<KomikDetail?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var chapters by remember { mutableStateOf<List<KomikChapter>>(emptyList()) }
    var loadingMore by remember { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    var newest by rememberSaveable { mutableStateOf(true) }
    val now = remember { System.currentTimeMillis() }
    LaunchedEffect(src, id, tick) {
        err = null
        try {
            val x = KomikApi.detail(src, id); d = x; chapters = x.chapters
            // seri panjang: sisa chapter dimuat bertahap di belakang layar
            var off = x.moreOffset
            loadingMore = off != null
            while (off != null) {
                val (c, next) = KomikApi.moreChapters(src, id, off)
                val seen = chapters.mapTo(HashSet()) { it.id }; chapters = chapters + c.filter { seen.add(it.id) }; off = next
            }
        } catch (e: KomikError) { if (d == null) err = e.message else NnToast.show("Sebagian chapter gagal dimuat.") }
        catch (e: Exception) { if (d == null) err = "Gagal memuat chapter." }
        loadingMore = false
    }
    val saved = remember(src, id, KomikDownloads.saved.size) { KomikDownloads.savedChapters(src, id) }
    val key = q.trim()
    val ordered = if (newest) chapters else chapters.asReversed()
    val shown = if (key.isEmpty()) ordered else ordered.filter { it.ch == key || it.ch.startsWith("$key.") || (key.length > 1 && it.ch.contains(key)) || it.title.contains(key, true) }
    val readSoon = { NnToast.show("Pembaca chapter hadir di tahap berikutnya.") }

    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding().imePadding()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart)) { RoundBtn("back", "Kembali", 42.dp, onClick = onBack) }
            Text("Daftar chapter", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.align(Alignment.CenterEnd)) { RoundBtn("download", "Unduh chapter", 42.dp, onClick = onDownload) }
        }
        val x = d
        when {
            err != null -> KomikMessage(err.orEmpty(), retry = { tick++ })
            x == null -> KomikLoading()
            else -> {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                    item(key = "head") {
                        Column(Modifier.padding(top = 6.dp, bottom = 10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(x.title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${chapters.size} chapter tersedia", color = Nn.Mu, fontSize = 11.5.sp, modifier = Modifier.padding(start = 8.dp))
                            }
                            Text(
                                (if (key.isNotEmpty()) "${shown.size} hasil · " else "") + (if (newest) "Urut dari chapter terbaru" else "Urut dari chapter pertama") + if (loadingMore) " · memuat sisanya…" else "",
                                color = Nn.Mu, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    items(shown, key = { it.id }) { c -> ListRow(c, KomikTime.isNew(c.at, now), c.ch in saved, KomikTime.ago(c.at, now), readSoon) }
                    if (shown.isEmpty()) item { KomikMessage("Chapter $key tidak ditemukan.") }
                }
                // bilah cari + urutan
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).height(52.dp)
                        .clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
                    BasicTextField(
                        q, { q = it.take(8) }, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 14.sp), cursorBrush = SolidColor(Nn.Gold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                        decorationBox = { inner -> Box { if (q.isEmpty()) Text("Cari chapter…", color = Nn.Mu, fontSize = 14.sp); inner() } },
                    )
                    if (q.isNotEmpty()) Icon(NnIcons.get("x", 2f), "Hapus", tint = Nn.Mu, modifier = Modifier.size(18.dp).clickable { q = "" })
                    Box(Modifier.width(1.dp).height(24.dp).background(Nn.Line))
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp)).clickable { newest = !newest }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(KomikIcons.get(if (newest) "sortDown" else "sortUp"), null, tint = Nn.RedT, modifier = Modifier.size(16.dp))
                        Text(if (newest) "Terbaru" else "Terlama", color = Nn.RedT, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ListRow(c: KomikChapter, isNew: Boolean, saved: Boolean, ago: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // status baca: lingkaran kosong = belum dibaca (riwayat baca tersambung di Tahap 2); bintang emas = rilis baru
        if (isNew) Icon(NnIcons.get("star", 2f), null, tint = Nn.Gold, modifier = Modifier.size(16.dp))
        else Box(Modifier.size(11.dp).clip(RoundedCornerShape(50)).border(1.5.dp, Nn.Mu, RoundedCornerShape(50)))
        Column(Modifier.weight(1f)) {
            Text(buildString { append(if (c.ch.isNotEmpty()) "Chapter ${c.ch}" else "Chapter"); if (c.title.isNotEmpty()) append(" · ").append(c.title) }, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ago.isNotEmpty()) Text(ago, color = Nn.Mu, fontSize = 11.sp)
        }
        if (isNew) Text("BARU", color = Nn.Gold, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x26F2B33D)).padding(horizontal = 8.dp, vertical = 3.dp))
        if (saved) Icon(NnIcons.get("check", 2.4f), "Tersimpan", tint = Nn.Ok, modifier = Modifier.size(16.dp))
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
    }
}
