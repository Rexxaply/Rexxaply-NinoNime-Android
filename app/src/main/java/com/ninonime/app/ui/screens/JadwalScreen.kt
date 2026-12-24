package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.fmtScore
import com.ninonime.app.ui.cover.CoverBadge
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.AIR_WINDOW_MS
import com.ninonime.app.data.Anime
import com.ninonime.app.data.DITUNDA
import com.ninonime.app.data.ScheduleCache
import com.ninonime.app.data.ScheduleSources
import com.ninonime.app.data.sortSchedule
import com.ninonime.app.data.DAYS_ID
import com.ninonime.app.data.MONTHS_ID
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.Social
import com.ninonime.app.data.episodeSummary
import com.ninonime.app.data.hhmm
import com.ninonime.app.data.wibDateOf
import com.ninonime.app.data.wibNow
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.rememberCardDecor
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.komik.track
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Hari ditampilkan Senin → Minggu; angkanya sama dengan WibNow.day / Slot.day (Minggu = 0). */
private val ORDER = listOf(1, 2, 3, 4, 5, 6, 0)
private val SHORT = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")
private val GREEN = Color(0xFF3DDC84)
private val HEAD_BG = Color(0xFF111826)

/** Ingatan layar Jadwal: hasil per hari, tab, dan posisi gulir — pindah tab lalu kembali tidak memuat ulang. */
internal object ScheduleStore {
    /** Status ambil data per sumber: "loading" | "failed" | "ok". Isi jadwalnya ada di [ScheduleCache]. */
    val state = mutableStateMapOf<String, String>()
    var notice by mutableStateOf<String?>(null)
    var onlySaved by mutableStateOf(false)
    /** Saringan jenis: "all" | "anime" | "donghua". Diingat di HP (tetap ada walau aplikasi ditutup). */
    var kind by mutableStateOf(com.ninonime.app.data.Supa.prefs().getString("jadwal_kind", "all").orEmpty().takeIf { it == "anime" || it == "donghua" } ?: "all")
        private set
    fun saveKind(k: String) { kind = k; com.ninonime.app.data.Supa.prefs().edit().putString("jadwal_kind", k).apply() }
    var savedIds by mutableStateOf<Set<Int>?>(null)
    var savedFailed by mutableStateOf(false)
    var scrolled = false
    var index = 0
    var offset = 0
}

/** Satu baris pada daftar seminggu. [day] = hari (Minggu = 0) pemilik baris, dipakai menentukan chip yang menyala. */
private const val TOP_KEY = "jadwal_top"
private const val STICKY_KEY = "jadwal_sticky"

private sealed class Row_(val key: String, val day: Int) {
    class Head(day: Int, val count: Int?) : Row_("h$day", day)
    class Loading(day: Int) : Row_("l$day", day)
    class Failed(day: Int) : Row_("f$day", day)
    class Empty(day: Int) : Row_("e$day", day)
    class Group(day: Int, val label: String) : Row_("g$day", day)
    class Now(day: Int) : Row_("n$day", day)
    class Item(day: Int, val it: ScheduleItem, val last: Boolean) : Row_("i${it.anime.id}", day)
}

