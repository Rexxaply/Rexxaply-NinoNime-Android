package com.ninonime.app.ui.player

import com.ninonime.app.data.ContentCategory

/*
 * Aturan murni (tanpa API Android/Compose, diuji di jvm-tests) untuk timer tidur, tampilan subtitle, hemat data, dan lapor rusak.
 */

/** Timer tidur: pilihan menit dan teks sisa waktu. */
object SleepLogic {
    val MINUTES = listOf(15, 30, 60)

    /** Sisa waktu sampai [endMs], tidak pernah negatif. */
    fun remaining(endMs: Long, nowMs: Long): Long = (endMs - nowMs).coerceAtLeast(0)

    /** "14:59" atau "1:00:00"; detik dibulatkan ke atas supaya tidak menampilkan 00:00 sebelum benar-benar habis. */
    fun label(leftMs: Long): String {
        val s = (leftMs.coerceAtLeast(0) + 999) / 1000
        val h = s / 3600; val m = s % 3600 / 60; val ss = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%02d:%02d".format(m, ss)
    }
}

/** Tampilan subtitle pilihan pengguna; tiap nilai = indeks pilihan. Bawaan = tampilan lama (sedang, putih, tanpa latar, bawah). */
data class SubStyle(val size: Int = 1, val color: Int = 0, val background: Int = 0, val position: Int = 0) {
    val scale: Float get() = SIZE_SCALE[size]
    val textArgb: Int get() = COLOR_ARGB[color]
    val backgroundArgb: Int get() = BACKGROUND_ARGB[background]
    val bottomFraction: Float get() = POSITION_FRACTION[position]
    /** Warna/latar diubah → gaya bawaan berkas subtitle harus diabaikan supaya pilihan pengguna benar-benar terpakai. */
    val overridesEmbedded: Boolean get() = color != 0 || background != 0

    fun encode(): String = "$size,$color,$background,$position"

    companion object {
        val SIZE_NAMES = listOf("Kecil", "Sedang", "Besar", "Sangat besar")
        val SIZE_SCALE = listOf(0.85f, 1.1f, 1.35f, 1.65f)
        val COLOR_NAMES = listOf("Putih", "Kuning", "Hijau", "Biru muda")
        val COLOR_ARGB = listOf(0xFFFFFFFF.toInt(), 0xFFFFE14D.toInt(), 0xFF8CF29A.toInt(), 0xFF8FD8FF.toInt())
        val BACKGROUND_NAMES = listOf("Tanpa", "Transparan", "Hitam")
        val BACKGROUND_ARGB = listOf(0x00000000, 0x99000000.toInt(), 0xFF000000.toInt())
        val POSITION_NAMES = listOf("Bawah", "Agak naik", "Tinggi")
        val POSITION_FRACTION = listOf(0.06f, 0.14f, 0.24f)

        /** Nilai tersimpan yang rusak / di luar rentang kembali ke bawaan per bagian. */
        fun decode(raw: String?): SubStyle {
            val p = raw.orEmpty().split(",").map { it.trim().toIntOrNull() }
            val d = SubStyle()
            fun at(i: Int, max: Int, def: Int) = p.getOrNull(i)?.takeIf { it in 0 until max } ?: def
            return SubStyle(
                at(0, SIZE_SCALE.size, d.size), at(1, COLOR_ARGB.size, d.color),
                at(2, BACKGROUND_ARGB.size, d.background), at(3, POSITION_FRACTION.size, d.position),
            )
        }
    }
}

/** Hemat data: batas tinggi video saat memakai data seluler. Hanya memengaruhi pilihan OTOMATIS, bukan pilihan manual. */
object DataSaver {
    const val CAP_HEIGHT = 480

    private val HEIGHT = Regex("""(\d{3,4})\s*p""", RegexOption.IGNORE_CASE)
    private val DUP = Regex("""\s+#\d+$""")

    fun heightOf(quality: String): Int = HEIGHT.find(quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /** Indeks tinggi terbaik ≤ batas; bila semuanya di atas batas, yang terendah. -1 bila tak ada tinggi yang diketahui. */
    fun pick(heights: List<Int>, cap: Int = CAP_HEIGHT): Int {
        val known = heights.withIndex().filter { it.value > 0 }
        if (known.isEmpty()) return -1
        return (known.filter { it.value <= cap }.maxByOrNull { it.value } ?: known.minByOrNull { it.value })!!.index
    }

    /**
     * Server yang menyediakan resolusi sebagai stream terpisah: dari stream [idx] yang sudah dipilih, ambil saudaranya (nama &
     * jenis sama, masih boleh dipakai) yang paling pas dengan batas. Tanpa label resolusi → [idx] apa adanya.
     */
    fun sibling(
        names: List<String>, web: List<Boolean>, qualities: List<String>, idx: Int,
        usable: (Int) -> Boolean = { true },
    ): Int {
        val name = names.getOrNull(idx)?.replace(DUP, "") ?: return idx
        val group = names.indices.filter { names[it].replace(DUP, "") == name && web[it] == web[idx] && (it == idx || usable(it)) }
        val p = pick(group.map { heightOf(qualities[it]) })
        return if (p < 0) idx else group[p]
    }
}

/** Lapor rusak: kode alasan yang dikirim ke server dan labelnya. */
object ReportLogic {
    val REASONS = listOf(
        "gagal" to "Video tidak bisa diputar",
        "av" to "Gambar atau suara bermasalah",
        "subtitle" to "Subtitle bermasalah",
        "salah" to "Episode atau judul salah",
        "lain" to "Lainnya",
    )

    fun label(code: String): String = REASONS.firstOrNull { it.first == code }?.second ?: code

    /** Judul 18+ tidak pernah dilaporkan (isolasi 18+); video lokal dan hasil unduhan tidak punya sumber untuk diperbaiki. */
    fun canReport(category: ContentCategory?, local: Boolean, server: String?): Boolean =
        category != null && category != ContentCategory.MATURE && !local && server != "Unduhan"

    /** Nama server yang dikirim: nama asli tanpa akhiran "#2", ditandai bila berupa halaman web. */
    fun serverName(raw: String?, web: Boolean): String =
        raw.orEmpty().replace(Regex("""\s+#\d+$"""), "").let { if (web && it.isNotBlank() && !it.endsWith("Web")) "$it (WEB)" else it }
}
