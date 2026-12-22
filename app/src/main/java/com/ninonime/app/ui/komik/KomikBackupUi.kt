package com.ninonime.app.ui.komik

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Library
import com.ninonime.app.data.Social
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.komik.BackupHistRow
import com.ninonime.app.data.komik.BackupLibRow
import com.ninonime.app.data.komik.BkEntry
import com.ninonime.app.data.komik.BkMatchStatus
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikBackup
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.app.data.komik.ParsedBackup
import com.ninonime.app.data.komik.SearchCandidate
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.time.Instant
import java.time.LocalDate

/** Ringkasan hasil impor format `bk.portable.backup` (BacaKomik). */
data class BkImportSummary(
    val total: Int,
    val matchedBacakomik: Int,
    val matchedFallback: Int,
    val alreadyInLib: Int,
    val addedLib: Int,
    val updatedHist: Int,
    val skippedHist: Int,
    val notFound: List<String>,
    val syncError: String? = null,
)

internal fun exportKomikSettingsMap(): Map<String, String> {
    val K = KomikSettings
    KomikLibrary.readPrefs()
    return linkedMapOf(
        "mode" to K.readMode.value,
        "avatar" to K.avatarFx.value,
        "autohide" to K.autoHide.value.toString(),
        "longshare" to K.longShare.value.toString(),
        "autoscroll" to K.autoScroll.value,
        "screen" to K.screen.value,
        "autonext" to K.autoNext.value,
        "saver" to K.saver.value.toString(),
        "fav_grid" to KomikLibrary.grid.toString(),
        "fav_sort" to KomikLibrary.sort,
    )
}

internal fun applyKomikSettingsMap(map: Map<String, String>) {
    if (map.isEmpty()) return
    val K = KomikSettings
    map["mode"]?.takeIf { it == "scroll" || it == "slide" }?.let { K.set("mode", K.readMode, it) }
    map["avatar"]?.takeIf { it == "lite" || it == "normal" }?.let { K.set("avatar", K.avatarFx, it) }
    map["autohide"]?.toBooleanStrictOrNull()?.let { K.set("autohide", K.autoHide, it) }
    map["longshare"]?.toBooleanStrictOrNull()?.let { K.set("longshare", K.longShare, it) }
    map["autoscroll"]?.takeIf { it in setOf("off", "1", "2", "3") }?.let { K.set("autoscroll", K.autoScroll, it) }
    map["screen"]?.takeIf { it == "std" || it == "full" }?.let { K.set("screen", K.screen, it) }
    map["autonext"]?.takeIf { it in setOf("off", "1", "2", "3", "5") }?.let { K.set("autonext", K.autoNext, it) }
    map["saver"]?.toBooleanStrictOrNull()?.let { K.set("saver", K.saver, it) }
    map["fav_grid"]?.toBooleanStrictOrNull()?.let { KomikLibrary.chooseGrid(it) }
    map["fav_sort"]?.takeIf { it.isNotBlank() }?.let { KomikLibrary.chooseSort(it) }
}

/** Bangun objek JSON backup Ninokuu lengkap (koleksi, riwayat baca, pengaturan, penanda chapter terbaca). */
internal fun buildCurrentNinokuuBackupJson(): JsonObject = KomikBackup.buildNinokuuJson(
    lib = KomikLibrary.lib.map { BackupLibRow(it.src, it.id, it.title, it.cover, it.notify, it.shelf, it.addedAt) },
    hist = KomikLibrary.hist.map { BackupHistRow(it.src, it.id, it.title, it.cover, it.chapter, it.page, it.readAt) },
    settings = exportKomikSettingsMap(),
    readChs = KomikReadMarks.exportAll(),
)

/** Pulihkan objek backup Ninokuu (merge koleksi, riwayat, penanda chapter, & pengaturan). */
internal suspend fun applyNinokuuBackup(b: ParsedBackup.Ninokuu): Pair<KomikLibrary.BulkMergeResult, Int> {
    applyKomikSettingsMap(b.settings)
    val marks = KomikReadMarks.importAll(b.readChs)
    val merged = KomikLibrary.importBulk(b.lib, b.hist)
    return merged to marks
}

