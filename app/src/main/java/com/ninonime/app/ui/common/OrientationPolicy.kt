package com.ninonime.app.ui.common

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.util.DisplayMetrics

/**
 * Aturan orientasi layar. Tablet = LAYAR FISIK (sisi terpendek ≥ 600dp pada kepadatan bawaan perangkat), bukan ukuran jendela:
 * di tablet, Mode Baca (Ninokuu) meminta potret sehingga sistem menampilkannya sebagai jendela sempit di tengah layar landscape; ukuran jendela itu
 * ikut menyempit (smallestScreenWidthDp < 600), sehingga pengecekan berbasis jendela salah mengira "ini HP" dan orientasi tidak pernah dilepas lagi
 * waktu kembali ke NinoNime. Ukuran layar fisik tidak berubah oleh jendela sempit maupun pengaturan "Ukuran tampilan".
 */
object OrientationPolicy {
    fun isTablet(a: Activity): Boolean {
        val stable = DisplayMetrics.DENSITY_DEVICE_STABLE / 160f
        val minPx = if (Build.VERSION.SDK_INT >= 30) a.windowManager.maximumWindowMetrics.bounds.let { minOf(it.width(), it.height()) }
        else a.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }
        return minPx / stable >= 600f || a.resources.configuration.smallestScreenWidthDp >= 600
    }

    /** HP: selalu tegak. Tablet: Mode Tonton (NinoNime) bebas diputar (termasuk landscape), Mode Baca (Ninokuu) tegak mengikuti sensor. */
    fun apply(a: Activity, readMode: Boolean) {
        a.requestedOrientation = when {
            !isTablet(a) -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            readMode -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
    }

    /** Tablet yang sedang landscape saat masuk Mode Baca: beri tahu bahwa mode ini tegak. */
    fun needsPortraitNotice(a: Activity): Boolean = isTablet(a) && a.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
}
