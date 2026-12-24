package com.ninonime.desktop.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.DetailExtras
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.MangaNext
import com.ninonime.app.data.Social
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Data satu halaman Info: kartu yang diklik tampil dulu, sisanya menyusul. */
class DetailModel(start: Anime) {
    var anime by mutableStateOf(start); private set
    var episodes by mutableStateOf<List<EpInfo>?>(null); private set
    var thumbs by mutableStateOf<Map<Int, String>>(emptyMap()); private set
    var related by mutableStateOf<List<Anime>>(emptyList()); private set
    var error by mutableStateOf<String?>(null); private set
    var full by mutableStateOf(false); private set
    /** Karakter, relasi, galeri, dan manganya; disimpan bersama judulnya supaya kembali ke halaman ini tidak memuat ulang. */
    val extras = DetailExtras()
    val manga = MangaNext()
    private var busy = false

    fun load() {
        if (busy || full) return
        busy = true; error = null
        Boot.scope.launch {
            try {
                val known = AnimeCache.get(anime.id) ?: anime
                val got = SourceRegistry.infoFor(known.id, known.category, known.sourceId, known.sourceKey, known.title)
                    .let { if (anime.cover.isNotEmpty()) it.copy(cover = anime.cover) else it }      // sampulnya tidak berganti saat data lengkap datang
                anime = got; full = true; AnimeCache.put(got)
                if (known.sourceKey.isEmpty()) launch { runCatching { Social.registerSource(got) } }
                launch { episodes = runCatching { SourceRegistry.episodes(got) }.getOrDefault(emptyList()) }
                launch { thumbs = runCatching { SourceRegistry.thumbs(got) }.getOrDefault(emptyMap()) }
                launch { related = runCatching { SourceRegistry.related(got) }.getOrDefault(emptyList()).filter { it.id != got.id } }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Info lengkap belum bisa dimuat." } finally { busy = false }
        }
    }

    companion object {
        private val memory = object : LinkedHashMap<Int, DetailModel>(16, .75f, true) {
            override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, DetailModel>?) = size > 12
        }
        fun of(a: Anime): DetailModel = memory.getOrPut(a.id) { DetailModel(a) }
    }
}
