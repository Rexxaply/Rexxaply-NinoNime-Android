package com.ninonime.desktop.komik

import androidx.compose.runtime.mutableStateMapOf
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikuDirect
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.platform.Dirs
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Sampul tegak dari halaman info. Daftar Komiku hanya memberi gambar mendatar, jadi sampul aslinya diambil sekali per komik langsung dari
 * situsnya (tidak lewat Supabase) lalu diingat di komputer ini.
 */
object ComicCovers {
    private const val DAYS = 45
    private const val KEEP = 4_000
    private const val SERVER_MAX = 30      // cadangan lewat server dibatasi per sesi: hemat egress
    private val gate = Semaphore(4)
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val viaServer = AtomicInteger()
    private val found = mutableStateMapOf<String, String>()
    private val missing = mutableStateMapOf<String, Boolean>()
    @Volatile private var loaded = false
    internal var file = File(Dirs.cache, "sampul-komik.txt")
    /** Diganti jawaban buatan saat uji. */
    internal var ask: suspend (String) -> String = ::fromInfo

    /** Sumber yang daftarnya memakai gambar mendatar. */
    fun flat(src: String) = src == "komiku"
    private fun key(src: String, id: String) = "$src|$id"

    fun of(src: String, id: String): String? = if (flat(src)) found[key(src, id)] else null
    fun gaveUp(src: String, id: String) = key(src, id) in missing

    /** Dicari di belakang layar; hasilnya muncul sendiri lewat [of]. */
    fun find(src: String, id: String) {
        val k = key(src, id)
        if (!flat(src) || k in found || !asked.add(k)) return
        Boot.scope.launch {
            load()
            if (k in found) return@launch
            val url = try { gate.withPermit { ask(id) } } catch (e: CancellationException) { throw e } catch (e: Exception) { "" }
            if (url.isEmpty()) missing[k] = true else note(src, id, url)
        }
    }

    /** Sampul dari halaman info yang memang sudah dibuka. */
    fun note(src: String, id: String, url: String) {
        val k = key(src, id)
        if (!flat(src) || url.isBlank()) return
        load()
        if (found[k] == url) return
        found[k] = url
        synchronized(this) { runCatching { file.parentFile?.mkdirs(); file.appendText("${today()}\t$k\t$url\n") } }
    }

    private suspend fun fromInfo(id: String): String = try { KomikuDirect.detail(id).cover } catch (e: CancellationException) { throw e } catch (e: Exception) {
        if (viaServer.incrementAndGet() > SERVER_MAX) "" else KomikApi.detail("komiku", id).cover
    }

    private fun today() = System.currentTimeMillis() / 86_400_000

    /** Dipanggil saat aplikasi mulai, di belakang layar. */
    @Synchronized
    fun load() {
        if (loaded) return
        loaded = true
        runCatching {
            if (!file.isFile) return
            val lines = file.readLines(); val oldest = today() - DAYS
            val good = lines.filter { l -> l.split('\t').let { it.size == 3 && (it[0].toLongOrNull() ?: 0) >= oldest } }.takeLast(KEEP)
            good.forEach { l -> val (_, k, url) = l.split('\t'); found[k] = url }
            if (good.size < lines.size) file.writeText(good.joinToString("") { "$it\n" })
        }
    }

    internal fun reset(to: File) { file = to; loaded = false; found.clear(); missing.clear(); asked.clear() }
}
