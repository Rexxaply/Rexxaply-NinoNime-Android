package com.ninonime.app.data.source

/**
 * Penggabungan daftar sumber utama + pelengkap: item pelengkap yang judulnya sudah ada di sumber utama dibuang, sisanya ditambahkan
 * DI BELAKANG daftar utama (urutan utama tak berubah). Berkas MURNI (generik), dites di jvm-tests.
 */
object AnimeMerge {
    fun <T> merge(primary: List<T>, complement: List<T>, title: (T) -> String, type: (T) -> String): List<T> {
        val seen = HashSet<String>()
        primary.forEach { p -> TitleNorm.dedupeKey(title(p), type(p)).takeIf { it.isNotEmpty() }?.let { seen += it } }
        val extra = ArrayList<T>()
        for (c in complement) {
            val k = TitleNorm.dedupeKey(title(c), type(c))
            if (k.isEmpty() || seen.add(k)) extra += c   // kunci kosong: tak bisa dipastikan sama, tampilkan
        }
        return primary + extra
    }
}
