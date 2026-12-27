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
    /** Jeda minimum antar seek pratinjau selama menggeser. */
    const val SCRUB_INTERVAL_MS = 250L

    /** Seek pratinjau boleh dijalankan: sudah ≥ [SCRUB_INTERVAL_MS] sejak seek terakhir DAN tujuan berubah. */
    fun shouldScrubSeek(nowMs: Long, lastAtMs: Long, targetMs: Long, lastTargetMs: Long): Boolean =
        targetMs != lastTargetMs && nowMs - lastAtMs >= SCRUB_INTERVAL_MS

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

/**
 * Tumpukan lompat ±5 dtk ala YouTube (murni, diuji di jvm-tests). Ketukan ganda pertama membuka jendela [WINDOW_MS]; tiap ketukan di sisi
 * yang sama selama jendela terbuka menambah tumpukan dan memperpanjang jendela; sisi berlawanan / jendela habis = mulai dari awal.
 */
object SkipStack {
    const val WINDOW_MS = 650L
    const val STEP_MS = 5_000L
    /** Jeda maksimum antar dua ketukan agar dianggap ketuk ganda (membuka tumpukan). */
    const val DOUBLE_TAP_MS = 300L

    data class State(val fwd: Boolean, val count: Int, val at: Long) {
        /** Total lompatan bertanda dalam ms. */
        val totalMs get() = (if (fwd) 1 else -1) * count * STEP_MS
    }

    fun active(s: State?, now: Long): Boolean = s != null && now - s.at < WINDOW_MS

    /** Ketukan di sisi [fwd] pada waktu [now]: tambah tumpukan bila sisi sama & jendela terbuka, selain itu mulai baru (count = 1). */
    fun tap(s: State?, fwd: Boolean, now: Long): State =
        if (s != null && active(s, now) && s.fwd == fwd) State(fwd, s.count + 1, now) else State(fwd, 1, now)

    /** "+5s" / "+10s" / "-15s". */
    fun label(s: State): String = (if (s.fwd) "+" else "-") + (s.count * (STEP_MS / 1000)) + "s"
}

/**
 * Satu rangkaian ketuk ganda beserta nasib kendali pemutar. [restoreControlsOnEnd] dicatat SEKALI saat rangkaiannya dimulai: ketukan
 * berikutnya (juga pindah sisi) tidak mengubahnya, karena sesudah ketukan pertama kendalinya memang sudah disembunyikan.
 * Bilah waktu terpisah dari kendali: selama rangkaiannya berjalan bilah itu selalu tampil (lihat [SkipFlow.seekBar]).
 */
data class SkipRun(
    /** Tumpukan yang sedang tampil; null = tidak ada, atau tulisannya sedang memudar. */
    val stack: SkipStack.State? = null,
    val running: Boolean = false,
    val restoreControlsOnEnd: Boolean = false,
    /** Ketukan pertama yang belum jelas tunggal atau ganda. */
    val first: First? = null,
) {
    /** [shown] = kendali tampil saat ketukan ini; [restore] = kendali harus ada setelah rangkaian yang mungkin dimulainya. */
    data class First(val at: Long, val shown: Boolean, val restore: Boolean)
}

/** Aturan [SkipRun] (murni, diuji di jvm-tests). */
object SkipFlow {
    /** Lama tulisannya memudar; kendali baru dimunculkan lagi sesudahnya. */
    const val FADE_MS = 200L

    /**
     * Satu ketukan. Hasil dengan [SkipRun.first] terisi = tunggu dulu [SkipStack.DOUBLE_TAP_MS], jangan mengubah tampilan apa pun;
     * selain itu ketukan ini melompat 5 detik dan kendalinya disembunyikan; yang tersisa hanya bilah waktunya.
     */
    fun tap(r: SkipRun, fwd: Boolean, now: Long, controlsShown: Boolean): SkipRun {
        val first = r.first?.takeIf { now - it.at <= SkipStack.DOUBLE_TAP_MS }
        if (first == null && !SkipStack.active(r.stack, now)) return r.copy(first = SkipRun.First(now, controlsShown, controlsShown || r.running && r.restoreControlsOnEnd))
        return SkipRun(SkipStack.tap(r.stack, fwd, now), running = true, restoreControlsOnEnd = if (r.running) r.restoreControlsOnEnd else first?.restore ?: controlsShown)
    }

    /**
     * Bilah waktu + tulisan waktunya tampil: bersama kendali, selama rangkaian ketuk ganda (sampai tulisannya selesai memudar), dan selama
     * menggeser waktu. Setelah rangkaiannya selesai ia hanya tinggal bila kendalinya kembali.
     */
    fun seekBar(r: SkipRun, controlsShown: Boolean, scrubbing: Boolean = false): Boolean = controlsShown || r.running || scrubbing

    /**
     * Jarak subtitle dari dasar video (dp) supaya tidak tertutup. Layar penuh ([full]): setinggi kendali bila tampil atau sebentar lagi
     * kembali (jadi subtitle tidak naik turun), setinggi bilah waktu bila hanya bilah itu yang tampil. Mode tegak: videonya pendek, jadi
     * subtitle cukup duduk tepat di atas bilah waktu dan tidak naik sampai ke tombol tengah.
     */
    fun subtitleLift(r: SkipRun, controlsShown: Boolean, full: Boolean): Int = when {
        !full -> if (seekBar(r, controlsShown)) 20 else 0
        controlsShown || r.running && r.restoreControlsOnEnd -> 68
        r.running -> 36
        else -> 0
    }

    /** Ternyata ketukan tunggal: kendalinya dibalik dari yang terlihat saat diketuk. */
    fun showAfterSingle(r: SkipRun): Boolean = r.first?.shown == false
    fun single(r: SkipRun): SkipRun = r.copy(first = null)

    /** Tidak ada ketukan lagi: tulisannya mulai memudar, rangkaiannya belum selesai. */
    fun fade(r: SkipRun): SkipRun = r.copy(stack = null)
    /** Sudah memudar. Dipanggil setelah [SkipRun.restoreControlsOnEnd] dibaca. */
    fun end(r: SkipRun): SkipRun = SkipRun(first = r.first)
}
