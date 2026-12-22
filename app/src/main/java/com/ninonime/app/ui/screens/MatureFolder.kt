package com.ninonime.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.snapshotFlow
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
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.MatureGuard
import com.ninonime.app.data.MatureLib
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.episodeSummary
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.komik.DoujinSubTabBar
import com.ninonime.app.ui.komik.DoujinTabBar
import com.ninonime.app.ui.komik.SecureScreenEffect
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Accent = Color(0xFFE5484D)
private val CardBg = Color(0xD9161E2E)

/** Satu bagian Beranda 18+ / isi "Lihat semua". [key]: "all" (rilis terbaru), "hentai", "jav", atau "genre:<nama>". */
private class Section(val key: String, val title: String, val sub: String)

private val LATEST = Section("all", "Rilis terbaru", "Baru ditambahkan")
private val HENTAI = Section("hentai", "Hentai", "Seri animasi dewasa")
private val JAV = Section("jav", "JAV", "Film dewasa Jepang")

/** Genre pilihan (nama; sumber mengubahnya menjadi slug) dan warna kartunya. */
private val GENRES = listOf(
    "Action" to Color(0xFFE5484D), "Romance" to Color(0xFFE0468A), "Harem" to Color(0xFFA352E8), "Vanilla" to Color(0xFFE0A21B),
    "Milf" to Color(0xFFB3243F), "Big Oppai" to Color(0xFF3B82F6), "Yuri" to Color(0xFF12A594),
)

private suspend fun loadCatalogue(key: String, page: Int): AnimePage = when {
    key == "hentai" -> SourceRegistry.matureCategory("hentai", page)
    key == "jav" -> SourceRegistry.matureMovies(page)
    key.startsWith("genre:") -> SourceRegistry.matureByGenre(key.removePrefix("genre:"), page)
    else -> SourceRegistry.matureLatestPage(page)
}

/** Daftar "Lihat semua": bertambah sendiri saat digulir. */
internal class MatureList(val key: String, val title: String, val sub: String) {
    val items = mutableStateListOf<Anime>()
    val grid = LazyGridState()
    var more by mutableStateOf(true); private set
    var busy by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    private var page = 0

    suspend fun load() {
        if (busy || !more) return
        busy = true; failed = false
        try {
            for (i in 0 until 4) {      // halaman yang isinya habis tersaring dilewati
                val r = loadCatalogue(key, page + 1)
                if (r.items.isEmpty() && !r.next) { if (items.isEmpty()) failed = true else more = false; break }
                val fresh = r.items.filter { n -> items.none { it.id == n.id } }
                items.addAll(fresh); page++; more = r.next
                if (fresh.isNotEmpty() || !more) break
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true } finally { busy = false }
    }
}

/** Posisi di Folder 18+ (tab, daftar, gulir) bertahan saat membuka Info lalu kembali; dibuang saat keluar atau sakelar dimatikan. */
object MatureSession {
    internal var tab by mutableIntStateOf(0)
    internal var sub by mutableIntStateOf(0)
    internal var q by mutableStateOf("")
    internal var list by mutableStateOf<MatureList?>(null)
    internal var homeScroll = ScrollState(0)
    internal var catScroll = ScrollState(0)
    internal var libGrid = LazyGridState()
    /** Isi bagian Beranda per [Section.key]; daftar kosong = gagal dimuat. */
    internal val home = mutableStateMapOf<String, List<Anime>>()
    internal var homeAt = 0L

