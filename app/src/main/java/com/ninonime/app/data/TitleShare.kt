package com.ninonime.app.data

import com.ninonime.app.data.komik.KOMIK_OPEN_IDS
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.source.SourceRegistry
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Kode pendek halaman Info di server (supabase/nn-title-share.sql). Bentuk dan pemeriksaan tautannya di [TitleLink]. */
object TitleShare {
    private val known = HashMap<TitleRef, String>()

    fun of(a: Anime): TitleRef? = TitleLink.watch(a.id, a.category, a.sourceId, if (a.sourceId == SRC_SOON) "" else SourceRegistry.keyOf(a))
    fun ofComic(src: String, id: String): TitleRef? = TitleLink.comic(src, id, KOMIK_OPEN_IDS)

    /** Tautan halaman ini, siap dibagikan. Pesan penolakan server (batas harian, butuh keypass) dilempar apa adanya sebagai [ApiError]. */
    suspend fun url(r: TitleRef, title: String, cover: String): String {
        val code = known[r] ?: (Supa.rpc("get_or_create_title_share", buildJsonObject {
            put("p_kind", r.kind); put("p_source", r.source); put("p_item", r.item); put("p_key", r.key)
            put("p_title", title.take(300)); put("p_cover", KomikImg.direct(cover).takeIf { it.length <= 1000 }.orEmpty())
        }) as? JsonPrimitive)?.contentOrNull
        return TitleLink.url(code)?.also { known[r] = code!! } ?: throw ApiError("Tautan belum bisa dibuat. Coba lagi.")
    }

    /** Halaman di balik [code]; null = kodenya tidak ada atau isinya tidak boleh dibuka. Gangguan jaringan dilempar. */
    suspend fun open(code: String): TitleTarget? {
        val o = Supa.rpc("get_title_share", buildJsonObject { put("p_code", code) }) as? JsonObject ?: return null
        fun t(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return TitleLink.target(TitleRef(t("kind"), t("source"), t("item"), t("key")), t("title"), t("cover"), KOMIK_OPEN_IDS)
    }
}
