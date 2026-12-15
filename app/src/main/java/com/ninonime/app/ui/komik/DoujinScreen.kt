package com.ninonime.app.ui.komik

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.komik.DoujinHistoryItem
import com.ninonime.app.data.komik.DoujinItem
import com.ninonime.app.data.komik.DoujinLibrary
import com.ninonime.app.data.komik.DoujinPage
import com.ninonime.app.data.komik.DoujinTaxPage
import com.ninonime.app.data.komik.DoujinTaxTerm
import com.ninonime.app.data.komik.DoujindesuParser
import com.ninonime.app.data.komik.DoujindesuSource
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class DoujinListMode { DOUJINSHI_MANGA, MANHWA, TAXONOMY }

internal sealed class DoujinNav {
    data object Root : DoujinNav()
    data class FullList(
        val mode: DoujinListMode,
        val title: String,
        val subtitle: String = "",
        val taxonomy: String = "",
        val slug: String = "",
    ) : DoujinNav() {
        val stateKey: String get() = "${mode.name}|$taxonomy|$slug"
    }
    data class TaxIndex(
        val taxonomy: String,
        val title: String,
        val placeholder: String,
    ) : DoujinNav()
    data class Detail(val slug: String) : DoujinNav()
}

/**
 * State holder khusus sesi Folder 18+ Ninokuu (`"k-mature"`):
 * - Menyimpan tab aktif, tumpukan sub-halaman internal, nomor halaman paginasi per daftar,
 *   kata kunci & filter genre Pencarian, query pencarian lokal Categories, cache hasil fetch per halaman/query,
 *   serta `ScrollState` (posisi gulir persis) untuk setiap tab & sub-halaman.
 * - Kembali dari `DoujinDetailPane` atau `KomikReaderScreen` langsung memulihkan halaman & posisi gulir tanpa reload ke halaman 1.
 * - Hanya di-reset saat pengguna benar-benar keluar dari Folder 18+ (`"k-mature"`) menuju Beranda reguler atau mematikan sakelar 18+.
 */
object DoujinSessionState {
    var activeTab by mutableIntStateOf(0)
    internal val stack = mutableStateListOf<DoujinNav>(DoujinNav.Root)

    // Beranda
    var homeDoujinshi by mutableStateOf<List<DoujinItem>>(emptyList())
    var homeManhwa by mutableStateOf<List<DoujinItem>>(emptyList())
    var homeLoaded by mutableStateOf(false)
    var homeScroll by mutableStateOf(ScrollState(0))
        private set

    // Favorit, Riwayat, & Categories root scroll
    var favSubTab by mutableIntStateOf(0)       // 0 = Favorit, 1 = Riwayat
    var favScroll by mutableStateOf(ScrollState(0))
        private set
    var historyScroll by mutableStateOf(ScrollState(0))
        private set
    var catScroll by mutableStateOf(ScrollState(0))
        private set

    // Pencarian
    var searchQuery by mutableStateOf("")
    var searchGenre by mutableStateOf<DoujinTaxTerm?>(null)
    var searchPage by mutableIntStateOf(1)
    var allGenres by mutableStateOf<List<DoujinTaxTerm>>(emptyList())
    val searchCache = HashMap<String, DoujinPage>()
    var searchScroll by mutableStateOf(ScrollState(0))
        private set

    // Sub-halaman Daftar Penuh / Filter Taksonomi (key = FullList.stateKey)
    val listPages = mutableStateMapOf<String, Int>()
    val listCache = HashMap<String, DoujinPage>()
    private val listScrolls = HashMap<String, ScrollState>()

    // Sub-halaman Indeks Taksonomi (key = taxonomy)
    val taxQueries = mutableStateMapOf<String, String>()
    val taxPages = mutableStateMapOf<String, Int>()
    val taxCache = HashMap<String, DoujinTaxPage>()
    private val taxScrolls = HashMap<String, ScrollState>()

    fun listScrollFor(key: String): ScrollState = listScrolls.getOrPut(key) { ScrollState(0) }
    fun taxScrollFor(taxonomy: String): ScrollState = taxScrolls.getOrPut(taxonomy) { ScrollState(0) }

    fun reset() {
        activeTab = 0
        stack.clear()
        stack.add(DoujinNav.Root)
        homeDoujinshi = emptyList()
        homeManhwa = emptyList()
        homeLoaded = false
        homeScroll = ScrollState(0)
        favSubTab = 0
        favScroll = ScrollState(0)
        historyScroll = ScrollState(0)
        catScroll = ScrollState(0)
        searchQuery = ""
        searchGenre = null
        searchPage = 1
        allGenres = emptyList()
        searchCache.clear()
        searchScroll = ScrollState(0)
        listPages.clear()
        listCache.clear()
        listScrolls.clear()
        taxQueries.clear()
        taxPages.clear()
        taxCache.clear()
        taxScrolls.clear()
    }
}

private data class DoujinCategoryDef(
    val taxonomy: String,
    val title: String,
    val subtitle: String,
    val placeholder: String,
    val icon: String,
)

