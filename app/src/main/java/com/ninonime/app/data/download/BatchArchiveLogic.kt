package com.ninonime.app.data.download

import java.io.File

/**
 * Logika murni (tanpa API Android, diuji di `jvm-tests`) untuk Batch Offline:
 * - memilih satu hoster yang berhasil untuk tiap blok batch; hoster cadangan di blok yang sama
 *   hanya dicoba bila hoster sebelumnya gagal;
 * - menentukan status "sudah terunduh" untuk chip batch, terkunci sampai berkas offline dihapus.
 */
object BatchArchiveLogic {
    /**
     * Kelompokkan kandidat per [blockOf] lalu per [hosterOf]. Dalam tiap blok, hoster diurutkan menurut
     * [rankOf] dan [attempt] dipanggil untuk seluruh berkas milik satu hoster. Bila [attempt] mengembalikan
     * nilai non-null (berhasil), hoster lain di blok yang sama tidak dicoba sama sekali.
     */
    suspend fun <T, R : Any> firstSuccessPerBlock(
        candidates: List<T>,
        blockOf: (T) -> Int,
        hosterOf: (T) -> String,
        rankOf: (String) -> Int,
        attempt: suspend (List<T>) -> R?,
    ): List<Pair<Int, R>> {
        val out = ArrayList<Pair<Int, R>>()
        for ((block, list) in candidates.groupBy(blockOf).toSortedMap()) {
            val byHoster = LinkedHashMap<String, MutableList<T>>()
            for (c in list) byHoster.getOrPut(hosterOf(c)) { ArrayList() } += c
            for ((_, group) in byHoster.entries.sortedBy { rankOf(it.key) }) {
                val result = attempt(group)
                if (result != null) {
                    out += block to result
                    break
                }
            }
        }
        return out
    }
}

/** Pemeriksaan status offline Batch (murni, tanpa API Android); [exists] bisa diganti di unit test. */
object BatchOfflineState {
    const val BATCH_SERVER = "Batch"

    data class Saved(val resolution: String, val server: String, val path: String)

    fun isVideoDownloaded(
        quality: String,
        saved: List<Saved>,
        exists: (String) -> Boolean = { File(it).exists() },
    ): Boolean {
        val q = quality.trim()
        if (q.isEmpty()) return false
        return saved.any {
            it.resolution.trim().equals(q, true) &&
                it.server.trim().equals(BATCH_SERVER, true) &&
                exists(it.path)
        }
    }

    fun isSubtitleDownloaded(
        subtitleFiles: List<String>,
        exists: (String) -> Boolean = { File(it).exists() },
    ): Boolean = subtitleFiles.any { exists(it) }

    fun isDownloaded(
        quality: String,
        saved: List<Saved>,
        subtitleFiles: List<String>,
        exists: (String) -> Boolean = { File(it).exists() },
    ): Boolean = if (ArchiveExtract.looksLikeSubtitleQuality(quality)) {
        isSubtitleDownloaded(subtitleFiles, exists)
    } else {
        isVideoDownloaded(quality, saved, exists)
    }

    /** Unduhan baru hanya boleh dimulai bila tidak sedang berjalan dan belum tersimpan offline. */
    fun canStart(active: Boolean, downloaded: Boolean): Boolean = !active && !downloaded
}