/** Pulihkan blok tontonan NinoNime (`WatchHistory`, `favorites`, `navPos`). */
internal suspend fun applyNinoNimeWatchBackup(o: JsonObject): Triple<Int, Int, Int> {
    val hist = (o["history"] as? JsonObject)?.let { WatchHistory.importJson(it) } ?: 0
    (o["navPos"] as? JsonPrimitive)?.content?.let { k ->
        com.ninonime.app.ui.nav.NavPos.entries.firstOrNull { it.key == k }?.let { com.ninonime.app.ui.nav.NavPrefs.set(it) }
    }
    runCatching { Library.load() }
    val have = Library.items.orEmpty().map { it.id }.toSet()
    var added = 0
    var failed = 0
    for (e in (o["favorites"] as? JsonArray).orEmpty()) {
        val f = e as? JsonObject ?: continue
        val id = (f["id"] as? JsonPrimitive)?.intOrNull ?: continue
        if (id in have) continue
        val a = Anime(
            id = id,
            title = (f["t"] as? JsonPrimitive)?.content.orEmpty(),
            cover = (f["c"] as? JsonPrimitive)?.content.orEmpty(),
            category = runCatching { ContentCategory.valueOf((f["k"] as? JsonPrimitive)?.content.orEmpty()) }.getOrDefault(ContentCategory.ANIME),
            sourceId = (f["s"] as? JsonPrimitive)?.content.orEmpty(),
        )
        try {
            Social.save(a, notify = (f["n"] as? JsonPrimitive)?.booleanOrNull == true)
            added++
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            failed++
        }
    }
    if (added > 0) runCatching { Library.load() }
    return Triple(hist, added, failed)
}

/**
 * Jalankan pencocokan & impor massal `bk.portable.backup` dengan prioritas:
 * 1. Server **BacaKomik** (`bacakomik`) terlebih dahulu (slug langsung & pencarian nama),
 * 2. Fallback otomatis ke sumber komik aktif lainnya **berdasarkan judul (`by name`)** bila tidak cocok di BacaKomik.
 */