private val DOUJIN_CATEGORIES = listOf(
    DoujinCategoryDef("genres", "Genre", "Jelajahi seluruh genre & tema 18+", "Search genre...", "tag"),
    DoujinCategoryDef("authors", "Authors", "Daftar kreator & artist", "Search authors...", "user"),
    DoujinCategoryDef("groups", "Groups", "Daftar circle & doujin group", "Search groups...", "layers"),
    DoujinCategoryDef("series", "Series", "Daftar parodi & seri asal", "Search series...", "book"),
    DoujinCategoryDef("characters", "Characters", "Daftar karakter favorit", "Search characters...", "star"),
)

private fun taxonomyLabel(tax: String): String = when (tax.lowercase()) {
    "genre", "genres" -> "Genre"
    "author", "authors" -> "Author"
    "group", "groups" -> "Group"
    "series" -> "Series"
    "character", "characters" -> "Character"
    else -> tax.replaceFirstChar { it.uppercase() }
}

/**
 * Folder 18+ Terpisah untuk Ninokuu (Target Sumber: `https://doujin.desu.xxx/`).
 * - Mengaktifkan `FLAG_SECURE` otomatis selama berada di dalam ruang 18+ (kembali normal saat keluar).
 * - Keluar otomatis bila sakelar 18+ dimatikan atau konfirmasi usia hilang.
 * - Navigasi internal 4 tab bergaya Liquid Glass: Beranda, Favorit, Pencarian, Categories.
 * - Seluruh posisi tab, paginasi, pencarian, cache, & scroll dipertahankan oleh [DoujinSessionState] saat membuka Detail/Reader.
 */
@Composable
fun DoujinFolderScreen(
    onBack: () -> Unit,
    onRead: (slug: String, chapterId: String, page: Int) -> Unit,
) {
    // Proteksi layar FLAG_SECURE otomatis aktif sepanjang Folder 18+ terbuka
    SecureScreenEffect(enabled = true)

    fun exitFolder() {
        DoujinSessionState.reset()
        onBack()
    }

    // Sakelar dimatikan / konfirmasi usia hilang → bersihkan sesi & keluar seketika
    LaunchedEffect(MatureMode.show, MatureMode.confirmed) {
        if (!MatureMode.show || !MatureMode.confirmed) exitFolder()
    }

    // Segarkan RemoteConfig di latar bila > 5 menit agar perubahan doujindesu_base_url di Supabase langsung aktif tanpa hapus data aplikasi
    LaunchedEffect(Unit) {
        if (System.currentTimeMillis() - com.ninonime.app.data.config.RemoteConfig.updatedAt > 5 * 60_000L) {
            runCatching { com.ninonime.app.data.config.RemoteConfig.refresh() }
        }
    }

    remember { DoujinLibrary.ensure() }

    val stack = DoujinSessionState.stack
    val current = stack.lastOrNull() ?: DoujinNav.Root

    fun push(dest: DoujinNav) { stack.add(dest) }
    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else exitFolder()
    }
    fun openTerm(term: DoujinTaxTerm) {
        push(
            DoujinNav.FullList(
                mode = DoujinListMode.TAXONOMY,
                title = term.name,
                subtitle = taxonomyLabel(term.taxonomy),
                taxonomy = term.taxonomy,
                slug = term.slug,
            ),
        )
    }

    // Back dari sub-halaman pop tumpukan; Back dari Root keluar Folder 18+ & reset sesi
    BackHandler(enabled = true) { pop() }

    when (val screen = current) {
        is DoujinNav.Root -> {
            Column(Modifier.fillMaxSize().background(Nn.Bg)) {
                // Header atas Folder 18+ Ninokuu
                Row(
                    Modifier.fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(40.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(DoujinGlassBg)
                            .border(1.dp, DoujinGlassBorder, RoundedCornerShape(13.dp))
                            .clickable(onClick = ::exitFolder),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
                    }
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Folder Ninokuu", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        DoujinTag(10.5f)
                    }
                }

                // 4-tab Liquid Glass navigation bar
                DoujinTabBar(
                    selected = DoujinSessionState.activeTab,
                    onSelect = { DoujinSessionState.activeTab = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )

                Spacer(Modifier.height(6.dp))

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (DoujinSessionState.activeTab) {
                        0 -> DoujinHomeTab(
                            onOpenDetail = { push(DoujinNav.Detail(it)) },
                            onResume = onRead,
                            onSeeAllHistory = {
                                DoujinSessionState.favSubTab = 1
                                DoujinSessionState.activeTab = 1
                            },
                            onSeeMoreDoujinshi = {
                                push(DoujinNav.FullList(DoujinListMode.DOUJINSHI_MANGA, "Doujinshi & Manga"))
                            },
                            onSeeMoreManhwa = {
                                push(DoujinNav.FullList(DoujinListMode.MANHWA, "Manhwa"))
                            },
                        )
                        1 -> DoujinFavoritesTab(
                            onOpenDetail = { push(DoujinNav.Detail(it)) },
                            onResume = onRead,
                        )
                        2 -> DoujinSearchTab(
                            onOpenDetail = { push(DoujinNav.Detail(it)) },
                        )
                        else -> DoujinCategoriesTab(
                            onOpenCategory = { def ->
                                push(DoujinNav.TaxIndex(def.taxonomy, def.title, def.placeholder))
                            },
                        )
                    }
                }
            }
        }

        is DoujinNav.FullList -> {
            DoujinFullListPane(
                screen = screen,
                onBack = ::pop,
                onOpenDetail = { push(DoujinNav.Detail(it)) },
            )
        }

        is DoujinNav.TaxIndex -> {
            DoujinTaxIndexPane(
                screen = screen,
                onBack = ::pop,
                onPickTerm = ::openTerm,
            )
        }

        is DoujinNav.Detail -> {
            DoujinDetailPane(
                slug = screen.slug,
                onBack = ::pop,
                onOpenTaxonomy = ::openTerm,
                onRead = { slug, chId -> onRead(slug, chId, DoujinLibrary.lastPageFor(slug, chId)) },
            )
        }
    }
}

