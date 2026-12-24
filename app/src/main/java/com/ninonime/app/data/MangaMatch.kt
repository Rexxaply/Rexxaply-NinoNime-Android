package com.ninonime.app.data

import com.ninonime.app.data.komik.KomikBackup

/** Bekal halaman pencarian bila komiknya tidak ditemukan: [words] = kata kunci dari yang paling longgar, [near] = sumber yang punya hasil untuk itu. */
data class MangaAsk(val words: List<String>, val near: List<String>) {
    /** Sumber [now] dipertahankan, kecuali hanya sumber lain yang punya hasil. */
    fun source(now: String): String = if (near.isEmpty() || now in near) now else near.first()
}

/** Kata kunci satu manga: [short] cukup dua kata berarti, [mid] tiga (dipakai bila [short] terlalu ramai), [other] judul Inggrisnya. */
data class MangaWords(val long: String, val short: String, val mid: String, val other: String) {
    val all: List<String> get() = listOf(short, long, other).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
}

/**
 * Mencocokkan judul di sumber Ninokuu dengan entri MANGA AniList (murni, dites di jvm-tests). Tiap sumber menulis romaji dengan caranya sendiri,
 * jadi yang dibandingkan hurufnya, bukan katanya: "dakedo" = "da kedo", "wo" = "o", "ō" = "ou".
 */
class MangaMatch(m: MangaRel) {
    private val main = m.titles.map { it to letters(it) }.filter { it.second.isNotEmpty() }
    // singkatan pendek ("Tengobu", "OPM") bisa milik judul lain
    private val more = m.more.map(::letters).filter { it.length >= if (it.all { c -> c.code < 0x250 }) 8 else 4 }

    /** [EXACT], [CUT], [NEAR], atau 0 bila bukan judul yang sama. "X Anthology" dan "X 2" bukan "X". */
    fun grade(title: String, alt: String = ""): Int {
        val all = (listOf(title, alt) + alt.split(',', ';', '/', '|', '\n')).map(::letters).filter { it.isNotEmpty() }.distinct()
        if (all.any { c -> c in more || main.any { it.second == c } }) return EXACT
        val long = main.filter { it.second.length >= LONG }
        if (all.any { c -> c.length >= LONG && long.any { (raw, w) -> w.startsWith(c) && !SIDE.containsMatchIn(raw) } }) return CUT
        return if (all.any { c -> long.any { close(it.second, c) } }) NEAR else 0
    }

    companion object {
        const val EXACT = 3
        /** Sumbernya memotong subjudul yang panjang. */
        const val CUT = 2
        /** Selisih beberapa huruf pada judul panjang, mis. "Tensei" yang dibaca "Tenshou". */
        const val NEAR = 1
        private const val LONG = 30

        private val SIDE = Regex("""gaiden|anthology|spin.?off|side stor|bangai|another story""", RegexOption.IGNORE_CASE)
        private val PARTICLE = mapOf("wo" to "o", "ha" to "wa")
        private val LONG_O = Regex("o[ou]+"); private val LONG_U = Regex("u{2,}")

        internal fun letters(s: String): String = KomikBackup.normQ(s.replace('×', 'x')).split(' ').joinToString("") { PARTICLE[it] ?: it }.replace(LONG_O, "o").replace(LONG_U, "u")

        private fun close(w: String, c: String): Boolean {
            val most = maxOf(w.length, c.length) * 8 / 100
            if (c.length < LONG || kotlin.math.abs(w.length - c.length) > most || c.startsWith(w)) return false
            return w.filter { it.isDigit() } == c.filter { it.isDigit() } && distance(w, c) <= most
        }

        private fun distance(a: String, b: String): Int {
            var row = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val next = IntArray(b.length + 1); next[0] = i
                for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                row = next
            }
            return row[b.length]
        }

        private val SUBTITLE = Regex("""[:：]\s|\s[-–—|]\s|[~～(\[【]""")
        private val POSSESSIVE = Regex("""[’'`](?:s|t|m|d|re|ve|ll)\b""", RegexOption.IGNORE_CASE)
        private val SIGN = Regex("""(?:[^\p{L}\p{M}\p{N}’'`]|(?<![\p{L}\p{N}])[’'`]|[’'`](?![\p{L}\p{N}]))+""")
        private val SMALL = setOf("a", "an", "the", "of", "and", "to", "in", "is", "i", "my", "na", "no", "ni", "wo", "o", "wa", "ha", "ga", "de", "mo", "e", "he", "x")

        /** Kata judul tanpa subjudul dan tanda baca. */
        private fun parts(title: String): List<String> {
            val head = SUBTITLE.find(title)?.let { title.substring(0, it.range.first) }?.takeIf { letters(it).length >= 4 } ?: title
            return head.replace(SIGN, " ").trim().split(' ').filter { it.isNotEmpty() }
        }

        /** Potongan awal berurutan yang memuat [n] kata berarti; sebagian situs mencari frasa utuh, jadi partikel di tengahnya ikut. */
        private fun head(words: List<String>, n: Int): String {
            var left = n; val out = ArrayList<String>()
            for (w in words) { out += w; if (w.lowercase() !in SMALL && --left == 0) break }
            return out.dropLastWhile { out.size > 1 && it.lowercase() in SMALL }.joinToString(" ")
        }

        /** Bentuk yang dikirim ke sumber: apostrofnya ditulis berbeda-beda di tiap situs. */
        fun plain(q: String): String = q.replace(POSSESSIVE, "").replace(Regex("[’'`]"), " ")

        fun words(titles: List<String>): MangaWords {
            val w = parts(titles.firstOrNull().orEmpty()); val en = titles.getOrNull(1)?.let(::parts).orEmpty()
            return MangaWords(head(w.take(6), 6), head(w, 2), head(w, 3), head(en, 3))
        }
    }
}
