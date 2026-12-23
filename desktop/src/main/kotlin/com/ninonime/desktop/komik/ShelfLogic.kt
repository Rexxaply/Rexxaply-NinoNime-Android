package com.ninonime.desktop.komik

import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLatest
import com.ninonime.app.data.komik.KomikLibItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.data.source.SearchFilter

/** Satu komik di Koleksi beserta chapter terbarunya. [unread] = jumlah chapter setelah yang terakhir dibaca. */
class ShelfItem(val item: KomikLibItem, val latest: KomikLatest?, val read: String?, val unread: Int)

object ShelfLogic {
    val sorts = listOf("update" to "New Update", "read" to "Terakhir dibaca", "added" to "Terakhir ditambah", "az" to "Judul A–Z", "za" to "Judul Z–A")

    /** Selisih nomor chapter; 0 bila salah satunya bukan angka. */
    fun unread(latest: String?, read: String?): Int {
        val a = latest?.trim()?.toDoubleOrNull() ?: return 0; val b = read?.trim()?.toDoubleOrNull() ?: return 0
        return (a - b).let { if (it <= 0) 0 else kotlin.math.ceil(it).toInt() }
    }

    /** [shelf] null = semua rak. */
    fun rows(lib: List<KomikLibItem>, hist: List<KomikHistItem>, latest: Map<String, KomikLatest>, shelf: String?, sort: String, find: String): List<ShelfItem> {
        val seen = hist.associateBy { KomikLibrary.key(it.src, it.id) }
        val rows = SearchFilter.filter(find, lib.filter { shelf == null || it.shelf == shelf }, { it.title }).map { i ->
            val k = KomikLibrary.key(i.src, i.id); val r = seen[k]?.chapter
            ShelfItem(i, latest[k], r, unread(latest[k]?.ch, r))
        }
        return when (sort) {
            "read" -> rows.sortedByDescending { KomikTime.epochMs(seen[KomikLibrary.key(it.item.src, it.item.id)]?.readAt.orEmpty()) ?: 0L }
            "added" -> rows.sortedByDescending { it.item.addedAt }
            "az" -> rows.sortedBy { it.item.title.lowercase() }
            "za" -> rows.sortedByDescending { it.item.title.lowercase() }
            else -> rows.sortedWith(compareByDescending<ShelfItem> { it.latest?.at.orEmpty() }.thenByDescending { it.item.addedAt })
        }
    }
    fun shelves(lib: List<KomikLibItem>) = lib.map { it.shelf }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
}
