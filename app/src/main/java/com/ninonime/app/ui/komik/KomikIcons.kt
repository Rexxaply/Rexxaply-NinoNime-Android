package com.ninonime.app.ui.komik

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.theme.NnIcons

/** Ikon garis tambahan khusus Mode Baca (gaya sama dengan NnIcons; ui/theme tidak diubah). Nama tak dikenal → NnIcons. */
object KomikIcons {
    /** Satu-satunya ikon membaca (PRD.md bagian 7): buku terbuka. Dipakai semua tombol Baca, Mulai baca, Lanjut baca, dan penanda bacaan. */
    const val READ = "read"

    private val PATHS = mapOf(
        "download" to listOf("M12 3v12", "m7 10 5 5 5-5", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"),
        "like" to listOf("M7 10v12", "M15 5.88 14 10h5.83a2 2 0 0 1 1.92 2.56l-2.33 8A2 2 0 0 1 17.5 22H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2h2.76a2 2 0 0 0 1.79-1.11L12 2a3.13 3.13 0 0 1 3 3.88Z"),
        READ to listOf("M13.8 7.5C15.5 6.5 17.500 6 20.100 6c.2 0 .4.2.4.4v10.200c0 .2-.2.4-.4.4-2.500 0-4.500.4-6.300 1.200z"),
        "building" to listOf("M4 21V5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v16", "M16 9h2a2 2 0 0 1 2 2v10", "M3 21h18", "M8 7h4M8 11h4M8 15h4"),
        "pen" to listOf("M12 20h9", "M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z"),
        "folder" to listOf("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"),
        "sliders" to listOf("M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0", "M16 4v4M10 10v4M18 16v4"),
        "import" to listOf("M12 3v12", "m7 10 5 5 5-5", "M5 21h14"),
        "chart" to listOf("M4 20V10M10 20V4M16 20v-7M22 20H2"),
        "phone" to listOf("M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2Z", "M11 18h2"),
        "circle" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0"),
        "sortDown" to listOf("M7 4v16", "m3 16 4 4 4-4", "M14 6h7M14 11h5M14 16h3"),
        "funnel" to listOf("M3 6h18", "M7 12h10", "M10 18h4"),
        "swap" to listOf("M7 4 3 8l4 4", "M3 8h13", "m17 20 4-4-4-4", "M21 16H8"),
        "sortUp" to listOf("M7 20V4", "m3 8 4-4 4 4", "M14 6h3M14 11h5M14 16h7"),
    )
    /** Bagian yang terisi penuh. Ikon membaca dua nada, sama dengan di PC (`PcIcons`): halaman kiri penuh (sudah dibaca), kanan garis (berikutnya). */
    private val SOLID = mapOf(READ to "M11.100 6.900C9.300 5.600 6.900 5 3.900 5 3.100 5 2.500 5.600 2.500 6.400v10.200c0 .8.6 1.400 1.400 1.400 2.900 0 5.200.6 7.200 1.900z")

    /** Ikon tombol utama menurut tulisannya: "Baca" = buku terbuka, selain itu (Tonton, Buka) = segitiga putar. */
    fun action(label: String): String = if (label.startsWith("Baca")) READ else "play"

    private val cache = HashMap<String, ImageVector>()

    fun get(name: String, weight: Float = 2f): ImageVector {
        val p = PATHS[name] ?: return NnIcons.get(name, weight)
        return cache.getOrPut("$name/$weight") {
            val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            SOLID[name]?.let { b.addPath(PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) }
            for (d in p) b.addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = weight, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            b.build()
        }
    }
}
