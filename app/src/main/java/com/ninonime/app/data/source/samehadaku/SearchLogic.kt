package com.ninonime.app.data.source.samehadaku

import com.ninonime.app.data.source.TitleNorm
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

    // ------------------------------------------------------------------ Deduplikasi judul & entri 404

    private val EP_TAIL_RE = Regex("""-episode-\d+.*$""", RegexOption.IGNORE_CASE)
    /** Awalan slug postingan yang bukan bagian slug seri (mis. `/list-episode-kono-subarashii-...-episode-12/`). */
    private val POST_PREFIX_RE = Regex("""^(?:list-episode-|nonton-)""", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_RE = Regex("""[^\p{L}\p{N}]+""")

    /**
     * Path seri `/anime/{slug}/` dari tautan EPISODE / BATCH: hanya segmen path TERAKHIR yang dipakai, jadi
     * `/batch/sasaki-to-pii-chan-episode-1-12-batch/` -> `/anime/sasaki-to-pii-chan/` (dulu menjadi `/anime/batch/sasaki-to-pii-chan/` = 404);
     * awalan `list-episode-` dibuang. Hasilnya tetap TEBAKAN (slug postingan bisa berbeda dari slug seri, mis. `balanceunlimited` vs
     * `balance-unlimited`): lihat [cardPath] dan [PathIndex].
     * Kosong bila slug tidak bisa diturunkan.
     */
    fun seriesPathFromEpisodeHref(href: String): String {
        val path = href.trim().substringBefore('#').substringBefore('?').replace(Regex("^(?:https?:)?//[^/]+", RegexOption.IGNORE_CASE), "")
        val last = path.trim('/').substringAfterLast('/')
        val slug = last.replace(POST_PREFIX_RE, "").replace(EP_TAIL_RE, "").trim('-')
        return if (slug.isEmpty() || slug.contains("..")) "" else "/anime/$slug/"
    }

    /** Kunci judul untuk membandingkan: huruf kecil, tanpa tanda baca/tanda hubung/spasi ganda ("Sasaki to Pii-chan" == "sasaki to pii  chan"). */
    fun titleKey(title: String): String =
        java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT).replace(NON_ALNUM_RE, "")

    /**
     * Buang judul kembar (kunci [titleKey] sama) dan entri yang sudah terbukti 404 ([isDead] atas [keyOf]). Dari tiap grup dipilih entri
     * terbaik: bukan 404, lalu [rank] tertinggi (mis. poster vertikal, jumlah episode, skor); sisanya urutan pertama. Urutan hasil = urutan
     * kemunculan grup. Judul kosong tidak digabung. Bila SEMUA entri satu grup terbukti 404, grup itu dibuang.
     */
    fun <T> dedupeByTitle(items: List<T>, titleOf: (T) -> String, keyOf: (T) -> String, rank: (T) -> Int, isDead: (String) -> Boolean): List<T> {
        val order = LinkedHashMap<String, MutableList<T>>()
        var uniq = 0
        for (it in items) {
            if (isDead(keyOf(it))) continue
            val k = titleKey(titleOf(it)).ifEmpty { "\u0000${uniq++}" }
            order.getOrPut(k) { ArrayList() } += it
        }
        return order.values.map { g -> g.withIndex().maxWithOrNull(compareBy({ rank(it.value) }, { -it.index }))!!.value }
    }

    // ------------------------------------------------------------------ Kartu hasil cari: path seri, judul, peringkat

    private val TITLE_PREFIX_RE = Regex("""^\s*Nonton\s+(?:Anime\s+)?""", RegexOption.IGNORE_CASE)
    private val TITLE_TAIL_RE = Regex("""\s*(?:Subtitle\s+Indonesia|Sub\s*Indo|Sub\s*Indonesia)\s*$""", RegexOption.IGNORE_CASE)
    private val TITLE_EP_TAIL_RE = Regex("""\s+Episode\s+\d+.*$""", RegexOption.IGNORE_CASE)

    /** Judul seri dari judul kartu/halaman: tanpa "Nonton (Anime)", "Subtitle Indonesia", dan ekor "Episode N ..." / "[BATCH]". */
    fun cleanTitle(raw: String): String = raw
        .replace(TITLE_PREFIX_RE, "").replace(TITLE_TAIL_RE, "").replace(TITLE_EP_TAIL_RE, "").trim()

    /** Path seri `/anime/<slug>/` dari URL yang memuat `/anime/`; "" bila bukan halaman seri. */
    fun seriesPathOfHref(raw: String): String {
        val clean = raw.trim()
        if (!clean.contains("/anime/", true)) return ""
        val slug = clean.substringAfter("/anime/").substringBefore('/').substringBefore('?').substringBefore('#').trim('/')
        return if (slug.isEmpty() || slug.contains("..")) "" else "/anime/$slug/"
    }

    /** Path relatif aman (`/a/b/`) dari URL postingan; "" bila kosong / mencurigakan. Dipakai sebagai cadangan detail di host sumber sendiri. */
    fun postPath(href: String): String {
        val p = href.trim().substringBefore('#').substringBefore('?').replace(Regex("^(?:https?:)?//[^/]+", RegexOption.IGNORE_CASE), "")
        if (!p.startsWith("/") || p.contains("..") || p.contains("//") || p.length > 300) return ""
        return if (p.endsWith("/")) p else "$p/"
    }

    /** Path seri satu kartu. [origin] kosong = dari tautan `/anime/` asli; selain itu = path postingan episode/batch yang menjadi dasar TEBAKAN [path]. */
    class CardPath(val path: String, val origin: String) { val guessed get() = origin.isNotEmpty() }

    /**
     * Kartu `.animepost` hasil cari `/?s=` bisa berupa kartu SERI (tautan `/anime/<slug>/`) atau POSTINGAN episode/batch (tanpa tautan seri).
     * Untuk postingan, path seri hanya bisa ditebak dari slug postingan ([seriesPathFromEpisodeHref]); asal postingannya dicatat supaya detail
     * bisa dipulihkan lewat tautan seri di halaman postingan bila tebakan ternyata 404. Rilisan BD juga berupa postingan, tetapi alamatnya
     * tanpa "-episode-" (`/jujutsu-kaisen-0-bd/`): lihat [bdPost].
     */
    fun cardPath(el: Element): CardPath? {
        val link = el.selectFirst("h2 a[href*=/anime/], .title a[href*=/anime/], a[href*=/anime/]")
        seriesPathOfHref(link?.attr("href").orEmpty()).takeIf { it.isNotEmpty() }?.let { return CardPath(it, "") }
        val ep = el.selectFirst("div.thumb a[href], a[href*=-episode-]")?.attr("href").orEmpty().ifEmpty { bdPost(el) }
        if (ep.isEmpty()) return null
        val guess = seriesPathFromEpisodeHref(ep).ifEmpty { return null }
        return CardPath(guess, postPath(ep))
    }

    /** Tautan postingan rilisan BD (kartu yang judulnya memuat BD / Blu-ray); "" untuk postingan lain, yang memang bukan kartu anime. */
    private fun bdPost(el: Element): String {
        val h = el.selectFirst("h2") ?: return ""
        if (!TitleNorm.isBd(h.text())) return ""
        return (h.selectFirst("a[href]") ?: h.closest("a[href]"))?.attr("href").orEmpty()
    }

    /**
     * Tautan seri di halaman postingan episode/batch: breadcrumb (`ol li`), tombol "All Episode" (`.naveps`), "Tonton Episode Lainnya",
     * info batch (`.infox`) — bukan rekomendasi di sidebar. Cadangan: tautan `/anime/` pertama.
     */
    fun seriesLinkOf(doc: Document): String {
        val sel = ".widget_senction ol li a[href*=/anime/], ol li a[href*=/anime/], .naveps a[href*=/anime/], .nvs a[href*=/anime/], " +
            ".all-eps-btn a[href*=/anime/], .infox a[href*=/anime/], .areainfo a[href*=/anime/]"
        return (doc.select(sel) + doc.select("a[href*=/anime/]")).asSequence().map { seriesPathOfHref(it.attr("href")) }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    /**
     * Nilai "kesehatan" kartu untuk memilih satu dari judul kembar: poster vertikal +4, jumlah episode +2, skor +1; path batch -8,
     * path TEBAKAN (dari postingan, belum terbukti seri asli) -6, path terbukti 404 -100.
     */
    fun health(cover: String, eps: Int?, score: Double?, key: String, guessed: Boolean, dead: Boolean): Int =
        (if (cover.isNotBlank() && !isLandscapeThumb(cover)) 4 else 0) + (if (eps != null) 2 else 0) + (if (score != null) 1 else 0) +
            (if (key.startsWith("/anime/batch/")) -8 else 0) + (if (guessed) -6 else 0) + (if (dead) -100 else 0)

    /**
     * Gabungkan halaman baru [fresh] ke daftar [old] LINTAS halaman: id yang sudah ada dilewati; judul kembar ([titleKey] sama) tidak
     * ditambahkan — bila kartu baru lebih sehat ([rank] lebih tinggi), ia MENGGANTIKAN kartu lama di posisinya (urutan tetap). Judul kosong
     * tidak digabung.
     */
    fun <T> mergePages(old: List<T>, fresh: List<T>, titleOf: (T) -> String, idOf: (T) -> Any, rank: (T) -> Int): List<T> {
        val out = old.toMutableList()
        val byTitle = HashMap<String, Int>()
        val ids = HashSet<Any>()
        old.forEachIndexed { i, a -> ids += idOf(a!!); titleKey(titleOf(a)).takeIf { it.isNotEmpty() }?.let { byTitle.putIfAbsent(it, i) } }
        for (a in fresh) {
            if (!ids.add(idOf(a!!))) continue
            val k = titleKey(titleOf(a))
            val j = if (k.isEmpty()) null else byTitle[k]
            when {
                j == null -> { if (k.isNotEmpty()) byTitle[k] = out.size; out += a }
                rank(a) > rank(out[j]) -> out[j] = a
            }
        }
        return out
    }

    /**
     * Indeks path kartu (memori, dibatasi, aman lintas thread): path yang terbukti seri asli, asal postingan dari path TEBAKAN, dan alias
     * tebakan -> path seri asli (diketahui setelah detail dipulihkan lewat halaman postingan).
     */
    class PathIndex(private val max: Int = 600) {
        private fun <V> lru() = object : LinkedHashMap<String, V>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean = size > max
        }
        private val real = lru<Boolean>()
        private val origin = lru<String>()
        private val alias = lru<String>()
        @Synchronized fun note(c: CardPath) { if (c.guessed) { if (c.origin.isNotEmpty()) origin[c.path] = c.origin } else real[c.path] = true }
        @Synchronized fun isGuess(path: String): Boolean = real[path] == null && (origin.containsKey(path) || alias.containsKey(path))
        @Synchronized fun originOf(path: String): String = origin[path].orEmpty()
        @Synchronized fun setAlias(guess: String, series: String) { if (guess != series && series.isNotEmpty()) { alias[guess] = series; real[series] = true } }
        @Synchronized fun aliasOf(path: String): String = alias[path].orEmpty()
        @get:Synchronized val size: Int get() = maxOf(real.size, origin.size, alias.size)
    }

    /** Cache memori ringan untuk path seri yang terbukti HTTP 404 (dibatasi [max] entri; yang terlama dibuang). Aman dipakai lintas thread. */
    class DeadSet(private val max: Int = 300) {
        private val set = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
        fun add(key: String) { if (key.isBlank()) return; synchronized(set) { set.remove(key); set.add(key); while (set.size > max) set.remove(set.first()) } }
        fun contains(key: String): Boolean = set.contains(key)
        fun remove(key: String) { set.remove(key) }
        val size: Int get() = set.size
    }
}
