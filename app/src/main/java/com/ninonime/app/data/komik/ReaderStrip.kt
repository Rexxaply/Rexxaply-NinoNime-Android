package com.ninonime.app.data.komik

/** Satu chapter yang sudah masuk ke gulungan baca. [id] = id chapter di sumbernya, [set] = gambar-gambarnya. */
data class StripPart(val id: String, val set: KomikPageSet) { val total: Int get() = set.images.size }

private const val DIVIDER = "#batas"

/** Satu baris di gulungan. [key] tetap untuk isi yang sama, jadi posisi gulir tidak melompat saat chapter baru ditempel di bawah. */
sealed interface StripRow {
    val key: String
    /** Halaman ke-[index] (mulai 0) dari chapter [part]. */
    data class PageItem(val part: Int, val chapterId: String, val index: Int, val url: String, val ref: String) : StripRow { override val key get() = "$chapterId#hal$index" }
    /** Kartu pembatas di akhir setiap chapter. */
    data class ChapterDividerItem(val part: Int, val chapterId: String) : StripRow { override val key get() = chapterId + DIVIDER }
    /** Chapter berikutnya sedang disiapkan, atau gagal dan menunggu "Coba Lagi". */
    data class LoadingNextItem(val afterId: String) : StripRow { override val key get() = "$afterId#lanjut" }
    /** Tidak ada chapter lagi sesudah [afterId]. */
    data class EndOfComicItem(val afterId: String) : StripRow { override val key get() = "$afterId#tamat" }
}

/** Yang ada di bawah kartu pembatas paling akhir. */
enum class StripTail { NONE, NEXT, END }

/** Posisi baca: chapter ke-[part] di gulungan, halaman [page] (mulai 1). [divider] = yang teratas di layar adalah kartu pembatasnya. */
data class StripSpot(val part: Int, val page: Int, val divider: Boolean = false)

/**
 * Hitungan gulungan chapter mode Scroll (murni, uji ReaderStripTest). Susunan baris: semua halaman chapter, satu kartu pembatas, lalu chapter berikutnya.
 * Gulungan hanya bertambah ke bawah: tidak ada yang ditempel di atas chapter pertama.
 */
object ReaderStrip {
    /** Chapter berikutnya disiapkan saat sisa halaman chapter terakhir di gulungan sebanyak ini. */
    const val PRELOAD_LEFT = 4

    fun rows(parts: List<StripPart>, tail: StripTail): List<StripRow> {
        if (parts.isEmpty()) return emptyList()
        val out = ArrayList<StripRow>(parts.sumOf { it.total + 1 } + 1)
        parts.forEachIndexed { p, c ->
            c.set.images.forEachIndexed { i, u -> out += StripRow.PageItem(p, c.id, i, u, c.set.ref) }
            out += StripRow.ChapterDividerItem(p, c.id)
        }
        when (tail) {
            StripTail.NEXT -> out += StripRow.LoadingNextItem(parts.last().id)
            StripTail.END -> out += StripRow.EndOfComicItem(parts.last().id)
            StripTail.NONE -> Unit
        }
        return out
    }

    /** Nomor baris halaman pertama chapter ke-[part]. */
    fun first(parts: List<StripPart>, part: Int): Int { var n = 0; for (i in 0 until part.coerceIn(0, parts.size)) n += parts[i].total + 1; return n }
    /** Nomor baris kartu pembatas chapter ke-[part]. */
    fun divider(parts: List<StripPart>, part: Int): Int = first(parts, part) + (parts.getOrNull(part)?.total ?: 0)

    /** Chapter dan halaman pada baris [row]. Kartu pembatas = halaman terakhir chapter di atasnya; baris sesudah pembatas terakhir ikut chapter terakhir. */
    fun at(parts: List<StripPart>, row: Int): StripSpot {
        if (parts.isEmpty()) return StripSpot(0, 1)
        var left = row.coerceAtLeast(0)
        parts.forEachIndexed { p, c ->
            if (left < c.total) return StripSpot(p, left + 1)
            if (left == c.total) return StripSpot(p, c.total.coerceAtLeast(1), true)
            left -= c.total + 1
        }
        return StripSpot(parts.lastIndex, parts.last().total.coerceAtLeast(1), true)
    }

