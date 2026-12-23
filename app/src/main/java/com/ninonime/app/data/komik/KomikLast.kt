package com.ninonime.app.data.komik

/**
 * Chapter dan halaman terakhir menurut riwayat akun, bukan catatan satu perangkat saja: yang dibaca di PC dilanjutkan di HP, begitu juga sebaliknya.
 * Murni supaya bisa diuji di JVM.
 */
object KomikLast {
    /** Nama chapter seperti yang ditulis ke riwayat akun. */
    fun label(c: KomikChapter): String = c.ch.take(40).ifEmpty { "-" }

    /** [label] = chapter di riwayat akun (kosong = tidak ada / belum masuk), [localId] = chapter terakhir yang dibuka di perangkat ini. */
    fun chapter(all: List<KomikChapter>, label: String, localId: String?): KomikChapter? {
        val local = localId?.let { id -> all.firstOrNull { it.id == id } }
        if (label.isEmpty() || label == "-" || local != null && label(local) == label) return local      // nomor yang sama bisa punya beberapa versi
        return all.firstOrNull { label(it) == label } ?: local
    }

    /** Chapter yang menurut log akun sudah dibaca sampai habis. */
    fun read(all: List<KomikChapter>, labels: Set<String>): List<String> = all.filter { it.ch.isNotEmpty() && label(it) in labels }.map { it.id }
}
