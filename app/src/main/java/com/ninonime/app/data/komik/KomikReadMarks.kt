package com.ninonime.app.data.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder

/**
 * Tanda "sudah dibaca" per chapter (aturan sama dengan Ninokuu): HANYA chapter yang benar-benar dibuka yang bertanda.
 * Membuka chapter 102 tidak menandai chapter 1–101 sebagai terbaca. Disimpan di HP per komik; "terakhir dibaca" diambil dari
 * tabel `history` akun (sama dengan Ninokuu), jadi penanda bookmark ikut tersinkron antar aplikasi.
 * Pembaca chapter nanti cukup memanggil [mark] sekali saat chapter dibuka.
 */
object KomikReadMarks {
    private const val CAP = 3000
    private fun key(src: String, id: String) = "nk_rc:$src|$id"
    /** Naik tiap ada perubahan supaya layar yang membaca [ids] ikut tergambar ulang. */
    var version by mutableIntStateOf(0)
        private set

    fun ids(src: String, id: String): Set<String> {
        @Suppress("UNUSED_EXPRESSION") version
        // Kiryuu: tanda dari alamat domain lama tetap dikenali
        return Supa.prefs().getString(key(src, id), null)?.split('\n')?.filter { it.isNotEmpty() }?.mapTo(HashSet()) { if (src == "kiryuu") KiryuuParser.canon(it) else it }.orEmpty()
    }

    fun mark(src: String, id: String, chapterId: String) {
        if (chapterId.isEmpty()) return
        val cur = ids(src, id)
        if (chapterId in cur) return
        val all = (cur.toList() + chapterId).takeLast(CAP)
        Supa.prefs().edit().putString(key(src, id), all.joinToString("\n")).apply()
        version++
    }

    private class Log(val at: Long, val labels: Set<String>)
    private val logs = HashMap<String, Log>()
    /** Tanda dari perangkat lain: chapter yang tercatat habis dibaca di akun, dan yang terakhir dibuka. Diambil paling sering 5 menit sekali per komik. */
    suspend fun sync(src: String, id: String, all: List<KomikChapter>) {
        if (Supa.session == null || all.isEmpty()) return
        val k = "${Supa.session?.userId}|$src|$id"; val now = System.currentTimeMillis()
        val log = synchronized(logs) { logs[k] }?.takeIf { now - it.at < 5 * 60_000L } ?: run {
            fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
            val rows = runCatching { Supa.rest("read_log?select=chapter&source=eq.${enc(src)}&comic_id=eq.${enc(id)}&limit=3000") as? JsonArray }.getOrNull() ?: return
            Log(now, rows.mapNotNullTo(HashSet()) { (it as? JsonObject)?.get("chapter")?.str()?.takeIf { c -> c.isNotEmpty() } }).also { synchronized(logs) { if (logs.size > 60) logs.clear(); logs[k] = it } }
        }
        importAll(mapOf("$src|$id" to KomikLast.read(all, log.labels) + listOfNotNull(KomikReader.last(src, id, all)?.id)))
    }

    /** Ekspor seluruh penanda chapter terbaca di HP ("src|id" -> daftar chapterId) untuk backup. */
    fun exportAll(): Map<String, List<String>> {
        val out = LinkedHashMap<String, List<String>>()
        for ((k, v) in Supa.prefs().all) {
            if (!k.startsWith("nk_rc:")) continue
            val ids = (v as? String)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
            if (ids.isNotEmpty()) out[k.removePrefix("nk_rc:")] = ids
        }
        return out
    }

    /** Gabungkan penanda chapter terbaca dari backup ke HP tanpa menghapus yang sudah ada. */
    fun importAll(data: Map<String, List<String>>): Int {
        if (data.isEmpty()) return 0
        val ed = Supa.prefs().edit()
        var added = 0
        for ((pair, list) in data) {
            if ('|' !in pair || list.isEmpty()) continue
            val prefKey = "nk_rc:$pair"
            val existing = Supa.prefs().getString(prefKey, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
            val set = LinkedHashSet(existing)
            val before = set.size
            list.filter { it.isNotEmpty() }.forEach(set::add)
            if (set.size > before) {
                added += (set.size - before)
                ed.putString(prefKey, set.toList().takeLast(CAP).joinToString("\n"))
            }
        }
        if (added > 0) { ed.apply(); version++ }
        return added
    }
}
