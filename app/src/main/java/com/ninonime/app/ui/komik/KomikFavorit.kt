package com.ninonime.app.ui.komik

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Supa
import com.ninonime.app.data.download.CustomCovers
import com.ninonime.app.data.download.DownloadStorage
import com.ninonime.app.data.komik.DlSaved
import com.ninonime.app.data.download.DlText
import com.ninonime.app.data.download.guessTotal
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.ui.download.DlAct
import com.ninonime.app.ui.download.DlLine
import com.ninonime.app.ui.download.DlRow
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

private val SUBS = listOf("koleksi" to "Koleksi", "riwayat" to "Riwayat", "unduhan" to "Unduhan")
private val AUTO = listOf("never" to "Jangan", "now" to "Langsung", "1d" to "1 hari", "7d" to "7 hari")
private val ARCHIVE_MIMES = arrayOf(
    "application/vnd.comicbook+zip",
    "application/x-cbz",
    "application/zip",
    "application/x-zip-compressed",
    "application/octet-stream",
    "*/*",
)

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

/** Kata pencarian berubah: hasilnya dibaca dari yang teratas. Tidak berlaku saat halamannya baru dibuka, supaya posisi gulir yang diingat tetap. */
@Composable
internal fun ScrollTopOn(q: String, go: () -> Unit) {
    var last by remember { mutableStateOf(q) }
    LaunchedEffect(q) { if (last != q) { last = q; go() } }
}

