package com.ninonime.app.ui.player

/**
 * Menunggu satu server sampai videonya siap (murni, diuji di jvm-tests). Dua tahap:
 * - belum ada jawaban sama sekali: paling lama [silentMs];
 * - sudah menjawab tetapi videonya belum terbaca: paling lama [readyMs] sejak jawaban pertamanya, supaya jaringan lambat tidak dianggap mati.
 * Semua waktu dari jam yang sama (ms). [answered] boleh dipanggil dari utas mana pun.
 */
class ServerWait(private val startedAt: Long, private val silentMs: Long, private val readyMs: Long = READY_MS) {
    @Volatile private var answeredAt = -1L
    var ready = false
        private set

    /** Server membalas permintaan videonya dengan sukses. */
    fun answered(now: Long) { if (answeredAt < 0) answeredAt = now }

    /**
     * ExoPlayer melapor isi video. Tepat saat media dipasang ia sudah melapor isi sementara ([placeholder]) sebelum menghubungi server,
     * jadi laporan itu tidak berarti servernya menjawab.
     */
    fun timeline(empty: Boolean, placeholder: Boolean) { if (!empty && !placeholder) ready = true }

    /** Sisa waktu tunggu; nol atau kurang = server dianggap tidak merespons. */
    fun left(now: Long): Long = if (answeredAt >= 0) answeredAt + readyMs - now else startedAt + silentMs - now

    companion object { const val READY_MS = 25_000L }
}

/** Posisi mulai saat server berganti. Halaman web tidak melaporkan posisinya, jadi dari sana dipakai posisi terakhir sebelum halaman itu dibuka. */
fun startPosition(resume: Boolean, fromWeb: Boolean, resumeMs: Long, playerMs: Long): Long = if (resume || fromWeb) resumeMs else playerMs