// =================================================================================================
// TAB 1: BERANDA (2 Seksi berurutan: Doujinshi & Manga [3x5 = 15] + See More, Manhwa [3x5 = 15] + See More)
// =================================================================================================

@Composable
private fun DoujinHomeTab(
    onOpenDetail: (String) -> Unit,
    onResume: (slug: String, chapterId: String, page: Int) -> Unit,
    onSeeAllHistory: () -> Unit,
    onSeeMoreDoujinshi: () -> Unit,
    onSeeMoreManhwa: () -> Unit,
) {
    val doujinshi = DoujinSessionState.homeDoujinshi
    val manhwa = DoujinSessionState.homeManhwa
    val recentHistory = DoujinLibrary.history.take(8)
    var loading by remember { mutableStateOf(!DoujinSessionState.homeLoaded) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        if (!MatureMode.show) return@LaunchedEffect
        if (DoujinSessionState.homeLoaded && reload == 0 && (doujinshi.isNotEmpty() || manhwa.isNotEmpty())) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        runCatching {
            coroutineScope {
                val d = async { DoujindesuSource.listDoujinshiManga(page = 1, limit = 15) }
                val m = async { DoujindesuSource.listManhwa(page = 1, limit = 15) }
                d.await().items.take(15) to m.await().items.take(15)
            }
        }.onSuccess { (d, m) ->
            DoujinSessionState.homeDoujinshi = d
            DoujinSessionState.homeManhwa = m
            DoujinSessionState.homeLoaded = true
        }.onFailure {
            error = it.message ?: "Gagal memuat katalog 18+."
        }
        loading = false
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(DoujinSessionState.homeScroll)
            .padding(horizontal = 16.dp),
    ) {
        // Bagian "Lanjut Baca" di paling atas Beranda 18+ (hanya tampil bila riwayat 18+ tidak kosong)
        if (recentHistory.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Lanjut Baca", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Terakhir dibaca di ruang 18+", color = Nn.Mu, fontSize = 12.sp)
                }
                Text(
                    "Lihat Semua",
                    color = DoujinAccent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSeeAllHistory)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                )
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                items(recentHistory.size, key = { i -> "resume_${recentHistory[i].slug}_$i" }) { idx ->
                    val h = recentHistory[idx]
                    val shape = RoundedCornerShape(16.dp)
                    val frac = if (h.totalPages > 0) (h.lastPage.toFloat() / h.totalPages.toFloat()).coerceIn(0.05f, 1f) else 0.08f
                    Row(
                        Modifier.width(248.dp)
                            .clip(shape)
                            .background(DoujinGlassBg)
                            .border(1.dp, DoujinGlassBorder, shape)
                            .clickable { onResume(h.slug, h.lastChapterSlug, h.lastPage) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DoujinCover(
                            h.coverUrl,
                            h.title,
                            Modifier.size(width = 48.dp, height = 66.dp).clip(RoundedCornerShape(9.dp)),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                h.title,
                                color = Nn.Tx,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                buildString {
                                    append("Ch. ${h.lastChapterNum.ifBlank { "?" }}")
                                    if (h.totalPages > 0) append(" · hal ${h.lastPage}/${h.totalPages}")
                                    else if (h.lastPage > 1) append(" · hal ${h.lastPage}")
                                },
                                color = Nn.Mu,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            DoujinProgressBar(frac, Modifier.padding(top = 3.dp))
                        }
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(DoujinAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(NnIcons.get("play", 2.2f), "Lanjut baca", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        when {
            loading && doujinshi.isEmpty() && manhwa.isEmpty() -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DoujinAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(28.dp))
                }
            }
            error != null && doujinshi.isEmpty() && manhwa.isEmpty() -> {
                KomikMessage(error ?: "Gagal memuat katalog.", retry = { reload++ })
            }
            else -> {
                // Seksi 1: Doujinshi & Manga (grid 3 kolom x maksimal 5 baris = 15 item + See More)
                DoujinSectionHeader("Doujinshi & Manga", "Terbaru · 15 judul pilihan")
                Spacer(Modifier.height(10.dp))
                if (doujinshi.isEmpty()) {
                    KomikMessage("Belum ada judul Doujinshi & Manga.")
                } else {
                    DoujinGrid3(doujinshi.take(15), onOpenDetail)
                    Spacer(Modifier.height(12.dp))
                    SeeMoreButton("See More", onSeeMoreDoujinshi)
                }

                Spacer(Modifier.height(22.dp))

                // Seksi 2: Manhwa (grid 3 kolom x maksimal 5 baris = 15 item + See More)
                DoujinSectionHeader("Manhwa", "Terbaru · 15 judul pilihan")
                Spacer(Modifier.height(10.dp))
                if (manhwa.isEmpty()) {
                    KomikMessage("Belum ada judul Manhwa.")
                } else {
                    DoujinGrid3(manhwa.take(15), onOpenDetail)
                    Spacer(Modifier.height(12.dp))
                    SeeMoreButton("See More", onSeeMoreManhwa)
                }
            }
        }
        Spacer(Modifier.height(28.dp).navigationBarsPadding())
    }
}

