package com.ninonime.desktop.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPageList
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Daftar komik yang dimuat bertahap. [items] null = masih dimuat, atau gagal bila [error] terisi. */
class ComicList(private val load: suspend (Int) -> KomikPageList) {
    var items by mutableStateOf<List<KomikItem>?>(null)
    var more by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    private var page = 0
    private val born = System.currentTimeMillis()

    /** Sudah cukup lama: dimuat ulang saat layarnya dibuka lagi. */
    val stale get() = System.currentTimeMillis() - born > 15 * 60_000L

    fun next(): Job? {
        if (loading || page > 0 && !more) return null
        loading = true; error = null
        return Boot.scope.launch {
            try {
                val r = load(page + 1)
                val old = items.orEmpty()
                val all = (old + r.items).distinctBy { it.src + "|" + it.id }
                page++; more = r.hasNext && all.size > old.size; items = all
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Belum bisa dimuat." } finally { loading = false }
        }
    }
}