    internal fun leave() { tab = 0; sub = 0; q = ""; list = null; homeScroll = ScrollState(0); catScroll = ScrollState(0); libGrid = LazyGridState() }
    fun reset() { leave(); home.clear(); homeAt = 0L }
}

/** Folder 18+ NinoNime, sekeluarga dengan Folder 18+ Ninokuu: Beranda per bagian, Favorit & Riwayat, Pencarian, Kategori. */
@Composable
fun MatureFolderScreen(onBack: () -> Unit) {
    SecureScreenEffect(enabled = true)      // sama dengan Folder Ninokuu: isinya tidak terlihat di tangkapan layar & daftar aplikasi terakhir
    remember { MatureLib.ensure() }
    val s = MatureSession
    fun exit() { s.leave(); onBack() }
    // sakelar dimatikan / konfirmasi hilang selagi di sini → keluar
    LaunchedEffect(MatureMode.show, MatureMode.confirmed) { if (!MatureMode.show || !MatureMode.confirmed) exit() }
    // panel Info di tablet ditutup lebih dulu oleh TwoPane
    BackHandler(enabled = !paneOpen("mature")) { if (s.list != null) s.list = null else exit() }
    val open = s.list
    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val shape = RoundedCornerShape(13.dp)
            Box(Modifier.size(40.dp).clip(shape).background(CardBg).border(1.dp, Nn.Line, shape).clickable { if (open != null) s.list = null else exit() }, contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(open?.title ?: "Folder NinoNime", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MatureTag(10.5f)
                }
                if (open != null) Text(open.sub, color = Nn.Mu, fontSize = 12.sp)
            }
        }
        if (open != null) { ListPane(open); return@Column }
        DoujinTabBar(s.tab, { s.tab = it }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), listOf("Beranda", "Favorit", "Pencarian", "Kategori"))
        Spacer(Modifier.height(6.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (s.tab) { 0 -> HomeTab(); 1 -> LibraryTab(); 2 -> SearchTab(); else -> CategoryTab() }
        }
    }
}

private fun show(s: Section) { MatureSession.list = MatureList(s.key, s.title, s.sub) }

/** Kolom sampul: tablet (>= 5 kolom) diperkecil satu kolom; HP tetap. */
@Composable
private fun cols() = gridCols().let { if (it >= 5) it + 1 else it }

/** Judul favorit / riwayat yang tersimpan; yang sekarang dilarang [MatureGuard] tidak ikut tampil. */
private fun lookup(id: Int): Anime? = (MatureMode.byId(id) ?: MetadataCache.get(id))?.takeUnless { MatureGuard.blocked(MatureGuard.AnimeText(it.title, it.alt, it.genres, it.synopsis)) }

// ------------------------------------------------------------------------------------------------ Beranda

@Composable
private fun HomeTab() {
    val s = MatureSession
    val scope = rememberCoroutineScope()
    suspend fun fill(sec: Section) {
        val l = try { loadCatalogue(sec.key, 1).items } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        s.home[sec.key] = l
    }
    LaunchedEffect(Unit) {
        val old = System.currentTimeMillis() - s.homeAt > 5 * 60_000L
        coroutineScope { listOf(LATEST, HENTAI, JAV).filter { old || s.home[it.key].isNullOrEmpty() }.forEach { launch { fill(it) } } }
        s.homeAt = System.currentTimeMillis()
    }
    val retry: (Section) -> Unit = { sec -> s.home.remove(sec.key); scope.launch { fill(sec) } }
    Column(Modifier.fillMaxSize().verticalScroll(s.homeScroll).padding(bottom = 28.dp).navigationBarsPadding()) {
        val recent = MatureLib.history.take(8).mapNotNull { (id, _) -> lookup(id) }
        if (recent.isNotEmpty()) {
            Head("Terakhir dibuka", "Lanjutkan dari yang terakhir", "Riwayat") { s.sub = 1; s.tab = 1 }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 16.dp)) { items(recent, key = { it.id }) { RecentCard(it) } }
        }
        // rilis terbaru: sampul besar yang digeser; dua kategori di bawahnya berupa grid dua baris
        Head(LATEST)
        Body(LATEST, retry) { l ->
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                items(l.take(14), key = { it.id }) { GridItem(it, episodeSummary(it), Modifier.width(if (gridCols() >= 5) 156.dp else 138.dp), from = "mnew") }
            }
        }
        val n = cols()
        for ((sec, from) in listOf(HENTAI to "mhen", JAV to "mjav")) {
            Head(sec)
            Body(sec, retry) { l -> Grid(l.take(n * 2), n, from) }
        }
    }
}