@Composable
private fun DoujinSectionHeader(title: String, subtitle: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = Nn.Mu, fontSize = 12.sp)
    }
}

@Composable
private fun SeeMoreButton(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(DoujinGlassBg)
            .border(1.dp, DoujinAccent.copy(alpha = 0.45f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color(0xFFFFC5C8), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Icon(NnIcons.get("chev", 2.2f), null, tint = DoujinAccent, modifier = Modifier.size(15.dp))
    }
}

/** Grid 3 kolom seragam untuk Beranda (15 item) dan Daftar Penuh (24 item). */
@Composable
private fun DoujinGrid3(items: List<DoujinItem>, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item ->
                    DoujinGridCard(item = item, onClick = { onOpen(item.slug) }, modifier = Modifier.weight(1f))
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// =================================================================================================
// TAB 2: FAVORIT & RIWAYAT BACAAN 18+ (Sub-tab Liquid Glass: Favorit | Riwayat)
// =================================================================================================

@Composable
private fun DoujinFavoritesTab(
    onOpenDetail: (String) -> Unit,
    onResume: (slug: String, chapterId: String, page: Int) -> Unit,
) {
    remember { DoujinLibrary.ensure() }
    val subTab = DoujinSessionState.favSubTab
    val favCount = DoujinLibrary.favs.size
    val histCount = DoujinLibrary.history.size

    Column(Modifier.fillMaxSize()) {
        // Sub-tab pill bergaya Liquid Glass: Favorit | Riwayat
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(DoujinGlassBg)
                .border(1.dp, DoujinGlassBorder, RoundedCornerShape(13.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("Favorit ($favCount)", "Riwayat ($histCount)").forEachIndexed { idx, label ->
                val active = subTab == idx
                Box(
                    Modifier.weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) DoujinAccent else Color.Transparent)
                        .clickable { DoujinSessionState.favSubTab = idx },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (active) Color.White else Nn.Mu,
                        fontSize = 12.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        if (subTab == 0) {
            val favs = DoujinLibrary.favs
            Column(
                Modifier.weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(DoujinSessionState.favScroll)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DoujinSectionHeader("Favorit 18+", "Tersimpan privat di HP ini · terpisah dari koleksi utama")
                if (favs.isEmpty()) {
                    DoujinEmptyHint("heart", "Belum ada favorit 18+", "Ketuk ikon hati pada halaman detail komik 18+ untuk menyimpannya di sini.")
                } else {
                    favs.forEach { fav ->
                        val track = DoujinLibrary.tracks[fav.slug]
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(shape)
                                .background(DoujinGlassBg)
                                .border(1.dp, DoujinGlassBorder, shape)
                                .clickable { onOpenDetail(fav.slug) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DoujinCover(
                                fav.cover,
                                fav.title,
                                Modifier.size(width = 56.dp, height = 76.dp).clip(RoundedCornerShape(10.dp)),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    fav.title,
                                    color = Nn.Tx,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 18.sp,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (fav.type.isNotBlank()) {
                                        Text(
                                            fav.type,
                                            color = Nn.Mu,
                                            fontSize = 10.5.sp,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Nn.S2)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        if (track != null && track.lastChapterId.isNotBlank()) "Terakhir: Ch. ${track.lastChapterLabel}"
                                        else "Belum dibaca",
                                        color = if (track != null) DoujinAccent else Nn.Mu,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (track != null) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (track != null && track.lastChapterId.isNotBlank()) {
                                Box(
                                    Modifier.clip(RoundedCornerShape(11.dp))
                                        .background(DoujinAccent)
                                        .clickable {
                                            onResume(fav.slug, track.lastChapterId, DoujinLibrary.lastPageFor(fav.slug, track.lastChapterId))
                                        }
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Lanjut", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(28.dp).navigationBarsPadding())
            }
        } else {
            DoujinHistoryPane(
                onOpenDetail = onOpenDetail,
                onResume = onResume,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DoujinHistoryPane(
    onOpenDetail: (String) -> Unit,
    onResume: (slug: String, chapterId: String, page: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val history = DoujinLibrary.history
    var clearConfirm by remember { mutableStateOf(false) }
    val nowMs = remember(history.size, history.firstOrNull()?.lastReadAt) { System.currentTimeMillis() }

    Column(
        modifier
            .verticalScroll(DoujinSessionState.historyScroll)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (history.isEmpty()) {
            DoujinEmptyHint(
                icon = "clock",
                title = "Belum ada riwayat bacaan",
                subtitle = "Chapter komik 18+ yang kamu baca akan tercatat otomatis di sini secara privat.",
            )
        } else {
            val hero = history.first()
            val rest = history.drop(1)

            // Header Terakhir Dibuka + Hapus Semua Riwayat
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Terakhir dibuka", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Hapus Semua Riwayat",
                    color = DoujinAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { clearConfirm = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }

            // Kartu Hero (Terakhir dibuka) — selaras dengan HistHero Ninokuu reguler
            DoujinHistoryHeroCard(
                item = hero,
                nowMs = nowMs,
                onOpen = { onOpenDetail(hero.slug) },
                onResume = { onResume(hero.slug, hero.lastChapterSlug, hero.lastPage) },
                onDelete = {
                    DoujinLibrary.removeHistoryItem(hero.slug)
                    NnToast.show("Dihapus dari riwayat 18+")
                },
            )

            if (rest.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Bacaan sebelumnya", color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${rest.size} judul", color = Nn.Mu, fontSize = 12.sp)
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rest.forEach { item ->
                        DoujinHistoryRowCard(
                            item = item,
                            nowMs = nowMs,
                            onOpen = { onOpenDetail(item.slug) },
                            onResume = { onResume(item.slug, item.lastChapterSlug, item.lastPage) },
                            onDelete = {
                                DoujinLibrary.removeHistoryItem(item.slug)
                                NnToast.show("Dihapus dari riwayat 18+")
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp).navigationBarsPadding())
    }

    if (clearConfirm) {
        NnAlert(
            onDismissRequest = { clearConfirm = false },
            containerColor = Nn.S1,
            title = { Text("Hapus Semua Riwayat?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Seluruh ${history.size} judul di riwayat bacaan 18+ akan dihapus dari HP ini. Daftar Favorit 18+ tidak berubah.",
                    color = Nn.Soft,
                    fontSize = 13.sp,
                )
            },
            dismissButton = { NnTextButton(onClick = { clearConfirm = false }) { Text("Batal") } },
            confirmButton = {
                NnTextButton(onClick = {
                    clearConfirm = false
                    DoujinLibrary.clearAllHistory()
                    NnToast.show("Seluruh riwayat 18+ dibersihkan")
                }) { Text("Hapus Semua", color = DoujinAccent) }
            },
        )
    }
}

@Composable
private fun DoujinHistoryHeroCard(
    item: DoujinHistoryItem,
    nowMs: Long,
    onOpen: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val frac = if (item.totalPages > 0) (item.lastPage.toFloat() / item.totalPages.toFloat()).coerceIn(0.05f, 1f) else 0.08f
    val ago = DoujindesuParser.formatRelativeTime(item.lastReadAt, nowMs)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xD9161E2E), Color(0xCC111724))))
            .border(1.dp, DoujinAccent.copy(alpha = 0.35f), shape)
            .clickable(onClick = onOpen)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DoujinCover(
            item.coverUrl,
            item.title,
            Modifier.width(82.dp).aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    item.title,
                    color = Nn.Tx,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0x18FFFFFF))
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NnIcons.get("x", 2.2f), "Hapus dari riwayat", tint = Nn.Mu, modifier = Modifier.size(13.dp))
                }
            }
            if (ago.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(NnIcons.get("clock", 2f), null, tint = Nn.Mu, modifier = Modifier.size(11.dp))
                    Text(ago, color = Nn.Mu, fontSize = 11.5.sp, maxLines = 1)
                }
            }
            Text(
                buildString {
                    append("Ch. ${item.lastChapterNum.ifBlank { "?" }}")
                    if (item.totalPages > 0) append("  ·  hal ${item.lastPage}/${item.totalPages}")
                    else if (item.lastPage > 1) append("  ·  hal ${item.lastPage}")
                },
                color = Nn.Soft,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DoujinProgressBar(frac, Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.height(36.dp)
                    .clip(CircleShape)
                    .background(DoujinAccent)
                    .clickable(onClick = onResume)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(12.dp))
                Text("Lanjut baca", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DoujinHistoryRowCard(
    item: DoujinHistoryItem,
    nowMs: Long,
    onOpen: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(15.dp)
    val frac = if (item.totalPages > 0) (item.lastPage.toFloat() / item.totalPages.toFloat()).coerceIn(0.05f, 1f) else 0.08f
    val ago = DoujindesuParser.formatRelativeTime(item.lastReadAt, nowMs)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(DoujinGlassBg)
            .border(1.dp, DoujinGlassBorder, shape)
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DoujinCover(
            item.coverUrl,
            item.title,
            Modifier.size(width = 50.dp, height = 68.dp).clip(RoundedCornerShape(9.dp)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                item.title,
                color = Nn.Tx,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append("Ch. ${item.lastChapterNum.ifBlank { "?" }}")
                    if (item.totalPages > 0) append(" · hal ${item.lastPage}/${item.totalPages}")
                    else if (item.lastPage > 1) append(" · hal ${item.lastPage}")
                    if (ago.isNotBlank()) append(" · $ago")
                },
                color = Nn.Mu,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DoujinProgressBar(frac, Modifier.padding(top = 2.dp))
        }
        Row(
            Modifier.height(34.dp)
                .clip(CircleShape)
                .background(DoujinAccent)
                .clickable(onClick = onResume)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(11.dp))
            Text("Lanjut", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.size(30.dp)
                .clip(CircleShape)
                .background(Color(0x14FFFFFF))
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NnIcons.get("x", 2.2f), "Hapus", tint = Nn.Mu, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun DoujinProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape).background(Color(0x28FFFFFF)),
    ) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0.04f, 1f)).height(3.5.dp).clip(CircleShape).background(DoujinAccent),
        )
    }
}

@Composable
private fun DoujinEmptyHint(icon: String, title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp, start = 20.dp, end = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(58.dp)
                .clip(CircleShape)
                .background(DoujinGlassBg)
                .border(1.dp, DoujinGlassBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NnIcons.get(icon, 2f), null, tint = Nn.Mu, modifier = Modifier.size(24.dp))
        }
        Text(title, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(subtitle, color = Nn.Mu, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
    }
}

// =================================================================================================
// TAB 3: PENCARIAN (Dedicated search box + Filter Genre 18+ + Grid 3x8 + Paginasi Numerik)
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DoujinSearchTab(onOpenDetail: (String) -> Unit) {
    val query = DoujinSessionState.searchQuery
    val selectedGenre = DoujinSessionState.searchGenre
    val page = DoujinSessionState.searchPage
    val allGenres = DoujinSessionState.allGenres
    val scroll = DoujinSessionState.searchScroll

    var genreSheet by remember { mutableStateOf(false) }
    val cacheKey = "${query.trim()}|${selectedGenre?.slug.orEmpty()}|$page"
    var result by remember(cacheKey) { mutableStateOf(DoujinSessionState.searchCache[cacheKey]) }
    var loading by remember(cacheKey) { mutableStateOf(false) }
    var error by remember(cacheKey) { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (DoujinSessionState.allGenres.isEmpty()) {
            runCatching { DoujindesuSource.genres() }.onSuccess { DoujinSessionState.allGenres = it }
        }
    }

    LaunchedEffect(cacheKey, retryTick) {
        if (!MatureMode.show) return@LaunchedEffect
        val q = query.trim()
        val g = selectedGenre?.slug.orEmpty()
        if (q.isEmpty() && g.isEmpty()) {
            result = null
            error = null
            loading = false
            return@LaunchedEffect
        }
        if (retryTick == 0) {
            DoujinSessionState.searchCache[cacheKey]?.let { cached ->
                result = cached
                error = null
                loading = false
                return@LaunchedEffect
            }
        }
        if (q.isNotEmpty()) delay(280)
        loading = true
        error = null
        runCatching { DoujindesuSource.search(query = q, genreSlug = g, page = page, limit = 24) }
            .onSuccess {
                DoujinSessionState.searchCache[cacheKey] = it
                result = it
            }
            .onFailure { error = it.message ?: "Gagal mencari komik 18+." }
        loading = false
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(2.dp))
        NnField(
            label = "",
            value = query,
            onChange = {
                DoujinSessionState.searchQuery = it.take(80)
                DoujinSessionState.searchPage = 1
            },
            placeholder = "Cari judul komik 18+...",
            leading = "search",
        )

        // Baris filter Genre 18+
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val pillShape = RoundedCornerShape(99.dp)
            Row(
                Modifier.clip(pillShape)
                    .background(if (selectedGenre != null) DoujinAccent.copy(alpha = 0.2f) else DoujinGlassBg)
                    .border(
                        1.dp,
                        if (selectedGenre != null) DoujinAccent.copy(alpha = 0.6f) else DoujinGlassBorder,
                        pillShape,
                    )
                    .clickable { genreSheet = true }
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(KomikIcons.get("filter"), null, tint = if (selectedGenre != null) DoujinAccent else Nn.Soft, modifier = Modifier.size(14.dp))
                Text(
                    selectedGenre?.let { "Genre: ${it.name}" } ?: "Filter Genre 18+",
                    color = if (selectedGenre != null) Color.White else Nn.Soft,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (selectedGenre != null || query.isNotBlank()) {
                Text(
                    "Reset",
                    color = Nn.Mu,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            DoujinSessionState.searchQuery = ""
                            DoujinSessionState.searchGenre = null
                            DoujinSessionState.searchPage = 1
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }

        val qEmpty = query.isBlank() && selectedGenre == null
        when {
            qEmpty -> {
                KomikMessage("Ketik kata kunci judul atau pilih Genre 18+ untuk mulai mencari.")
            }
            loading && result == null -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DoujinAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(26.dp))
                }
            }
            error != null && result == null -> {
                KomikMessage(error ?: "Pencarian gagal.", retry = { retryTick++ })
            }
            result != null -> {
                val res = result!!
                Text(
                    "${res.total} judul ditemukan · Hal ${res.page}/${res.totalPages}",
                    color = Nn.Mu,
                    fontSize = 12.sp,
                )
                if (res.items.isEmpty()) {
                    KomikMessage("Tidak ada komik 18+ yang cocok.")
                } else {
                    DoujinGrid3(res.items, onOpenDetail)
                    DoujinPaginationBar(
                        current = res.page,
                        totalPages = res.totalPages,
                        onPage = { p ->
                            DoujinSessionState.searchPage = p
                            scope.launch { scroll.animateScrollTo(0) }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(28.dp).navigationBarsPadding())
    }

    if (genreSheet) {
        var gf by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { genreSheet = false },
            containerColor = Color(0xFF121826),
            scrimColor = Color(0x9E03050A),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pilih Genre 18+", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (selectedGenre != null) {
                        Text(
                            "Hapus filter",
                            color = DoujinAccent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                DoujinSessionState.searchGenre = null
                                DoujinSessionState.searchPage = 1
                                genreSheet = false
                            },
                        )
                    }
                }
                NnField("", gf, { gf = it.take(40) }, placeholder = "Cari genre...", leading = "search")
                val filtered = remember(allGenres, gf) {
                    if (gf.isBlank()) allGenres else allGenres.filter { it.name.contains(gf.trim(), ignoreCase = true) }
                }
                if (filtered.isEmpty()) {
                    KomikMessage("Genre belum dimuat atau tidak ditemukan.")
                } else {
                    Column(
                        Modifier.fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            filtered.forEach { g ->
                                val on = selectedGenre?.slug == g.slug
                                val cs = RoundedCornerShape(99.dp)
                                Text(
                                    if (g.count > 0) "${g.name} (${g.count})" else g.name,
                                    color = if (on) Color.White else Nn.Soft,
                                    fontSize = 12.sp,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(cs)
                                        .background(if (on) DoujinAccent else Nn.S1)
                                        .border(0.8.dp, if (on) DoujinAccent else DoujinGlassBorder, cs)
                                        .clickable {
                                            DoujinSessionState.searchGenre = g
                                            DoujinSessionState.searchPage = 1
                                            genreSheet = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =================================================================================================
// TAB 4: CATEGORIES (5 Taksonomi: Genre, Authors, Groups, Series, Characters)
// =================================================================================================

@Composable
private fun DoujinCategoriesTab(onOpenCategory: (DoujinCategoryDef) -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(DoujinSessionState.catScroll)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DoujinSectionHeader("Categories", "Telusuri katalog berdasarkan taksonomi 18+")
        Spacer(Modifier.height(2.dp))
        DOUJIN_CATEGORIES.forEach { cat ->
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xD9161E2E), Color(0xCC111724))),
                    )
                    .border(1.dp, DoujinGlassBorder, shape)
                    .clickable { onOpenCategory(cat) }
                    .padding(horizontal = 14.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DoujinAccent.copy(alpha = 0.16f))
                        .border(0.8.dp, DoujinAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NnIcons.get(cat.icon, 2f), null, tint = DoujinAccent, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(cat.title, color = Nn.Tx, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    Text(cat.subtitle, color = Nn.Mu, fontSize = 12.sp)
                }
                Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(28.dp).navigationBarsPadding())
    }
}

// =================================================================================================
// SUB-PAGE: INDEKS TAKSONOMI (Header + Search lokal + Grid 2 kolom `name` & `• N TITLE` + Paginasi)
// =================================================================================================

@Composable
private fun DoujinTaxIndexPane(
    screen: DoujinNav.TaxIndex,
    onBack: () -> Unit,
    onPickTerm: (DoujinTaxTerm) -> Unit,
) {
    val query = DoujinSessionState.taxQueries[screen.taxonomy].orEmpty()
    val page = DoujinSessionState.taxPages[screen.taxonomy] ?: 1
    val scroll = DoujinSessionState.taxScrollFor(screen.taxonomy)
    val cacheKey = "${screen.taxonomy}|${query.trim()}|$page"

    var data by remember(cacheKey) { mutableStateOf(DoujinSessionState.taxCache[cacheKey]) }
    var loading by remember(cacheKey) { mutableStateOf(data == null) }
    var error by remember(cacheKey) { mutableStateOf<String?>(null) }
    var reload by remember(cacheKey) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(cacheKey, reload) {
        if (!MatureMode.show) return@LaunchedEffect
        if (reload == 0) {
            DoujinSessionState.taxCache[cacheKey]?.let { cached ->
                data = cached
                error = null
                loading = false
                return@LaunchedEffect
            }
        }
        if (query.isNotBlank()) delay(250)
        loading = true
        error = null
        runCatching { DoujindesuSource.taxonomyIndex(screen.taxonomy, query = query, page = page, limit = 60) }
            .onSuccess {
                DoujinSessionState.taxCache[cacheKey] = it
                data = it
            }
            .onFailure { error = it.message ?: "Gagal memuat daftar ${screen.title}." }
        loading = false
    }

    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        // Header
        Row(
            Modifier.fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(DoujinGlassBg)
                    .border(1.dp, DoujinGlassBorder, RoundedCornerShape(13.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(screen.title, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                data?.let {
                    Text("${it.total} entri", color = Nn.Mu, fontSize = 11.5.sp)
                }
            }
        }

        // Kolom pencarian lokal
        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            NnField(
                label = "",
                value = query,
                onChange = {
                    DoujinSessionState.taxQueries[screen.taxonomy] = it.take(60)
                    DoujinSessionState.taxPages[screen.taxonomy] = 1
                },
                placeholder = screen.placeholder,
                leading = "search",
            )
        }

        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            when {
                loading && data == null -> Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DoujinAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(28.dp))
                }
                error != null && data == null -> KomikMessage(error ?: "Gagal memuat.", retry = { reload++ })
                data != null -> {
                    val d = data!!
                    if (d.terms.isEmpty()) {
                        KomikMessage("Tidak ada entri yang cocok.")
                    } else {
                        // Grid 2 kolom kartu entri: nama + "• N TITLE"
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            d.terms.chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    pair.forEach { term ->
                                        TaxTermCard(term = term, onClick = { onPickTerm(term) }, modifier = Modifier.weight(1f))
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        DoujinPaginationBar(
                            current = d.page,
                            totalPages = d.totalPages,
                            onPage = { p ->
                                DoujinSessionState.taxPages[screen.taxonomy] = p
                                scope.launch { scroll.animateScrollTo(0) }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun TaxTermCard(term: DoujinTaxTerm, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(DoujinGlassBg)
            .border(1.dp, DoujinGlassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            term.name,
            color = Nn.Tx,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "• ${term.count} TITLE",
            color = Nn.Mu,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
        )
    }
}

// =================================================================================================
// SUB-PAGE: DAFTAR PENUH / TERFILTER (Grid 3 kolom x 8 baris = 24 item + Paginasi Numerik)
// =================================================================================================

@Composable
private fun DoujinFullListPane(
    screen: DoujinNav.FullList,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    val key = screen.stateKey
    val page = DoujinSessionState.listPages[key] ?: 1
    val scroll = DoujinSessionState.listScrollFor(key)
    val cacheKey = "$key|$page"

    var data by remember(cacheKey) { mutableStateOf(DoujinSessionState.listCache[cacheKey]) }
    var loading by remember(cacheKey) { mutableStateOf(data == null) }
    var error by remember(cacheKey) { mutableStateOf<String?>(null) }
    var reload by remember(cacheKey) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(cacheKey, reload) {
        if (!MatureMode.show) return@LaunchedEffect
        if (reload == 0) {
            DoujinSessionState.listCache[cacheKey]?.let { cached ->
                data = cached
                error = null
                loading = false
                return@LaunchedEffect
            }
        }
        loading = true
        error = null
        runCatching {
            when (screen.mode) {
                DoujinListMode.DOUJINSHI_MANGA -> DoujindesuSource.listDoujinshiManga(page = page, limit = 24)
                DoujinListMode.MANHWA -> DoujindesuSource.listManhwa(page = page, limit = 24)
                DoujinListMode.TAXONOMY -> DoujindesuSource.listByTaxonomy(screen.taxonomy, screen.slug, page = page, limit = 24)
            }
        }.onSuccess {
            DoujinSessionState.listCache[cacheKey] = it
            data = it
        }.onFailure {
            error = it.message ?: "Gagal memuat daftar komik."
        }
        loading = false
    }

    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        // Header
        Row(
            Modifier.fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(DoujinGlassBg)
                    .border(1.dp, DoujinGlassBorder, RoundedCornerShape(13.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    screen.title,
                    color = Nn.Tx,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildString {
                    if (screen.subtitle.isNotBlank()) append("${screen.subtitle} · ")
                    data?.let { append("Hal ${it.page}/${it.totalPages} · ${it.total} judul") }
                }
                if (sub.isNotBlank()) Text(sub, color = Nn.Mu, fontSize = 11.5.sp, maxLines = 1)
            }
        }

        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp),
        ) {
            when {
                loading && data == null -> Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DoujinAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(28.dp))
                }
                error != null && data == null -> KomikMessage(error ?: "Gagal memuat halaman.", retry = { reload++ })
                data != null -> {
                    val d = data!!
                    if (d.items.isEmpty()) {
                        KomikMessage("Belum ada judul pada halaman ini.")
                    } else {
                        Spacer(Modifier.height(4.dp))
                        // Grid 3 kolom x 8 baris = 24 item per halaman
                        DoujinGrid3(d.items.take(24), onOpenDetail)
                        Spacer(Modifier.height(8.dp))
                        DoujinPaginationBar(
                            current = d.page,
                            totalPages = d.totalPages,
                            onPage = { p ->
                                DoujinSessionState.listPages[key] = p
                                scope.launch { scroll.animateScrollTo(0) }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp).navigationBarsPadding())
        }
    }
}
