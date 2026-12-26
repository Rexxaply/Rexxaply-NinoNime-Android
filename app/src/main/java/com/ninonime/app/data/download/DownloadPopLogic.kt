package com.ninonime.app.data.download

import java.util.Locale

/** Teks angka unduhan yang sama di pop-up, notifikasi, dan halaman Unduhan (HP dan PC). */
object DlText {
    private const val MB = 1048576.0

    /** "0 MB", "8.4 MB", "110 MB", "1.2 GB". */
    fun size(bytes: Long): String {
        if (bytes <= 0) return "0 MB"
        val m = bytes / MB
        return when {
            m >= 1000 -> String.format(Locale.US, "%.1f GB", m / 1024)
            m < 10 -> String.format(Locale.US, "%.1f MB", m)
            else -> "${m.toInt()} MB"
        }
    }

    /** "5.7 MB/s"; kosong selama kecepatannya belum terukur. */
    fun speed(bytesPerSec: Long): String = when {
        bytesPerSec <= 0 -> ""
        bytesPerSec < MB / 10 -> "${(bytesPerSec / 1024).coerceAtLeast(1)} KB/s"
        else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / MB)
    }

    fun percent(fraction: Float): String = "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%"

    /** "110 MB / 262 MB"; [guess] = totalnya perkiraan (komik), total belum diketahui = hanya yang sudah terunduh. */
    fun progress(done: Long, total: Long, guess: Boolean = false): String =
        if (total <= 0) size(done) else "${size(done)} / ${if (guess) "±" else ""}${size(maxOf(total, done))}"

    /** Potongan yang ada isinya dirangkai dengan titik tengah. */
    fun line(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString(" · ")
}

/** Keadaan satu unduhan untuk ditampilkan. */
enum class DlPhase { WAITING, RUNNING, DONE, FAILED }

/** Satu unduhan (episode, batch, atau chapter komik) dalam bentuk yang sama untuk pop-up dan notifikasi. */
data class DlSnap(
    val key: String, val title: String, val cover: String,
    /** "Episode 3 · 720p", "Batch 720p", "Ch. 12 · 2/10 chapter". */
    val detail: String,
    val phase: DlPhase, val fraction: Float, val done: Long, val total: Long, val speed: Long,
    val comic: Boolean = false,
    /** Situs komik tidak memberi ukuran, jadi [total] dihitung dari halaman yang sudah masuk. */
    val guess: Boolean = false,
    /** Tampil di tempat kecepatan selama belum ada angkanya: "Menyiapkan", "Mengekstrak". */
    val note: String = "",
    /** Penunjuk episode di daftar tersimpan; dipakai memastikan unduhannya benar selesai. */
    val animeId: Int = 0, val episode: Int = 0,
    /** Situs asal komik, untuk memuat sampulnya. */
    val src: String = "",
) {
    val speedText: String get() = when (phase) {
        DlPhase.DONE -> "Selesai"
        DlPhase.FAILED -> "Gagal"
        DlPhase.WAITING -> "Menunggu"
        DlPhase.RUNNING -> note.ifEmpty { DlText.speed(speed).ifEmpty { "Menyiapkan" } }
    }
    val percentText: String get() = DlText.percent(fraction)
    val sizeText: String get() = DlText.progress(done, total, guess)
}

/** Keadaan akhir untuk ditampilkan: selesai = penuh, gagal = berhenti di tempatnya. */
fun DlSnap.end(phase: DlPhase): DlSnap =
    if (phase == DlPhase.DONE) copy(phase = phase, fraction = 1f, done = maxOf(done, total), speed = 0) else copy(phase = phase, speed = 0)

/** Perkiraan ukuran seluruh unduhan komik dari halaman yang sudah masuk; 0 = belum cukup data untuk menebak. */
fun guessTotal(done: Long, fraction: Float): Long = if (done <= 0 || fraction < .02f) 0 else (done / fraction.coerceAtMost(1f)).toLong()

/** Kecepatan rata-rata dari potongan yang datang, dihitung ulang paling cepat tiap [windowMs]. */
class SpeedMeter(private val windowMs: Long = 700) {
    private var since = 0L
    private var bytes = 0L
    var value = 0L
        private set

    fun add(size: Long, now: Long): Long {
        if (since == 0L) since = now
        bytes += size
        val dt = now - since
        if (dt >= windowMs) { value = bytes * 1000 / dt; since = now; bytes = 0 }
        return value
    }

    fun reset() { since = 0; bytes = 0; value = 0 }
}

/**
 * Aturan tampil pop-up unduhan, tanpa Compose supaya bisa diuji.
 * - Unduhan baru: terbuka besar ([expanded]) lalu mengecil lewat [collapse].
 * - [dismiss]: tidak tampil lagi sampai antrean itu habis, walau antreannya ditambah, dijeda, atau halamannya berganti.
 * - Antrean yang sudah ada saat aplikasi dibuka hanya tampil sebagai kartu mini.
 */
data class PopState(
    val known: Set<String>? = null,
    val expanded: Boolean = false,
    val dismissed: Boolean = false,
    /** Naik tiap kali terbuka besar, supaya hitungan 5 detiknya diulang. */
    val turn: Int = 0,
) {
    /** [live] = unduhan yang belum selesai: menunggu, berjalan, atau dijeda. */
    fun seen(live: Set<String>): PopState = when {
        known == null -> copy(known = live)
        live.isEmpty() -> PopState(emptySet(), turn = turn)
        (live - known).isEmpty() -> this
        dismissed -> copy(known = known + live)
        else -> copy(known = known + live, expanded = true, turn = turn + 1)
    }

    fun collapse(): PopState = if (expanded) copy(expanded = false) else this
    fun dismiss(): PopState = copy(expanded = false, dismissed = true)

    companion object { const val OPEN_MS = 5_000L; const val END_MS = 3_500L }
}
