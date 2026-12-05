package com.ninonime.app.data.download

/**
 * Logika murni (tanpa Android) untuk Folder Lokal: penyaring ekstensi video, urutan alami, dan judul dari nama file.
 * Dipisah supaya bisa diuji di JVM biasa.
 */
object LocalVideoLogic {
    /** Ekstensi video yang ditampilkan di Folder Lokal (huruf kecil, tanpa titik). */
    val EXT = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v")

    fun isVideo(name: String): Boolean {
        val i = name.lastIndexOf('.')
        return i in 1 until name.lastIndex && name.substring(i + 1).lowercase() in EXT
    }

    /** Nama file tanpa ekstensi videonya, dipakai sebagai judul di pemutar. */
    fun title(name: String): String = if (isVideo(name)) name.substring(0, name.lastIndexOf('.')) else name

    /**
     * Urutan alami tanpa peduli huruf besar/kecil: "Ep 2" < "Ep 10"; deretan angka dibandingkan sebagai bilangan
     * (angka sangat panjang dibandingkan per panjang lalu per isi, jadi tidak pernah meluap).
     */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0; var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]; val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ei = i; while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j; while (ej < b.length && b[ej].isDigit()) ej++
                val na = a.substring(i, ei).trimStart('0'); val nb = b.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length.compareTo(nb.length)
                val c = na.compareTo(nb)
                if (c != 0) return c
                // bilangan sama nilainya ("01" vs "1"): yang lebih pendek (tanpa nol di depan) lebih dulu
                val lz = (ei - i).compareTo(ej - j)
                if (lz != 0) return lz
                i = ei; j = ej
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++; j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    /** Posisi lanjut yang layak disimpan: sudah ditonton > 3 detik dan belum hampir selesai (< 95%). */
    fun resumable(pos: Long, dur: Long): Boolean = pos > 3_000 && (dur <= 0 || pos < dur * 0.95)
}
