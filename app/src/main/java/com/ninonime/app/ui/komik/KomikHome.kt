package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import com.ninonime.app.ui.common.BANNER_COUNT
import com.ninonime.app.ui.common.BANNER_READ
import com.ninonime.app.ui.common.BannerItem
import com.ninonime.app.ui.common.BannerLoading
import com.ninonime.app.ui.common.GreetingLine
import com.ninonime.app.ui.common.HomeBanner
import com.ninonime.app.ui.common.StatusBarShade
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.common.homeBannerHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.ninonime.app.ui.common.NnMenu
import com.ninonime.app.ui.common.NnMenuItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.data.komik.readingRow
import com.ninonime.app.ui.quotes.QuoteLine
import com.ninonime.app.ui.screens.greeting
import com.ninonime.app.ui.theme.Nn

/** Kutipan Beranda Ninokuu (assets.js QUOTES). Ketuk untuk kutipan lain. */
private val QUOTES = listOf(
    "Satu chapter lagi tidak pernah benar-benar satu chapter.", "Jangan lewati halaman pembukanya, sering ada petunjuk di situ.",
    "Pahlawan juga pernah kalah di bab pertama.", "Istirahat sebentar, petualangan tidak ke mana-mana.",
    "Coba perhatikan latar panelnya, kadang ada yang iseng.", "Baca pelan-pelan juga boleh, tidak ada yang mengejar.",
    "Plot twist terbesar adalah kamu sudah membaca sampai pagi.", "Tokoh utamanya juga pernah gagal ujian.",
    "Jangan menilai seri dari sampulnya, beri dia tiga chapter.", "Hari yang berat terasa ringan setelah satu bab yang seru.",
    "Semoga ending-nya tidak mengecewakan.", "Sudah ketemu tokoh favorit hari ini?",
    "Daftar bacaanmu masih panjang, santai saja.", "Kalau cliffhanger membuatmu penasaran, berarti ceritanya berhasil.",
    "Tidak ada kata terlambat untuk mulai seri yang sudah tamat.", "Habis baca shounen, tiba-tiba ingin olahraga.",
    "Simpan energi, chapter baru rilis besok.", "Isekai dulu sebentar, nanti balik lagi.", "Minum air dulu, baru lanjut baca.",
    "Awalnya cuma penasaran, tahu-tahu sudah chapter 80.", "Siapkan tisu kalau tag-nya drama.",
    "Baca yang membuatmu tersenyum, sisanya bisa menunggu.", "Kalah di chapter ini, balas di chapter depan.",
    "Selesai baca, saatnya bikin teori.",
    "Gulir terus, siapa tahu ketemu seri baru.",
    "Tokoh sampingan pun punya cerita yang layak dibaca.",
    "Rak penuh, yang dibaca itu-itu saja.",
    "Chapter pendek pun bisa meninggalkan kesan panjang.",
    "Tidak semua tokoh jahat lahir jahat, baca dulu masa lalunya.",
    "Panel tanpa dialog justru sering yang paling kena.",
    "Menunggu chapter baru adalah latihan sabar paling seru.",
    "Baca ulang seri lama, kamu akan menemukan hal yang dulu terlewat.",
    "Satu chapter seminggu, mangakanya pasti kurang tidur.",
    "Kalau hari ini berantakan, anggap saja arc latihan.",
    "Musuhnya kuat, tapi jadwal rilisnya lebih kejam.",
    "Belum cocok sekarang? Coba lagi bulan depan.",
    "Satu chapter selesai, lanjut atau tidur?",
    "Jangan buru-buru ke halaman akhir, nikmati tiap panelnya.",
    "Komik yang bagus membuat perjalanan jauh terasa dekat.",
    "Rekomendasi teman kadang berubah jadi seri favorit seumur hidup.",
    "Yang hiatus pasti balik. Semoga.",
    "Tertawa sendiri karena satu panel itu hal yang wajar.",
    "Dari level satu pun, semua legenda pernah memulainya.",
    "Latarnya cuma sekolah, dramanya ke mana-mana.",
    "Ingat-ingat bab awalnya, biasanya kepakai di akhir.",
    "Mata lelah? Tandai halamannya, ceritanya tetap menunggumu.",
    "Kalau jadi tokoh utamanya, kamu pilih apa?",
    "Tidak perlu membaca semuanya, cukup yang membuatmu betah.",
    "Perjalanan seratus chapter dimulai dari satu halaman.",
    "Malam yang tenang dan komik yang seru adalah pasangan serasi.",
)

internal val SORT_NAME = linkedMapOf("update" to "Update terbaru", "popular" to "Populer", "az" to "Judul A-Z", "za" to "Judul Z-A", "rating" to "Rating tertinggi")
/** Urutan yang didukung tiap sumber (sama dengan Edge Function / Ninokuu SRC_SORTS). */
internal val SRC_SORTS = mapOf(
    "komiku" to listOf("update", "popular"), "kiryuu" to listOf("update", "popular"),
    "shinigami" to listOf("update", "popular", "rating"), "westmanga" to listOf("update", "popular", "az", "za"),
    "bacakomik" to listOf("update", "popular", "az", "za"),
)

