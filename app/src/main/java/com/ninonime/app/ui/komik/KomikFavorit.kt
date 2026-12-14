package com.ninonime.app.ui.komik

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.DlSaved
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private val SUBS = listOf("koleksi" to "Koleksi", "riwayat" to "Riwayat", "unduhan" to "Unduhan")
private val AUTO = listOf("never" to "Jangan", "now" to "Langsung", "1d" to "1 hari", "7d" to "7 hari")

/** Sub-tab Favorit yang aktif (dipakai juga oleh menu Unduhan/Riwayat baca di tab Lainnya). */
object KomikFavState {
    private val sp get() = com.ninonime.app.data.Supa.prefs()
    private var _sub by mutableStateOf(sp.getString("nk_fav_sub", "koleksi") ?: "koleksi")
    private var _filter by mutableStateOf(sp.getString("nk_fav_filter", "all") ?: "all")
    var keep = false
    /** Sub-tab & rak Koleksi disimpan di HP: tetap sama setelah aplikasi ditutup lalu dibuka lagi. */
    var sub: String
        get() = _sub
        set(v) { _sub = v; sp.edit().putString("nk_fav_sub", v).apply() }
    var filter: String
        get() = _filter
        set(v) { _filter = v; sp.edit().putString("nk_fav_filter", v).apply() }
}

