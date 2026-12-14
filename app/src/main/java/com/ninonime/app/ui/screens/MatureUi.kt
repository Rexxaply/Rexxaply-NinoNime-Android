package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import androidx.compose.runtime.produceState
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.MetadataCache
import kotlinx.coroutines.delay

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.MatureLib
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.episodeSummary
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val MatureRed = Color(0xFFE5484D)

/** true bila sampul item ini harus ditutup (18+ dan belum dikonfirmasi pada sesi ini). */
internal fun Anime.veiled() = category == ContentCategory.MATURE && !MatureMode.confirmed

/** Sampul 18+ yang belum dikonfirmasi: diburamkan (Android 12+). Versi lama tetap tertutup oleh [MatureVeil]. */
internal fun Modifier.matureBlur(a: Anime): Modifier = if (a.veiled()) this.blur(18.dp) else this

/** Lapisan penutup sampul 18+: scrim gelap + ikon kunci + "18+". Tidak menggambar apa pun setelah dikonfirmasi. */
@Composable
internal fun BoxScope.MatureVeil(a: Anime, small: Boolean = true) {
    if (!a.veiled()) return
    Box(Modifier.matchParentSize().background(Color(0xCC0B1018)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(if (small) 30.dp else 36.dp).clip(CircleShape).background(MatureRed.copy(alpha = .22f)).border(1.dp, MatureRed.copy(alpha = .6f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("lock", 2.2f), null, tint = Color.White, modifier = Modifier.size(if (small) 15.dp else 18.dp))
            }
            Text("18+", fontSize = if (small) 11.sp else 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

/** Lencana kecil "18+" di sampul. */
@Composable
internal fun MatureTag(fs: Float, modifier: Modifier = Modifier) = Text(
    "18+", fontSize = fs.sp, lineHeight = (fs * 1.2f).sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, softWrap = false,
    modifier = modifier.clip(RoundedCornerShape(5.dp)).background(MatureRed).padding(horizontal = 5.dp, vertical = 1.5.dp),
)

/** Dialog konfirmasi usia; tampil selama ada aksi yang menunggu ([MatureMode.pending]). */
@Composable
internal fun MatureGate() {
    if (MatureMode.pending == null) return
    NnAlert(
        onDismissRequest = { MatureMode.cancel() },
        containerColor = Nn.S1,
        icon = { Icon(NnIcons.get("lock", 2f), null, tint = MatureRed, modifier = Modifier.size(26.dp)) },
        title = { Text("Konten 18+", style = MaterialTheme.typography.titleMedium) },
        text = {
            Text(
                "Konten ini khusus pengguna berusia minimal 18 tahun. Dengan melanjutkan, kamu menyatakan sudah berusia 18 tahun atau lebih. " +
                    "Konfirmasi berlaku sampai aplikasi ditutup.",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        dismissButton = { NnTextButton(onClick = { MatureMode.cancel() }) { Text("Batal") } },
        confirmButton = { NnTextButton(onClick = { MatureMode.accept() }) { Text("Ya, Saya 18+") } },
    )
}

/** Kartu "Folder 18+" di Beranda (di bawah Donghua, di atas Tamat). */
@Composable
internal fun MatureFolderCard() {
    val openTab = LocalOpenTab.current
    val shape = RoundedCornerShape(18.dp)
    val n = MatureMode.DEMO.size
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp).clip(shape).background(Nn.S1).border(1.dp, MatureRed.copy(alpha = .35f), shape)
            .clickable { MatureMode.gate { openTab("mature") } }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(MatureRed.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("lock", 2f), null, tint = MatureRed, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Folder", style = MaterialTheme.typography.titleMedium)
                MatureTag(10f)
            }
            Text(
                if (MatureMode.confirmed) "$n judul · favorit & riwayat khusus di HP ini" else "Konten dewasa · perlu konfirmasi usia",
                style = MaterialTheme.typography.bodySmall, color = Nn.Mu,
            )
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

/** Salinan "Rilis terbaru" Folder 18+ di memori. */
private object MatureLatest { var list: List<Anime> = emptyList(); var at = 0L; var next = true }

/** Genre populer Nekopoi untuk chip Folder 18+ (nama; sumber mengubahnya ke slug `/genres/<slug>/`). */
private val MATURE_GENRES = listOf(
    "Action", "Romance", "Big Oppai", "Milf", "Harem", "Schoolgirl", "Vanilla", "Yuri",
)

private fun matureChips(): List<Pair<String, String>> =
    listOf("all" to "Semua", "hentai" to "Hentai", "jav" to "JAV") +
        MATURE_GENRES.map { "genre:$it" to it }

/** Satu halaman katalog 18+ sesuai chip: Semua (rilis terbaru), Hentai, JAV, atau genre. */
private suspend fun loadMatureCatalogue(key: String, page: Int): AnimePage = when {
    key == "hentai" -> SourceRegistry.matureCategory("hentai", page)
    key == "jav" -> SourceRegistry.matureMovies(page)
    key.startsWith("genre:") -> SourceRegistry.matureByGenre(key.removePrefix("genre:"), page)
    else -> SourceRegistry.matureLatestPage(page)
}

/** Halaman Folder 18+: pencarian khusus 18+, rilis terbaru, Favorit & Riwayat 18+ (lokal). */
@Composable
fun MatureFolderScreen(onBack: () -> Unit) {
    var q by remember { mutableStateOf("") }
    remember { MatureLib.ensure() }
    // sakelar dimatikan / konfirmasi hilang selagi di sini → keluar
    LaunchedEffect(MatureMode.show, MatureMode.confirmed) { if (!MatureMode.show || !MatureMode.confirmed) onBack() }
    // tablet (>= 5 kolom): sampul diperkecil satu kolom; HP tetap seperti semula
    val cols = gridCols().let { if (it >= 5) it + 1 else it }

    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp))
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Folder", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                MatureTag(11f)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            NnField("", q, { q = it.take(60) }, placeholder = "Cari judul 18+", leading = "search")
            if (q.isNotBlank()) {
                // lewat SourceRegistry (sumber 18+ tidak dipanggil bila sakelar mati); jeda singkat supaya tidak mencari tiap huruf
                val r by produceState(emptyList<Anime>(), q) { delay(250); value = runCatching { SourceRegistry.matureSearch(q) }.getOrDefault(emptyList()) }
                Title("Hasil pencarian", "${r.size} judul")
                if (r.isEmpty()) Empty("Tidak ada judul 18+ yang cocok.") else Grid(r, cols, "msearch")
            } else {
                // Katalog 18+ berhalaman: Semua / Hentai / JAV / genre populer. Halaman pertama diingat di memori
                // supaya kembali dari Info tidak memuat ulang; "Muat lagi" menambah halaman berikutnya.
                val firstPage = remember { MatureLatest.list }
                var cat by remember { mutableStateOf("all") }
                val items = remember { androidx.compose.runtime.mutableStateListOf<Anime>().apply { addAll(firstPage) } }
                var page by remember { mutableIntStateOf(if (firstPage.isNotEmpty()) 1 else 0) }
                var hasMore by remember { mutableStateOf(if (firstPage.isNotEmpty()) MatureLatest.next else true) }
                var loading by remember { mutableStateOf(firstPage.isEmpty()) }
                var failed by remember { mutableStateOf(false) }
                var loadingMore by remember { mutableStateOf(false) }
                var moreFailed by remember { mutableStateOf(false) }
                var reload by remember { mutableIntStateOf(0) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(cat, reload) {
                    if (!MatureMode.show) return@LaunchedEffect
                    val useCache = cat == "all" && reload == 0 && items.isNotEmpty() &&
                        System.currentTimeMillis() - MatureLatest.at < 3 * 60_000L
                    if (useCache) return@LaunchedEffect
                    loading = true; failed = false; moreFailed = false
                    runCatching { loadMatureCatalogue(cat, 1) }
                        .onSuccess { res ->
                            items.clear(); items.addAll(res.items)
                            page = 1; hasMore = res.next && res.items.isNotEmpty()
                            if (cat == "all" && res.items.isNotEmpty()) {
                                MatureLatest.list = res.items; MatureLatest.at = System.currentTimeMillis()
                                MatureLatest.next = hasMore
                            }
                        }
                        .onFailure { failed = true }
                    loading = false
                }
                fun loadMore() {
                    if (loadingMore || !hasMore) return
                    loadingMore = true; moreFailed = false
                    scope.launch {
                        try {
                            val res = loadMatureCatalogue(cat, page + 1)
                            items.addAll(res.items.filter { n -> items.none { it.id == n.id } })
                            page += 1
                            hasMore = res.next && res.items.isNotEmpty()
                        } catch (e: CancellationException) { throw e
                        } catch (e: Exception) { moreFailed = true
                        } finally { loadingMore = false }
                    }
                }

                Title("Katalog 18+", "Semua, Hentai, JAV, atau genre")
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    MorphChips(matureChips(), cat) { picked ->
                        if (picked != cat) {
                            cat = picked; items.clear(); failed = false
                            // "Semua" yang masih segar dipulihkan dari memori (tanpa jaringan); chip lain mulai dari halaman 1.
                            val cached = picked == "all" && MatureLatest.list.isNotEmpty() &&
                                System.currentTimeMillis() - MatureLatest.at < 3 * 60_000L
                            if (cached) { items.addAll(MatureLatest.list); page = 1; hasMore = MatureLatest.next; loading = false }
                            else { page = 0; hasMore = true; loading = true }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                when {
                    loading && items.isEmpty() -> Box(Modifier.fillMaxWidth().padding(top = 26.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.2.dp, modifier = Modifier.size(24.dp))
                    }
                    failed && items.isEmpty() -> Column(
                        Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Katalog belum bisa dimuat.", color = Nn.RedT, fontSize = 13.sp)
                        NnButton("Coba lagi", { reload++ }, primary = false)
                    }
                    items.isEmpty() && !loading -> Empty("Belum ada judul untuk pilihan ini.")
                    else -> {
                        Grid(items, cols, "mcat")
                        // tombol "Muat lagi" tepat di bawah grid katalog, sebelum Favorit 18+
                        Box(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                            when {
                                loadingMore -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                moreFailed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Gagal memuat halaman berikutnya.", color = Nn.RedT, fontSize = 12.5.sp)
                                    NnButton("Coba lagi", { loadMore() }, primary = false)
                                }
                                hasMore -> Text(
                                    "Muat lagi", color = Nn.Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(CircleShape).border(1.dp, Nn.Gold.copy(alpha = .5f), CircleShape)
                                        .clickable { loadMore() }.padding(horizontal = 22.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                val favs = MatureLib.favs.mapNotNull { MatureMode.byId(it) ?: MetadataCache.get(it) }
                Title("Favorit 18+", "Tersimpan di HP ini, terpisah dari Favorit utama")
                if (favs.isEmpty()) Empty("Belum ada. Ketuk Simpan di halaman Info judul 18+.") else Shelf(favs, "mfav")

                val hist = MatureLib.history.mapNotNull { (id, _) -> MatureMode.byId(id) ?: MetadataCache.get(id) }
                Row(verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.weight(1f)) { Title("Riwayat 18+", "Judul yang terakhir dibuka") }
                    if (hist.isNotEmpty()) Text(
                        "Hapus", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT,
                        modifier = Modifier.padding(bottom = 12.dp).clip(RoundedCornerShape(8.dp)).clickable { MatureLib.clearHistory() }.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                if (hist.isEmpty()) Empty("Belum ada riwayat.") else Shelf(hist, "mhist")
            }
            Spacer(Modifier.height(40.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun Title(t: String, sub: String) = Column(Modifier.padding(top = 24.dp, bottom = 12.dp)) {
    Text(t, style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp))
    Text(sub, style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
}

@Composable
private fun Empty(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = Nn.Mu, textAlign = TextAlign.Start)

@Composable
private fun Grid(l: List<Anime>, cols: Int, from: String) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    l.chunked(cols).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { GridItem(it, episodeSummary(it), Modifier.weight(1f), from = from) }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Shelf(l: List<Anime>, from: String) = LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 4.dp)) {
    items(l.distinctBy { it.id }, key = { it.id }) { GridItem(it, episodeSummary(it), Modifier.width(if (gridCols() >= 5) 100.dp else 112.dp), from = from) }
}

/** Pengganti tombol Simpan/lonceng di Info judul 18+: Favorit lokal saja (tidak ke nn_saved, tanpa notifikasi). */
@Composable
internal fun MatureSaveBar(a: Anime, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    remember { MatureLib.ensure() }
    val saved = a.id in MatureLib.favs
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (saved) Nn.Red.copy(alpha = 0.16f) else Nn.S1)
            .border(1.dp, if (saved) Nn.RedT.copy(alpha = 0.5f) else Nn.Line, shape)
            .clickable {
                val on = MatureLib.toggleFav(a.id)
                com.ninonime.app.ui.common.NnToast.show(if (on) "Disimpan di Favorit 18+" else "Dihapus dari Favorit 18+")
            }.padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        com.ninonime.app.ui.common.ReactIcon(com.ninonime.app.ui.common.ReactKind.HEART, saved, NnIcons.get(if (saved) "heartF" else "heart", 2f), null, Nn.RedT, Nn.Tx, 17.dp)
        Spacer(Modifier.width(7.dp))
        Text(if (saved) "Tersimpan di Favorit 18+" else "Simpan ke Favorit 18+", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = if (saved) Nn.RedT else Nn.Tx)
    }
}
