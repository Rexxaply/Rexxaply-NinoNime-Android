package com.ninonime.desktop.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Ikon garis yang hanya dibutuhkan di PC, digambar dengan garis yang sama seperti ikon HP. */
object PcIcons {
    private val paths = mapOf(
        "download" to "M12 4v11M7 11l5 5 5-5M5 20h14",
        "full" to "M4 9V6a2 2 0 0 1 2-2h3M15 4h3a2 2 0 0 1 2 2v3M20 15v3a2 2 0 0 1-2 2h-3M9 20H6a2 2 0 0 1-2-2v-3",
        "phone" to "M8 2.5h8a2 2 0 0 1 2 2v15a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2v-15a2 2 0 0 1 2-2zM10.500 18.500h3",
        "trophy" to "M7.500 3.500h9v5.500a4.500 4.500 0 0 1-9 0zM7.500 5H4.500v1.500a3 3 0 0 0 3 3M16.500 5h3v1.500a3 3 0 0 1-3 3M12 13.500v3.500M8.500 20.500h7M10 17h4l.8 3.500H9.200z",
        "keyboard" to "M4.500 6h15a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM6.500 10h.01M10 10h.01M13.500 10h.01M17 10h.01M8 14h8",
        "read" to "M13.800 7.500C15.500 6.500 17.500 6 20.100 6c.2 0 .4.2.4.4v10.200c0 .2-.2.4-.4.4-2.500 0-4.500.4-6.300 1.200z",
        "popout" to "M9 20.500H6a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2V7M14.500 10.500h4a1.500 1.500 0 0 1 1.500 1.500v7a1.500 1.500 0 0 1-1.500 1.500h-4a1.500 1.500 0 0 1-1.500-1.500v-7a1.500 1.500 0 0 1 1.500-1.500z",
        "dock" to "M20 13v4.500a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2h5M20 4l-8.500 8.500M11.500 7.500v5h5",
        "pin" to "M9 3.500h6M10 3.500v6l-3 3.500h10l-3-3.500v-6M12 13v7.500",
        "unlock" to "M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1zM8 11V7a4 4 0 0 1 7.700-1.500",
        "volume" to "M4.500 9.500v5h3l4.500 4V5.500l-4.500 4zM15.500 9.200a4 4 0 0 1 0 5.600M18 6.700a7.500 7.500 0 0 1 0 10.600",
        "browser" to "M13.500 4.500h6v6M19.500 4.500l-8 8M10 5.500H6.500a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V14",
        "note" to "M9.500 18V6l10-2v11.500M9.500 18a2.700 2.700 0 1 1-5.400 0 2.700 2.700 0 0 1 5.400 0zM19.500 15.500a2.700 2.700 0 1 1-5.400 0 2.700 2.700 0 0 1 5.400 0zM9.500 9.700l10-2",
        "winmin" to "M5 12h14",
        "winmax" to "M7 5h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
        "winback" to "M6 9h7a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM9 5.500a2 2 0 0 1 1.800-1.500H18a2 2 0 0 1 2 2v7.200a2 2 0 0 1-1.500 1.800",
        "exitfull" to "M9 4v3a2 2 0 0 1-2 2H4M20 9h-3a2 2 0 0 1-2-2V4M15 20v-3a2 2 0 0 1 2-2h3M4 15h3a2 2 0 0 1 2 2v3",
    )
    /** Ikon dua nada: halaman kiri penuh (sudah dibaca), kanan garis (berikutnya). */
    private val solid = mapOf("read" to "M11.100 6.900C9.300 5.600 6.900 5 3.900 5 3.100 5 2.500 5.600 2.500 6.400v10.200c0 .8.6 1.400 1.400 1.400 2.900 0 5.200.6 7.200 1.900z")
    private val cache = HashMap<String, ImageVector>()

    fun get(name: String): ImageVector? = cache[name] ?: paths[name]?.let { d ->
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply { solid[name]?.let { addPath(PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) } }.addPath(
            PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build().also { cache[name] = it }
    }
}
