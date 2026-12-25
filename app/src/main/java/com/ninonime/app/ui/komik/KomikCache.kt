package com.ninonime.app.ui.komik

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Simpanan Mode Baca selama aplikasi terbuka: isi daftar, posisi gulir, dan detail yang sudah dibuka.
 * Pindah tab (Beranda ↔ Cari ↔ Favorit) atau kembali dari Detail tidak memuat ulang dan tidak melompat ke atas.
 * Permintaan berjalan di cakupan milik objek ini (bukan layar), jadi tidak terputus saat tab ditinggal.
 * Data yang lebih tua dari [STALE_MS] dimuat ulang saat layarnya dibuka lagi.
 */
object KomikCache {
    const val STALE_MS = 15 * 60_000L
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // ---- Beranda ----
    private val homeLists = HashMap<String, KomikListState>()
    private val homeRows = HashMap<String, LazyListState>()
    fun homeList(src: String, type: String, sort: String): KomikListState = homeLists.getOrPut("$src|$type|$sort") { KomikListState() }
    fun homeRow(src: String, type: String, sort: String): LazyListState = homeRows.getOrPut("$src|$type|$sort") { LazyListState() }
    val homeTop = mutableStateMapOf<String, List<KomikItem>>()
    val homeTopErr = mutableStateMapOf<String, String>()
    private val homeTopAt = HashMap<String, Long>()
    fun topStale(src: String) = homeTop[src] == null || System.currentTimeMillis() - (homeTopAt[src] ?: 0L) > STALE_MS
    fun putTop(src: String, v: List<KomikItem>) { homeTop[src] = v; homeTopAt[src] = System.currentTimeMillis(); homeTopErr.remove(src) }
    /** Baris Lanjut baca di Beranda (dari akun). */
    var reads by mutableStateOf<List<com.ninonime.app.data.komik.KomikHistItem>>(emptyList())
    val homeScroll = LazyListState()

    // ---- Cari ----
    var searchQ by mutableStateOf("")
    var searchApplied by mutableStateOf("")
    var searchKey: String? = null
    val searchList = KomikListState()
    val searchGrid = LazyGridState()

    // ---- Favorit ----
    val favLists = HashMap<String, LazyListState>()
    val favGrids = HashMap<String, LazyGridState>()

    // ---- Detail (beberapa terakhir; kembali dari daftar chapter / buka ulang langsung tampil) ----
    private class Memo(val at: Long, val v: KomikDetail)
    private val details = LinkedHashMap<String, Memo>(16, .75f, true)
    fun detail(src: String, id: String): KomikDetail? = details["$src|$id"]?.takeIf { System.currentTimeMillis() - it.at < STALE_MS }?.v
    fun putDetail(src: String, id: String, d: KomikDetail) {
        details["$src|$id"] = Memo(System.currentTimeMillis(), d)
        com.ninonime.app.data.komik.KomikLibrary.noteDetail(d)
        while (details.size > 12) details.remove(details.keys.first())
    }

    fun stale(st: KomikListState) = st.loadedAt > 0L && System.currentTimeMillis() - st.loadedAt > STALE_MS

    /** Keluar akun / ganti akun: semua simpanan dibuang. */
    fun clear() {
        homeLists.values.forEach { it.reset() }; homeLists.clear(); homeRows.clear(); homeTop.clear(); homeTopErr.clear(); homeTopAt.clear(); reads = emptyList()
        searchQ = ""; searchApplied = ""; searchKey = null; searchList.reset(); favLists.clear(); favGrids.clear(); details.clear(); com.ninonime.app.data.komik.KomikLibrary.clear()
    }
}
