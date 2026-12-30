package com.ninonime.app.data.komik

import com.ninonime.app.data.Supa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Kode pendek tautan chapter di server (supabase/nn-chapter-share.sql). Bentuk dan pemeriksaan tautannya di [ComicLink]. */
object ChapterShare {
    private const val WAIT_MS = 4_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val known = object : LinkedHashMap<ComicShare, String>(16, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<ComicShare, String>?) = size > 100
    }

    /**
     * Tautan untuk dibagikan: berkode pendek, atau bertoken bila server tidak menjawab dalam [WAIT_MS] (offline, gangguan, batas harian). Permintaannya
     * berjalan di cakupan sendiri, jadi jawaban yang terlambat tetap dipakai saat chapter itu dibagikan lagi. Dipanggil di thread utama.
     */
    suspend fun url(s: ComicShare): String? {
        known[s]?.let { return ComicLink.codeUrl(it) }
        val ask = scope.async {
            try {
                val code = (Supa.rpc("get_or_create_chapter_share", buildJsonObject {
                    put("p_source", s.src); put("p_comic_id", s.slug); put("p_chapter_num", s.num); put("p_chapter_id", s.chapterId)
                }) as? JsonPrimitive)?.contentOrNull
                ComicLink.codeUrl(code)?.also { known[s] = code!! }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
        return withTimeoutOrNull(WAIT_MS) { ask.await() } ?: ComicLink.tokenUrl(s)
    }

    /** Chapter di balik [code]; null = kodenya tidak ada atau isinya tidak boleh dibuka. Gangguan jaringan dilempar. */
    suspend fun open(code: String, sources: Set<String>): ComicTarget? {
        val o = Supa.rpc("get_chapter_share", buildJsonObject { put("p_code", code) }) as? JsonObject ?: return null
        fun t(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return ComicLink.target(ComicShare(t("source"), t("comic_id"), t("chapter_num"), t("chapter_id")), sources)
    }
}