/** Tab Favorit Mode Baca: Koleksi | Riwayat | Unduhan. Koleksi & Riwayat dibaca dari akun (sama dengan web Ninokuu). */
@Composable
fun KomikFavorit(openComic: (String, String) -> Unit, readComic: (String, String, String, Int) -> Unit = { _, _, _, _ -> }) {
    val sub = KomikFavState.sub
    val ctxAct = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    // membuka komik lalu kembali → tetap di sub-tab yang sama (tidak ke Koleksi)
    val onOpen = { s: String, id: String -> KomikFavState.keep = true; openComic(s, id) }
    val onRead = { s: String, id: String, ch: String, p: Int -> KomikFavState.keep = true; readComic(s, id, ch, p) }
    // keluar dari tab Favorit → kembali ke Koleksi (menu Unduhan/Riwayat di Lainnya mengatur sub-tab sebelum membuka tab ini)
    androidx.compose.runtime.DisposableEffect(Unit) {
        val act = ctxAct
        onDispose { if (KomikFavState.keep) KomikFavState.keep = false else if (act?.isChangingConfigurations != true && act?.isFinishing != true) KomikFavState.sub = "koleksi" }
    }
    // pencarian & posisi gulir diingat per sub-tab (tersinkron saat berpindah tab atau kembali dari komik)
    var qKol by rememberSaveable { mutableStateOf("") }
    var qRiw by rememberSaveable { mutableStateOf("") }
    var qUnd by rememberSaveable { mutableStateOf("") }
    val kolGrid = remember { KomikCache.favGrids.getOrPut("koleksi") { androidx.compose.foundation.lazy.grid.LazyGridState() } }
    val kolList = remember { KomikCache.favLists.getOrPut("koleksi") { androidx.compose.foundation.lazy.LazyListState() } }
    val undList = remember { KomikCache.favLists.getOrPut("unduhan") { androidx.compose.foundation.lazy.LazyListState() } }
    val riwList = remember { KomikCache.favLists.getOrPut("riwayat") { androidx.compose.foundation.lazy.LazyListState() } }
    val scrolled by remember {
        androidx.compose.runtime.derivedStateOf {
            when (KomikFavState.sub) {
                "koleksi" -> if (KomikLibrary.grid) kolGrid.isScrolledDown() else kolList.isScrolledDown()
                "unduhan" -> undList.isScrolledDown()
                else -> riwList.isScrolledDown()
            }
        }
    }
    // Koleksi/Riwayat belum ada isinya (belum masuk, memuat, kosong) → tidak ada yang dicari
    val barOn = when (sub) {
        "koleksi" -> Supa.session != null && KomikLibrary.loaded && KomikLibrary.lib.isNotEmpty()
        "riwayat" -> Supa.session != null && KomikLibrary.loaded && KomikLibrary.hist.isNotEmpty()
        else -> true
    }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.compose.runtime.LaunchedEffect(sub) { focus.clearFocus() }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
        Text("Favorit", color = Nn.Tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp, bottom = 14.dp))
        Segmented(SUBS, sub) { KomikFavState.sub = it }
        androidx.compose.animation.AnimatedVisibility(barOn) {
            // satu titik panggil saja (bukan per cabang `when`) supaya animasi lebar tidak ter-reset saat berpindah tab
            Box(Modifier.padding(top = 12.dp, bottom = 8.dp)) {
                FavSearchBar(
                    sub, scrolled,
                    when (sub) { "koleksi" -> qKol; "riwayat" -> qRiw; else -> qUnd },
                    when (sub) { "koleksi" -> "Cari di koleksimu"; "riwayat" -> "Cari di riwayat"; else -> "Cari di unduhan" },
                ) { v -> when (sub) { "koleksi" -> qKol = v; "riwayat" -> qRiw = v; else -> qUnd = v } }
            }
        }
        // isi sub-tab berganti dengan geser pendek searah + pudar (pegas tanpa pantulan), seirama dengan kapsul penanda yang meregang
        androidx.compose.animation.AnimatedContent(
            sub,
            transitionSpec = {
                val d = if (SUBS.indexOfFirst { it.first == targetState } >= SUBS.indexOfFirst { it.first == initialState }) 1 else -1
                (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.spring(1f, 520f)) { d * it / 8 } +
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200))) togetherWith
                    (androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(170)) { -d * it / 12 } +
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)))
            },
            label = "favSub",
        ) { sb ->
            when (sb) {
                "unduhan" -> UnduhanPane(qUnd, undList)
                "koleksi" -> KoleksiPane(qKol, kolGrid, kolList, onOpen, onRead)
                else -> RiwayatPane(qRiw, riwList, onOpen, onRead)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnduhanPane(q: String, listState: androidx.compose.foundation.lazy.LazyListState) {
    val job = KomikDownloads.active
    var cancelAsk by remember { mutableStateOf(false) }
    var delAsk by remember { mutableStateOf<DlSaved?>(null) }
    val card = RoundedCornerShape(16.dp)
    val uq = q.trim()
    val savedShown = KomikDownloads.saved.toList().filter { uq.isEmpty() || it.title.contains(uq, ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = 12.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(KomikIcons.get("folder"), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
                Column { Text("Lokasi penyimpanan", color = Nn.Mu, fontSize = 10.5.sp); Text("Internal / Documents / Ninokuu", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).clickable { NnToast.show("Membaca file CBZ/ZIP hadir di tahap berikutnya.") },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) { Icon(NnIcons.get("book", 2f), null, tint = Nn.Tx, modifier = Modifier.size(16.dp)); Text("  Baca dari file CBZ / ZIP di HP", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
        if (job != null) item(key = "active") {
            Column(Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Sedang mengunduh", color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    if (KomikDownloads.pending.isNotEmpty()) Text("${KomikDownloads.pending.size} antrean", color = Nn.Mu, fontSize = 11.5.sp)
                }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KomikCover(job.cover, job.src, job.title, Modifier.size(width = 46.dp, height = 64.dp).clip(RoundedCornerShape(9.dp)).background(Nn.S2))
                    Column(Modifier.weight(1f)) {
                        Text(job.title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("Ch. ${job.range} · ${job.format} · chapter ${job.index + 1} dari ${job.chapters.size} · ${(job.percent * 100).toInt()}%", color = Nn.Mu, fontSize = 11.sp, maxLines = 2, modifier = Modifier.padding(top = 3.dp))
                        ProgressBar(job.percent, Nn.Red, Modifier.padding(top = 8.dp))
                    }
                    RoundBtn(if (job.paused) "play" else "pause", if (job.paused) "Lanjutkan" else "Jeda", 38.dp) { KomikDownloads.togglePause() }
                    RoundBtn("x", "Batalkan", 38.dp, on = true) { cancelAsk = true }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(NnIcons.get("trash", 2f), null, tint = Nn.Gold, modifier = Modifier.size(19.dp))
                    Column {
                        Text("Hapus otomatis setelah dibaca", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (KomikDownloads.autoDelete == "never") "Mati · file tetap disimpan sampai kamu hapus sendiri" else "Aktif · file dihapus otomatis setelah dibaca", color = Nn.Mu, fontSize = 11.sp)
                    }
                }
                Segmented(AUTO, KomikDownloads.autoDelete, Modifier.padding(top = 12.dp)) { KomikDownloads.autoDelete = it }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(NnIcons.get("clock", 2f), null, tint = Nn.Gold, modifier = Modifier.size(19.dp))
                Column(Modifier.weight(1f)) {
                    Text("Hapus unduhan lama", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("Yang tidak dibuka lebih dari 30 hari", color = Nn.Mu, fontSize = 11.sp)
                }
                Switch(
                    KomikDownloads.purgeOld, { KomikDownloads.purgeOld = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line),
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Label("TERSIMPAN DI HP · ${"%.1f".format(KomikDownloads.savedMb)} MB")
                if (KomikDownloads.saved.isNotEmpty() && uq.isEmpty()) Text("Hapus semua", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { KomikDownloads.deleteAll(); NnToast.show("Unduhan dihapus dari HP") }.padding(4.dp))
            }
        }
        if (savedShown.isEmpty()) item { Text(if (uq.isEmpty()) "Belum ada file unduhan di HP" else "Tidak ada unduhan yang cocok", color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        else savedShown.forEach { s ->
            item(key = "s${System.identityHashCode(s)}") {
                Row(Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KomikCover(s.cover, s.src, s.title, Modifier.size(width = 46.dp, height = 64.dp).clip(RoundedCornerShape(9.dp)).background(Nn.S2))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("Ch. ${s.range} · ${s.format} · ${"%.1f".format(s.mb)} MB", color = Nn.Mu, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                    RoundBtn("trash", "Hapus", 38.dp, on = true) { delAsk = s }
                }
            }
        }
    }
    if (cancelAsk && job != null) ConfirmSheet(
        "Batalkan unduhan?", "${job.title} (Ch. ${job.range}) akan dihentikan. Belum ada chapter yang selesai, jadi tidak ada yang tersimpan.", "Batal", "Batalkan",
        onNo = { cancelAsk = false }, onYes = { cancelAsk = false; KomikDownloads.cancelActive(); NnToast.show("Unduhan dibatalkan") },
    )
    delAsk?.let { s ->
        ConfirmSheet("Hapus dari HP?", "${s.title} (Ch. ${s.range}, ${"%.1f".format(s.mb)} MB) akan dihapus dari penyimpanan HP.", "Batal", "Hapus",
            onNo = { delAsk = null }, onYes = { delAsk = null; KomikDownloads.deleteSaved(s); NnToast.show("Unduhan dihapus dari HP") })
    }
}

@Composable
internal fun ProgressBar(p: Float, color: Color, modifier: Modifier = Modifier) {
    val v by androidx.compose.animation.core.animateFloatAsState(p, androidx.compose.animation.core.tween(350), label = "pb")
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Nn.S2)) {
        Box(Modifier.fillMaxWidth(v.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(color))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmSheet(title: String, text: String, no: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onNo, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Text(title, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text, color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S2).clickable(onClick = onNo), contentAlignment = Alignment.Center) { Text(no, color = Nn.Tx, fontWeight = FontWeight.SemiBold) }
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(Nn.Red).clickable(onClick = onYes), contentAlignment = Alignment.Center) { Text(yes, color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
