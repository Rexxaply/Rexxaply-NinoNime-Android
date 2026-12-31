package com.ninonime.app.data

import com.ninonime.app.data.source.GenreLogic

/** Sumbernya menjawab, tetapi tidak ada judul yang cocok dengan genre pilihan. [message] = tulisan di kartunya. */
class GachaEmpty(message: String) : Exception(message)

/** Pengundian Gacha (murni, diuji jvm-tests). [roll] = angka acak 0 sampai sebelum batasnya. */
object GachaLogic {
    /** Banyaknya nama yang lewat sebelum kartunya boleh dibuka; berbeda tiap kali, jadi jumlah kocokannya juga berbeda. */
    fun turns(roll: (Int) -> Int): Int = 9 + roll(9)

    /**
     * Satu judul acak. Yang belum pernah dibuka ([seen]) dan belum baru saja keluar ([recent]) didahulukan; kalau habis, yang pernah dibuka
     * boleh keluar lagi, dan yang baru saja keluar hanya bila tidak ada pilihan lain.
     */
    fun <T> pick(pool: List<T>, key: (T) -> String, recent: Collection<String>, seen: Set<String>, roll: (Int) -> Int): T? {
        val old = recent.toSet()
        val fresh = pool.filter { key(it) !in old }
        val from = fresh.filter { key(it) !in seen }.ifEmpty { fresh }.ifEmpty { pool }
        return if (from.isEmpty()) null else from[roll(from.size)]
    }

    /** Nama berikutnya yang lewat di bawah kartu; tidak sama dengan yang sedang tampil. */
    fun next(names: List<String>, now: String, roll: (Int) -> Int): String =
        names.filter { it != now }.let { if (it.isEmpty()) now else it[roll(it.size)] }

    /** Satu dari [all] secara acak, selain yang ada di [avoid] (yang baru saja dipakai). */
    fun <T> other(all: List<T>, avoid: Collection<T>, roll: (Int) -> Int): T = all.filter { it !in avoid }.ifEmpty { all }.let { it[roll(it.size)] }

    /** Halaman katalog yang dicoba berurutan: acak jauh, acak dekat, lalu yang pertama (genre yang jarang hanya punya sedikit halaman). */
    fun pages(max: Int, roll: (Int) -> Int): List<Int> = listOf(1 + roll(max.coerceAtLeast(1)), 1 + roll(3.coerceAtMost(max.coerceAtLeast(1))), 1).distinct()

    /** Pilih atau lepas satu genre, paling banyak [max]; yang ketiga diabaikan. */
    fun <T> toggle(sel: List<T>, one: T, max: Int): List<T> = if (one in sel) sel - one else if (sel.size >= max) sel else sel + one

    /** Genre yang sama ditulis berbeda di tiap sumber. */
    private val SAME = mapOf("science-fiction" to "sci-fi", "history" to "historical", "sport" to "sports", "demon" to "demons", "martial-art" to "martial-arts", "school-life" to "school")
    /** "Sci-Fi & Fantasy" cocok dengan namanya sendiri dan dengan kedua bagiannya. */
    private fun keys(name: String): Set<String> = (listOf(name) + name.split('&', '/', ',')).map(GenreLogic::slug).filter { it.isNotEmpty() }.mapTo(HashSet()) { SAME[it] ?: it }

    /** true = [have] memuat semua genre di [want]. */
    fun matches(have: List<String>, want: List<String>): Boolean {
        val mine = have.flatMapTo(HashSet()) { keys(it) }
        return want.all { w -> keys(w).any { it in mine } }
    }

    /** Genre untuk Gacha Anime: gabungan Anime dan Donghua, tanpa kembaran dan tanpa 18+. */
    fun watchGenres(): List<Pair<String, String>> =
        (GenreLogic.listFor(false) + GenreLogic.listFor(true)).distinctBy { SAME[it.first] ?: it.first }.sortedBy { it.second }

    /** Jenis (true = Donghua) yang punya semua genre di [want], dengan nama genre menurut jenis itu. */
    fun watchKinds(want: List<String>): List<Pair<Boolean, List<String>>> = listOf(false, true).mapNotNull { donghua ->
        val have = GenreLogic.listFor(donghua).map { it.first }
        want.map { w -> have.firstOrNull { (SAME[it] ?: it) == (SAME[w] ?: w) } }.takeIf { null !in it }?.let { donghua to it.filterNotNull() }
    }

    /** Jeda antarnama: terbaca sejak awal, lalu melambat menjelang akhir. */
    fun pace(i: Int): Long = if (i < 6) 120L else (120L + (i - 5) * 28L).coerceAtMost(260L)
}
