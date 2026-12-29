package com.ninonime.app.ui.komik

import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReader

/**
 * Menentukan chapter yang dibuka tombol "Lanjut baca": chapter terakhir di riwayat akun (nomor chapter dicocokkan ke daftar chapter),
 * atau chapter terakhir yang dibuka di HP ini; kalau belum pernah membaca, chapter pertama. Halaman terakhir dari riwayat ikut dipulihkan.
 * Mendukung navigasi instan: metadata (judul, chapter, halaman) diteruskan lewat [stage]/[consume] sehingga [KomikReaderScreen]
 * langsung terbuka seketika tanpa menunggu fetch detail di Beranda.
 */
object KomikResume {
    const val AUTO = "__resume__"

    data class Pending(val src: String, val id: String, val title: String, val chapterLabel: String, val page: Int, val link: com.ninonime.app.data.komik.ChapterRef? = null)

    @Volatile private var pending: Pending? = null
    private val titleHints = HashMap<String, String>()

    fun hintTitle(src: String, id: String, title: String) {
        if (title.isNotBlank()) titleHints["$src|$id"] = title
    }

    /** Simpan metadata resume & kembalikan chapterId instan (dari cache/lokal bila ada, atau [AUTO] untuk diselesaikan di Reader). */
    fun stage(src: String, id: String, chapterLabel: String, page: Int, title: String = ""): String {
        // Berkas unduhan/CBZ lokal: `chapterLabel` sudah berupa path/URI file target — JANGAN kembalikan AUTO ("__resume__")!
        if (src == com.ninonime.app.data.komik.KomikDownloads.LOCAL_SRC) {
            val savedItem = com.ninonime.app.data.komik.KomikDownloads.findSaved(id, chapterLabel)
            val resolvedTitle = title.ifBlank { savedItem?.title.orEmpty() }
            val cleanCh = savedItem?.files?.firstOrNull { it.pathOrUri == chapterLabel }?.ch?.takeIf { it.isNotBlank() }
                ?: com.ninonime.app.data.komik.KomikStorageLogic.cleanDisplayChapter(chapterLabel)
            pending = Pending(src, id, resolvedTitle, cleanCh, page)
            return chapterLabel.ifBlank { savedItem?.files?.firstOrNull()?.pathOrUri ?: AUTO }
        }
        // Sumber 18+ Ninokuu (terisolasi dari riwayat/cache reguler)
        if (src == com.ninonime.app.data.komik.DoujindesuSource.SOURCE_ID) {
            val cached = com.ninonime.app.data.komik.DoujindesuSource.cachedDetail(id)
            val resolvedTitle = title.ifBlank { cached?.title.orEmpty() }
            val chLabel = cached?.chapters?.firstOrNull { it.id == chapterLabel }?.number.orEmpty()
            pending = Pending(src, id, resolvedTitle, chLabel, page)
            return chapterLabel.ifBlank { cached?.chapters?.lastOrNull()?.id ?: AUTO }
        }
        val resolvedTitle = title.ifBlank {
            titleHints["$src|$id"]
                ?: KomikCache.detail(src, id)?.title
                ?: KomikLibrary.hist.firstOrNull { it.src == src && it.id == id }?.title
                ?: KomikLibrary.lib.firstOrNull { it.src == src && it.id == id }?.title
                ?: ""
        }
        pending = Pending(src, id, resolvedTitle, chapterLabel, page)
        val cached = KomikCache.detail(src, id)
        if (cached != null) {
            return resolveFromDetail(src, id, cached, chapterLabel, page) ?: AUTO
        }
        // bila chapterLabel kosong dan ada chapterId terakhir di HP, langsung pakai; bila chapterLabel ada, biarkan Reader mencocokkan agar akurat
        if (chapterLabel.isBlank()) {
            KomikReader.lastChapterId(src, id)?.let { return it }
        }
        return AUTO
    }

    /**
     * Tautan chapter: Reader dibuka dengan [AUTO] lalu mencari tepat chapter itu di daftar chapternya. Beda dengan [stage], tidak pernah jatuh ke
     * chapter lain (terakhir dibaca atau pertama) bila chapternya tidak ada.
     */
    fun stageLink(t: com.ninonime.app.data.komik.ComicTarget): String {
        val title = titleHints["${t.src}|${t.id}"] ?: KomikCache.detail(t.src, t.id)?.title.orEmpty()
        pending = Pending(t.src, t.id, title, t.chapter.label, 1, t.chapter)
        return AUTO
    }

    fun consume(src: String, id: String): Pending? {
        val p = pending
        return if (p != null && p.src == src && p.id == id) {
            pending = null
            p
        } else null
    }

    fun resolveFromDetail(src: String, id: String, d: KomikDetail?, chapterLabel: String, page: Int): String? {
        val chs = d?.chapters.orEmpty()
        val byLabel = if (chapterLabel.isNotEmpty()) chs.firstOrNull { it.ch == chapterLabel } else null
        val local = KomikReader.lastChapterId(src, id)?.takeIf { l -> chs.isEmpty() || chs.any { it.id == l } }
        val cid = byLabel?.id ?: local ?: chs.lastOrNull()?.id ?: return null
        // halaman terakhir di akun didahulukan (mis. diteruskan di PC); selain itu yang dibawa kartunya bila di HP ini belum tercatat
        chs.firstOrNull { it.id == cid }?.let { KomikReader.adopt(src, id, it) }
        if (byLabel != null && page > 1 && KomikReader.readPos(src, id, cid) <= 1) KomikReader.savePos(src, id, cid, page, Int.MAX_VALUE)
        return cid
    }

    suspend fun target(src: String, id: String, chapterLabel: String, page: Int): String? {
        val d = KomikCache.detail(src, id) ?: runCatching { KomikApi.detail(src, id).also { KomikCache.putDetail(src, id, it) } }.getOrNull()
        return resolveFromDetail(src, id, d, chapterLabel, page)
    }
}
