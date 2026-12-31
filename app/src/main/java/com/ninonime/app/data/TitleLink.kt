package com.ninonime.app.data

import com.ninonime.app.data.komik.ComicLink
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.stableId

/** Halaman Info yang dibagikan, sebelum dikirim ke server. [item] = slug komik atau nomor judul; [key] = kunci judul di sumbernya. */
data class TitleRef(val kind: String, val source: String, val item: String, val key: String = "")

/** Halaman Info yang ditunjuk tautan; isinya sudah diperiksa, aman langsung dibuka. */
sealed interface TitleTarget {
    data class Comic(val src: String, val id: String) : TitleTarget
    data class Watch(val id: Int, val category: ContentCategory, val source: String, val key: String, val title: String, val cover: String) : TitleTarget
}

/**
 * Tautan bagikan halaman Info (murni, uji TitleLinkTest): `https://ninokuu.id/i/<kode>` dan `ninonime://i/<kode>`. Kodenya 8–10 huruf/angka dan isinya
 * disimpan server ([TitleShare], supabase/nn-title-share.sql). Tautan chapter `/c/` punya aturan sendiri di [ComicLink] dan tidak berubah.
 *
 * Jawaban server tetap diperiksa di sini ([target]): 18+, `local`, dan sumber tak dikenal ditolak, dan nomor judul harus benar-benar milik kuncinya.
 */
object TitleLink {
    private const val SOON = "mal"               // sama dengan SRC_SOON
    private val HEAD = Regex("^(?:https://${Regex.escape(OwnDomain.HOST)}/i/|ninonime://i/)", RegexOption.IGNORE_CASE)
    private val CODE = Regex("^[A-Za-z0-9]{8,10}$")
    private val KINDS = mapOf("anime" to ContentCategory.ANIME, "donghua" to ContentCategory.DONGHUA, "drama" to ContentCategory.DRAMA)
    private val NAMES = mapOf("comic" to "Komik", "anime" to "Anime", "donghua" to "Donghua", "drama" to "Drama & Film")

    private fun owns(id: Int, key: String): Boolean {
        val hit = SourceRanges.of(id) ?: return false
        return key.isNotBlank() && key.toByteArray().size <= 1200 && key.none { it.isISOControl() || it in "<>\"" } &&
            stableId(SourceRanges.startOf(hit.sourceId) ?: return false, key, SourceRanges.spanOf(hit.sourceId)) == id
    }

    /** Anime, Donghua, atau Drama; null = tidak bisa dibagikan (18+, sumber tak dikenal, atau kunci judulnya belum diketahui). */
    fun watch(id: Int, category: ContentCategory, source: String, key: String): TitleRef? {
        val kind = KINDS.entries.firstOrNull { it.value == category }?.key ?: return null
        if (source == SOON) return TitleRef("anime", SOON, "$id").takeIf { kind == "anime" && id in 1 until SourceRanges.KISSKH }
        return TitleRef(kind, source, "$id", key).takeIf { SourceRanges.consistent(id, category, source) && owns(id, key) }
    }
    fun comic(src: String, id: String, sources: Set<String>): TitleRef? = ComicLink.comicSlug(src, id, sources)?.let { TitleRef("comic", src, it) }

    fun url(code: String?): String? = code?.takeIf { CODE.matches(it) }?.let { "${OwnDomain.SITE}/i/$it" }
    /** Teks yang dibagikan: judul dan jenisnya, lalu tautannya di baris kedua. */
    fun text(title: String, kind: String, url: String): String = listOf(listOf(title.trim(), NAMES[kind].orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "), url).filter { it.isNotEmpty() }.joinToString("\n")

    /** Apakah [url] memang tautan halaman Info (sah maupun rusak). */
    fun isLink(url: String?): Boolean = url != null && HEAD.containsMatchIn(url)
    fun code(url: String?): String? = url?.takeIf { it.length <= 300 }?.let { u -> HEAD.find(u)?.let { u.substring(it.range.last + 1).substringBefore('?').substringBefore('#').trimEnd('/', '.', ',', ')') } }?.takeIf { CODE.matches(it) }

    /** Pemeriksaan jawaban server; null = tidak boleh dibuka. */
    fun target(r: TitleRef, title: String, cover: String, sources: Set<String>): TitleTarget? {
        if (r.kind == "comic") return ComicLink.comicId(r.source, r.item, sources)?.let { TitleTarget.Comic(r.source, it) }
        val cat = KINDS[r.kind] ?: return null
        val id = r.item.takeIf { Regex("^[1-9][0-9]{0,9}$").matches(it) }?.toIntOrNull() ?: return null
        if (watch(id, cat, r.source, r.key) == null) return null
        return TitleTarget.Watch(id, cat, r.source, if (r.source == SOON) "" else r.key, title.filterNot { it.isISOControl() }.take(150), cover.takeIf { it.startsWith("https://") }.orEmpty())
    }
}