    /** Chapter yang kartu pembatasnya ada di antara [keys] baris yang terlihat. */
    fun dividers(keys: List<Any>): List<String> = keys.mapNotNull { k -> (k as? String)?.takeIf { it.endsWith(DIVIDER) }?.removeSuffix(DIVIDER) }

    /** Hanya bila yang dibaca adalah chapter terakhir di gulungan: jadi paling banyak satu chapter disiapkan di depan. */
    fun wantsNext(parts: List<StripPart>, at: StripSpot): Boolean = parts.isNotEmpty() && at.part == parts.lastIndex && parts.last().total - at.page <= PRELOAD_LEFT

    /** Tempel [next] di bawah. Chapter yang sudah ada tidak ditempel dua kali. */
    fun append(parts: List<StripPart>, next: StripPart): List<StripPart> = if (parts.any { it.id == next.id }) parts else parts + next

    /** Chapter sesudah chapter terakhir di gulungan. [chapters] terbaru dulu, seperti di Info komik. Yang sudah ada di gulungan tidak diulang. */
    fun nextOf(chapters: List<KomikChapter>, parts: List<StripPart>): KomikChapter? {
        val i = chapters.indexOfFirst { it.id == (parts.lastOrNull()?.id ?: return null) }
        return if (i > 0) chapters[i - 1].takeIf { c -> parts.none { it.id == c.id } } else null
    }

    /** Gambar pada [count] halaman sesudah posisi [at], menyambung ke chapter berikutnya bila sudah ada: pasangan alamat dan Referer. */
    fun ahead(parts: List<StripPart>, at: StripSpot, count: Int): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>(count); var p = at.part; var i = if (at.divider) Int.MAX_VALUE else at.page
        while (out.size < count && p < parts.size) {
            val s = parts[p].set
            if (i < s.images.size) { out += s.images[i] to s.ref; i++ } else { p++; i = 0 }
        }
        return out
    }
}

/**
 * Penjaga catatan baca selama pembaca terbuka (murni, uji ReaderStripTest). Bolak-balik melewati kartu pembatas tidak mengulang apa pun:
 * tiap chapter ditandai sekali, EXP-nya sekali, dan riwayat hanya bergerak maju ([ahead]) kecuali pengguna sendiri membuka chapter lain ([restart]).
 */
class ReaderGuard(private val minMs: Long = 15_500L) {
    private val opened = LinkedHashSet<String>()
    private val ended = HashSet<String>()
    private val paid = HashSet<String>()
    private val spent = HashMap<String, Long>()
    private var cur: String? = null
    private var since = 0L
    private var top = -1

    /** Semua chapter yang benar-benar dibaca (bukan yang hanya disiapkan). */
    val chapters: List<String> get() = opened.toList()

    /** Gulungan baru dari chapter pilihan pengguna. */
    fun restart() { top = -1 }

    /** Chapter [id] sekarang yang dibaca. true hanya pada kali pertama sejak pembaca dibuka. */
    fun enter(id: String, now: Long): Boolean {
        if (cur != id) { cur?.let { spent[it] = (spent[it] ?: 0L) + (now - since).coerceAtLeast(0L) }; cur = id; since = now }
        return opened.add(id)
    }

    /** Bolehkah posisi di chapter ke-[part] ditulis ke riwayat? Tidak bila pengguna sedang menengok lagi chapter yang sudah lewat. */
    fun ahead(part: Int): Boolean { if (part < top) return false; top = part; return true }

    /** Kartu pembatas chapter [id] sudah terlihat. */
    fun reachedEnd(id: String) { ended += id }

    /** Sisa waktu (ms) sampai EXP chapter [id] boleh dikirim; null = belum sampai akhir, atau sudah pernah dikirim. */
    fun payIn(id: String, now: Long): Long? {
        if (id !in ended || id in paid) return null
        val had = (spent[id] ?: 0L) + if (cur == id) (now - since).coerceAtLeast(0L) else 0L
        return (minMs - had).coerceAtLeast(0L)
    }

    /** true sekali saja per chapter. */
    fun pay(id: String): Boolean = paid.add(id)
}
