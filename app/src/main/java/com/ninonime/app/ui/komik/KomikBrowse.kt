package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.cover.ComicItem
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Keadaan daftar komik berhalaman (dipakai Beranda & Cari). Satu kali muat per kunci (sumber+filter); halaman berikutnya saat mendekati ujung. */
class KomikListState {
    var items by mutableStateOf<List<KomikItem>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var hasNext by mutableStateOf(false); private set
    private var page = 0
    private var job: Job? = null
    private var gen = 0         // naik tiap reset: hasil permintaan lama (filter/sumber sebelumnya) tidak boleh menimpa yang baru

    /** Waktu halaman pertama berhasil dimuat (0 = belum); dipakai cache tab supaya data lama dimuat ulang diam-diam. */
    var loadedAt = 0L; private set
    /** Sudah ada isi (atau sedang dimuat) → tidak perlu dimuat ulang saat tab dibuka lagi. */
    val warm: Boolean get() = items.isNotEmpty() || loading

    fun reset() { gen++; job?.cancel(); items = emptyList(); page = 0; hasNext = false; error = null; loading = false; loadedAt = 0L }

    fun more(scope: kotlinx.coroutines.CoroutineScope, load: suspend (Int) -> com.ninonime.app.data.komik.KomikPageList) {
        if (loading || (page > 0 && !hasNext)) return
        loading = true; error = null
        val next = page + 1
        val g = gen
        job = scope.launch {
            try {
                val r = load(next)
                if (g != gen) return@launch
                val seen = items.mapTo(HashSet()) { it.src + "|" + it.id }
                items = items + r.items.filter { seen.add(it.src + "|" + it.id) }
                hasNext = r.hasNext; page = next
                if (next == 1) loadedAt = System.currentTimeMillis()
            } catch (e: kotlinx.coroutines.CancellationException) { if (g == gen) loading = false; throw e
            } catch (e: KomikError) { if (g == gen) error = e.message
            } catch (e: Exception) { if (g == gen) error = "Gagal memuat komik." }
            if (g == gen) loading = false
        }
    }
}

/** Kolom sampul komik: tablet miring mengikuti kisi NinoNime; HP dan tablet tegak tetap tiga. */
@Composable
internal fun komikCols(): Int = if (com.ninonime.app.ui.screens.isWideWindow()) com.ninonime.app.ui.screens.gridCols() else 3

/** Kolom tampilan daftar. */
@Composable
internal fun komikRows(): Int = if (com.ninonime.app.ui.screens.isWideWindow()) 2 else 1

/** Grid komik dengan muat-otomatis di ujung. [header] disusun sebagai item penuh di atas grid. */
@Composable
fun KomikGrid(
    state: KomikListState, onOpen: (KomikItem) -> Unit, onLoad: () -> Unit, gridState: LazyGridState = rememberLazyGridState(),
    empty: String = "Tidak ada komik.", list: Boolean = false, first: (@Composable (KomikItem) -> Unit)? = null, header: @Composable () -> Unit,
) {
    val cols = komikCols()
    val nearEnd by remember { derivedStateOf { val l = gridState.layoutInfo; val last = l.visibleItemsInfo.lastOrNull()?.index ?: 0; l.totalItemsCount > 0 && last >= l.totalItemsCount - 7 } }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd && state.items.isNotEmpty()) onLoad() }
    LazyVerticalGrid(
        GridCells.Fixed(if (list) komikRows() else cols), Modifier.fillMaxSize().statusBarsPadding(), state = gridState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(if (list) 2.dp else 14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "head") { header() }
        // [first]: hasil teratas punya kartu besar sendiri selebar layar
        val big = first != null && state.items.isNotEmpty(); val skip = if (big) 1 else 0
        if (first != null && big) item(span = { GridItemSpan(maxLineSpan) }, key = "first") { state.items.firstOrNull()?.let { first(it) } }
        items((state.items.size - skip).coerceAtLeast(0), key = { i -> state.items[i + skip].let { "${it.src}|${it.id}_${i + skip}" } }) { idx ->
            val it = state.items[idx + skip]
            if (list) KomikRowCard(it) { onOpen(it) } else ComicItem(it, note = if (it.chapter.isNotEmpty()) "Chapter ${it.chapter}" else "") { onOpen(it) }
        }
        // muatan pertama: kerangka berkilau (Ninokuu .sk); muatan lanjutan: pemutar kecil di bawah
        if (state.loading && state.items.isEmpty()) items(if (list) 6 else cols * 3, key = { "sk$it" }) { if (list) SkeletonRow(shimmerBrush()) else SkeletonCard(shimmerBrush()) }
        else if (state.loading) item(span = { GridItemSpan(maxLineSpan) }, key = "load") { KomikLoading() }
        state.error?.let { e -> item(span = { GridItemSpan(maxLineSpan) }, key = "err") { KomikMessage(e, retry = onLoad, mascot = true) } }
        if (!state.loading && state.error == null && state.items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "empty") { KomikMessage(empty, mascot = true) }
    }
}
