package com.ninonime.app.data.komik

import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Sampul tegak untuk kartu Komiku. Daftarnya hanya memberi gambar mendatar, jadi sampul aslinya diambil sekali per komik langsung dari halaman
 * infonya (tidak lewat Supabase) lalu diingat di HP. Hanya kartu yang tampil di layar yang dicarikan.
 */
object KomikUpright {
    private const val DAYS = 45
    private const val KEEP = 2_000
    private const val FLAT = "/manga_img_horizontal"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(4)
    private val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val found = mutableStateMapOf<String, String>()
    private val missing = mutableStateMapOf<String, Boolean>()
    private var file: File? = null

    /** Gambar [cover] dari sumber [src] mendatar, jadi perlu dicarikan gantinya. */
    fun flat(src: String, cover: String) = src == "komiku" && FLAT in cover
    fun of(id: String): String? = found[id]
    fun gaveUp(id: String) = id in missing

    /** Dicari di belakang layar; hasilnya muncul sendiri lewat [of]. [dir] = folder cache aplikasi. */
    fun find(dir: File, id: String) {
        if (id in found || !asked.add(id)) return
        scope.launch {
            load(dir)
            if (id in found) return@launch
            val url = try { gate.withPermit { KomikuDirect.detail(id).cover } } catch (e: CancellationException) { throw e } catch (e: Exception) { "" }
            if (url.isBlank() || FLAT in url) missing[id] = true else note(id, url)
        }
    }

    private fun note(id: String, url: String) {
        found[id] = url
        synchronized(this) { runCatching { file?.appendText("${today()}\t$id\t$url\n") } }
    }

    private fun today() = System.currentTimeMillis() / 86_400_000

    @Synchronized
    private fun load(dir: File) {
        if (file != null) return
        val f = File(dir, "sampul-komiku.txt"); file = f
        runCatching {
            if (!f.isFile) return
            val lines = f.readLines(); val oldest = today() - DAYS
            val good = lines.map { it.split('\t') }.filter { it.size == 3 && (it[0].toLongOrNull() ?: 0) >= oldest }.takeLast(KEEP)
            good.forEach { (_, id, url) -> found[id] = url }
            if (good.size < lines.size) f.writeText(good.joinToString("") { it.joinToString("\t") + "\n" })
        }
    }
}
