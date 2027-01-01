package com.ninonime.app.ui.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ninonime.app.NinoActivity
import com.ninonime.app.R
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.Push
import com.ninonime.app.data.cast.CastPc
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Remote NinoNime PC di luar aplikasi: kontrol media di notifikasi dan layar kunci (putar/jeda, geser waktu, ±5 detik, episode berikutnya,
 * berhenti) dan tombol volume HP mengatur volume PC. Hidup selama video diputar di PC, juga saat aplikasinya ditutup. Keadaannya tetap milik
 * [PlayerHost] dan [CastHost]; layanan ini hanya mencerminkannya. MediaSession bawaan Android, tanpa pustaka tambahan.
 */
class CastService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null
    private var session: MediaSession? = null
    private var volume: VolumeProvider? = null
    private var art: Bitmap? = null
    private var artUrl = ""
    private var last: List<Any?> = emptyList()
    private var lastPos = 0L
    private var lastAt = 0L
    private var wokeAt = -60_000L
    private val wake by lazy {
        (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NinoNime:cast").apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        channels(this)
        if (session == null) session = open()
        refresh(force = true)      // startForeground wajib dipanggil segera, juga bila cast sudah telanjur berhenti
        if (loop?.isActive != true) loop = scope.launch {
            var off = 0
            while (true) {
                delay(500)
                if (PlayerHost.casting) { off = 0; refresh(); awake() } else if (++off >= 3) break
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            popupCancel(this@CastService)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel(); runCatching { wake.release() }; session?.release(); session = null; super.onDestroy() }

    /**
     * PC tidak bisa mencari episode sendiri, jadi HP harus tetap bangun saat layarnya mati: untuk lanjut otomatis dan tombol episode berikutnya
     * di PC. Diperpanjang tiap menit selama video berjalan; dijeda lama = dilepas sendiri.
     */
    private fun awake() {
        val now = SystemClock.elapsedRealtime()
        if (!PlayerHost.playing && !PlayerHost.loading || now - wokeAt < 60_000) return
        wokeAt = now
        runCatching { wake.acquire(AWAKE_MS) }
    }

    private fun open(): MediaSession = MediaSession(this, "NinoNime PC").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() { if (!PlayerHost.playing) act(TOGGLE) }
            override fun onPause() { if (PlayerHost.playing) act(TOGGLE) }
            override fun onSeekTo(pos: Long) { if (PlayerHost.casting) { PlayerHost.seekTo(pos); refresh(force = true) } }
            override fun onSkipToNext() = act(NEXT)
            override fun onRewind() = act(BACK)
            override fun onFastForward() = act(FORWARD)
            override fun onStop() = act(STOP)
            override fun onCustomAction(action: String, extras: Bundle?) = act(action)
        }, Handler(Looper.getMainLooper()))
        val v = object : VolumeProvider(VolumeProvider.VOLUME_CONTROL_ABSOLUTE, 100, CastHost.volume) {
            override fun onSetVolumeTo(volume: Int) { CastHost.chooseVolume(volume); currentVolume = CastHost.volume }
            override fun onAdjustVolume(direction: Int) { if (direction != 0) { CastHost.chooseVolume(CastHost.volume + 5 * direction); currentVolume = CastHost.volume } }
        }
        volume = v
        setPlaybackToRemote(v)
        setSessionActivity(openApp(this@CastService))
        isActive = true
    }

    /** Notifikasi hanya ditulis ulang bila isinya berubah; posisi dihitung sistem sendiri dan dikoreksi bila meleset. */
    private fun refresh(force: Boolean = false) {
        val s = session ?: return
        val a = PlayerHost.anime
        val secret = a?.category == ContentCategory.MATURE      // judul & sampul 18+ tidak tampil di notifikasi / layar kunci
        val pc = CastHost.pc?.name ?: "PC"
        val title = if (a == null || secret) "NinoNime" else a.title
        val text = if (a == null || secret) "Diputar di $pc" else "${PlayerHost.pickText ?: EpCode.label(a.category, PlayerHost.episode)} · $pc"
        val busy = PlayerHost.loading || PlayerHost.buffering || PlayerHost.durMs <= 0
        val playing = PlayerHost.playing && !busy
        val cover = if (secret) "" else a?.cover.orEmpty()
        if (cover != artUrl) { artUrl = cover; art = null; loadArt(cover) }
        val now = SystemClock.elapsedRealtime()
        val pos = PlayerHost.posMs
        val speed = PlayerHost.speed
        val guess = if (playing) lastPos + ((now - lastAt) * speed).toLong() else lastPos
        val key = listOf(title, text, playing, busy, PlayerHost.durMs, PlayerHost.hasNext, speed, art)
        if (volume?.currentVolume != CastHost.volume) volume?.currentVolume = CastHost.volume
        val changed = force || key != last
        if (!changed && abs(guess - pos) < 1_500) return
        lastPos = pos; lastAt = now
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_REWIND or PlaybackState.ACTION_FAST_FORWARD or if (PlayerHost.hasNext) PlaybackState.ACTION_SKIP_TO_NEXT else 0L,
                )
                .setState(if (busy) PlaybackState.STATE_BUFFERING else if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, pos, if (playing) speed else 0f, now)
                // Android 13+ menyusun tombolnya dari sini, bukan dari aksi notifikasi
                .addCustomAction(BACK, "Mundur 5 detik", R.drawable.ic_cast_back)
                .addCustomAction(FORWARD, "Maju 5 detik", R.drawable.ic_cast_fwd)
                .addCustomAction(STOP, "Berhenti", R.drawable.ic_cast_stop)
                .build(),
        )
        if (!changed) return
        last = key
        s.setMetadata(
            MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, text)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, PlayerHost.durMs).apply { art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }.build(),
        )
        val n = build(s, title, text, playing)
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, n)
        }
    }

    private fun build(s: MediaSession, title: String, text: String, playing: Boolean): Notification {
        val b = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_ninonime).setContentTitle(title).setContentText(text).setLargeIcon(art)
            .setContentIntent(openApp(this)).setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false).setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setColor(0xFFE0242B.toInt())
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(0, 1, 2))
        fun add(icon: Int, label: String, action: String) { b.addAction(Notification.Action.Builder(Icon.createWithResource(this, icon), label, intent(this, action)).build()) }
        add(R.drawable.ic_cast_back, "Mundur 5 detik", BACK)
        if (playing) add(R.drawable.ic_cast_pause, "Jeda", TOGGLE) else add(R.drawable.ic_cast_play, "Putar", TOGGLE)
        add(R.drawable.ic_cast_fwd, "Maju 5 detik", FORWARD)
        if (PlayerHost.hasNext) add(R.drawable.ic_cast_next, "Episode berikutnya", NEXT)
        add(R.drawable.ic_cast_stop, "Berhenti", STOP)
        return b.build()
    }

    private fun loadArt(url: String) {
        if (url.isBlank()) return
        scope.launch {
            val d = runCatching {
                coil.Coil.imageLoader(this@CastService).execute(coil.request.ImageRequest.Builder(this@CastService).data(url).size(512).allowHardware(false).build()).drawable
            }.getOrNull()
            if (url == artUrl) (d as? BitmapDrawable)?.bitmap?.let { art = it; refresh() }
        }
    }

    companion object {
        private const val CHANNEL = "nn_cast"
        private const val CHANNEL_POPUP = "nn_cast_hi"
        private const val AWAKE_MS = 10 * 60_000L
        private const val ID = 7_301
        private const val ID_POPUP = 7_302
        /** Pop-up menutup sendiri; kontrol medianya tetap ada di bilah notifikasi. */
        private const val POPUP_MS = 9_000L

        internal const val TOGGLE = "com.ninonime.cast.TOGGLE"
        internal const val BACK = "com.ninonime.cast.BACK"
        internal const val FORWARD = "com.ninonime.cast.FORWARD"
        internal const val NEXT = "com.ninonime.cast.NEXT"
        internal const val STOP = "com.ninonime.cast.STOP"
        internal const val PLAY_ON_PC = "com.ninonime.cast.PLAY_ON_PC"

        /** Video mulai diputar di PC. */
        fun start(ctx: Context, quiet: Boolean = false) {
            // ditolak sistem bila aplikasi tidak sedang tampil: cast tetap jalan, hanya tanpa kontrol di notifikasi
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, CastService::class.java)) }
            if (quiet) return      // PC memutar sendiri: cukup kontrol di notifikasi, tanpa pop-up
            val a = PlayerHost.anime
            val text = if (a == null || a.category == ContentCategory.MATURE) "Kendalikan dari notifikasi ini" else "${a.title} · ${PlayerHost.pickText ?: EpCode.label(a.category, PlayerHost.episode)}"
            popup(ctx, "Diputar di ${CastHost.pc?.name ?: "PC"}", text, listOf(Triple(R.drawable.ic_cast_pause, "Jeda / Putar", TOGGLE), Triple(R.drawable.ic_cast_stop, "Berhenti", STOP)))
        }

        /** PC yang sudah dipasangkan baru saja ditemukan menyala. */
        fun announce(ctx: Context, pc: CastPc) {
            val open = PlayerHost.castBlock() == null || PlayerHost.castAlt() >= 0
            popup(
                ctx, "Terhubung ke ${pc.name}",
                when {
                    open -> "Putar video yang sedang dibuka di PC?"
                    CastHost.auto -> "Video yang kamu buka langsung diputar di PC"
                    else -> "Buka video, lalu ketuk Putar di PC"
                },
                if (open) listOf(Triple(R.drawable.ic_cast_pc, "Putar di PC", PLAY_ON_PC)) else emptyList(),
            )
        }

        internal fun act(action: String?) {
            if (action == PLAY_ON_PC) { CastHost.start(); return }
            if (!PlayerHost.casting) return
            when (action) {
                TOGGLE -> PlayerHost.toggle()
                BACK -> PlayerHost.seekBy(-5_000)
                FORWARD -> PlayerHost.seekBy(5_000)
                NEXT -> PlayerHost.next()
                // aplikasi tidak tampil: tutup saja, jangan memuat videonya lagi di HP
                STOP -> if (CastHost.onScreen) PlayerHost.castEnd(play = false) else PlayerHost.close(stopPc = true)
            }
        }

        private fun popup(ctx: Context, title: String, text: String, actions: List<Triple<Int, String, String>>) {
            if (!Push.canPost(ctx)) return
            channels(ctx)
            val b = NotificationCompat.Builder(ctx, CHANNEL_POPUP).setSmallIcon(R.drawable.ic_stat_ninonime).setContentTitle(title).setContentText(text)
                .setColor(0xFFE0242B.toInt()).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setTimeoutAfter(POPUP_MS).setContentIntent(openApp(ctx))
            actions.forEach { (icon, label, action) -> b.addAction(icon, label, intent(ctx, action)) }
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(ID_POPUP, b.build()) }
        }

        internal fun popupCancel(ctx: Context) { runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(ID_POPUP) } }

        private fun openApp(ctx: Context): PendingIntent =
            PendingIntent.getActivity(ctx, ID, Intent(ctx, NinoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun intent(ctx: Context, action: String): PendingIntent =
            PendingIntent.getBroadcast(ctx, 0, Intent(ctx, CastReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun channels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Kontrol NinoNime PC", NotificationManager.IMPORTANCE_LOW).apply { description = "Remote selama video diputar di PC" })
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_POPUP, "NinoNime PC terhubung", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Pop-up saat PC ditemukan atau mulai memutar"; setSound(null, null); enableVibration(false)
                },
            )
        }
    }
}

/** Tombol di notifikasi & pop-up. Tidak diekspor: hanya aplikasi ini yang bisa memanggilnya. */
class CastReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != CastService.TOGGLE) CastService.popupCancel(ctx)
        CastService.act(intent.action)
    }
}
