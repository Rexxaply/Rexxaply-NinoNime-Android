package com.ninonime.app.data.source.samehadaku

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

/**
 * Logika murni (Jsoup + Kotlin, tanpa API Android) untuk daftar/cari Samehadaku: deteksi cuplikan landscape dan penentuan "masih ada halaman berikutnya".
 * Dipisah dari [SamehadakuSource] supaya bisa diuji di JVM.
 */
internal object SearchLogic {
    /** Halaman dengan kartu kurang dari ini dianggap halaman TERAKHIR (halaman normal Samehadaku berisi puluhan kartu). */
    const val MIN_FULL_PAGE = 6

    private val WP_SIZE_RE = Regex("""-(\d{2,4})x(\d{2,4})\.(?:jpe?g|png|webp|gif)(?:\?.*)?$""", RegexOption.IGNORE_CASE)
    private val PAGE_OF_RE = Regex("""Page\s+(\d+)\s+of\s+(\d+)""", RegexOption.IGNORE_CASE)
    private val PAGE_NUM_RE = Regex("""/page/(\d+)|[?&]paged?=(\d+)""", RegexOption.IGNORE_CASE)

    /**
     * Gambar WordPress ber-akhiran ukuran `-300x170.jpg` yang lebarnya jelas melebihi tinggi = cuplikan (thumbnail) EPISODE 16:9,
     * bukan poster vertikal seri. Poster vertikal ber-akhiran mis. `-100x150`, `-215x300`, `-106x150`.
     */
    fun isLandscapeThumb(url: String): Boolean {
        val m = WP_SIZE_RE.find(url.trim()) ?: return false
        val w = m.groupValues[1].toIntOrNull() ?: return false
        val h = m.groupValues[2].toIntOrNull() ?: return false
        return h > 0 && w.toDouble() / h >= 1.25
    }

    /**
     * Masih ada halaman berikutnya? [cardCount] = jumlah kartu SEBELUM penyaringan jenis di aplikasi; [page] = halaman yang sedang dibaca.
     * Urutan: (1) kartu < [MIN_FULL_PAGE] -> habis; (2) "Page X of Y" menentukan; (3) tautan "berikutnya" harus sungguhan: bukan
     * `disabled` / `aria-disabled`, href bukan kosong / `#` / `javascript:`, dan nomor halamannya (`/page/N/`, `?paged=N`) lebih besar dari halaman sekarang.
     * Tema ini bisa menggambar panah berikutnya yang mati pada halaman tunggal; dulu hanya keberadaan elemennya yang dicek, sehingga
     * hasil pencarian yang cuma 3 kartu masih menampilkan "Muat lagi".
     */
    fun hasNext(doc: Document, cardCount: Int = Int.MAX_VALUE, page: Int = 0): Boolean {
        if (cardCount < MIN_FULL_PAGE) return false
        val pag = doc.selectFirst("div.pagination")
        PAGE_OF_RE.find(pag?.text().orEmpty())?.let { return it.groupValues[1].toInt() < it.groupValues[2].toInt() }
        val next = pag?.selectFirst("a.arrow_pag:has(#nextpagination), a.next")
            ?: doc.selectFirst("a.next.page-numbers, .hpage a.r, .nav-links a.next") ?: return false
        return realNext(next, page)
    }

    private fun realNext(a: Element, page: Int): Boolean {
        val dead = listOf(a, a.parent()).any { e -> e != null && (e.hasClass("disabled") || e.attr("aria-disabled").equals("true", true)) }
        if (dead) return false
        val href = a.attr("href").trim()
        if (href.isEmpty() || href == "#" || href.lowercase(Locale.ROOT).startsWith("javascript")) return false
        val n = PAGE_NUM_RE.find(href)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] }.toIntOrNull() }
        return n == null || page <= 0 || n > page
    }
}