/**
 * Jadwal seminggu dalam satu daftar yang bisa digulir: Anime + Donghua per hari dengan bilah hari di atas (ketuk = loncat ke hari itu,
 * ikut berganti saat digulir) dan judul hari yang menempel. Tiap hari berupa lini masa: jam WIB di kiri, titik di garis (terisi = sudah tayang),
 * garis hijau SEKARANG, dan di bawahnya yang jam tayangnya belum diumumkan. Tab "Tersimpan" hanya memuat anime yang kusimpan.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun JadwalScreen() {
    var wib by remember { mutableStateOf(wibNow()) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); wib = wibNow(); nowMs = System.currentTimeMillis() } }
    val today = wib.day
    val dates = remember(today) { ORDER.associateWith { wibDateOf(it) } }
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }

    // Ambil ulang tiap sumber (paralel, hari ini dulu). Berhasil → cache sumber itu ditimpa penuh; gagal → cache lama dipertahankan + pesan ringan.
    suspend fun load(srcs: List<String>, force: Boolean) {
        val order = listOf(today) + ORDER.filter { it != today }
        srcs.forEach { ScheduleStore.state[it] = "loading" }
        val ok = coroutineScope { srcs.map { src -> async { src to ScheduleCache.refresh(src, force, order) } }.awaitAll() }
        ok.forEach { (src, good) -> ScheduleStore.state[src] = if (good) "ok" else "failed" }
        val bad = ok.filter { !it.second }.map { it.first }
        ScheduleStore.notice = if (bad.isEmpty()) null else bad.joinToString(" & ") { ScheduleSources.label(it) }.let { names ->
            if (bad.all { ScheduleCache.has(it) }) "Gagal memperbarui jadwal $names. Memakai data terakhir." else "Jadwal $names belum bisa dimuat."
        }
    }
    // saat dibuka: sumber yang cache-nya belum ada / lebih tua dari 10 menit diambil ulang (sisanya langsung pakai cache)
    LaunchedEffect(today, reload) {
        val stale = ScheduleSources.all.filter { ScheduleCache.age(it) > 10 * 60_000L }
        if (stale.isNotEmpty()) load(stale, force = true)
    }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(ScheduleStore.notice) { if (ScheduleStore.notice != null) { delay(6_000); ScheduleStore.notice = null } }
    LaunchedEffect(ScheduleStore.onlySaved, reload) {
        if (ScheduleStore.onlySaved && (ScheduleStore.savedIds == null || ScheduleStore.savedFailed)) {
            ScheduleStore.savedFailed = false
            runCatching { Social.savedIds() }.onSuccess { ScheduleStore.savedIds = it }.onFailure { ScheduleStore.savedFailed = true }
        }
    }

    // ---- susun baris seminggu ----
    val only = ScheduleStore.onlySaved
    val saved = ScheduleStore.savedIds
    val snap = ScheduleCache.items.toMap()
    val metaV = com.ninonime.app.data.source.MetadataCache.version      // judul yang ketahuan Tamat belakangan ikut hilang dari Jadwal
    val states = ScheduleStore.state.toMap()
    // sumber yang ditampilkan menurut saringan jenis (Semua = Anime + Donghua); pengambilan data tetap untuk semua sumber
    val kind = ScheduleStore.kind
    val shownSrcs = when (kind) { "anime" -> listOf(ScheduleSources.anime); "donghua" -> listOf(ScheduleSources.donghua); else -> ScheduleSources.all }
    // bagian Ditunda hanya ada bila ada isinya (setelah disaring Tersimpan & jenis)
    val hasDelayed = remember(snap, kind, only, saved) { shownSrcs.any { src -> snap["$src|$DITUNDA"].orEmpty().any { !only || saved?.contains(it.anime.id) == true } } }
    val lastDay = if (hasDelayed) DITUNDA else ORDER.last()
    val rows = remember(snap, states, only, saved, today, nowMs / 60_000, hasDelayed, metaV, kind) {
        buildList<Row_> {
            for (d in ORDER + if (hasDelayed) listOf(DITUNDA) else emptyList()) {
                // gabungan semua sumber untuk hari ini; null = belum ada satu pun sumber yang punya data hari ini
                val raw = shownSrcs.mapNotNull { snap["$it|$d"] }.takeIf { it.isNotEmpty() }?.flatten()?.distinctBy { it.anime.id }?.filterNot { isFinished(it.anime) }?.let { sortSchedule(it) }
                val l = raw?.filter { !only || saved?.contains(it.anime.id) == true }
                add(Row_.Head(d, l?.size))
                when {
                    raw == null && shownSrcs.none { states[it] == "loading" } && shownSrcs.any { states[it] == "failed" } -> add(Row_.Failed(d))
                    raw == null -> add(Row_.Loading(d))
                    l!!.isEmpty() -> add(Row_.Empty(d))
                    else -> {
                        val timed = l.filter { it.timed }; val untimed = l.filter { !it.timed }
                        var nowDone = d != today
                        timed.forEachIndexed { i, it ->
                            if (!nowDone && (it.airTimestampUtc ?: 0L) > nowMs) { add(Row_.Now(d)); nowDone = true }
                            add(Row_.Item(d, it, i == timed.lastIndex && untimed.isEmpty()))
                        }
                        if (!nowDone) add(Row_.Now(d))
                        if (untimed.isNotEmpty()) {
                            if (d != DITUNDA) add(Row_.Group(d, "TBA / JAM BELUM DIUMUMKAN"))
                            untimed.forEachIndexed { i, it -> add(Row_.Item(d, it, i == untimed.lastIndex)) }
                        }
                    }
                }
            }
        }
    }
    val headIndex = remember(rows) { rows.withIndex().filter { it.value is Row_.Head }.associate { it.value.day to it.index } }
    // indeks LazyColumn: 0 = kepala (judul/saringan/catatan), 1 = bilah hari yang menempel, lalu baris jadwal; Senin langsung ke puncak (kepala ikut terlihat)
    fun jumpIndex(d: Int): Int? = headIndex[d]?.let { if (it == 0) 0 else it + 2 }

    val list = rememberLazyListState(ScheduleStore.index, ScheduleStore.offset)
    LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { ScheduleStore.index = it.first; ScheduleStore.offset = it.second } }
    // pertama kali dibuka: langsung ke hari ini
    val todayLoaded = snap.keys.any { it.endsWith("|$today") }
    LaunchedEffect(headIndex.size, todayLoaded) {
        if (!ScheduleStore.scrolled && todayLoaded) {
            ScheduleStore.scrolled = true
            jumpIndex(today)?.let { list.scrollToItem(it) }
        }
    }
    var jumping by remember { mutableStateOf<Int?>(null) }
    var scrollToken by remember { mutableIntStateOf(0) }
    var jumpJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pinned by remember { mutableStateOf<Int?>(null) }          // hari yang baru diketuk di bilah; dilepas begitu pengguna menggulir sendiri
    // hari yang terlihat = hari pemilik baris pertama di bawah bilah yang menempel. Judul hari di daftar setinggi bilah itu sendiri, jadi begitu judul
    // tepat tertutup bilah, bilah sudah menampilkan hari yang sama (serah-terima mulus); selama judul masih menyembul, bilah masih memegang hari sebelumnya.
    val viewDay by remember(rows, lastDay) {
        derivedStateOf {
            val vis = list.layoutInfo.visibleItemsInfo
            val st = vis.firstOrNull { it.key == STICKY_KEY }
            if (st != null && vis.any { it.index >= 2 } && !list.canScrollForward && list.canScrollBackward) lastDay
            else {
                val bottom = if (st == null) 0 else maxOf(0, st.offset) + st.size
                val c = vis.firstOrNull { it.index >= 2 && it.offset + it.size > bottom }
                val i = (c?.index ?: 2) - 2
                val r = rows.getOrNull(i)
                if (r is Row_.Head && i > 0) rows[i - 1].day else r?.day ?: today
            }
        }
    }
    // jari mulai menggeser: batalkan lompatan, lepas kunci sorotan seketika
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is androidx.compose.foundation.interaction.DragInteraction.Start) { jumpJob?.cancel(); scrollToken++; jumping = null; pinned = null } }
    }
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress && jumping == null) pinned = null }
    // daftar hari hanya ada bila tidak sedang menampilkan pesan Tersimpan kosong / memuat / galat; selain itu bilah tidak perlu bergerak
    val listShown = !(only && (saved == null || saved.isEmpty() || ScheduleStore.savedFailed))
    val sel = if (!listShown) today else jumping ?: pinned ?: viewDay
    // ganti Semua ⇄ Tersimpan: isi daftar berubah, jadi mulai lagi dari hari ini (bukan posisi lama yang sudah tidak cocok)
    var prevMode by remember { mutableStateOf(only to listShown) }       // dibandingkan agar kembali ke tab ini tidak melompat ke hari ini
    LaunchedEffect(only, listShown) {
        if (prevMode != (only to listShown)) {
            prevMode = only to listShown
            pinned = null
            if (listShown) jumpIndex(today)?.let { list.scrollToItem(it) }
        }
    }
    val todayAt = headIndex[today] ?: 0
    var stickyPx by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val open = LocalOpenAnime.current

    fun goDay(d: Int) {
        if (!listShown) return
        val i = jumpIndex(d) ?: return
        jumpJob?.cancel()
        val token = ++scrollToken
        jumpJob = scope.launch {
            jumping = d
            try { list.animateScrollToItem(i); if (scrollToken == token) pinned = d }       // dibatalkan (jari menggeser / animasi diganti) → pinned tidak dipasang
            finally { if (scrollToken == token) jumping = null }                              // hanya ketukan terbaru yang melepas kunci
        }
    }

    // tablet / layar lebar (>= 600dp) atau landscape: kepala dan bilah hari diringkas supaya daftar jadwal lebih lega; HP portrait tetap
    val cfg = LocalConfiguration.current
    val compact = cfg.screenWidthDp >= 600 || cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    // kepala (ikut tergulung): judul + Semua/Tersimpan, saringan jenis, catatan berjalan
    val headerBlock: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = if (compact) 6.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Jadwal", style = MaterialTheme.typography.headlineSmall.copy(fontSize = if (compact) 22.sp else 26.sp, lineHeight = if (compact) 26.sp else 30.sp), modifier = Modifier.weight(1f))
                // layar lebar: saringan jenis ikut satu baris dengan judul (hemat satu baris tinggi)
                if (compact) {
                    Box(Modifier.clip(CircleShape).background(Nn.S1).padding(3.dp)) {
                        MorphChips(listOf("all" to "Semua", "anime" to "Anime", "donghua" to "Donghua"), kind, plain = true) { ScheduleStore.saveKind(it) }
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Box(Modifier.clip(CircleShape).background(Nn.S1).padding(3.dp)) {
                    MorphChips(listOf("false" to "Semua", "true" to "Tersimpan"), only.toString(), plain = true) { ScheduleStore.onlySaved = it == "true" }
                }
            }
            if (!compact) Box(Modifier.padding(start = 20.dp, top = 10.dp).clip(CircleShape).background(Nn.S1).padding(3.dp)) {
                MorphChips(listOf("all" to "Semua", "anime" to "Anime", "donghua" to "Donghua"), kind, plain = true) { ScheduleStore.saveKind(it) }
            }
            // catatan tipis 1 baris (bergulir pelan karena kalimatnya lebih panjang dari lebar layar)
            Text(
                "Jadwal merupakan estimasi rilis berdasarkan update minggu lalu dan dapat berubah sewaktu-waktu.",
                fontSize = 10.5.sp, color = Nn.Mu, maxLines = 1, softWrap = false,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = if (compact) 2.dp else 4.dp).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500, velocity = 28.dp),
            )
            ScheduleStore.notice?.let { msg ->
                Text(
                    msg, fontSize = 12.sp, color = Nn.Soft, maxLines = 2,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S1)
                        .clickable { ScheduleStore.notice = null }.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    val dayBar: @Composable () -> Unit = {
        val track = com.ninonime.app.ui.komik.rememberMorphTrack()
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 12.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            // kapsul merah meregang dari hari lama ke hari baru dengan pegas (sama dengan tab lain)
            com.ninonime.app.ui.komik.MorphPill(track, if (sel == DITUNDA) ORDER.size else ORDER.indexOf(sel).coerceAtLeast(0), Nn.Red, 14.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ORDER.forEachIndexed { i, d -> DayChip(SHORT[d], dates[d]?.dayOfMonth ?: 0, on = d == sel, isToday = d == today, Modifier.weight(1f).track(track, i), compact, cover = track.cover(i)) { goDay(d) } }
                if (hasDelayed) DayChip("Tunda", null, on = sel == DITUNDA, isToday = false, Modifier.weight(1f).track(track, ORDER.size), compact, cover = track.cover(ORDER.size)) { goDay(DITUNDA) }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        // daftar dimulai di bawah bilah status; kepala yang tergulung keluar terpotong rapi di tepi itu
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            when {
                only && ScheduleStore.savedFailed -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    headerBlock(); dayBar()
                    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Daftar tersimpan belum bisa dimuat.", color = Nn.RedT, fontSize = 13.sp, textAlign = TextAlign.Center)
                        NnButton("Coba lagi", { ScheduleStore.savedFailed = false; ScheduleStore.savedIds = null; reload++ }, primary = false)
                    }
                }
                only && saved != null && saved.isEmpty() -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    headerBlock(); dayBar()
                    Text(
                        "Belum ada anime tersimpan. Ketuk Simpan di halaman Info, nanti jadwalnya muncul di sini.", color = Nn.Mu, fontSize = 13.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 50.dp, start = 28.dp, end = 28.dp),
                    )
                }
                only && saved == null -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    headerBlock(); dayBar()
                    Box(Modifier.fillMaxWidth().padding(top = 50.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                    }
                }
                else -> PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { scope.launch { refreshing = true; load(ScheduleSources.all, force = true); refreshing = false } },
                    modifier = Modifier.fillMaxSize(),
                ) { LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 140.dp)) {
                    // ikut tergulung naik
                    item(key = TOP_KEY) { headerBlock() }
                    // menempel: bilah hari + garis merah + judul hari aktif, latar solid supaya daftar di belakangnya tidak tembus
                    stickyHeader(key = STICKY_KEY) {
                        Column(Modifier.fillMaxWidth().background(Nn.Bg).onSizeChanged { stickyPx = it.height }) {
                            dayBar()
                            val hr = rows.firstOrNull { it is Row_.Head && it.day == viewDay } as? Row_.Head
                            DayHead(viewDay, dates[viewDay]?.dayOfMonth ?: 0, dates[viewDay]?.monthValue ?: 1, hr?.count, viewDay == today)
                        }
                    }
                    rows.forEach { r ->
                        when (r) {
                            // pemisah hari: setinggi bilah menempel (judul di dasarnya) agar saat sampai di puncak persis menimpa judul di bilah; Senin tanpa pemisah (sudah di bilah)
                            is Row_.Head -> item(key = r.key, contentType = "head") {
                                if (r === rows.first()) Spacer(Modifier.height(0.dp))
                                else Box(
                                    Modifier.fillMaxWidth().then(if (stickyPx > 0) Modifier.height(with(density) { stickyPx.toDp() }) else Modifier),
                                    contentAlignment = Alignment.BottomStart,
                                ) { DayHead(r.day, dates[r.day]?.dayOfMonth ?: 0, dates[r.day]?.monthValue ?: 1, r.count, r.day == today) }
                            }
                            is Row_.Loading -> item(key = r.key, contentType = "loading") {
                                Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                }
                            }
                            is Row_.Failed -> item(key = r.key, contentType = "failed") {
                                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Jadwal ${DAYS_ID[r.day]} belum bisa dimuat.", color = Nn.RedT, fontSize = 12.5.sp)
                                    NnButton("Coba lagi", { scope.launch { load(ScheduleSources.all.filter { ScheduleStore.state[it] == "failed" }.ifEmpty { ScheduleSources.all }, force = true) } }, primary = false)
                                }
                            }
                            is Row_.Empty -> item(key = r.key, contentType = "empty") {
                                Text("Tidak ada tayangan.", color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 26.dp))
                            }
                            is Row_.Group -> item(key = r.key, contentType = "group") { GroupLabel(r.label) }
                            is Row_.Now -> item(key = r.key, contentType = "now") { NowLine(hhmm(wib.min)) }
                            is Row_.Item -> item(key = r.key, contentType = "row") {
                                TimelineRow(r.it, nowMs, today = r.day == today, delayed = r.day == DITUNDA, last = r.last) { open(r.it.anime, "jad") }
                            }
                        }
                    }
                } }
            }
        }
        // kepala sudah tergulung keluar (bilah hari menempel) → filter berubah jadi tombol melayang; ketuk untuk memilih Semua/Anime/Donghua & Semua/Tersimpan
        val navSide = com.ninonime.app.ui.nav.NavPrefs.side(com.ninonime.app.ui.nav.isTablet())
        val headerGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
        var filterOpen by remember { mutableStateOf(false) }
        LaunchedEffect(headerGone, listShown) { if (!headerGone || !listShown) filterOpen = false }
        if (filterOpen) Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = .35f))
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { filterOpen = false },
        )
        AnimatedVisibility(
            visible = listShown && headerGone, enter = fadeIn(), exit = fadeOut(),
            // jangan menimpa navigasi: bilah bawah → naik di atasnya (plus inset sistem); rel samping di kanan → pindah ke kiri bawah; rel kiri → tetap kanan
            modifier = Modifier.align(if (navSide == com.ninonime.app.ui.nav.NavPos.RIGHT) Alignment.BottomStart else Alignment.BottomEnd)
                .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = if (navSide == null) 124.dp else 24.dp),
        ) {
            Column(horizontalAlignment = if (navSide == com.ninonime.app.ui.nav.NavPos.RIGHT) Alignment.Start else Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AnimatedVisibility(visible = filterOpen, enter = fadeIn(), exit = fadeOut()) {
                    Column(
                        Modifier.width(284.dp).clip(RoundedCornerShape(20.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(20.dp))
                            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { }       // ketukan di dalam kartu tidak menutupnya
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Filter jadwal", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, modifier = Modifier.weight(1f))
                            val dirty = kind != "all" || only
                            Text(
                                "Atur ulang", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (dirty) Nn.Gold else Nn.Mu,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = dirty) { ScheduleStore.saveKind("all"); ScheduleStore.onlySaved = false }.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Jenis", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu)
                            Box(Modifier.clip(CircleShape).background(Nn.S2).padding(3.dp)) {
                                MorphChips(listOf("all" to "Semua", "anime" to "Anime", "donghua" to "Donghua"), kind, plain = true) { ScheduleStore.saveKind(it) }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Tampilkan", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu)
                            Box(Modifier.clip(CircleShape).background(Nn.S2).padding(3.dp)) {
                                MorphChips(listOf("false" to "Semua", "true" to "Tersimpan"), only.toString(), plain = true) { ScheduleStore.onlySaved = it == "true" }
                            }
                        }
                    }
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(if (filterOpen) Nn.Red else Nn.S1).clickable { filterOpen = !filterOpen },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NnIcons.get(if (filterOpen) "x" else "filter", 2.2f), "Filter jadwal", tint = if (filterOpen) Color.White else Nn.Tx, modifier = Modifier.size(22.dp))
                    // titik emas: ada filter yang aktif (bukan Semua)
                    if (!filterOpen && (kind != "all" || only)) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(8.dp).clip(CircleShape).background(Nn.Gold))
                }
            }
        }
        // tombol "Hari ini": muncul bila hari ini tidak sedang terlihat; panah menunjuk arahnya
        AnimatedVisibility(
            visible = listShown && sel != today && jumping == null, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 124.dp),
        ) {
            val up = (headIndex[sel] ?: 0) > todayAt
            Row(
                Modifier.clip(CircleShape).background(Nn.Red).clickable { goDay(today) }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(NnIcons.get("down", 2.4f), null, tint = Color.White, modifier = Modifier.size(14.dp).rotate(if (up) 180f else 0f))
                Text("Hari ini", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun DayChip(label: String, date: Int?, on: Boolean, isToday: Boolean, modifier: Modifier, compact: Boolean = false, cover: Float = if (on) 1f else 0f, onClick: () -> Unit) {
    val mu = androidx.compose.ui.graphics.lerp(Nn.Mu, Color.White, cover); val tx = androidx.compose.ui.graphics.lerp(Nn.Tx, Color.White, cover)
    val shape = RoundedCornerShape(14.dp)
    val fg = tx
    if (compact) {
        // layar lebar: satu baris "Sen 30" (+ titik emas kecil bila hari ini), tinggi ±34dp
        Row(
            modifier.clip(shape).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = onClick).padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = mu, maxLines = 1)
            if (date != null) Text(date.toString(), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1, modifier = Modifier.padding(start = 5.dp))
            else Icon(NnIcons.get("pause", 2f), null, tint = fg, modifier = Modifier.padding(start = 4.dp).size(14.dp))
            if (isToday) Box(Modifier.padding(start = 4.dp).size(5.dp).clip(CircleShape).background(androidx.compose.ui.graphics.lerp(Nn.Gold, Color.White, cover)))
        }
        return
    }
    Column(
        modifier.clip(shape).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = onClick).padding(top = 8.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = mu, maxLines = 1)
        if (date != null) Text(date.toString(), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = tx, maxLines = 1)
        else Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) { Icon(NnIcons.get("pause", 2f), null, tint = tx, modifier = Modifier.size(17.dp)) }
        // titik kecil di bawah tanggal = hari ini
        Box(Modifier.size(5.dp).clip(CircleShape).background(if (isToday) (if (on) Color.White else Nn.Gold) else Color.Transparent))
    }
}

/** Judul hari yang menempel: garis merah di atas, nama hari + tanggal, jumlah anime di kanan. */
@Composable
private fun DayHead(day: Int, date: Int, month: Int, count: Int?, isToday: Boolean) {
    Column(Modifier.fillMaxWidth().background(HEAD_BG)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Nn.Red))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
            Text(if (day == DITUNDA) "Ditunda" else DAYS_ID[day], fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text(if (day == DITUNDA) "jadwal belum pasti" else "$date ${MONTHS_ID[month - 1]}", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.padding(start = 8.dp, bottom = 3.dp))
            if (isToday) Text(
                "HARI INI", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2A1600), maxLines = 1,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp).clip(RoundedCornerShape(5.dp)).background(Nn.Gold).padding(horizontal = 5.dp, vertical = 1.5.dp),
            )
            Spacer(Modifier.weight(1f))
            if (count != null) Text("$count anime", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, maxLines = 1, letterSpacing = 0.6.sp)
        Box(Modifier.weight(1f).height(1.dp).background(Nn.Gold.copy(alpha = .25f)))
    }
}