internal suspend fun runBkPortableImport(
    entries: List<BkEntry>,
    useImportShelf: Boolean,
    forceFavoriteAllSelected: Boolean = false,
    onProgress: (done: Int, total: Int, currentTitle: String) -> Unit = { _, _, _ -> },
): BkImportSummary = coroutineScope {
    if (Supa.session != null && !KomikLibrary.loaded) runCatching { KomikLibrary.refresh(true) }
    else if (!KomikLibrary.loaded) KomikLibrary.loadLocalSnapshot()

    val existing = KomikLibrary.lib.map { SearchCandidate(it.src, it.id, it.title, "", it.cover) }
    val activeSources = buildList {
        if (KOMIK_SOURCES.any { it.id == "bacakomik" && it.ready }) add("bacakomik")
        KOMIK_SOURCES.filter { it.ready && it.id != "bacakomik" }.forEach { add(it.id) }
    }

    val total = entries.size
    var done = 0
    var matchedBk = 0
    var matchedOther = 0
    var existingCount = 0
    val libRows = ArrayList<BackupLibRow>()
    val histRows = ArrayList<BackupHistRow>()
    val notFound = ArrayList<String>()
    val nowIso = Instant.now().toString()

    for (batch in entries.chunked(3)) {
        ensureActive()
        val results = batch.map { entry ->
            async(Dispatchers.IO) {
                val res = KomikBackup.resolveBkEntry(
                    entry = entry,
                    sources = activeSources,
                    existingLib = existing,
                    search = { src, q ->
                        KomikApi.browse(src, q = q, limit = 12, strict = false).items.map {
                            SearchCandidate(it.src, it.id, it.title, it.alt, it.cover)
                        }
                    },
                    detailBySlug = { src, slug ->
                        val d = KomikApi.detail(src, slug)
                        SearchCandidate(d.src, d.id, d.title, "", d.cover)
                    },
                )
                entry to res
            }
        }.awaitAll()

        for ((entry, res) in results) {
            done++
            onProgress(done, total, entry.title)
            val hit = res.hit
            when (res.status) {
                BkMatchStatus.EXISTING -> if (hit != null) {
                    existingCount++
                    if (entry.chapter.isNotEmpty()) {
                        histRows.add(
                            BackupHistRow(
                                src = hit.src,
                                id = hit.id,
                                title = hit.title,
                                cover = hit.cover.ifEmpty { entry.cover },
                                chapter = entry.chapter,
                                page = 1,
                                readAt = entry.readAtIso.ifEmpty { nowIso },
                            ),
                        )
                    }
                }
                BkMatchStatus.MATCHED -> if (hit != null) {
                    if (hit.src == "bacakomik") matchedBk++ else matchedOther++
                    if (entry.fav || forceFavoriteAllSelected) {
                        libRows.add(
                            BackupLibRow(
                                src = hit.src,
                                id = hit.id,
                                title = hit.title,
                                cover = hit.cover.ifEmpty { entry.cover },
                                notify = false,
                                shelf = if (useImportShelf) "Impor" else "",
                                addedAt = nowIso,
                            ),
                        )
                    }
                    if (entry.chapter.isNotEmpty()) {
                        histRows.add(
                            BackupHistRow(
                                src = hit.src,
                                id = hit.id,
                                title = hit.title,
                                cover = hit.cover.ifEmpty { entry.cover },
                                chapter = entry.chapter,
                                page = 1,
                                readAt = entry.readAtIso.ifEmpty { nowIso },
                            ),
                        )
                    }
                }
                BkMatchStatus.NOT_FOUND -> notFound.add(entry.title)
            }
        }
        if (done < total) delay(120)
    }

    val merged = KomikLibrary.importBulk(libRows, histRows)
    BkImportSummary(
        total = total,
        matchedBacakomik = matchedBk,
        matchedFallback = matchedOther,
        alreadyInLib = existingCount + merged.skippedLib,
        addedLib = merged.addedLib,
        updatedHist = merged.updatedHist,
        skippedHist = merged.skippedHist,
        notFound = notFound,
        syncError = merged.syncError,
    )
}

internal fun formatBkSummary(s: BkImportSummary): String = buildString {
    append("Impor selesai (${s.total} judul diproses):\n")
    append("• ${s.addedLib} koleksi baru ditambahkan")
    if (s.matchedBacakomik > 0 || s.matchedFallback > 0) {
        append(" (${s.matchedBacakomik} BacaKomik, ${s.matchedFallback} sumber lain)")
    }
    append("\n• ${s.updatedHist} riwayat baca disinkronkan")
    val skipped = s.alreadyInLib + s.skippedHist
    if (skipped > 0) append("\n• ${s.alreadyInLib} sudah di koleksi / dilewati")
    if (s.notFound.isNotEmpty()) append("\n• ${s.notFound.size} judul tidak ditemukan")
    if (!s.syncError.isNullOrBlank()) append("\nCatatan: disimpan di HP, sinkron server tertunda (${s.syncError})")
}

// =====================================================================================================================
// UI Halaman Backup, Pulihkan, & Impor BK (Mode Baca)
// =====================================================================================================================

@Composable
internal fun KomikBackupPage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var savedMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (Supa.session != null) runCatching { KomikLibrary.refresh() }
        else KomikLibrary.loadLocalSnapshot()
    }
    val libCount = KomikLibrary.lib.size
    val histCount = KomikLibrary.hist.size
    val markSeries = remember(KomikReadMarks.version) { KomikReadMarks.exportAll().size }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        savedMsg = null
        scope.launch {
            try {
                if (Supa.session != null) runCatching { KomikLibrary.refresh() }
                val json = buildCurrentNinokuuBackupJson()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
                }
                val msg = "Backup tersimpan: ${KomikLibrary.lib.size} koleksi, ${KomikLibrary.hist.size} riwayat baca, & pengaturan."
                savedMsg = msg
                NnToast.show(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NnToast.show(e.message ?: "Gagal menyimpan file backup.")
            } finally {
                busy = false
            }
        }
    }

    Text(
        "Simpan koleksi, riwayat baca, penanda chapter, dan pengaturan Ninokuu ke satu file .json di HP. File ini kompatibel penuh saat dipulihkan kembali.",
        color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp,
    )
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Isi backup", color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text("$libCount judul koleksi · $histCount riwayat baca · $markSeries penanda chapter · pengaturan baca", color = Nn.Mu, fontSize = 12.5.sp)
    }
    PrimaryActionBtn(
        icon = "download",
        label = if (busy) "Menyimpan backup…" else "Buat file backup",
        busy = busy,
        modifier = Modifier.padding(top = 18.dp),
    ) {
        saveLauncher.launch("ninokuu-backup-${LocalDate.now()}.json")
    }
    savedMsg?.let { ResultBox(it) }
}

