package com.ninonime.app.data.komik

import com.ninonime.app.data.Supa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Halaman satu chapter: [ref] = Referer untuk gambar, [images] = alamat gambar berurutan. */
data class KomikPageSet(val ref: String, val images: List<String>)

/**
 * Data pembaca chapter: daftar halaman (ingatan 30 menit, maks 12 chapter), posisi halaman per chapter (di HP),
 * riwayat baca ke akun (dikirim paling sering 1× per 20 detik + saat keluar, seperti Ninokuu web) dan EXP baca.
 */
object KomikReader {
    private class Memo(val at: Long, val v: KomikPageSet)
    private val memo = LinkedHashMap<String, Memo>()

    suspend fun pages(src: String, chapterId: String, force: Boolean = false): KomikPageSet {
        val k = "$src|$chapterId"
        if (!force) synchronized(memo) { memo[k] }?.let { if (System.currentTimeMillis() - it.at < 30 * 60_000L) return it.v }
        val v = KomikApi.pages(src, chapterId)
        synchronized(memo) { memo[k] = Memo(System.currentTimeMillis(), v); if (memo.size > 12) memo.remove(memo.keys.first()) }
        return v
    }

    // ---- posisi halaman per chapter (di HP) ----
    private fun posKey(src: String, id: String, ch: String) = "nk_pos:$src|$id|$ch"
    fun readPos(src: String, id: String, ch: String): Int = Supa.prefs().getInt(posKey(src, id, ch), 1)
    fun savePos(src: String, id: String, ch: String, page: Int, total: Int) {
        val e = Supa.prefs().edit()
        if (page > 1 && page < total) e.putInt(posKey(src, id, ch), page) else e.remove(posKey(src, id, ch))
        e.apply()
    }

    // ---- jumlah halaman chapter terakhir per komik (server riwayat tidak menyimpannya) → bilah progres Lanjut baca & Riwayat ----
    private fun totKey(src: String, id: String) = "nk_tot:$src|$id"
    private fun chKey(label: String) = label.take(40).ifEmpty { "-" }
    fun saveTotal(src: String, id: String, chapterLabel: String, total: Int) {
        if (total <= 0) return
        val v = chKey(chapterLabel) + "\u0001" + total
        if (Supa.prefs().getString(totKey(src, id), null) != v) Supa.prefs().edit().putString(totKey(src, id), v).apply()
    }
    /** Posisi halaman dalam chapter (0..1), atau null kalau jumlah halaman chapter itu belum tercatat di HP ini. */
    fun pageFrac(src: String, id: String, chapterLabel: String, page: Int): Float? {
        val v = Supa.prefs().getString(totKey(src, id), null) ?: return null
        val cut = v.lastIndexOf('\u0001'); if (cut < 0) return null
        if (v.substring(0, cut) != chKey(chapterLabel)) return null
        val tot = v.substring(cut + 1).toIntOrNull()?.takeIf { it > 0 } ?: return null
        return (page.toFloat() / tot).coerceIn(.04f, 1f)
    }

    /** chapter_id terakhir dibuka per komik (di HP; tabel history akun hanya menyimpan nomor chapter). */
    fun lastChapterId(src: String, id: String): String? = Supa.prefs().getString("nk_last:$src|$id", null)?.takeIf { it.isNotEmpty() }?.let { if (src == "kiryuu") KiryuuParser.canon(it) else it }
    fun setLastChapterId(src: String, id: String, ch: String) { Supa.prefs().edit().putString("nk_last:$src|$id", ch).apply() }

    /** Riwayat akun lebih baru daripada catatan perangkat ini (mis. chapter-nya diteruskan di PC): halamannya diikuti. */
    fun adopt(src: String, id: String, c: KomikChapter) {
        if (Supa.session == null) return
        val h = KomikLibrary.hist.firstOrNull { it.src == src && it.id == id && it.chapter == KomikLast.label(c) } ?: return
        if ((pageFrac(src, id, h.chapter, h.page) ?: 0f) >= 1f) return      // sudah dibaca sampai habis: mulai lagi dari awal
        savePos(src, id, c.id, h.page, Int.MAX_VALUE)
    }
    /** Chapter terakhir di antara [all], menurut riwayat akun lalu catatan perangkat ini. */
    fun last(src: String, id: String, all: List<KomikChapter>): KomikChapter? =
        KomikLast.chapter(all, if (Supa.session == null && lastChapterId(src, id) != null) "" else KomikLibrary.hist.firstOrNull { it.src == src && it.id == id }?.chapter.orEmpty(), lastChapterId(src, id))

    // ---- riwayat baca ke akun ----
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: KomikHistItem? = null
    private var timer: Job? = null

    /** Catat posisi baca. Tersimpan di daftar lokal seketika; dikirim ke akun paling sering 1× per 20 detik. */
    fun noteRead(src: String, id: String, title: String, cover: String, chapterLabel: String, page: Int) {
        if (Supa.session == null) return
        val h = KomikHistItem(src, id, title, cover, chapterLabel.take(40).ifEmpty { "-" }, page.coerceIn(1, 10000), java.time.Instant.now().toString())
        KomikLibrary.putHist(h)
        synchronized(this) {
            pending = h
            if (timer == null) timer = scope.launch { delay(20_000); flush() }
        }
    }

    /** Kirim sekarang (keluar dari pembaca / aplikasi ke latar belakang). */
    fun flush() { scope.launch { flushWait() } }
    suspend fun flushWait() {
        val h = synchronized(this) { timer?.cancel(); timer = null; pending.also { pending = null } } ?: return
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                Supa.upsert("history", buildJsonObject {
                    put("source", h.src); put("comic_id", h.id); put("title", h.title.take(300)); put("cover", h.cover.take(1000))
                    put("chapter", h.chapter); put("page", h.page); put("read_at", h.readAt)
                }, "user_id,source,comic_id")
            } catch (_: Exception) {
                // sedang tidak ada internet: dikirim lagi lewat pengiriman berikutnya, kecuali sudah lama (perangkat lain mungkin lebih baru)
                if (System.currentTimeMillis() - (KomikTime.epochMs(h.readAt) ?: 0L) < 10 * 60_000L) synchronized(this@KomikReader) { if (pending == null) pending = h }
            }
        }
    }

    /** EXP baca: baris log per chapter (server memberi EXP sekali per chapter, abaikan duplikat). */
    suspend fun award(src: String, id: String, chapter: String) {
        if (Supa.session == null || chapter.isEmpty()) return
        runCatching {
            Supa.upsert("read_log", buildJsonObject { put("source", src); put("comic_id", id); put("chapter", chapter.take(40)) }, "user_id,source,comic_id,chapter", ignoreDuplicates = true)
        }
    }
}