/** Pilihan Beranda yang bertahan selama aplikasi terbuka (sumber & urutan per sumber). */
object KomikHomeState {
    private val sp get() = com.ninonime.app.data.Supa.prefs()
    private var _src by mutableStateOf(sp.getString("nk_home_src", "komiku") ?: "komiku")
    /** Sumber terpilih; disimpan di HP supaya tidak kembali ke Komiku setelah aplikasi ditutup / dimatikan sistem. */
    var src: String
        get() = _src
        set(v) { _src = v; sp.edit().putString("nk_home_src", v).apply() }
    val sort = androidx.compose.runtime.mutableStateMapOf<String, String>()
    fun sortFor(s: String): String? = sort[s] ?: sp.getString("nk_home_sort_$s", null)?.also { sort[s] = it }
    fun setSort(s: String, k: String) { sort[s] = k; sp.edit().putString("nk_home_sort_$s", k).apply() }
    /** Jenis yang dipilih di seksi Koleksi. */
    var kind by mutableStateOf("manga")
    var quote by mutableStateOf(QUOTES.indices.random())
}

/** Beranda Mode Baca (susunan Ninokuu): banner, kutipan, Lanjut baca, Top Leaderboard, Top 10 populer, pilihan sumber, New Update, Gacha, Pilihan terbaik, Koleksi (Manga, Manhwa, Manhua), Paling banyak dibaca, Mirip bacaanmu, Sudah tamat, Genre hari ini, Genre Pilihan, lalu Diskusi. */
@Composable
fun KomikHome(onOpen: (src: String, id: String) -> Unit, onSearch: () -> Unit, onGenre: (src: String, name: String) -> Unit, onRead: (String, String, String, Int) -> Unit = { _, _, _, _ -> }, onOpenMature: () -> Unit = {}) {
    val src = KomikHomeState.src
    val sort = KomikHomeState.sortFor(src)?.takeIf { it in SRC_SORTS[src].orEmpty() } ?: "update"
    // isi & posisi gulir disimpan di KomikCache: pindah tab lalu kembali tidak memuat ulang dan tidak melompat ke atas
    val list = KomikCache.homeScroll
    val top = KomikCache.homeTop[src].orEmpty()
    val topErr = KomikCache.homeTopErr[src]
    // yang baru dibaca di sini mungkin belum sampai ke server, jadi riwayat di HP ikut digabung
    val mine = KomikLibrary.hist.take(3)
    val reads = remember(KomikCache.reads, mine) { readingRow((mine + KomikCache.reads).sortedByDescending { KomikTime.epochMs(it.readAt) ?: 0L }) }
    LaunchedEffect(Unit) { KomikLibrary.readLatest(); runCatching { KomikApi.lastReads(14) }.onSuccess { KomikCache.reads = it } }
    LaunchedEffect(src) {
        if (!KomikCache.topStale(src)) return@LaunchedEffect
        KomikCache.homeTopErr.remove(src)
        runCatching { KomikApi.browse(src, sort = "popular", limit = 15).items.take(15) }
            .onSuccess { KomikCache.putTop(src, it) }.onFailure { if (KomikCache.homeTop[src] == null) KomikCache.homeTopErr[src] = it.message.orEmpty() }
    }
    // banner: peringkat 11-15 supaya tidak dobel dengan Top 10; sumber yang halamannya pendek memakai peringkat terbawah
    val picks = (if (top.size >= 10 + BANNER_COUNT) top.drop(10) else top.takeLast(BANNER_COUNT)).take(BANNER_COUNT)
    LaunchedEffect(picks) { if (picks.isNotEmpty()) com.ninonime.app.data.komik.KomikPoster.prepare(picks) }
    val read = { c: KomikItem ->
        val h = KomikLibrary.hist.firstOrNull { it.src == c.src && it.id == c.id } ?: KomikCache.reads.firstOrNull { it.src == c.src && it.id == c.id }
        KomikResume.hintTitle(c.src, c.id, c.title); onRead(c.src, c.id, h?.chapter.orEmpty(), h?.page ?: 1)
    }
    val banner = picks.map { c ->
        BannerItem(
            key = "${c.src}|${c.id}", cover = c.cover, title = c.title,
            info = listOfNotNull(c.type.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }, c.score.takeIf { it.isNotBlank() && it != "0" }?.let { "★ $it" }, srcName(c.src)).joinToString(" · "),
            art = { m, ready -> KomikBannerImage(c, m, ready) },
            onOpen = { onOpen(c.src, c.id) },
            // langsung ke pembaca: lanjut dari riwayat, atau chapter pertama. Daftar chapternya diambil di dalam pembaca
            onAction = { read(c) },
            detail = true,
        )
    }
    val bannerH = homeBannerHeight()
    val noBanner = banner.isEmpty() && (topErr != null || KomikCache.homeTop[src] != null)
    val bannerPx = if (noBanner) 0f else with(LocalDensity.current) { (bannerH * 0.8f).toPx() }
    val shade by remember(list, bannerPx) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > bannerPx } }
    val brand: @Composable () -> Unit = { KomikHeader() }
    val open = { c: KomikItem -> onOpen(c.src, c.id) }
    val all = { type: String -> KomikBrowseState.pendingSrc = src; KomikBrowseState.pendingType = type; onSearch() }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp)) {
            item("banner") {
                when {
                    banner.isNotEmpty() -> HomeBanner(banner, BANNER_READ, Modifier.edgeToEdge(20.dp)) { brand() }
                    noBanner -> Box(Modifier.statusBarsPadding()) { brand() }
                    else -> BannerLoading(Modifier.edgeToEdge(20.dp)) { brand() }
                }
            }
            item("kutipan") {
                Column {
                    GreetingLine(greeting(), Account.displayName, Modifier.padding(top = 14.dp))
                    QuoteLine(QUOTES, KomikHomeState.quote, Modifier.padding(top = 8.dp)) { KomikHomeState.quote = it }
                }
            }
            if (reads.isNotEmpty()) item("lanjut") {
                Column {
                    SectionTitle("Lanjut baca", Modifier.padding(top = 22.dp, bottom = 12.dp))
                    ResumeRow(reads, { onOpen(it.src, it.id) }) { l -> KomikResume.hintTitle(l.src, l.id, l.title); onRead(l.src, l.id, l.chapter, l.page) }
                }
            }
            // papan peringkat di bawah Lanjut baca, sama dengan Beranda NinoNime (di bawah Terakhir Ditonton)
            item("peringkat") { Box(Modifier.padding(top = 22.dp)) { com.ninonime.app.ui.screens.leader.TopLeaderSection() } }
            item("top10") {
                Column {
                    SectionTitle("Top 10 populer", Modifier.padding(top = 20.dp))
                    when {
                        top.isNotEmpty() -> KomikTop10(top.take(10)) { onOpen(it.src, it.id) }
                        topErr != null -> Text(topErr.orEmpty(), color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.padding(vertical = 14.dp))
                        else -> { val b = shimmerBrush(); Row(Modifier.fillMaxWidth().padding(vertical = 34.dp), horizontalArrangement = Arrangement.Center) { Box(Modifier.size(width = 200.dp, height = 285.dp).clip(RoundedCornerShape(22.dp)).background(b)) } }
                    }
                }
            }
            if (com.ninonime.app.data.MatureMode.show) item("dewasa") { KomikMatureFolderCard(onOpen = onOpenMature, modifier = Modifier.padding(top = 10.dp)) }
            // tepat di atas rak yang isinya paling sering diganti-ganti; banner dan Top 10 di atasnya juga ikut sumber ini
            item("sumber") { SourceSegmented(src, Modifier.padding(top = 24.dp)) { KomikHomeState.src = it } }
            item("baru") {
                FreshShelf(if (sort == "update") "New Update" else SORT_NAME[sort] ?: "New Update", src, sort, { all("") }, open) { SortButton(src, sort) }
            }
            item("gacha") { KomikGacha(src, Modifier.padding(top = 28.dp), open, read) }
            item("terbaik") { BestShelf(src, open) }
            item("koleksi") { KindShelf(src, all, open) }
            item("terbanyak") { MostShelf(src, open) }
            reads.firstOrNull()?.let { last -> item("mirip") { SimilarShelf(last, remember(reads) { (KomikLibrary.hist + KomikCache.reads).mapTo(HashSet()) { "${it.src}|${it.id}" } }, open) } }
            item("tamat") { DoneShelf(src, { KomikBrowseState.pendingStatus = "completed"; all("") }, open) }
            item("genrehari") { DailyShelf(src, onGenre, open) }
            // urutan penutup sama dengan Beranda NinoNime: Genre Pilihan, lalu Diskusi (seksi yang sama, bukan salinan)
            item("genre") { KomikGenreSection(src, onGenre) }
            item("diskusi") { com.ninonime.app.ui.screens.DiscussHomeSection() }
        }
        StatusBarShade(shade, Modifier.align(Alignment.TopCenter))
        com.ninonime.app.ui.common.HomeUpdateBar(list, Modifier.align(Alignment.TopCenter))
    }
    com.ninonime.app.ui.screens.MatureGate()
}

/** Urutan rak New Update, menurut pilihan yang dimiliki sumbernya. */
@Composable
private fun SortButton(src: String, sort: String) = Box {
    var open by remember { mutableStateOf(false) }
    KomikIconBtn("sort", "Urutkan") { open = true }
    // sama dengan menu Urutkan di Favorit NinoNime: kartu tarik-turun, sorotan berpindah dengan pegas, centang emas
    NnMenu(open, { open = false }) {
        for (k in SRC_SORTS[src].orEmpty()) NnMenuItem(SORT_NAME[k] ?: k, { KomikHomeState.setSort(src, k) }, icon = "sort", selected = k == sort)
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = modifier)
}
