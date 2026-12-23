package com.ninonime.desktop.komik

import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPageList
import com.ninonime.app.data.source.SearchFilter
import kotlinx.coroutines.CancellationException

/**
 * Pencarian judul: hanya yang memuat SEMUA kata yang ditulis. Beberapa sumber menjawab longgar (cukup satu kata) dan mengurutkannya menurut
 * waktu, sehingga judul yang benar bisa ada di halaman berikutnya; di sini beberapa halaman diperiksa sekaligus sampai hasilnya cukup.
 */
class ComicSearch(private val q: ComicQuery, private val raw: suspend (Int) -> KomikPageList = { p -> KomikApi.browse(q.src, q.q.trim(), q.type, q.status, q.sort, p, 24, q.genres, strict = false) }) {
    private var at = 0

    fun list() = ComicList { load() }

    internal suspend fun load(): KomikPageList {
        val out = ArrayList<KomikItem>(); var more = true; var empty = 0
        for (i in 0 until PAGES) {
            val r = try { raw(at + 1) } catch (e: CancellationException) { throw e } catch (e: Exception) { if (out.isEmpty()) throw e else return KomikPageList(rank(out), true) }
            at++
            val hits = SearchFilter.filter(q.q, r.items.filter { q.type.isEmpty() || it.type.isEmpty() || it.type.equals(q.type, true) }, { it.title }, { listOf(it.alt, SearchFilter.slugText(it.id)) })
            out += hits; empty = if (hits.isEmpty()) empty + 1 else 0
            more = r.hasNext && r.items.isNotEmpty()
            // dua halaman berturut-turut tanpa satu pun yang cocok sesudah ada hasil: sisanya hanya jawaban longgar
            if (!more || out.size >= ENOUGH || out.isNotEmpty() && empty >= 2) break
        }
        return KomikPageList(rank(out), more && empty == 0)
    }

    private fun rank(l: List<KomikItem>) = SearchFilter.filter(q.q, l.distinctBy { it.id }, { it.title }, { listOf(it.alt, SearchFilter.slugText(it.id)) })

    companion object { private const val PAGES = 4; private const val ENOUGH = 18 }
}
