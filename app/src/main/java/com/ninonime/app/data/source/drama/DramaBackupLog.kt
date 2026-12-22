package com.ninonime.app.data.source.drama

import android.util.Log
import com.ninonime.app.data.source.VideoStream

/**
 * Jejak singkat rantai server cadangan (logcat, tag `NinoBackup`): sumber + tahap yang kosong/gagal + kunci episode.
 * Dipakai untuk melacak kenapa sebuah server susulan tidak muncul di lembar "Pilih Server" tanpa menebak-nebak.
 */
internal object DramaBackupLog {
    private const val TAG = "NinoBackup"

    fun step(source: String, episodeKey: String, what: String) {
        runCatching { Log.d(TAG, "$source · $what · $episodeKey") }
    }

    /** Catat tiap butir yang benar-benar dikembalikan (nama server, Direct/Web, potongan URL) agar isi hasil terlihat langsung. */
    fun items(source: String, episodeKey: String, out: List<VideoStream>) {
        if (out.isEmpty()) {
            step(source, episodeKey, "hasil kosong")
            return
        }
        for (s in out) step(source, episodeKey, "→ ${s.serverName} ${if (s.isEmbed) "Web" else "Direct"} ${s.url.take(90)}")
    }
}
