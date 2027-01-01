package com.ninonime.app.data

import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.stableId

/** Jenis judul yang boleh dibagikan (18+ tidak ada di sini), dan apakah sebuah nomor judul benar-benar milik sumber dan kuncinya. Murni, dipakai tautan bagikan dan kartu chat. */
object TitleKey {
    const val SOON = "mal"               // sama dengan SRC_SOON
    val KINDS = mapOf("anime" to ContentCategory.ANIME, "donghua" to ContentCategory.DONGHUA, "drama" to ContentCategory.DRAMA)
    fun kindOf(c: ContentCategory): String? = KINDS.entries.firstOrNull { it.value == c }?.key

    fun owns(id: Int, key: String): Boolean {
        val hit = SourceRanges.of(id) ?: return false
        return key.isNotBlank() && key.toByteArray().size <= 1200 && key.none { it.isISOControl() || it in "<>\"" } &&
            stableId(SourceRanges.startOf(hit.sourceId) ?: return false, key, SourceRanges.spanOf(hit.sourceId)) == id
    }
    fun ok(id: Int, category: ContentCategory, source: String, key: String): Boolean =
        if (source == SOON) category == ContentCategory.ANIME && id in 1 until SourceRanges.KISSKH else kindOf(category) != null && SourceRanges.consistent(id, category, source) && owns(id, key)
}