@Composable
private fun Head(s: Section) = Head(s.title, s.sub, "Lihat semua") { show(s) }

@Composable
private fun Head(title: String, sub: String, action: String?, onAction: () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Box(Modifier.size(4.dp, 34.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Accent, Accent.copy(alpha = .25f)))))
    Column(Modifier.weight(1f)) {
        Text(title, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = Nn.Mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (action != null) Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onAction).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(action, color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        Icon(NnIcons.get("chev", 2.2f), null, tint = Accent, modifier = Modifier.size(13.dp))
    }
}

/** Isi satu bagian: kerangka selagi memuat, pesan bila gagal; bagian lain tidak ikut menunggu. */
@Composable
private fun Body(s: Section, retry: (Section) -> Unit, content: @Composable (List<Anime>) -> Unit) {
    val l = MatureSession.home[s.key]
    when {
        l == null -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val b = com.ninonime.app.ui.komik.shimmerBrush()
            repeat(cols()) { Box(Modifier.weight(1f).aspectRatio(2f / 2.85f).clip(RoundedCornerShape(12.dp)).background(b)) }
        }
        l.isEmpty() -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Bagian ini belum bisa dimuat.", color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("Coba lagi", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { retry(s) }.padding(10.dp))
        }
        else -> content(l)
    }
}

@Composable
private fun RecentCard(a: Anime) {
    val open = LocalOpenAnime.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.width(248.dp).clip(shape).background(CardBg).border(1.dp, Nn.Line, shape).clickable { open(a, "mhist") }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CoverImage(a.cover, a.title, Modifier.size(48.dp, 66.dp).clip(RoundedCornerShape(9.dp)).matureBlur(a))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.title, color = Nn.Tx, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (a.type.isNotBlank()) Text(a.type, color = Nn.Mu, fontSize = 11.sp, maxLines = 1)
        }
        Box(Modifier.size(34.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) { Icon(NnIcons.get("play", 2.2f), "Buka", tint = Color.White, modifier = Modifier.size(14.dp)) }
    }
}

