package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Exp
import com.ninonime.app.data.ExpLogRow
import com.ninonime.app.data.ReadLogRow
import com.ninonime.app.data.RecapSync
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.screens.AkunStore
import com.ninonime.app.ui.screens.PageFrameFixed
import com.ninonime.app.ui.screens.KomikRecap
import com.ninonime.app.ui.screens.KomikRecapCard
import com.ninonime.app.ui.screens.RecapButton
import com.ninonime.app.ui.screens.captureCard
import com.ninonime.app.ui.screens.recapTitle
import com.ninonime.app.ui.screens.saveToGallery
import com.ninonime.app.ui.screens.shareImage
import com.ninonime.app.ui.screens.storyBitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.ninonime.app.ui.theme.Nn
import java.time.LocalDate

/** Halaman turunan "Lainnya" Mode Baca (AkunStore.page = "k-…"). */
@Composable
fun KomikSubPage(page: String, onBack: () -> Unit) {
    when (page) {
        "k-settings" -> PageFrameFixed("Pengaturan", onBack) { SettingsPage() }
        "k-recap" -> RecapPage(onBack)
        "k-about" -> PageFrameFixed("Tentang aplikasi", onBack) { com.ninonime.app.ui.screens.AboutPage() }
        "k-privacy" -> PageFrameFixed(KomikDocs.privacy.title, onBack) { DocPage(KomikDocs.privacy) }
        "k-terms" -> PageFrameFixed(KomikDocs.terms.title, onBack) { DocPage(KomikDocs.terms) }
        "k-backup" -> PageFrameFixed("Backup data offline", onBack) { KomikBackupPage() }
        "k-restore" -> PageFrameFixed("Pulihkan data", onBack) { KomikRestorePage() }
        "k-import" -> PageFrameFixed("Impor dari aplikasi lain", onBack) { KomikImportBkPage() }
        else -> AkunStore.page = null
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Pengaturan baca (disimpan di HP; dipakai pembaca chapter di Tahap 2)
// ---------------------------------------------------------------------------------------------------------------------

/** Pengaturan baca Mode Baca. Nilai disimpan di SharedPreferences HP ("nk_set_*"). */
object KomikSettings {
    private val sp get() = Supa.prefs()
    private fun s(k: String, d: String) = mutableStateOf(sp.getString("nk_set_$k", d) ?: d)
    private fun b(k: String, d: Boolean) = mutableStateOf(sp.getBoolean("nk_set_$k", d))
    val readMode = s("mode", sp.getString("nk_read_mode", "scroll") ?: "scroll")   // awalnya ikut pilihan lama dari pembaca
    val avatarFx = s("avatar", "normal")
    val autoHide = b("autohide", sp.getBoolean("nk_read_autohide", true))
    val longShare = b("longshare", sp.getBoolean("nk_read_lp", false))
    val autoScroll = s("autoscroll", sp.getInt("nk_read_as", 0).let { if (it == 0) "off" else it.toString() })
    val screen = s("screen", if (sp.getBoolean("nk_read_full", false)) "full" else "std")
    val autoNext = s("autonext", sp.getInt("nk_read_an", 0).let { if (it == 0) "off" else it.toString() })
    val saver = b("saver", false)
    /** Nilai baru datang dari akun ([com.ninonime.app.data.SettingsSync]). */
    fun reload() {
        for ((k, st) in listOf("mode" to readMode, "avatar" to avatarFx, "autoscroll" to autoScroll, "screen" to screen, "autonext" to autoNext)) st.value = sp.getString("nk_set_$k", null) ?: st.value
        for ((k, st) in listOf("autohide" to autoHide, "longshare" to longShare, "saver" to saver)) st.value = sp.getBoolean("nk_set_$k", st.value)
    }
    fun set(k: String, st: androidx.compose.runtime.MutableState<String>, v: String) { st.value = v; sp.edit().putString("nk_set_$k", v).apply() }
    fun set(k: String, st: androidx.compose.runtime.MutableState<Boolean>, v: Boolean) { st.value = v; sp.edit().putBoolean("nk_set_$k", v).apply() }
}

@Composable
private fun SettingsPage() {
    val K = KomikSettings
    SetHead("BACAAN")
    SetCard {
        SetLabel("Mode baca", "Scroll untuk webtoon, Slide untuk manga per halaman")
        Segmented(listOf("scroll" to "Scroll (webtoon)", "slide" to "Slide (halaman)"), K.readMode.value, Modifier.padding(top = 10.dp)) { K.set("mode", K.readMode, it) }
    }
    SetCard {
        SetToggle("Sembunyikan menu otomatis", "Menu bacaan hilang sendiri setelah diam ±1,5 detik", K.autoHide.value) { K.set("autohide", K.autoHide, it) }
        Divider()
        SetToggle("Tekan lama untuk bagikan", "Tekan lama gambar saat membaca untuk membagikan halaman itu", K.longShare.value) { K.set("longshare", K.longShare, it) }
    }
    SetCard {
        SetLabel("Gulir otomatis (mode Scroll)", "Halaman bergerak sendiri saat kamu menggulir")
        Segmented(listOf("off" to "OFF", "1" to "1x", "2" to "2x", "3" to "3x"), K.autoScroll.value, Modifier.padding(top = 10.dp)) { K.set("autoscroll", K.autoScroll, it) }
    }
    SetCard {
        SetLabel("Tampilan layar", "Fullscreen menyembunyikan bilah status & navigasi HP saat membaca")
        Segmented(listOf("std" to "Mode standar", "full" to "Mode fullscreen"), K.screen.value, Modifier.padding(top = 10.dp)) { K.set("screen", K.screen, it) }
    }
    SetCard {
        SetLabel("Lanjut otomatis ke chapter berikutnya", "Sampai di akhir chapter, chapter berikutnya terbuka setelah jeda ini")
        Segmented(listOf("off" to "OFF", "1" to "1 dtk", "2" to "2 dtk", "3" to "3 dtk", "5" to "5 dtk"), K.autoNext.value, Modifier.padding(top = 10.dp)) { K.set("autonext", K.autoNext, it) }
    }
    SetHead("TAMPILAN & KUOTA")
    SetCard {
        SetLabel("Mode efek avatar", "Ringan mematikan animasi bingkai di daftar panjang agar HP tetap dingin")
        Segmented(listOf("lite" to "Ringan", "normal" to "Normal"), K.avatarFx.value, Modifier.padding(top = 10.dp)) { K.set("avatar", K.avatarFx, it) }
    }
    SetCard {
        SetToggle("Hemat kuota", "Gambar halaman dimuat dalam ukuran lebih kecil. Pilih Asli bila ingin gambar paling tajam.", K.saver.value) { K.set("saver", K.saver, it) }
    }
    Text("Pengaturan ini juga ada di menu (…) pembaca chapter dan selalu sama.", color = Nn.Mu, fontSize = 11.5.sp, modifier = Modifier.padding(top = 12.dp))
}

@Composable private fun SetHead(t: String) { Text(t, color = Nn.Mu, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp)) }

@Composable
private fun SetCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(14.dp)) { content() }
}

