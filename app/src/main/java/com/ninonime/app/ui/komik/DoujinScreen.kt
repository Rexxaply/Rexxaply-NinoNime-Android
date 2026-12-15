package com.ninonime.app.ui.komik

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.komik.DoujinItem
import com.ninonime.app.data.komik.DoujinLibrary
import com.ninonime.app.data.komik.DoujinPage
import com.ninonime.app.data.komik.DoujinTaxPage
import com.ninonime.app.data.komik.DoujinTaxTerm
import com.ninonime.app.data.komik.DoujindesuSource
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DoujinListMode { DOUJINSHI_MANGA, MANHWA, TAXONOMY }

private sealed class DoujinNav {
    data object Root : DoujinNav()
    data class FullList(
        val mode: DoujinListMode,
        val title: String,
        val subtitle: String = "",
        val taxonomy: String = "",
        val slug: String = "",
    ) : DoujinNav()
    data class TaxIndex(
        val taxonomy: String,
        val title: String,
        val placeholder: String,
    ) : DoujinNav()
    data class Detail(val slug: String) : DoujinNav()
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
 */
@Composable
fun DoujinFolderScreen(
    onBack: () -> Unit,
    onRead: (slug: String, chapterId: String) -> Unit,
) {
    // Proteksi layar FLAG_SECURE otomatis aktif sepanjang Folder 18+ terbuka
    SecureScreenEffect(enabled = true)

    // Sakelar dimatikan / konfirmasi usia hilang → keluar seketika
    LaunchedEffect(MatureMode.show, MatureMode.confirmed) {
        if (!MatureMode.show || !MatureMode.confirmed) onBack()
    }

    remember { DoujinLibrary.ensure() }

    var activeTab by remember { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<DoujinNav>(DoujinNav.Root) }
    val current = stack.lastOrNull() ?: DoujinNav.Root

    fun push(dest: DoujinNav) { stack.add(dest) }
    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else onBack()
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

    BackHandler(enabled = stack.size > 1) { pop() }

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
                            .clickable(onClick = onBack),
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
                    selected = activeTab,
                    onSelect = { activeTab = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )

                Spacer(Modifier.height(6.dp))

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (activeTab) {
                        0 -> DoujinHomeTab(
                            onOpenDetail = { push(DoujinNav.Detail(it)) },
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
                onRead = onRead,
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
    onSeeMoreDoujinshi: () -> Unit,
    onSeeMoreManhwa: () -> Unit,
) {
    var doujinshi by remember { mutableStateOf<List<DoujinItem>>(emptyList()) }
    var manhwa by remember { mutableStateOf<List<DoujinItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        if (!MatureMode.show) return@LaunchedEffect
        loading = true
        error = null
        runCatching {
            coroutineScope {
                val d = async { DoujindesuSource.listDoujinshiManga(page = 1, limit = 15) }
                val m = async { DoujindesuSource.listManhwa(page = 1, limit = 15) }
                d.await().items.take(15) to m.await().items.take(15)
            }
        }.onSuccess { (d, m) ->
            doujinshi = d
            manhwa = m
        }.onFailure {
            error = it.message ?: "Gagal memuat katalog 18+."
        }
        loading = false
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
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
// TAB 2: FAVORIT (Terisolasi di HP + Tracking Chapter Terakhir Dibaca + Aksi Cepat Lanjut)
// =================================================================================================

@Composable
private fun DoujinFavoritesTab(
    onOpenDetail: (String) -> Unit,
    onResume: (slug: String, chapterId: String) -> Unit,
) {
    remember { DoujinLibrary.ensure() }
    val favs = DoujinLibrary.favs

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DoujinSectionHeader("Favorit 18+", "Tersimpan privat di HP ini · terpisah dari koleksi utama")
        if (favs.isEmpty()) {
            KomikMessage("Belum ada favorit 18+. Ketuk ikon hati pada halaman detail komik 18+.")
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
                                .clickable { onResume(fav.slug, track.lastChapterId) }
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
}

// =================================================================================================
// TAB 3: PENCARIAN (Dedicated search box + Filter Genre 18+ + Grid 3x8 + Paginasi Numerik)
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DoujinSearchTab(onOpenDetail: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf<DoujinTaxTerm?>(null) }
    var genreSheet by remember { mutableStateOf(false) }
    var allGenres by remember { mutableStateOf<List<DoujinTaxTerm>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var result by remember { mutableStateOf<DoujinPage?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { DoujindesuSource.genres() }.onSuccess { allGenres = it }
    }

    LaunchedEffect(query, selectedGenre, page) {
        if (!MatureMode.show) return@LaunchedEffect
        val q = query.trim()
        val g = selectedGenre?.slug.orEmpty()
        if (q.isEmpty() && g.isEmpty()) {
            result = null
            error = null
            loading = false
            return@LaunchedEffect
        }
        if (q.isNotEmpty()) delay(280)
        loading = true
        error = null
        runCatching { DoujindesuSource.search(query = q, genreSlug = g, page = page, limit = 24) }
            .onSuccess { result = it }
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
            onChange = { query = it.take(80); page = 1 },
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
                        .clickable { query = ""; selectedGenre = null; page = 1 }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }

        val qEmpty = query.isBlank() && selectedGenre == null
        when {
            qEmpty -> {
                KomikMessage("Ketik kata kunci judul atau pilih Genre 18+ untuk mulai mencari.")
            }
            loading -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DoujinAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(26.dp))
                }
            }
            error != null -> {
                KomikMessage(error ?: "Pencarian gagal.", retry = { page = page })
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
                            page = p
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
                            modifier = Modifier.clickable { selectedGenre = null; page = 1; genreSheet = false },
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
                                            selectedGenre = g
                                            page = 1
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
            .verticalScroll(rememberScrollState())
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
    var query by remember(screen) { mutableStateOf("") }
    var page by remember(screen) { mutableIntStateOf(1) }
    var data by remember(screen) { mutableStateOf<DoujinTaxPage?>(null) }
    var loading by remember(screen) { mutableStateOf(true) }
    var error by remember(screen) { mutableStateOf<String?>(null) }
    var reload by remember(screen) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(screen.taxonomy, query, page, reload) {
        if (!MatureMode.show) return@LaunchedEffect
        if (query.isNotBlank()) delay(250)
        loading = true
        error = null
        runCatching { DoujindesuSource.taxonomyIndex(screen.taxonomy, query = query, page = page, limit = 60) }
            .onSuccess { data = it }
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
                onChange = { query = it.take(60); page = 1 },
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
                                page = p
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
    var page by remember(screen) { mutableIntStateOf(1) }
    var data by remember(screen) { mutableStateOf<DoujinPage?>(null) }
    var loading by remember(screen) { mutableStateOf(true) }
    var error by remember(screen) { mutableStateOf<String?>(null) }
    var reload by remember(screen) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(screen, page, reload) {
        if (!MatureMode.show) return@LaunchedEffect
        loading = true
        error = null
        runCatching {
            when (screen.mode) {
                DoujinListMode.DOUJINSHI_MANGA -> DoujindesuSource.listDoujinshiManga(page = page, limit = 24)
                DoujinListMode.MANHWA -> DoujindesuSource.listManhwa(page = page, limit = 24)
                DoujinListMode.TAXONOMY -> DoujindesuSource.listByTaxonomy(screen.taxonomy, screen.slug, page = page, limit = 24)
            }
        }.onSuccess { data = it }
            .onFailure { error = it.message ?: "Gagal memuat daftar komik." }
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
                loading -> Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DoujinAccent, strokeWidth = 2.4.dp, modifier = Modifier.size(28.dp))
                }
                error != null -> KomikMessage(error ?: "Gagal memuat halaman.", retry = { reload++ })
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
                                page = p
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
