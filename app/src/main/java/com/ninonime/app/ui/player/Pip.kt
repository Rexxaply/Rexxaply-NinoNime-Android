package com.ninonime.app.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.core.content.ContextCompat
import java.lang.ref.WeakReference

/**
 * Picture-in-Picture pemutar, dengan tombol mundur 5 dtk / putar-jeda / maju 5 dtk (stream embed: tanpa tombol, kendali ada di halamannya).
 * MainActivity memanggil [attach] saat dibuat, [onUserLeave] dari onUserLeaveHint, dan [onModeChanged] dari onPictureInPictureModeChanged.
 */
object Pip {
    private const val ACTION = "com.ninonime.app.PIP"
    private var act: WeakReference<Activity>? = null
    private var receiver: BroadcastReceiver? = null

    val supported get() = Build.VERSION.SDK_INT >= 26

    fun attach(a: Activity) {
        act = WeakReference(a)
        if (receiver != null) return
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.getIntExtra("cmd", 0)) { 1 -> PlayerHost.seekBy(-5_000); 2 -> PlayerHost.toggle(); 3 -> PlayerHost.seekBy(5_000) }
            }
        }
        ContextCompat.registerReceiver(a.applicationContext, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun action(ctx: Context, cmd: Int, icon: Int, title: String): RemoteAction {
        val pi = PendingIntent.getBroadcast(
            ctx, cmd, Intent(ACTION).setPackage(ctx.packageName).putExtra("cmd", cmd),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return RemoteAction(Icon.createWithResource(ctx, icon), title, title, pi)
    }

    private fun params(a: Activity): PictureInPictureParams? {
        if (!supported) return null
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (!PlayerHost.isEmbed) b.setActions(listOf(
            action(a, 1, android.R.drawable.ic_media_rew, "Mundur 5 detik"),
            if (PlayerHost.playing) action(a, 2, android.R.drawable.ic_media_pause, "Jeda") else action(a, 2, android.R.drawable.ic_media_play, "Putar"),
            action(a, 3, android.R.drawable.ic_media_ff, "Maju 5 detik"),
        ))
        // Android 12+: masuk PiP otomatis saat ke layar utama selagi video diputar
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(!PlayerHost.casting && PlayerHost.clipSrc == null && PlayerHost.mode != PlayerHost.Mode.HIDDEN && (PlayerHost.playing || PlayerHost.isEmbed)).setSeamlessResizeEnabled(true)
        return b.build()
    }

    /** Perbarui tombol & izin masuk otomatis (dipanggil saat status putar berubah). */
    fun update() {
        val a = act?.get() ?: return
        if (!supported) return
        runCatching { params(a)?.let(a::setPictureInPictureParams) }
    }

    /** Masuk PiP sekarang (tombol di pemutar). false bila tidak didukung / ditolak sistem. */
    fun enter(): Boolean {
        val a = act?.get() ?: return false
        if (!supported || PlayerHost.mode == PlayerHost.Mode.HIDDEN || PlayerHost.clipSrc != null || PlayerHost.casting) return false
        return runCatching { a.enterPictureInPictureMode(params(a)!!) }.getOrDefault(false)
    }

    /** Pengguna menekan Home: Android < 12 masuk PiP manual bila video sedang diputar. */
    fun onUserLeave() { if (Build.VERSION.SDK_INT in 26..30 && PlayerHost.clipSrc == null && PlayerHost.mode != PlayerHost.Mode.HIDDEN && PlayerHost.playing) enter() }

    fun onModeChanged(inPip: Boolean) { PlayerHost.inPip = inPip }
}