@Composable
internal fun KomikRestorePage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var progText by remember { mutableStateOf<String?>(null) }
    var progFrac by remember { mutableStateOf(0f) }
    var result by remember { mutableStateOf<String?>(null) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        result = null
        progText = "Membaca file backup…"
        progFrac = 0f
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes(), Charsets.UTF_8) }
                }
                when (val parsed = KomikBackup.parseBackupFile(text)) {
                    is ParsedBackup.Ninokuu -> {
                        val (m, marks) = applyNinokuuBackup(parsed)
                        val msg = buildString {
                            append("Dipulihkan: ${m.addedLib} koleksi baru, ${m.updatedHist} riwayat baca")
                            if (marks > 0) append(", $marks penanda chapter")
                            if (m.skippedLib > 0) append(" (${m.skippedLib} sudah ada)")
                            append(".")
                            if (!m.syncError.isNullOrBlank()) append("\nCatatan sinkron: ${m.syncError}")
                        }
                        result = msg
                        NnToast.show("Data bacaan berhasil dipulihkan")
                    }
                    is ParsedBackup.NinoNime -> {
                        val (wHist, wFav, wFail) = applyNinoNimeWatchBackup(parsed.raw)
                        val kRes = parsed.komik?.let { applyNinokuuBackup(it).first }
                        val msg = buildString {
                            append("Dipulihkan: $wFav favorit & $wHist riwayat tontonan")
                            if (kRes != null) append(", serta ${kRes.addedLib} koleksi & ${kRes.updatedHist} riwayat komik")
                            if (wFail > 0) append(" ($wFail gagal)")
                            append(".")
                        }
                        result = msg
                        NnToast.show("Backup NinoNime berhasil dipulihkan")
                    }
                    is ParsedBackup.BkPortable -> {
                        val summary = runBkPortableImport(parsed.entries, useImportShelf = true) { done, total, title ->
                            progFrac = done.toFloat() / total.coerceAtLeast(1)
                            progText = "Mencocokkan $done / $total · $title"
                        }
                        result = formatBkSummary(summary)
                        NnToast.show("Impor backup BacaKomik selesai: ${summary.addedLib} koleksi, ${summary.updatedHist} riwayat")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val m = e.message ?: "Berkas backup tidak bisa dibaca."
                result = m
                NnToast.show(m)
            } finally {
                busy = false
                progText = null
            }
        }
    }

    Text(
        "Pilih file backup (.json) dari HP. Mendukung backup Ninokuu, backup NinoNime, maupun backup aplikasi BacaKomik (bk.portable.backup). Data digabung tanpa duplikasi.",
        color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp,
    )
    PrimaryActionBtn(
        icon = "refresh",
        label = if (busy) "Memulihkan data…" else "Pilih file backup",
        busy = busy,
        modifier = Modifier.padding(top = 18.dp),
    ) {
        openLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }
    if (busy && progText != null) {
        Column(
            Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(progText.orEmpty(), color = Nn.Tx, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (progFrac > 0f) ProgressBar(progFrac, Nn.Red)
        }
    }
    result?.let { ResultBox(it) }
}

