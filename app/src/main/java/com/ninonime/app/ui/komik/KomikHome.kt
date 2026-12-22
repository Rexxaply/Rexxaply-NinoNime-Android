package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import com.ninonime.app.ui.common.BANNER_COUNT
import com.ninonime.app.ui.common.BannerItem
import com.ninonime.app.ui.common.GreetingLine
import com.ninonime.app.ui.common.HomeBanner
import com.ninonime.app.ui.common.StatusBarShade
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.common.homeBannerHeight
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.ninonime.app.ui.common.NnMenu
import com.ninonime.app.ui.common.NnMenuItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.ui.screens.greeting
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Kutipan Beranda Ninokuu (assets.js QUOTES). Ketuk untuk kutipan lain. */
private val QUOTES = listOf(
    "Satu chapter lagi tidak pernah benar-benar satu chapter.", "Cerita terbaik sering datang dari halaman yang hampir kamu lewati.",
    "Pahlawan juga pernah kalah di bab pertama.", "Istirahat sebentar, petualangan tidak ke mana-mana.",
    "Setiap panel menyimpan detail yang menunggu untuk diperhatikan.", "Membaca pelan-pelan juga termasuk menikmati perjalanan.",
    "Plot twist terbesar adalah kamu sudah membaca sampai pagi.", "Karakter tumbuh lewat cobaan, begitu juga kita.",
    "Jangan menilai seri dari sampulnya, beri dia tiga chapter.", "Hari yang berat terasa ringan setelah satu bab yang seru.",
    "Ending yang bagus selalu sepadan dengan penantiannya.", "Teman seperjalanan terbaik kadang ada di dalam halaman.",
    "Sedikit demi sedikit, daftar bacaanmu menjadi cerita hidupmu.", "Kalau cliffhanger membuatmu penasaran, berarti ceritanya berhasil.",
    "Tidak ada kata terlambat untuk mulai seri yang sudah tamat.", "Semangat tokoh utama bisa menular ke pembacanya.",
    "Simpan energi, chapter baru rilis besok.", "Dunia lain hanya berjarak satu ketukan.", "Minum air dulu, baru lanjut baca.",
    "Setiap seri favorit dimulai dari rasa penasaran kecil.", "Bab sedih mengajarkan arti bab bahagia.",
    "Baca yang membuatmu tersenyum, sisanya bisa menunggu.", "Kekuatan sejati muncul saat tokohnya memilih untuk bangkit lagi.",
    "Halaman terakhir hanyalah awal dari teori-teori baru.",
    "Satu gulungan layar bisa membawamu ke dunia yang sama sekali baru.",
    "Tokoh sampingan pun punya cerita yang layak dibaca.",
    "Rak bacaan yang penuh adalah tanda rasa ingin tahu yang hidup.",
    "Chapter pendek pun bisa meninggalkan kesan panjang.",
    "Tidak semua tokoh jahat lahir jahat, baca dulu masa lalunya.",
    "Kadang satu panel tanpa dialog bicara paling banyak.",
    "Menunggu chapter baru adalah latihan sabar paling seru.",
    "Baca ulang seri lama, kamu akan menemukan hal yang dulu terlewat.",
    "Setiap goresan tinta adalah kerja keras seseorang.",
    "Kalau hari ini berantakan, anggap saja arc latihan.",
    "Lawan terberat sang tokoh sering kali dirinya sendiri.",
    "Seri yang tepat selalu datang di waktu yang tepat.",
    "Tutup satu bab, buka bab berikutnya, begitu juga hidup.",
    "Jangan buru-buru ke halaman akhir, nikmati tiap panelnya.",
    "Komik yang bagus membuat perjalanan jauh terasa dekat.",
    "Rekomendasi teman kadang berubah jadi seri favorit seumur hidup.",
    "Hiatus bukan akhir, hanya jeda sebelum kembali lebih kuat.",
    "Tertawa sendiri karena satu panel itu hal yang wajar.",
    "Dari level satu pun, semua legenda pernah memulainya.",
    "Latar yang sederhana bisa menyimpan cerita yang luar biasa.",
    "Janji kecil di bab awal sering jadi kunci di bab akhir.",
    "Mata lelah? Tandai halamannya, ceritanya tetap menunggumu.",
    "Satu keputusan tokoh utama bisa mengubah seluruh cerita, begitu juga keputusanmu.",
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
private val CATS = listOf(Triple("manga", "Manga" to "Jepang", "🇯🇵"), Triple("manhwa", "Manhwa" to "Korea", "🇰🇷"), Triple("manhua", "Manhua" to "Tiongkok", "🇨🇳"), Triple("", "Semua" to "Cari judul", ""))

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
    var quote by mutableStateOf(QUOTES.indices.random())
}