@Composable
private fun Grid(l: List<Anime>, n: Int, from: String) = Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    l.chunked(n).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { GridItem(it, episodeSummary(it), Modifier.weight(1f), from = from) }
            repeat(n - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// ------------------------------------------------------------------------------------------------ Lihat semua

@Composable
private fun ListPane(l: MatureList) {
    val n = cols()
    val scope = rememberCoroutineScope()
    LaunchedEffect(l) {
        snapshotFlow { l.items.size to ((l.grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= l.items.size - n * 2) }
            .collect { (_, near) -> if (near && !l.failed) l.load() }
    }
    LazyVerticalGrid(
        GridCells.Fixed(n), Modifier.fillMaxSize(), state = l.grid, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(l.items, key = { it.id }) { GridItem(it, episodeSummary(it), from = "mlist") }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(vertical = 18.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    l.busy -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.2.dp, modifier = Modifier.size(24.dp))
                    l.failed -> { Text("Daftar belum bisa dimuat.", color = Nn.RedT, fontSize = 13.sp); NnButton("Coba lagi", { scope.launch { l.load() } }, primary = false) }
                    !l.more -> Text("Sudah semua", color = Nn.Mu, fontSize = 12.5.sp)
                    else -> NnButton("Muat lagi", { scope.launch { l.load() } }, primary = false)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ Favorit & Riwayat

@Composable
private fun LibraryTab() {
    val s = MatureSession
    val list = (if (s.sub == 0) MatureLib.favs else MatureLib.history.map { it.first }).mapNotNull(::lookup).distinctBy { it.id }
    Column(Modifier.fillMaxSize()) {
        DoujinSubTabBar(listOf("Favorit", "Riwayat"), s.sub, { s.sub = it; s.libGrid = LazyGridState() }, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        if (list.isEmpty()) {
            if (s.sub == 0) Hint("heart", "Belum ada favorit", "Ketuk Simpan ke Favorit 18+ di halaman Info. Daftarnya hanya ada di HP ini.")
            else Hint("clock", "Belum ada riwayat", "Judul yang kamu buka muncul di sini. Daftarnya hanya ada di HP ini.")
            return@Column
        }
        if (s.sub == 1) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${list.size} judul · hanya di HP ini", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("Hapus semua", color = Nn.RedT, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { MatureLib.clearHistory() }.padding(horizontal = 8.dp, vertical = 8.dp))
        }
        Covers(list, s.libGrid, if (s.sub == 0) "mfav" else "mhis2")
    }
}

@Composable
private fun Covers(l: List<Anime>, state: LazyGridState, from: String) = LazyVerticalGrid(
    GridCells.Fixed(cols()), Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 60.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
) { items(l, key = { it.id }) { GridItem(it, episodeSummary(it), from = from) } }

// ------------------------------------------------------------------------------------------------ Pencarian

@Composable
private fun SearchTab() {
    val s = MatureSession
    var found by remember { mutableStateOf<List<Anime>?>(null) }      // null = sedang mencari
    LaunchedEffect(s.q) {
        found = null
        if (s.q.isBlank()) return@LaunchedEffect
        delay(350)      // tidak mencari tiap huruf
        found = try { SourceRegistry.matureSearch(s.q) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { NnField("", s.q, { s.q = it.take(60) }, placeholder = "Cari judul 18+", leading = "search") }
        val l = found
        when {
            s.q.isBlank() -> Hint("search", "Cari judul 18+", "Pencarian ini terpisah dari Cari di NinoNime dan tidak disimpan.")
            l == null -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.2.dp, modifier = Modifier.size(24.dp)) }
            l.isEmpty() -> Hint("search", "Tidak ditemukan", "Coba kata kunci lain atau lihat tab Kategori.")
            else -> Covers(l, remember(l) { LazyGridState() }, "msearch")
        }
    }
}

// ------------------------------------------------------------------------------------------------ Kategori

@Composable
private fun CategoryTab() = Column(Modifier.fillMaxSize().verticalScroll(MatureSession.catScroll).padding(bottom = 28.dp).navigationBarsPadding()) {
    Head("Jenis", "Dua koleksi utama", null)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(HENTAI.title, HENTAI.sub, Accent, Modifier.weight(1f), 96) { show(HENTAI) }
        Tile(JAV.title, JAV.sub, Color(0xFF8B5CF6), Modifier.weight(1f), 96) { show(JAV) }
    }
    Head("Genre", "Telusuri menurut tema", null)
    val n = if (gridCols() >= 5) 4 else 2
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GENRES.chunked(n).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (g, c) -> Tile(g, null, c, Modifier.weight(1f), 68) { show(Section("genre:$g", g, "Genre 18+")) } }
                repeat(n - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Tile(title: String, sub: String?, tint: Color, modifier: Modifier, h: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.height(h.dp).clip(shape).background(Nn.S1).background(Brush.linearGradient(listOf(tint.copy(alpha = .42f), tint.copy(alpha = .08f)))).border(1.dp, tint.copy(alpha = .4f), shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(title, color = Color.White, fontSize = if (sub != null) 18.sp else 14.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = Nn.Soft, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Hint(icon: String, title: String, sub: String) = Column(Modifier.fillMaxWidth().padding(top = 56.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(64.dp).clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape), contentAlignment = Alignment.Center) { Icon(NnIcons.get(icon, 2f), null, tint = Nn.Mu, modifier = Modifier.size(26.dp)) }
    Text(title, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
    Text(sub, color = Nn.Mu, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
}
