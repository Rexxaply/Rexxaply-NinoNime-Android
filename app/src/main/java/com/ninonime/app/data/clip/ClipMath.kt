package com.ninonime.app.data.clip

/**
 * Logika murni Clip & media (tanpa API Android): jenis media dari URL, serta batas pegangan timeline trimmer.
 * Dipakai pemutar utama, pratinjau Clip, dan ekspor Clip; diuji di jvm-tests (ClipMathTest).
 */
object ClipMath {
    enum class Kind { HLS, DASH, OTHER }

    /** Jenis media: HLS bila ditandai sumbernya ([hlsFlag], mis. master Pentos `config-<n>.json?t=`) atau URL-nya `.m3u8`. */
    fun kindOf(url: String, hlsFlag: Boolean): Kind {
        val u = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            hlsFlag || u.endsWith(".m3u8") || url.contains(".m3u8", ignoreCase = true) -> Kind.HLS
            u.endsWith(".mpd") -> Kind.DASH
            else -> Kind.OTHER
        }
    }

    /** Berkas lokal (bukan jaringan): tidak butuh header, cookie, atau token. */
    fun isLocal(url: String): Boolean = url.startsWith("file:") || url.startsWith("content:")

    /** Bagian timeline yang sedang diseret. */
    enum class Target { START, END, PLAYHEAD }

    /** Posisi x (0..[width]) → milidetik di jendela [winStart]..[winStart]+[win]. */
    fun xToMs(x: Float, width: Float, winStart: Long, win: Long): Long {
        if (width <= 0f || win <= 0L || x.isNaN()) return winStart
        return winStart + ((x / width).coerceIn(0f, 1f) * win).toLong()
    }

    /** Milidetik → pecahan 0..1 di jendela (di luar jendela dijepit ke tepi). */
    fun msToFrac(ms: Long, winStart: Long, win: Long): Float =
        if (win <= 0L) 0f else ((ms - winStart).toFloat() / win).coerceIn(0f, 1f)

    /**
     * Pegangan mana yang diambil saat sentuhan dimulai di [x]: yang terdekat dalam radius [slop] (px), mengutamakan
     * pegangan awal/akhir di atas playhead bila berimpit. Di luar radius semua pegangan = playhead (tekan di mana saja untuk menggeser).
     */
    fun pick(x: Float, startX: Float, endX: Float, headX: Float, slop: Float): Target {
        val ds = Math.abs(x - startX); val de = Math.abs(x - endX); val dh = Math.abs(x - headX)
        val handle = if (ds <= de) Target.START to ds else Target.END to de
        return if (handle.second <= slop && handle.second <= dh + slop / 2) handle.first else Target.PLAYHEAD
    }

    /** Awal baru saat pegangan kiri diseret ke [ms]: panjang tetap di [minMs]..[maxMs] terhadap akhir [end], tak kurang dari 0. */
    fun clampStart(ms: Long, end: Long, minMs: Long, maxMs: Long): Long =
        ms.coerceAtMost(end - minMs).coerceAtLeast((end - maxMs).coerceAtLeast(0L)).coerceAtLeast(0L)

    /** Akhir baru saat pegangan kanan diseret ke [ms]: panjang tetap di [minMs]..[maxMs] terhadap awal [start], tak lewat [dur]. */
    fun clampEnd(ms: Long, start: Long, dur: Long, minMs: Long, maxMs: Long): Long =
        ms.coerceAtLeast(start + minMs).coerceAtMost(minOf(dur, start + maxMs)).coerceAtLeast(start)

    /** Playhead selalu di dalam rentang klip. */
    fun clampHead(ms: Long, start: Long, end: Long): Long = if (end < start) start else ms.coerceIn(start, end)

    /** Pecahan bilah buffer (0..1) dari posisi tersangga dan durasi; tak pernah di bawah [progress]. */
    fun bufferFrac(bufferedMs: Long, durMs: Long, progress: Float): Float =
        if (durMs <= 0L) 0f else maxOf(progress, (bufferedMs.toFloat() / durMs).coerceIn(0f, 1f))

    /** Teks "m:ss / m:ss" posisi relatif dalam klip. */
    fun relLabel(posMs: Long, start: Long, end: Long): String {
        fun f(ms: Long): String { val t = (ms / 1000).coerceAtLeast(0); return "${t / 60}:${(t % 60).toString().padStart(2, '0')}" }
        return "${f(clampHead(posMs, start, end) - start)} / ${f(end - start)}"
    }
}
