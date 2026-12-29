package com.ninonime.app.ui.komik

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikPageSet
import com.ninonime.app.data.komik.ReaderStrip
import com.ninonime.app.data.komik.StripPart
import com.ninonime.app.data.komik.StripSpot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Gulungan chapter mode Scroll: dimulai dari chapter pilihan pengguna dan hanya bertambah ke bawah. Hitungannya di [ReaderStrip].
 * Satu gulungan dibuang begitu pengguna memilih chapter lain atau memuat ulang.
 */
@Stable
internal class ReaderChain {
    var parts by mutableStateOf<List<StripPart>>(emptyList()); private set
    /** Chapter berikutnya sedang diambil: selama ini tidak ada permintaan kedua. */
    var loadingNext by mutableStateOf(false); private set
    var nextError by mutableStateOf<String?>(null); private set
    var tries by mutableIntStateOf(0); private set
    private var turn = 0

    fun start(p: StripPart) { if (parts.isEmpty()) parts = listOf(p) }
    fun retry() { if (!loadingNext) { nextError = null; tries++ } }

    /** Tunggu sampai posisi [at] dekat akhir, lalu ambil [next] sekali dan tempel di bawah. Dipanggil dari satu LaunchedEffect saja. */
    suspend fun follow(next: KomikChapter, at: () -> StripSpot, load: suspend (String) -> KomikPageSet) {
        if (parts.isEmpty() || parts.any { it.id == next.id }) return
        val mine = ++turn
        nextError = null
        snapshotFlow { ReaderStrip.wantsNext(parts, at()) }.first { it }
        loadingNext = true
        try {
            val set = load(next.id)
            if (set.images.isEmpty()) nextError = "Chapter ini belum punya gambar." else parts = ReaderStrip.append(parts, StripPart(next.id, set))
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            nextError = cleanReaderError(e.message?.takeIf { it.isNotBlank() } ?: "Gagal memuat chapter.")
        } finally { if (turn == mine) loadingNext = false }
    }
}
