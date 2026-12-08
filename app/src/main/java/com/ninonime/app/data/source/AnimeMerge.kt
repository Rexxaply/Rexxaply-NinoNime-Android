package com.ninonime.app.data.source

/**
 * Penggabungan daftar sumber utama + pelengkap: item pelengkap yang judulnya sudah ada di sumber utama dibuang, sisanya ditambahkan
 * DI BELAKANG daftar utama (urutan utama tak berubah). "Sudah ada" memakai [TitleNorm.pick] (persis, atau judul yang dipotong),
 * sama dengan sisipan server. Berkas MURNI (generik), dites di jvm-tests.
 */
object AnimeMerge {
    fun <T> merge(primary: List<T>, complement: List<T>, title: (T) -> String, type: (T) -> String): List<T> {
        val seen = HashSet<String>()
        primary.forEach { p -> TitleNorm.dedupeKey(title(p), type(p)).takeIf { it.isNotEmpty() }?.let { seen += it } }
        // judul dipotong: kandidat yang sudah punya pasangan persis di daftar utama tidak ikut diperebutkan
        val open = complement.filter { TitleNorm.dedupeKey(title(it), type(it)) !in seen }
        primary.mapNotNull { p -> TitleNorm.pick(title(p), type(p), open, title, type) }
            .forEach { seen += TitleNorm.dedupeKey(title(it), type(it)) }
        val extra = ArrayList<T>()
        for (c in complement) {
            val k = TitleNorm.dedupeKey(title(c), type(c))
            if (k.isEmpty() || seen.add(k)) extra += c   // kunci kosong: tak bisa dipastikan sama, tampilkan
        }
        return primary + extra
    }
}
