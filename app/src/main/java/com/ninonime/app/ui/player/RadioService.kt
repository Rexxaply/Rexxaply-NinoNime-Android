package com.ninonime.app.ui.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.ninonime.app.NinoActivity
import com.ninonime.app.R
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Menjaga Radio anime tetap berbunyi saat layar mati atau aplikasinya ditinggalkan, dengan kontrol di notifikasi, layar kunci, dan tombol
 * headset. Keadaannya milik [RadioHost]; layanan ini hanya mencerminkannya. Dijeda lama = ditutup sendiri.
 */
class RadioService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null
    private var session: MediaSession? = null
    private var art: Bitmap? = null
    private var artUrl = ""
    private var last: List<Any?> = emptyList()
    private var lastPos = 0L
    private var lastAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Radio anime", NotificationManager.IMPORTANCE_LOW).apply { description = "Kontrol selama Radio anime diputar" })
        if (session == null) session = open()
        session?.isActive = true
        act(intent?.action)
        refresh(force = true)      // startForeground wajib dipanggil segera, juga bila radionya sudah telanjur berhenti
        if (loop?.isActive != true) loop = scope.launch {
            var still = 0L
            while (!RadioHost.parked) {
                delay(500)
                refresh()
                if (RadioHost.playing || RadioHost.loading) still = 0L
                else if (still == 0L) still = SystemClock.elapsedRealtime()
                else if (SystemClock.elapsedRealtime() - still > IDLE_MS) RadioHost.stop()
            }
            session?.isActive = false
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Aplikasinya disingkirkan dari daftar aplikasi terakhir: radio yang berbunyi lanjut terus, yang dijeda ikut ditutup. */
    override fun onTaskRemoved(rootIntent: Intent?) { if (!RadioHost.playing && !RadioHost.loading) RadioHost.stop() }

    override fun onDestroy() { scope.cancel(); session?.release(); session = null; super.onDestroy() }

    private fun act(a: String?) {
        when (a) {
            TOGGLE -> if (RadioHost.playing || RadioHost.loading) RadioHost.pause() else RadioHost.play()
            NEXT -> RadioHost.next(); PREV -> RadioHost.prev(); STOP -> RadioHost.stop()
        }
    }

    private fun open(): MediaSession = MediaSession(this, "Radio NinoNime").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() { RadioHost.play(); refresh(true) }
            override fun onPause() { RadioHost.pause(); refresh(true) }
            override fun onSkipToNext() { RadioHost.next(); refresh(true) }
            override fun onSkipToPrevious() { RadioHost.prev(); refresh(true) }
            override fun onSeekTo(pos: Long) { RadioHost.seekTo(pos); refresh(true) }
            override fun onStop() = RadioHost.stop()
            override fun onCustomAction(action: String, extras: Bundle?) = act(action)
        }, Handler(Looper.getMainLooper()))
        setSessionActivity(openApp())
        isActive = true
    }

    /** Notifikasi hanya ditulis ulang bila isinya berubah; posisi dihitung sistem sendiri dan dikoreksi bila meleset. */
    private fun refresh(force: Boolean = false) {
        val s = session ?: return
        val song = RadioHost.now
        val title = song?.title ?: "Radio anime"
        val text = song?.let { listOf(it.artist, it.anime).filter { t -> t.isNotEmpty() }.joinToString(" · ") }.orEmpty().ifEmpty { if (song == null) "Menyiapkan lagu" else song.use }
        val playing = RadioHost.playing; val busy = RadioHost.loading
        val cover = song?.cover.orEmpty()
        if (cover != artUrl) { artUrl = cover; art = null; loadArt(cover) }
        val now = SystemClock.elapsedRealtime(); val pos = RadioHost.positionMs(); val dur = RadioHost.durationMs()
        val guess = if (playing) lastPos + now - lastAt else lastPos
        val key = listOf(song?.id, title, text, playing, busy, dur, art)
        val changed = force || key != last
        if (!changed && abs(guess - pos) < 1_500) return
        lastPos = pos; lastAt = now
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP,
                )
                .setState(if (busy) PlaybackState.STATE_BUFFERING else if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, pos, if (playing) 1f else 0f, now)
                .addCustomAction(STOP, "Berhenti", R.drawable.ic_cast_stop)      // Android 13+ menyusun tombolnya dari sini
                .build(),
        )
        if (!changed) return
        last = key
        s.setMetadata(
            MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, text)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, dur).apply { art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }.build(),
        )
        val n = build(s, title, text, playing || busy)
        runCatching { if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, n) }
    }

    private fun build(s: MediaSession, title: String, text: String, playing: Boolean): Notification {
        val b = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_ninonime).setContentTitle(title).setContentText(text).setLargeIcon(art)
            .setContentIntent(openApp()).setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false).setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setColor(0xFFE0242B.toInt())
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(0, 1, 2))
        fun add(icon: Int, label: String, action: String) { b.addAction(Notification.Action.Builder(Icon.createWithResource(this, icon), label, intent(action)).build()) }
        add(R.drawable.ic_radio_prev, "Lagu sebelumnya", PREV)
        if (playing) add(R.drawable.ic_cast_pause, "Jeda", TOGGLE) else add(R.drawable.ic_cast_play, "Putar", TOGGLE)
        add(R.drawable.ic_cast_next, "Lagu berikutnya", NEXT)
        add(R.drawable.ic_cast_stop, "Berhenti", STOP)
        return b.build()
    }

    private fun loadArt(url: String) {
        if (url.isBlank()) return
        scope.launch {
            val d = runCatching {
                coil.Coil.imageLoader(this@RadioService).execute(coil.request.ImageRequest.Builder(this@RadioService).data(url).size(512).allowHardware(false).build()).drawable
            }.getOrNull()
            if (url == artUrl) (d as? BitmapDrawable)?.bitmap?.let { art = it; refresh() }
        }
    }

    private fun intent(action: String): PendingIntent =
        PendingIntent.getService(this, 0, Intent(this, RadioService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, ID, Intent(this, NinoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("push_kind", OPEN), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        /** Penanda di intent: notifikasinya diketuk, buka layar Radio. */
        const val OPEN = "radio"
        private const val CHANNEL = "nn_radio"
        private const val ID = 7_311
        private const val IDLE_MS = 10 * 60_000L
        private const val TOGGLE = "com.ninonime.radio.TOGGLE"
        private const val NEXT = "com.ninonime.radio.NEXT"
        private const val PREV = "com.ninonime.radio.PREV"
        private const val STOP = "com.ninonime.radio.STOP"

        /** Ditolak sistem bila aplikasinya tidak sedang tampil: radio tetap berbunyi, hanya tanpa kontrol di notifikasi. */
        fun start(ctx: Context) { runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, RadioService::class.java)) } }
    }
}