/** Kartu yang memudar atau berpindah tempat saat daftar disaring tidak digambar di atas batas daftarnya (dulu melayang menutupi tab). */
private fun Modifier.clipTop(): Modifier = drawWithContent {
    clipRect(-size.width, 0f, size.width * 2, size.height * 2) { this@drawWithContent.drawContent() }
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
    ScrollTopOn(qKol) { kolGrid.requestScrollToItem(0); kolList.requestScrollToItem(0) }
    ScrollTopOn(qRiw) { riwList.requestScrollToItem(0) }
    ScrollTopOn(qUnd) { undList.requestScrollToItem(0) }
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
            sub, Modifier.clipTop(),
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
                "unduhan" -> UnduhanPane(qUnd, undList, onRead)
                "koleksi" -> KoleksiPane(qKol, kolGrid, kolList, onOpen, onRead)
                else -> RiwayatPane(qRiw, riwList, onOpen, onRead)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnduhanPane(
    q: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onRead: (String, String, String, Int) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    DownloadStorage.ensure(ctx)
    KomikDownloads.init(ctx)
    LaunchedEffect(DownloadStorage.revision) { KomikDownloads.rescanLocalAsync() }

    val job = KomikDownloads.active
    var cancelAsk by remember { mutableStateOf(false) }
    var delAsk by remember { mutableStateOf<DlSaved?>(null) }
    var delAllAsk by remember { mutableStateOf(false) }
    var coverTarget by remember { mutableStateOf<DlSaved?>(null) }
    var chapterPickTarget by remember { mutableStateOf<DlSaved?>(null) }
    var openingCbz by remember { mutableStateOf(false) }

    val rootPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            if (DownloadStorage.setCustomRoot(ctx, uri)) {
                KomikDownloads.rescanLocalAsync()
                NnToast.show("Lokasi penyimpanan diperbarui")
            } else {
                NnToast.show("Folder ini tidak bisa dipakai. Pilih folder lain.")
            }
        }
    }

    val cbzPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        openingCbz = true
        scope.launch {
            val res = KomikDownloads.preparePickedArchive(ctx, uri)
            openingCbz = false
            res.fold(
                onSuccess = { (localKey, chRef) -> onRead(KomikDownloads.LOCAL_SRC, localKey, chRef, 1) },
                onFailure = { e -> NnToast.show(e.message ?: "Gagal membuka file CBZ / ZIP.") },
            )
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = coverTarget
        if (uri != null && target != null) {
            scope.launch {
                val ok = CustomCovers.setFromUri(ctx, target.coverKey, uri)
                coverTarget = null
                NnToast.show(if (ok) "Sampul berhasil diperbarui" else "Gagal memuat gambar sampul")
            }
        }
    }

    val card = RoundedCornerShape(16.dp)
    val uq = q.trim()
    val savedShown = KomikDownloads.saved.toList().filter {
        uq.isEmpty() || it.title.contains(uq, ignoreCase = true) || it.range.contains(uq, ignoreCase = true)
    }.distinctBy { it.key }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = 12.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "storage_loc") {
            Column(
                Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).clickable { rootPicker.launch(null) }.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(KomikIcons.get("folder"), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Lokasi penyimpanan", color = Nn.Mu, fontSize = 10.5.sp)
                        Text(DownloadStorage.mangaFolderLabel(), color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    RoundBtn("refresh", "Pindai ulang folder", 34.dp) {
                        KomikDownloads.rescanLocalAsync()
                        NnToast.show("Memindai folder Ninokuu Manga…")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Ubah folder",
                        color = Nn.Tx,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).background(Nn.S2).clickable { rootPicker.launch(null) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                    if (DownloadStorage.isCustom) {
                        Text(
                            "Reset bawaan",
                            color = Nn.Gold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(CircleShape).background(Nn.S2).clickable {
                                DownloadStorage.resetToDefault(ctx)
                                KomikDownloads.rescanLocalAsync()
                                NnToast.show("Folder kembali ke Documents / Ninokuu")
                            }.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    if (KomikDownloads.scanning) {
                        Spacer(Modifier.weight(1f))
                        CircularProgressIndicator(Modifier.size(14.dp), color = Nn.Gold, strokeWidth = 1.8.dp)
                    }
                }
            }
        }
        item(key = "open_cbz") {
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                    .clickable(enabled = !openingCbz) { cbzPicker.launch(ARCHIVE_MIMES) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                if (openingCbz) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Nn.Gold, strokeWidth = 2.dp)
                    Text("  Membuka file CBZ / ZIP…", color = Nn.Mu, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(KomikIcons.get(KomikIcons.READ, 2f), null, tint = Nn.Tx, modifier = Modifier.size(18.dp))
                    Text("  Baca dari file CBZ / ZIP di HP", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (job != null) item(key = "active") {
            val total = guessTotal(job.bytes, job.percent)
            DlRow(
                job.title, DlText.line("Chapter ${job.chapters.getOrNull(job.index).orEmpty()}", if (job.chapters.size > 1) "${job.index + 1} dari ${job.chapters.size}" else "", job.format, if (KomikDownloads.pending.isEmpty()) "" else "+${KomikDownloads.pending.size} antrean"),
                DlLine(job.percent, if (job.paused) "Dijeda" else DlText.percent(job.percent), if (job.paused) DlText.percent(job.percent) else DlText.speed(job.speed), if (job.bytes > 0) DlText.progress(job.bytes, total, guess = true) else "", if (job.paused) Nn.Mu else Nn.Red),
                listOf(
                    if (job.paused) DlAct("play", "Lanjutkan", Nn.Gold) { KomikDownloads.togglePause() } else DlAct("pause", "Jeda") { KomikDownloads.togglePause() },
                    DlAct("x", "Batalkan", Nn.RedT) { cancelAsk = true },
                ),
            ) { m -> KomikCover(job.cover, job.src, job.title, m.background(Nn.S2)) }
        }
        items(KomikDownloads.failed.toList(), key = { "gagal|${it.src}|${it.id}" }) { f ->
            DlRow(
                f.title, DlText.line("Chapter ${f.range}", f.format),
                DlLine(0f, "", "", "", Nn.RedT, "${f.requests.size} chapter gagal diunduh"),
                listOf(DlAct("refresh", "Coba lagi", Nn.Gold) { KomikDownloads.retryFailed(f) }, DlAct("x", "Hapus dari daftar", Nn.RedT) { KomikDownloads.dropFailed(f) }),
                Modifier.animateItem(),
            ) { m -> KomikCover(f.cover, f.src, f.title, m.background(Nn.S2)) }
        }
        item(key = "auto_del") {
            Column(Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(NnIcons.get("trash", 2f), null, tint = Nn.Gold, modifier = Modifier.size(19.dp))
                    Column {
                        Text("Hapus otomatis setelah dibaca", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (KomikDownloads.autoDelete == "never") "Mati. File disimpan sampai kamu hapus sendiri" else "Aktif. File dihapus setelah selesai dibaca", color = Nn.Mu, fontSize = 11.sp)
                    }
                }
                Segmented(AUTO, KomikDownloads.autoDelete, Modifier.padding(top = 12.dp)) { KomikDownloads.autoDelete = it }
            }
        }
        item(key = "purge_old") {
            Row(Modifier.fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(NnIcons.get("clock", 2f), null, tint = Nn.Gold, modifier = Modifier.size(19.dp))
                Column(Modifier.weight(1f)) {
                    Text("Hapus unduhan lama", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("Yang tidak dibuka selama 30 hari", color = Nn.Mu, fontSize = 11.sp)
                }
                Switch(
                    KomikDownloads.purgeOld, { KomikDownloads.purgeOld = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line),
                )
            }
        }
        item(key = "saved_hdr") {
            Row(Modifier.animateItem().fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Label("TERSIMPAN DI HP · ${"%.1f".format(KomikDownloads.savedMb)} MB")
                if (KomikDownloads.saved.isNotEmpty() && uq.isEmpty()) {
                    Text(
                        "Hapus semua",
                        color = Nn.RedT,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { delAllAsk = true }.padding(4.dp),
                    )
                }
            }
        }
        if (savedShown.isEmpty()) {
            item(key = "saved_empty") {
                Text(
                    if (uq.isEmpty()) "Belum ada unduhan. Ketuk Unduh di halaman info komik untuk menyimpan chapter." else "Tidak ada unduhan yang cocok",
                    color = Nn.Mu,
                    fontSize = 12.5.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        } else {
            items(savedShown, key = { "s_" + it.key }, contentType = { "simpan" }) { s ->
                val shownCover = CustomCovers.coverOf(s.coverKey, s.cover)
                Row(
                    Modifier.animateItem().fillMaxWidth().clip(card).background(Nn.S1).border(1.dp, Nn.Line, card)
                        .clickable {
                            if (s.files.size <= 1) {
                                s.files.firstOrNull()?.let { f -> onRead(KomikDownloads.LOCAL_SRC, s.key, f.pathOrUri, 1) }
                            } else {
                                chapterPickTarget = s
                            }
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    KomikCover(
                        shownCover,
                        s.src,
                        s.title,
                        Modifier.size(width = 48.dp, height = 66.dp).clip(RoundedCornerShape(9.dp)).background(Nn.S2)
                            .clickable { coverTarget = s },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(if (s.count > 1) "${s.count} chapter (Ch. ${s.range})" else "Ch. ${s.range}")
                                append(" · ").append(s.format)
                                append(" · ").append("%.1f".format(s.mb)).append(" MB")
                            },
                            color = Nn.Mu,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    RoundBtn("image", "Atur sampul", 36.dp) { coverTarget = s }
                    RoundBtn("trash", "Hapus", 36.dp, on = true) { delAsk = s }
                }
            }
        }
    }

    if (cancelAsk && job != null) ConfirmSheet(
        "Batalkan unduhan?", "${job.title} (Ch. ${job.range}) akan dihentikan. Chapter yang sudah selesai tetap tersimpan di HP.", "Batal", "Batalkan",
        onNo = { cancelAsk = false }, onYes = { cancelAsk = false; KomikDownloads.cancelActive(); NnToast.show("Unduhan dibatalkan") },
    )
    delAsk?.let { s ->
        val note = if (s.isExternalPick) "${s.title} akan dilepas dari daftar bacaan (file asli pilihanmu tidak dihapus)." else "${s.title} (Ch. ${s.range}, ${"%.1f".format(s.mb)} MB) akan dihapus dari penyimpanan HP."
        ConfirmSheet(if (s.isExternalPick) "Lepas dari daftar?" else "Hapus dari HP?", note, "Batal", if (s.isExternalPick) "Lepas" else "Hapus",
            onNo = { delAsk = null }, onYes = { delAsk = null; KomikDownloads.deleteSaved(s); NnToast.show(if (s.isExternalPick) "Dilepas dari daftar" else "Unduhan dihapus dari HP") })
    }
    if (delAllAsk) ConfirmSheet(
        "Hapus semua unduhan?",
        "Seluruh file komik unduhan (${"%.1f".format(KomikDownloads.savedMb)} MB) akan dihapus dari penyimpanan HP.",
        "Batal",
        "Hapus semua",
        onNo = { delAllAsk = false },
        onYes = { delAllAsk = false; KomikDownloads.deleteAll(); NnToast.show("Unduhan dihapus dari HP") },
    )

    chapterPickTarget?.let { s ->
        ModalBottomSheet(
            onDismissRequest = { chapterPickTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF121826),
            scrimColor = Color(0x9E03050A),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
                Text(s.title, color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${s.files.size} chapter tersimpan · ketuk untuk membaca offline", color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(s.files.size, key = { i -> "${s.files[i].pathOrUri}_$i" }) { idx ->
                        val f = s.files[idx]
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(12.dp))
                                .clickable {
                                    chapterPickTarget = null
                                    onRead(KomikDownloads.LOCAL_SRC, s.key, f.pathOrUri, 1)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(KomikIcons.get(KomikIcons.READ, 2f), null, tint = Nn.RedT, modifier = Modifier.size(17.dp))
                            Text("Chapter ${f.ch}", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("${f.format} · ${"%.1f".format(f.bytes / (1024f * 1024f))} MB", color = Nn.Mu, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }

    coverTarget?.let { s ->
        val hasCustom = CustomCovers.hasCustom(s.coverKey)
        val previewUrl = CustomCovers.coverOf(s.coverKey, s.cover)
        ModalBottomSheet(
            onDismissRequest = { coverTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF121826),
            scrimColor = Color(0x9E03050A),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    KomikCover(previewUrl, s.src, s.title, Modifier.size(width = 58.dp, height = 80.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2))
                    Column(Modifier.weight(1f)) {
                        Text("Atur sampul", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(s.title, color = Nn.Soft, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        Text(
                            if (hasCustom) "Memakai gambar pilihanmu" else "Memakai sampul bawaan",
                            color = Nn.Mu,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(Nn.Red)
                        .clickable { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(NnIcons.get("image", 2f), null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("  Pilih gambar dari galeri", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                if (hasCustom) {
                    Row(
                        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(14.dp))
                            .clickable {
                                CustomCovers.reset(ctx, s.coverKey)
                                coverTarget = null
                                NnToast.show("Sampul bawaan dipakai lagi")
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(NnIcons.get("restore", 2f), null, tint = Nn.Gold, modifier = Modifier.size(17.dp))
                        Text("  Pakai sampul bawaan", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