@Composable
internal fun KomikImportBkPage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<BkEntry>?>(null) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var searchQ by remember { mutableStateOf("") }
    var useImportShelf by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var doneCount by remember { mutableIntStateOf(0) }
    var totalCount by remember { mutableIntStateOf(0) }
    var currentTitle by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf<BkImportSummary?>(null) }
    var errText by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        if (Supa.session != null) runCatching { KomikLibrary.refresh() }
        else KomikLibrary.loadLocalSnapshot()
    }
    val existingTitleKeys = remember(KomikLibrary.lib.size) {
        KomikLibrary.lib.map { KomikBackup.normQ(it.title) }.toSet()
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        errText = null
        summary = null
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes(), Charsets.UTF_8) }
                }
                when (val parsed = KomikBackup.parseBackupFile(text)) {
                    is ParsedBackup.BkPortable -> {
                        entries = parsed.entries
                        val fresh = parsed.entries.filter { it.key !in existingTitleKeys || it.chapter.isNotEmpty() }.map { it.key }.toSet()
                        selectedKeys = fresh.ifEmpty { parsed.entries.map { it.key }.toSet() }
                        searchQ = ""
                    }
                    is ParsedBackup.Ninokuu -> {
                        busy = true
                        val (m, _) = applyNinokuuBackup(parsed)
                        busy = false
                        NnToast.show("Backup Ninokuu dipulihkan: ${m.addedLib} koleksi, ${m.updatedHist} riwayat")
                        errText = "File backup Ninokuu langsung dipulihkan: ${m.addedLib} koleksi baru, ${m.updatedHist} riwayat baca."
                    }
                    is ParsedBackup.NinoNime -> {
                        busy = true
                        val (wHist, wFav, _) = applyNinoNimeWatchBackup(parsed.raw)
                        val kRes = parsed.komik?.let { applyNinokuuBackup(it).first }
                        busy = false
                        errText = "File backup NinoNime dipulihkan: $wFav favorit, $wHist riwayat tontonan" +
                            (if (kRes != null) ", ${kRes.addedLib} koleksi & ${kRes.updatedHist} riwayat komik." else ".")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errText = e.message ?: "File backup tidak bisa dibaca."
                NnToast.show(errText.orEmpty())
            }
        }
    }

    Text(
        "Pindahkan koleksi & riwayat baca dari aplikasi BacaKomik (bk.portable.backup .json). Prioritas dicocokkan ke server BacaKomik terlebih dahulu, lalu otomatis dicari ke sumber aktif lain berdasarkan judul bila belum ketemu.",
        color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp,
    )
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).padding(14.dp)) {
        Text("Cara mendapatkan file backup", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        Text("Di aplikasi BacaKomik buka menu Backup / Cadangkan Data, simpan file .json di HP, lalu pilih di bawah ini.", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Text(
            if (Supa.session != null) "Hasil impor otomatis tersinkron ke akunmu & tersimpan di HP."
            else "Kamu belum masuk akun: hasil impor tetap disimpan di HP ini.",
            color = Nn.Gold, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }

    PrimaryActionBtn(
        icon = "import",
        label = if (entries == null) "Pilih file backup (.json)" else "Ganti file backup",
        busy = busy,
        modifier = Modifier.padding(top = 16.dp),
    ) {
        if (!busy) pickLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    errText?.let { ResultBox(it) }

    if (busy) {
        val frac = if (totalCount > 0) doneCount.toFloat() / totalCount else 0f
        Column(
            Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Mengimpor komik…", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("$doneCount / $totalCount", color = Nn.Gold, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
            ProgressBar(frac, Nn.Red)
            if (currentTitle.isNotEmpty()) {
                Text("Mencocokkan: $currentTitle", color = Nn.Mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "Batalkan impor",
                color = Nn.RedT,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    activeJob?.cancel()
                    busy = false
                    NnToast.show("Impor dibatalkan")
                }.padding(vertical = 4.dp),
            )
        }
    }

    summary?.let { s ->
        ResultBox(formatBkSummary(s))
        if (s.notFound.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Tidak ditemukan (${s.notFound.size})", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                s.notFound.take(25).forEach { t ->
                    Text("• $t", color = Nn.Mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (s.notFound.size > 25) Text("… dan ${s.notFound.size - 25} judul lainnya", color = Nn.Mu, fontSize = 11.5.sp)
            }
        }
    }

    val list = entries
    if (list != null && !busy) {
        val nFav = remember(list) { list.count { it.fav } }
        val nHist = remember(list) { list.count { it.chapter.isNotEmpty() } }
        val qNorm = remember(searchQ) { KomikBackup.normQ(searchQ) }
        val shown = remember(list, qNorm) {
            if (qNorm.isEmpty()) list else list.filter { it.key.contains(qNorm) }
        }

        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("${list.size} judul di file · $nFav favorit · $nHist dengan riwayat baca", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
                Box(Modifier.weight(1f)) {
                    if (searchQ.isEmpty()) Text("Cari judul di file backup…", color = Nn.Mu, fontSize = 13.sp)
                    BasicTextField(
                        value = searchQ,
                        onValueChange = { searchQ = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Nn.Tx, fontSize = 13.sp),
                        cursorBrush = SolidColor(Nn.Red),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${selectedKeys.size} dipilih", color = Nn.Mu, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Pilih tampil", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                        selectedKeys = selectedKeys + shown.map { it.key }
                    })
                    Text("Kosongkan", color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                        selectedKeys = emptySet()
                    })
                }
            }
            Column(
                Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shown.take(150).forEach { item ->
                    val on = item.key in selectedKeys
                    val inLib = item.key in existingTitleKeys
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (on) Color(0x1FE0242B) else Nn.S2)
                            .clickable { selectedKeys = if (on) selectedKeys - item.key else selectedKeys + item.key }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier.size(20.dp).clip(CircleShape).background(if (on) Nn.Red else Color.Transparent).border(1.5.dp, if (on) Nn.Red else Nn.Mu, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(NnIcons.get("check", 2.5f), null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val meta = buildList {
                                if (item.type.isNotEmpty()) add(item.type.replaceFirstChar { it.uppercase() })
                                if (item.chapter.isNotEmpty()) add("Ch. ${item.chapter}")
                                if (item.fav) add("Favorit")
                                if (inLib) add("Sudah di koleksi")
                            }.joinToString(" · ")
                            if (meta.isNotEmpty()) Text(meta, color = Nn.Mu, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
                if (shown.size > 150) {
                    Text("Menampilkan 150 dari ${shown.size} judul (gunakan kotak cari untuk menyaring).", color = Nn.Mu, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Masukkan ke rak \"Impor\"", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Memudahkan merapikan komik hasil impor di Koleksi", color = Nn.Mu, fontSize = 11.sp)
                }
                Switch(
                    checked = useImportShelf,
                    onCheckedChange = { useImportShelf = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line),
                )
            }
            PrimaryActionBtn(
                icon = "check",
                label = "Mulai impor ${selectedKeys.size} judul",
                busy = false,
                enabled = selectedKeys.isNotEmpty(),
            ) {
                val chosen = list.filter { it.key in selectedKeys }
                if (chosen.isEmpty()) return@PrimaryActionBtn
                busy = true
                summary = null
                errText = null
                doneCount = 0
                totalCount = chosen.size
                currentTitle = ""
                activeJob = scope.launch {
                    try {
                        val res = runBkPortableImport(chosen, useImportShelf = useImportShelf) { d, tot, title ->
                            doneCount = d
                            totalCount = tot
                            currentTitle = title
                        }
                        summary = res
                        NnToast.show("Impor selesai: ${res.addedLib} koleksi baru, ${res.updatedHist} riwayat baca")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        errText = e.message ?: "Gagal menjalankan impor."
                        NnToast.show(errText.orEmpty())
                    } finally {
                        busy = false
                        activeJob = null
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryActionBtn(icon: String, label: String, busy: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val active = enabled && !busy
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(if (active) Nn.Red else Nn.S2)
            .clickable(enabled = active, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        } else {
            Icon(KomikIcons.get(icon), null, tint = if (active) Color.White else Nn.Mu, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = if (active) Color.White else Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ResultBox(text: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(14.dp),
    ) {
        Text(text, color = Nn.Tx, fontSize = 12.5.sp, lineHeight = 18.sp)
    }
}