@Composable
private fun SetLabel(t: String, sub: String) {
    Text(t, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    Text(sub, color = Nn.Mu, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun SetToggle(t: String, sub: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { SetLabel(t, sub) }
        Switch(v, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Nn.Red, checkedThumbColor = Color.White, uncheckedTrackColor = Nn.S2, uncheckedThumbColor = Nn.Mu, uncheckedBorderColor = Nn.Line))
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Rekap bacaan (dari read_log Ninokuu, hanya baca)
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun RecapPage(onBack: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var period by remember { mutableStateOf("week") }
    var logs by remember { mutableStateOf<List<KomikApi.ReadLog>?>(null) }
    var expLogs by remember { mutableStateOf<List<ExpLogRow>>(emptyList()) }
    var watchDates by remember { mutableStateOf<Set<LocalDate>>(emptySet()) }
    var meta by remember { mutableStateOf<Map<String, Pair<String, String>>>(emptyMap()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val wib = RecapSync.WIB
    LaunchedEffect(tick) {
        err = null
        try {
            val today = LocalDate.now(wib)
            val earliest = RecapSync.earliestStart(today, "week", "month")
            val sinceIso = RecapSync.sinceIso(earliest)
            coroutineScope {
                val readJob = async { KomikApi.readLog(sinceIso) }
                val metaJob = async { runCatching { KomikApi.historyMeta() }.getOrDefault(emptyMap()) }
                val expJob = async { runCatching { Exp.expLogsSince(earliest).rows }.getOrDefault(emptyList()) }
                val watchJob = async { runCatching { Exp.watchDatesSince(earliest) }.getOrDefault(emptySet()) }
                if (Exp.daily == null) launch { runCatching { Exp.refresh() } }
                if (com.ninonime.app.data.komik.KomikLibrary.stale()) launch { runCatching { com.ninonime.app.data.komik.KomikLibrary.refresh() } }
                val rLogs = readJob.await()
                val rMeta = metaJob.await()
                val rExp = expJob.await()
                val rWatch = watchJob.await()
                meta = rMeta
                expLogs = rExp
                watchDates = rWatch
                logs = rLogs
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = "Rekap belum bisa dimuat." }
    }
    PageFrameFixed("Rekap bacaan", onBack, trailing = {
        Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { logs = null; tick++ }, contentAlignment = Alignment.Center) {
            Icon(com.ninonime.app.ui.theme.NnIcons.get("refresh", 2.2f), "Muat ulang", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        }
    }) {
        val periods = listOf("week" to "Mingguan", "month" to "Bulanan")
        com.ninonime.app.ui.screens.LvTabs(periods.map { it.second }, periods.indexOfFirst { it.first == period }, listOf("Minggu ini", "Bulan ini")) { period = periods[it].first }
        val l = logs
        when {
            err != null -> KomikMessage(err.orEmpty())
            l == null -> KomikLoading()
            else -> {
                val today = LocalDate.now(wib)
                val readRows = remember(l) { l.map { ReadLogRow(it.src, it.id, it.at) } }
                val readDates = remember(l) { l.mapNotNull { RecapSync.wibDateOf(it.at) }.toSet() }
                val reading = remember(period, today, readRows) { RecapSync.summarizeReading(period, today, readRows) }
                val shared = remember(period, today, expLogs, readDates, watchDates) { RecapSync.summarizeActivity(period, today, expLogs, readDates + watchDates) }
                val top = remember(reading, meta) {
                    reading.top.map { (k, n) -> val m = meta[k]; Triple(m?.first.orEmpty(), m?.second.orEmpty(), n) }
                }
                val addedDates = com.ninonime.app.data.komik.KomikLibrary.lib.map { it.addedAt }
                val collection = remember(period, today, addedDates) { RecapSync.countCollectionAdded(period, today, addedDates) }
                val likes = remember(period, today, expLogs) { RecapSync.countReadingLikes(period, today, expLogs) }
                val data = KomikRecap(period, reading.chapters, reading.series, shared.activeDays, shared.elapsedDays, shared.exp, reading.perDay, top, likes, collection)
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { KomikRecapCard(data) }
                    fun run(action: suspend (android.graphics.Bitmap) -> Unit) {
                        if (busy) return
                        busy = true
                        scope.launch {
                            runCatching { action(storyBitmap(captureCard(layer))) }.onFailure { NnToast.show(it.message ?: "Gagal membuat gambar rekap.") }
                            busy = false
                        }
                    }
                    val label = recapTitle(period)
                    RecapButton("Bagikan", "send", true, busy, Modifier.fillMaxWidth()) { run { bmp -> shareImage(ctx, bmp, "$label-ku di Ninokuu", "rekap-ninokuu.png") } }
                    RecapButton("Simpan ke galeri", "image", false, busy, Modifier.fillMaxWidth()) {
                        run { bmp ->
                            val ok = saveToGallery(ctx, bmp, "Ninokuu-${label.replace(' ', '-')}")
                            NnToast.show(if (ok) "Tersimpan di galeri (Pictures/NinoNime)." else "Simpan butuh Android 10 ke atas. Pakai Bagikan.")
                        }
                    }
                    Text("Dibagikan sebagai gambar 9:16, pas untuk story.", fontSize = 12.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

@Composable
private fun Big(v: String, k: String, sub: String, modifier: Modifier) {
    Column(modifier) {
        Text(v, color = Nn.Gold, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Text(k, color = Nn.Tx, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = Nn.Mu, fontSize = 10.5.sp)
    }
}

@Composable
private fun Small(v: String, k: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text(k, color = Nn.Mu, fontSize = 10.5.sp)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Dokumen, berkas
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun DocPage(d: KomikDocs.Doc) {
    if (d.updated.isNotEmpty()) Text("Diperbarui ${d.updated}", color = Nn.Mu, fontSize = 11.5.sp)
    if (d.intro.isNotEmpty()) Text(d.intro, color = Nn.Soft, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
    d.secs.forEachIndexed { i, (t, b) ->
        Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).padding(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("%02d".format(i + 1), color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                Text(t, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text(b, color = Nn.Soft, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