/** Garis hijau SEKARANG di antara yang sudah dan belum tayang (hanya di hari ini). */
@Composable
private fun NowLine(time: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).padding(start = 20.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(time, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = GREEN, modifier = Modifier.width(52.dp), maxLines = 1, softWrap = false)
        Box(Modifier.size(10.dp).clip(CircleShape).background(GREEN))
        Box(Modifier.weight(1f).height(2.dp).background(GREEN))
        Text(
            "SEKARANG", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF06220F), maxLines = 1, softWrap = false,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(GREEN).padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

/** Satu tayangan di lini masa: jam (+ NEW / hitung mundur) | titik di garis | sampul + judul + episode. */
@Composable
private fun TimelineRow(item: ScheduleItem, nowMs: Long, today: Boolean, delayed: Boolean, last: Boolean, onClick: () -> Unit) {
    val a = item.anime
    val decor = rememberCardDecor(coverKey(a.id, "jad"))
    val ep = remember(a.id) { episodeSummary(a)?.rows?.firstOrNull()?.n }
    val ts = item.airTimestampUtc
    val aired = ts != null && nowMs >= ts
    val isNew = ts != null && aired && nowMs < ts + 24 * 3_600_000L
    val onAir = item.onAir(nowMs)
    val lineColor = Nn.Line
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .background(if (LocalPaneSel.current == a.id) Color(0x1FE0242B) else Color.Transparent)     // terbuka di panel kanan (dua panel)
            .clickable(onClick = onClick).padding(start = 20.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(52.dp), horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (item.airTimeWib != null) {
                Text(item.airTimeWib, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (onAir) GREEN else if (aired) Nn.Tx else Nn.Soft, maxLines = 1, softWrap = false)
                if (isNew) Tag("NEW", Color(0xFFFFFFFF), Nn.Red)
            } else Text("—", fontSize = 14.sp, color = Nn.Mu)
        }
        // garis lini masa + titik: terisi = sudah tayang, cincin = belum / jam belum diumumkan
        Box(
            Modifier.width(22.dp).fillMaxHeight().drawBehind {
                drawLine(lineColor, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 2.dp.toPx())
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(11.dp).clip(CircleShape).background(if (aired) Nn.Red else Nn.Bg)
                    .border(2.dp, if (aired) Nn.Red else Nn.Mu.copy(alpha = .7f), CircleShape),
            )
        }
        Row(Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(66.dp).sharedCover(coverKey(a.id, "jad")).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(10.dp)).background(Nn.S2)) {
                PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize())
                fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { CoverBadge(it, Modifier.align(Alignment.TopStart).padding(4.dp).graphicsLayer { alpha = decor.value }, size = 9f) }
            }
            Column(Modifier.weight(1f).graphicsLayer { alpha = 0.35f + 0.65f * decor.value }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(a.title, fontSize = 14.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    CatBadge(a.category)
                    // badge episode yang tayang di slot ini (bila ada); tanpa itu, tampil nomor episode terbaru seperti biasa
                    item.nextEpisode?.let { n ->
                        Text(
                            "Ep $n", fontSize = 9.5.sp, lineHeight = 11.4.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, maxLines = 1, softWrap = false,
                            modifier = Modifier.clip(RoundedCornerShape(5.dp)).border(1.dp, Nn.Gold.copy(alpha = .6f), RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    val sub = listOfNotNull(
                        if (item.nextEpisode == null) ep?.let { "Episode $it" } else null,
                        if (delayed) "Ditunda" else if (item.airTimeWib == null && today) "Update hari ini" else null,
                    ).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // jam WIB + hitung mundur (diperbarui tiap menit)
                if (item.airTimeWib != null && ts != null) {
                    val left = countdown(ts, nowMs)
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            append("${item.airTimeWib} WIB")
                            append(" · ")
                            when {
                                onAir -> withStyle(androidx.compose.ui.text.SpanStyle(color = GREEN, fontWeight = FontWeight.Bold)) { append("sedang tayang") }
                                left != null -> withStyle(androidx.compose.ui.text.SpanStyle(color = Nn.Gold, fontWeight = FontWeight.Bold)) { append(left) }
                                else -> append("sudah tayang")
                            }
                        },
                        fontSize = 12.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tag(t: String, fg: Color, bg: Color) = Text(
    t, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1, softWrap = false,
    modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(bg).padding(horizontal = 5.dp, vertical = 2.dp),
)

/** Penanda kategori kecil: Anime (merah) / Donghua (emas, sama dengan badge di Beranda). */
@Composable
internal fun CatBadge(c: com.ninonime.app.data.ContentCategory) {
    if (c == com.ninonime.app.data.ContentCategory.DONGHUA) DonghuaTag(9.5f)
    else Text(
        "Anime", fontSize = 9.5.sp, lineHeight = 11.4.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, softWrap = false,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Nn.Red).padding(horizontal = 5.dp, vertical = 1.5.dp),
    )
}

/** "10j 27m lagi" / "27m lagi" / "1hr 4j lagi"; null bila sudah lewat. */
private fun countdown(ts: Long, now: Long): String? {
    val m = (ts - now) / 60_000
    if (m <= 0) return null
    val d = m / 1440; val h = (m % 1440) / 60; val mm = m % 60
    return when { d > 0 -> "${d}hr ${h}j lagi"; h > 0 -> "${h}j ${mm}m lagi"; else -> "${mm}m lagi" }
}


/** Judul yang sudah tamat tidak ditampilkan di Jadwal: status dari sumber/MetadataCache (termasuk koreksi label episode END/Tamat). */
private fun isFinished(a: com.ninonime.app.data.Anime): Boolean {
    val m = com.ninonime.app.data.source.MetadataCache.get(a.id) ?: a
    return m.status.contains("finished", true) || (!m.airing && m.status.contains("complet", true))
}
