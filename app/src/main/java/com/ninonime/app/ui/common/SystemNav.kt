package com.ninonime.app.ui.common

import android.app.Activity
import android.os.Build
import android.provider.Settings
import android.view.WindowInsets
import androidx.core.view.WindowInsetsCompat

/** Cara HP ini berpindah aplikasi: usapan (garis kecil di bawah) atau tombol. */
object SystemNav {
    /**
     * Bilah yang boleh disembunyikan di layar penuh. Pada navigasi usapan bilah bawah dibiarkan: bila ikut disembunyikan, Android memakai usapan
     * pertama hanya untuk memunculkannya, sehingga pulang ke Home atau Kembali harus diusap dua kali.
     */
    fun hideable(act: Activity): Int = if (gestures(act)) WindowInsetsCompat.Type.statusBars() else WindowInsetsCompat.Type.systemBars()

    private fun gestures(act: Activity): Boolean {
        val mode = runCatching { Settings.Secure.getInt(act.contentResolver, "navigation_mode", -1) }.getOrDefault(-1)
        if (mode == 2) return true
        if (Build.VERSION.SDK_INT < 30) return false
        // sebagian merek tidak mengisi setelan di atas: navigasi usapan tidak punya tombol yang bisa diketuk di tepi layar
        val tap = act.window.decorView.rootWindowInsets?.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement()) ?: return false
        return tap.bottom == 0 && tap.left == 0 && tap.right == 0
    }
}