/** Beranda Mode Baca (susunan Ninokuu): logo, sapaan + kutipan, Lanjut baca, Top 10 populer, Jelajah kategori, Update terbaru. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KomikHome(onOpen: (src: String, id: String) -> Unit, onSearch: () -> Unit, onRead: (String, String, String, Int) -> Unit = { _, _, _, _ -> }, onOpenMature: () -> Unit = {}) {
    val src = KomikHomeState.src
    val sort = KomikHomeState.sortFor(src)?.takeIf { it in SRC_SORTS[src].orEmpty() } ?: "update"
    var sortSheet by remember { mutableStateOf(false) }
    // isi & posisi gulir disimpan di KomikCache: pindah tab lalu kembali tidak memuat ulang dan tidak melompat ke atas
    val st = KomikCache.homeList(src, sort)
    val grid = KomikCache.homeGrid
    val top = KomikCache.homeTop[src].orEmpty()
    val topErr = KomikCache.homeTopErr[src]
    val last = KomikCache.lastRead
    LaunchedEffect(Unit) { runCatching { KomikApi.lastRead() }.onSuccess { KomikCache.lastRead = it } }
    LaunchedEffect(src) {
        if (!KomikCache.topStale(src)) return@LaunchedEffect
        KomikCache.homeTopErr.remove(src)
        runCatching { KomikApi.browse(src, sort = "popular", limit = 15).items.take(15) }
            .onSuccess { KomikCache.putTop(src, it) }.onFailure { if (KomikCache.homeTop[src] == null) KomikCache.homeTopErr[src] = it.message.orEmpty() }
    }
    fun load() = st.more(KomikCache.scope) { p -> KomikApi.browse(src, sort = sort, page = p, limit = 15) }
    LaunchedEffect(src, sort) {
        if (KomikCache.stale(st) || (st.error != null && st.items.isEmpty())) st.reset()
        if (!st.warm) load()
    }
    // banner: peringkat 11-15 supaya tidak dobel dengan Top 10; sumber yang halamannya pendek memakai peringkat terbawah
    val banner = (if (top.size >= 10 + BANNER_COUNT) top.drop(10) else top.takeLast(BANNER_COUNT)).take(BANNER_COUNT).map { c ->
        BannerItem(
            key = "${c.src}|${c.id}", title = c.title,
            info = listOfNotNull(c.type.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }, c.score.takeIf { it.isNotBlank() && it != "0" }?.let { "★ $it" }, srcName(c.src)).joinToString(" · "),
            art = { m -> KomikCover(c.cover, c.src, c.title, m) },
            onOpen = { onOpen(c.src, c.id) }, onAction = { onOpen(c.src, c.id) },
        )
    }
    val bannerH = homeBannerHeight()
    val noBanner = banner.isEmpty() && (topErr != null || KomikCache.homeTop[src] != null)
    val bannerPx = if (noBanner) 0f else with(LocalDensity.current) { (bannerH * 0.8f).toPx() }
    val shade by remember(grid, bannerPx) { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > bannerPx } }
    val brand: @Composable () -> Unit = { Column { KomikHeader(); GreetingLine(greeting(), Account.displayName) } }
    Box(Modifier.fillMaxSize()) {
    KomikGrid(st, onOpen = { onOpen(it.src, it.id) }, onLoad = ::load, gridState = grid, empty = "Belum ada komik", list = KomikBrowseState.listLayout, edge = true) {
        Column {
            when {
                banner.isNotEmpty() -> HomeBanner(banner, "Baca", Modifier.edgeToEdge(20.dp)) { brand() }
                noBanner -> Box(Modifier.statusBarsPadding()) { brand() }
                else -> Box(Modifier.edgeToEdge(20.dp).fillMaxWidth().height(bannerH).background(Nn.S1)) {
                    Box(Modifier.statusBarsPadding().padding(horizontal = 20.dp)) { brand() }
                }
            }
            AnimatedContent(KomikHomeState.quote, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "quote") { qi ->
                Text(
                    "“${QUOTES[qi]}”", style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = Nn.Mu,
                    modifier = Modifier.padding(top = 10.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { KomikHomeState.quote = (qi + 1) % QUOTES.size },
                )
            }
            Box(Modifier.padding(top = 18.dp)) { com.ninonime.app.ui.screens.TopLeaderCard() }
            last?.let { l ->
                Cap("LANJUT BACA", Modifier.padding(top = 18.dp, bottom = 8.dp))
                ResumeCard(l) { KomikResume.hintTitle(l.src, l.id, l.title); onRead(l.src, l.id, l.chapter, l.page) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Top 10 populer"); Text(srcName(src), color = Nn.Mu, fontSize = 12.sp)
            }
            when {
                top.isNotEmpty() -> KomikTop10(top.take(10)) { onOpen(it.src, it.id) }
                topErr != null -> Text(topErr.orEmpty(), color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.padding(vertical = 14.dp))
                else -> { val b = shimmerBrush(); Row(Modifier.fillMaxWidth().padding(vertical = 34.dp), horizontalArrangement = Arrangement.Center) { Box(Modifier.size(width = 200.dp, height = 285.dp).clip(RoundedCornerShape(22.dp)).background(b)) } }
            }
            SectionTitle("Jelajah kategori", Modifier.padding(top = 4.dp, bottom = 10.dp))
            CATS.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (type, name, flag) ->
                        CategoryCard(name.first, name.second, flag, Modifier.weight(1f)) {
                            KomikBrowseState.pendingType = type; KomikBrowseState.pendingSrc = src; KomikBrowseState.pendingFocus = type.isEmpty(); onSearch()
                        }
                    }
                }
            }
            if (com.ninonime.app.data.MatureMode.show) {
                KomikMatureFolderCard(onOpen = onOpenMature, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(SORT_NAME[sort] ?: "Update terbaru")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Lihat semua", color = Nn.Red, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { KomikBrowseState.pendingSrc = src; KomikBrowseState.pendingType = ""; onSearch() }.padding(horizontal = 6.dp, vertical = 6.dp),
                    )
                    Box {
                        KomikIconBtn("sort", "Urutkan") { sortSheet = true }
                        // sama dengan menu Urutkan di Favorit NinoNime: kartu tarik-turun, sorotan berpindah dengan pegas, centang emas
                        NnMenu(sortSheet, { sortSheet = false }) {
                            for (k in SRC_SORTS[src].orEmpty()) NnMenuItem(SORT_NAME[k] ?: k, { KomikHomeState.setSort(src, k) }, icon = "sort", selected = k == sort)
                        }
                    }
                    KomikIconBtn(if (KomikBrowseState.listLayout) "grid" else "list", "Tata letak") { KomikBrowseState.listLayout = !KomikBrowseState.listLayout }
                }
            }
            SourceSegmented(src, Modifier.padding(top = 12.dp, bottom = 14.dp)) { KomikHomeState.src = it }
        }
    }
    StatusBarShade(shade, Modifier.align(Alignment.TopCenter))
    }
    com.ninonime.app.ui.screens.MatureGate()
}

/** Lembar pilihan tunggal (Urutkan): baris dengan centang merah di pilihan aktif. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickSheet(title: String, options: List<Pair<String, String>>, cur: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(title, color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
            options.forEach { (k, n) ->
                val on = k == cur
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) Color(0x14FFFFFF) else Color.Transparent).clickable { onPick(k) }.padding(horizontal = 12.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(n, color = if (on) Nn.Tx else Nn.Soft, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
                    if (on) Icon(NnIcons.get("check", 2.4f), null, tint = Nn.Red, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = modifier)
}

@Composable
internal fun Cap(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Nn.Mu, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = modifier)
}

/** Kartu Lanjut baca (Ninokuu .resume): sampul, sumber, judul, chapter & halaman, bilah merah, tombol putar merah. */
@Composable
private fun ResumeCard(l: KomikApi.LastRead, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KomikCover(l.cover, l.src, l.title, Modifier.size(width = 52.dp, height = 70.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2))
        Column(Modifier.weight(1f)) {
            Text(srcName(l.src), color = Nn.Mu, fontSize = 10.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Nn.S2).padding(horizontal = 8.dp, vertical = 2.dp))
            Text(l.title, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Text("Chapter ${l.chapter} · halaman ${l.page}", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            // posisi halaman dalam chapter (jumlah halaman dicatat di HP saat membaca); belum tercatat → bilah kecil seperti Ninokuu
            ProgressBar(com.ninonime.app.data.komik.KomikReader.pageFrac(l.src, l.id, l.chapter, l.page) ?: 0.04f, Nn.Red, Modifier.padding(top = 8.dp))
        }
        Box(Modifier.size(42.dp).clip(CircleShape).background(Nn.Red), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("play", 2f), "Lanjut baca", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun CategoryCard(title: String, sub: String, flag: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Nn.S2), contentAlignment = Alignment.Center) {
            if (flag.isNotEmpty()) Text(flag, fontSize = 20.sp) else Icon(NnIcons.get("search", 2f), null, tint = Nn.Gold, modifier = Modifier.size(18.dp))
        }
        Column {
            Text(title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, color = Nn.Mu, fontSize = 11.sp, maxLines = 1)
        }
    }
}
