package com.ninonime.app.data.source.drama

import android.util.Log

/**
 * Jejak singkat rantai server cadangan (logcat, tag `NinoBackup`): sumber + tahap yang kosong/gagal + kunci episode.
 * Dipakai untuk melacak kenapa sebuah server susulan tidak muncul di lembar "Pilih Server" tanpa menebak-nebak.
 */
internal object DramaBackupLog {
    private const val TAG = "NinoBackup"

    fun step(source: String, episodeKey: String, what: String) {
        runCatching { Log.d(TAG, "$source · $what · $episodeKey") }
    }
}
