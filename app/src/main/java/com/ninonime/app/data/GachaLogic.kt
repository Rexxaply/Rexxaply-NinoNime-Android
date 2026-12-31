package com.ninonime.app.data

/** Pengundian Gacha Beranda (murni, diuji jvm-tests). [roll] = angka acak 0 sampai sebelum batasnya. */
object GachaLogic {
    /** Banyaknya nama yang lewat sebelum kartunya boleh dibuka. */
    const val TURNS = 12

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

    /** Jeda antarnama: terbaca sejak awal, lalu melambat menjelang akhir. */
    fun pace(i: Int): Long = if (i < 6) 120L else (120L + (i - 5) * 28L).coerceAtMost(260L)
}
