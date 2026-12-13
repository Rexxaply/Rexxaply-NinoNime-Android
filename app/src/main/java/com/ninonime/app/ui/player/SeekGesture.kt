package com.ninonime.app.ui.player

/**
 * Hitungan murni untuk gestur pemutar Direct (tanpa API Android/Compose, diuji di jvm-tests):
 * geser horizontal = geser waktu (hanya pratinjau, seek dijalankan saat jari lepas) dan tekan-tahan = 2x.
 */
object SeekGesture {
    /** Satu lebar layar penuh ≈ 100 detik. */
    const val SPAN_MS = 100_000L
    /** Tekan-tahan ini (ms, tanpa bergeser) memasuki mode 2x. */
    const val HOLD_MS = 350L
    const val HOLD_SPEED = 2f

    /** Selisih waktu untuk geseran [dxPx] di layar selebar [widthPx]; 0 bila lebar tak valid. */
    fun deltaMs(dxPx: Float, widthPx: Float): Long =
        if (widthPx <= 0f) 0L else (dxPx / widthPx * SPAN_MS).toLong()

    /** Posisi pratinjau = [startMs] + selisih geseran, dijepit 0..[durMs]. Durasi ≤ 0 → tetap di [startMs]. */
    fun preview(startMs: Long, dxPx: Float, widthPx: Float, durMs: Long): Long =
        if (durMs <= 0L) startMs else (startMs + deltaMs(dxPx, widthPx)).coerceIn(0L, durMs)

    /** Awal sentuhan terlalu mepet tepi kiri/kanan (area gestur kembali sistem) → geser waktu diabaikan. */
    fun isEdgeStart(x: Float, widthPx: Float, edgePx: Float): Boolean = x < edgePx || x > widthPx - edgePx

    /** Pecahan 0..1 posisi [posMs] pada [durMs] untuk garis progres. */
    fun fraction(posMs: Long, durMs: Long): Float = if (durMs <= 0L) 0f else (posMs.toFloat() / durMs).coerceIn(0f, 1f)

    /** MM:SS, atau H:MM:SS bila [withHours]. Negatif dianggap 0. */
    fun clock(ms: Long, withHours: Boolean): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val ss = s % 60
        fun p(v: Long) = if (v < 10) "0$v" else "$v"
        return if (withHours) "$h:${p(m)}:${p(ss)}" else "${p(s / 60)}:${p(ss)}"
    }

    /** Waktu tujuan "MM:SS / MM:SS" (jam dipakai kedua sisi bila durasi ≥ 1 jam). */
    fun label(posMs: Long, durMs: Long): String {
        val h = durMs >= 3_600_000L
        return "${clock(posMs, h)} / ${clock(durMs, h)}"
    }

    /** Selisih singkat bertanda: "+00:12" / "-00:08" (jam bila ≥ 1 jam); nol → "+00:00". */
    fun deltaLabel(deltaMs: Long): String {
        val a = kotlin.math.abs(deltaMs)
        return (if (deltaMs < 0) "-" else "+") + clock(a, a >= 3_600_000L)
    }
}
