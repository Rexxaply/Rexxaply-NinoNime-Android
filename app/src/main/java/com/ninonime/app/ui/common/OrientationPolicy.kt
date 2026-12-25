package com.ninonime.app.ui.common

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.util.DisplayMetrics

/**
 * Aturan orientasi layar. Tablet = LAYAR FISIK (sisi terpendek ≥ 600dp pada kepadatan bawaan perangkat), bukan ukuran jendela, jadi tidak
 * berubah oleh jendela sempit maupun pengaturan "Ukuran tampilan".
 */
object OrientationPolicy {
    fun isTablet(a: Activity): Boolean {
        val stable = DisplayMetrics.DENSITY_DEVICE_STABLE / 160f
        val minPx = if (Build.VERSION.SDK_INT >= 30) a.windowManager.maximumWindowMetrics.bounds.let { minOf(it.width(), it.height()) }
        else a.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }
        return minPx / stable >= 600f || a.resources.configuration.smallestScreenWidthDp >= 600
    }

    /** HP selalu tegak; tablet bebas diputar, sama untuk NinoNime dan Ninokuu. */
    fun apply(a: Activity) {
        a.requestedOrientation = if (isTablet(a)) ActivityInfo.SCREEN_ORIENTATION_FULL_USER else ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
    }
}
