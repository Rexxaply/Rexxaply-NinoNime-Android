package com.ninonime.app.ui.theme

// Dibuat otomatis dari js/icons.js versi web (ikon garis 24×24). Tambah ikon: tambahkan baris di PATHS.

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object NnIcons {
    /** nama → daftar (data path SVG, diisi?) */
    private val PATHS: Map<String, List<Pair<String, Boolean>>> = mapOf(
        "home" to listOf("M3 10.5 12 3l9 7.5" to false, "M5 9.5V20h5v-6h4v6h5V9.5" to false),
        "search" to listOf("M4.0,11.0a7.0,7.0 0 1,0 14.0,0a7.0,7.0 0 1,0 -14.0,0" to false, "m20 20-3.5-3.5" to false),
        "heart" to listOf("M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z" to false),
        "heartF" to listOf("M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z" to true),
        "dots" to listOf("M3.6,12.0a1.4,1.4 0 1,0 2.8,0a1.4,1.4 0 1,0 -2.8,0" to true, "M10.6,12.0a1.4,1.4 0 1,0 2.8,0a1.4,1.4 0 1,0 -2.8,0" to true, "M17.6,12.0a1.4,1.4 0 1,0 2.8,0a1.4,1.4 0 1,0 -2.8,0" to true),
        "cal" to listOf("M5.0,5.0h14.0a2.0,2.0 0 0 1 2.0,2.0v12.0a2.0,2.0 0 0 1 -2.0,2.0h-14.0a2.0,2.0 0 0 1 -2.0,-2.0v-12.0a2.0,2.0 0 0 1 2.0,-2.0z" to false, "M3 10h18M8 3v4M16 3v4" to false),
        "play" to listOf("M7 5v14l12-7z" to false),
        // ikon genre (Genre Pilihan & kepala halaman genre)
        "gAction" to listOf("M13 2 4 14h7l-1 8 9-12h-7z" to false),
        "gAdventure" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "m15.5 8.5-2 5-5 2 2-5z" to false),
        "gComedy" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "M8.5 14s1.2 2.2 3.5 2.2 3.5-2.2 3.5-2.2" to false, "M9 9.5h.01" to false, "M15 9.5h.01" to false),
        "gFantasy" to listOf("M4 20 14 10" to false, "M17 3l.9 2.1L20 6l-2.1.9L17 9l-.9-2.1L14 6l2.1-.9z" to false, "M8 4.5v2M7 5.5h2" to false, "M19 13.5v2M18 14.5h2" to false),
        "gRomance" to listOf("M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z" to false),
        "gDrama" to listOf("M5 4h14v7a7 7 0 0 1-14 0z" to false, "M8.5 9h2" to false, "M13.5 9h2" to false, "M9.5 14.5s1-1.2 2.5-1.2 2.5 1.2 2.5 1.2" to false),
        "gMystery" to listOf("M4.0,11.0a7.0,7.0 0 1,0 14.0,0a7.0,7.0 0 1,0 -14.0,0" to false, "m20 20-3.5-3.5" to false, "M9.4 9.3a1.7 1.7 0 1 1 2.3 1.6c-.5.2-.7.6-.7 1.1" to false, "M11 14h.01" to false),
        "gSlice" to listOf("M4 9h12v6a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4z" to false, "M16 10.5h1.5a2.5 2.5 0 0 1 0 5H16" to false, "M8 3.5v2.5M12 3.5v2.5" to false),
        "gScifi" to listOf("M12 3c3 2 5 5.5 5 9.5L15 15H9l-2-2.5C7 8.5 9 5 12 3z" to false, "M10.3,10.0a1.7,1.7 0 1,0 3.4,0a1.7,1.7 0 1,0 -3.4,0" to false, "M9 15l-2 4.5 3-1.5M15 15l2 4.5-3-1.5" to false),
        "gSports" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "M12 7.5l4 2.9-1.5 4.6h-5L8 10.4z" to false, "M12 3v4.5M16 10.4l4.6-1.5M14.5 15l2.8 3.8M9.5 15l-2.8 3.8M8 10.4 3.4 8.9" to false),
        "gSuper" to listOf("M6 20V10a6 6 0 0 1 12 0v10l-2-1.5-2 1.5-2-1.5-2 1.5-2-1.5z" to false, "M10 10h.01" to false, "M14 10h.01" to false),
        "gSchool" to listOf("M2 9l10-5 10 5-10 5z" to false, "M6 11v5c2 2.2 10 2.2 12 0v-5" to false, "M22 9v5" to false),
        "gHorror" to listOf("M5 11a7 7 0 1 1 14 0c0 2.5-1 3.6-2 4.3V19H7v-3.7C6 14.6 5 13.5 5 11z" to false, "M8.3,11.5a1.5,1.5 0 1,0 3.0,0a1.5,1.5 0 1,0 -3.0,0" to true, "M12.7,11.5a1.5,1.5 0 1,0 3.0,0a1.5,1.5 0 1,0 -3.0,0" to true, "M10 19v-2M14 19v-2" to false),
        "gMecha" to listOf("M6.0,8.0h12.0a2.0,2.0 0 0 1 2.0,2.0v7.0a2.0,2.0 0 0 1 -2.0,2.0h-12.0a2.0,2.0 0 0 1 -2.0,-2.0v-7.0a2.0,2.0 0 0 1 2.0,-2.0z" to false, "M12 8V5" to false, "M11.0,4.0a1.0,1.0 0 1,0 2.0,0a1.0,1.0 0 1,0 -2.0,0" to false, "M9 12.5h.01M15 12.5h.01" to false, "M9.5 16h5" to false, "M2 12v3M22 12v3" to false),
        "gMartial" to listOf("M3 10h18v4H3z" to false, "M10.5,12.0a1.5,1.5 0 1,0 3.0,0a1.5,1.5 0 1,0 -3.0,0" to false, "M11 14l-3 6M13 14l3 6" to false),
        "film" to listOf("M4.0,10.0h16.0v9.0a2.0,2.0 0 0 1 -2.0,2.0h-12.0a2.0,2.0 0 0 1 -2.0,-2.0z" to false, "M4 10 3.3 7.6a1.6 1.6 0 0 1 1.1-2l12.4-3.5a1.6 1.6 0 0 1 2 1.1L19.5 5.5 4 10" to false, "m7.4 4.8 2.9 3.6" to false, "m12.8 3.3 2.9 3.6" to false),
        "tag" to listOf("M3 12V4a1 1 0 0 1 1-1h8l9 9-9 9z" to false, "M7.0,7.5a1.2,1.2 0 1,0 2.4,0a1.2,1.2 0 1,0 -2.4,0" to true),
        "done" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "m8 12 3 3 5-6" to false),
        "filter" to listOf("M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0" to false, "M14 4v4M8 10v4M16 16v4" to false),
        "updown" to listOf("M7 4v14m-3-3 3 3 3-3" to false, "M17 20V6m3 3-3-3-3 3" to false),
        "down" to listOf("m6 9 6 6 6-6" to false),
        "pause" to listOf("M8 5v14M16 5v14" to false),
        "x" to listOf("M6 6l12 12M18 6 6 18" to false),
        "back" to listOf("m15 6-6 6 6 6" to false),
        "chev" to listOf("m9 6 6 6-6 6" to false),
        "star" to listOf("M12 3l2.6 5.6 6 .7-4.5 4.1 1.2 6L12 16.8 6.7 19.4l1.2-6L3.4 9.3l6-.7z" to false),
        "key" to listOf("M4.0,15.0a4.0,4.0 0 1,0 8.0,0a4.0,4.0 0 1,0 -8.0,0" to false, "m11 12 9-9" to false, "m17 6 3 3" to false),
        "eye" to listOf("M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z" to false, "M9.0,12.0a3.0,3.0 0 1,0 6.0,0a3.0,3.0 0 1,0 -6.0,0" to false),
        "info" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "M12 11v5" to false, "M12 8h.01" to false),
        "radio" to listOf("M9 18V6l11-2v12" to false, "M3.5,18.0a2.75,2.75 0 1,0 5.5,0a2.75,2.75 0 1,0 -5.5,0" to false, "M14.5,16.0a2.75,2.75 0 1,0 5.5,0a2.75,2.75 0 1,0 -5.5,0" to false),
        "skipN" to listOf("M6 5l9 7-9 7z" to true, "M18.5 5v14" to false),
        "skipB" to listOf("M18 5l-9 7 9 7z" to true, "M5.5 5v14" to false),
        "moon" to listOf("M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z" to false),
        "clock" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "M12 7v5l3 2" to false),
        "bookmark" to listOf("M6 3h12v18l-6-4.5L6 21z" to false),
        "book" to listOf("M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2z" to false, "M4 21V5" to false),
        "list" to listOf("M8 6h12M8 12h12M8 18h12" to false, "M4 6h.01M4 12h.01M4 18h.01" to false),
        "grid" to listOf("M4.5,3.0h4.0a1.5,1.5 0 0 1 1.5,1.5v4.0a1.5,1.5 0 0 1 -1.5,1.5h-4.0a1.5,1.5 0 0 1 -1.5,-1.5v-4.0a1.5,1.5 0 0 1 1.5,-1.5z" to false, "M15.5,3.0h4.0a1.5,1.5 0 0 1 1.5,1.5v4.0a1.5,1.5 0 0 1 -1.5,1.5h-4.0a1.5,1.5 0 0 1 -1.5,-1.5v-4.0a1.5,1.5 0 0 1 1.5,-1.5z" to false, "M4.5,14.0h4.0a1.5,1.5 0 0 1 1.5,1.5v4.0a1.5,1.5 0 0 1 -1.5,1.5h-4.0a1.5,1.5 0 0 1 -1.5,-1.5v-4.0a1.5,1.5 0 0 1 1.5,-1.5z" to false, "M15.5,14.0h4.0a1.5,1.5 0 0 1 1.5,1.5v4.0a1.5,1.5 0 0 1 -1.5,1.5h-4.0a1.5,1.5 0 0 1 -1.5,-1.5v-4.0a1.5,1.5 0 0 1 1.5,-1.5z" to false),
        "sort" to listOf("M7 4v16" to false, "m3 16 4 4 4-4" to false, "M14 6h7M14 11h5M14 16h3" to false),
        "flame" to listOf("M12 3c1 3.2 5 5.2 5 10a5 5 0 0 1-10 0c0-2 1-3.2 2-4.2.2 1.4.9 2.2 1.8 2.6C10.4 8.6 10.6 5.8 12 3Z" to false),
        "az" to listOf("M5 10 8 4l3 6M6 8.4h4M5 14h6l-6 6h6M17 5v14m0 0-2.5-2.5M17 19l2.5-2.5" to false),
        "za" to listOf("M5 4h6L5 10h6M5 20l3-6 3 6M6 18.4h4M17 19V5m0 0-2.5 2.5M17 5l2.5 2.5" to false),
        "refresh" to listOf("M20 11a8 8 0 1 0-2.3 5.7" to false, "M20 4v7h-7" to false),
        "ban" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "m5.6 5.6 12.8 12.8" to false),
        "restore" to listOf("M4 12a8 8 0 1 0 2.3-5.6" to false, "M4 4v4h4" to false),
        "user" to listOf("M8.0,8.0a4.0,4.0 0 1,0 8.0,0a4.0,4.0 0 1,0 -8.0,0" to false, "M4 21a8 8 0 0 1 16 0" to false),
        "out" to listOf("M15 4h4v16h-4" to false, "M10 17l5-5-5-5" to false, "M15 12H3" to false),
        "wa" to listOf("M20 11.6a8.1 8.1 0 0 1-12.1 7.1L3.5 20l1.3-4.2A8.1 8.1 0 1 1 20 11.6z" to false, "M9 8.6c0 3 2.4 5.9 5.6 6.4l1-1.4-1.9-1-.9.8a5 5 0 0 1-2.4-2.4l.8-.9-1-1.9z" to false),
        "msg" to listOf("M4 5h16v11H9l-5 4z" to false),
        "reply" to listOf("M10 8 5 12l5 4" to false, "M5 12h9a5 5 0 0 1 5 5v1" to false),
        "send" to listOf("M4 12 20 4l-6 16-3-7z" to false, "M11 13l9-9" to false),
        "plus" to listOf("M12 5v14" to false, "M5 12h14" to false),
        "undo" to listOf("M9 14 4 9l5-5" to false, "M4 9h10.5a5.5 5.5 0 0 1 0 11H11" to false),
        "text" to listOf("M5 6V4h14v2" to false, "M12 4v16" to false, "M9 20h6" to false),
        "pen" to listOf("M4 20h4L19 9a2.8 2.8 0 0 0-4-4L4 16z" to false, "m13.5 6.5 4 4" to false),
        "eraser" to listOf("m7 21-4-4a2 2 0 0 1 0-2.8L13.2 4a2 2 0 0 1 2.8 0L21 9a2 2 0 0 1 0 2.8L11.8 21z" to false, "M22 21H7" to false, "m5 11 9 9" to false),
        "circle" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false),
        "square" to listOf("M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4z" to false),
        "sparkle" to listOf("M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z" to false, "M19 15l.8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8z" to false),
        "layers" to listOf("m12 3 9 5-9 5-9-5z" to false, "m3 13 9 5 9-5" to false),
        "smile" to listOf("M3.0,12.0a9.0,9.0 0 1,0 18.0,0a9.0,9.0 0 1,0 -18.0,0" to false, "M8.5 14.5s1.3 1.8 3.5 1.8 3.5-1.8 3.5-1.8" to false, "M9 9.5h.01" to false, "M15 9.5h.01" to false),
        "palette" to listOf("M12 3.500a8.500 8.500 0 1 0 0 17c1.700 0 2.300-1.200 1.800-2.500-.6-1.500.3-2.800 1.900-2.800h2c1.700 0 2.800-1.200 2.800-3.100C20.500 7.100 16.700 3.500 12 3.500z" to false, "M7.700 12.500h.01M9.500 8.300h.01M14 7.700h.01" to false),
        "image" to listOf("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z" to false, "m3 16 5-5 4 4 3-3 6 6" to false, "M8.5 9h.01" to false),
        "bell" to listOf("M6 16V11a6 6 0 1 1 12 0v5l2 2H4z" to false, "M10 21h4" to false),
        "check" to listOf("m5 12 4 4 10-10" to false),
        "mail" to listOf("M3 7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z" to false, "m3 7 9 6 9-6" to false),
        "lock" to listOf("M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1z" to false, "M8 11V7a4 4 0 0 1 8 0v4" to false),
        "tv" to listOf("M4 7h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1z" to false, "m8 3 4 4 4-4" to false),
        "cloud" to listOf("M7 18a5 5 0 1 1 1-9.9A6 6 0 0 1 19 10a4 4 0 0 1 0 8z" to false, "m9.5 13.5 2.5-2.5 2.5 2.5" to false, "M12 11v6" to false),
        "gift" to listOf("M20 12v9H4v-9" to false, "M2 7h20v5H2z" to false, "M12 21V7" to false, "M12 7H7.5a2.5 2.5 0 0 1 0-5C11 2 12 7 12 7z" to false, "M12 7h4.5a2.5 2.5 0 0 0 0-5C13 2 12 7 12 7z" to false),
        "doc" to listOf("M6 3h9l4 4v14H6z" to false, "M14 3v5h5" to false, "M9 13h7M9 17h5" to false),
        "shield" to listOf("M12 3 5 6v6c0 4.5 3 7.5 7 9 4-1.5 7-4.5 7-9V6z" to false),
        "trash" to listOf("M4 7h16" to false, "M9 7V4h6v3" to false, "M6 7l1 13h10l1-13" to false),
        "copy" to listOf("M11.2,9h6.6a2.2,2.2 0 0 1 2.2,2.2v6.6a2.2,2.2 0 0 1 -2.2,2.2h-6.6a2.2,2.2 0 0 1 -2.2,-2.2v-6.6a2.2,2.2 0 0 1 2.2,-2.2z" to false, "M5 15V6a2 2 0 0 1 2-2h8" to false),
        "eyeOff" to listOf("M3 3l18 18" to false, "M10.6 5.1A9.8 9.8 0 0 1 12 5c5 0 9 4.5 10 7a13 13 0 0 1-3 4.2M6.6 6.6C4.4 8 2.8 10.1 2 12c1 2.5 5 7 10 7 1.6 0 3.1-.4 4.4-1.1" to false, "M9.9 9.9a3 3 0 0 0 4.2 4.2" to false),
    )
    private val cache = HashMap<String, ImageVector>()

    /** Ikon garis (warna mengikuti tint Icon). weight = tebal garis seperti versi web (bawaan 1.8). */
    fun get(name: String, weight: Float = 1.8f): ImageVector = cache.getOrPut("$name/$weight") {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for ((d, filled) in PATHS[name].orEmpty()) {
            val nodes = PathParser().parsePathString(d).toNodes()
            if (filled) b.addPath(nodes, fill = SolidColor(Color.Black))
            else b.addPath(nodes, stroke = SolidColor(Color.Black), strokeLineWidth = weight, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        b.build()
    }
}
