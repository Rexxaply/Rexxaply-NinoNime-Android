package com.ninonime.app.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ninonime.app.MainActivity
import com.ninonime.app.R
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.data.komik.KomikPop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground service yang menjaga unduhan anime dan komik tetap hidup saat aplikasi ditinggalkan, dengan progresnya di notifikasi.
 * Mesin unduhnya ada di [Downloads], [BatchDownload], dan [KomikDownloads]; service ini hanya memantau dan berhenti sendiri saat semuanya selesai.
 * Bila anime dan komik berjalan bersamaan, masing-masing punya notifikasinya.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun busy() = Downloads.busy() || KomikDownloads.busy()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val n = main()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        if (loop?.isActive != true) loop = scope.launch {
            var idle = 0
            while (true) {
                delay(800)
                if (busy()) { idle = 0; refresh() } else if (++idle >= 2) break
            }
            finish()
        }
        return START_NOT_STICKY
    }

    /** Android 15 membatasi service jenis ini 6 jam sehari; tidak berhenti tepat waktu = aplikasinya dimatikan. */
    override fun onTimeout(startId: Int, fgsType: Int) = finish()

    override fun onDestroy() { manager.cancel(ID_COMIC); scope.cancel(); super.onDestroy() }

    private fun finish() { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }

    private val manager get() = getSystemService(NotificationManager::class.java)

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        // memanggil ulang untuk saluran yang sudah ada hanya memperbarui nama dan keterangannya
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Unduhan", NotificationManager.IMPORTANCE_LOW).apply { description = "Progres unduhan anime dan komik" })
    }

    private fun refresh() = runCatching {
        manager.notify(ID, main())
        val comic = KomikPop.now()
        if (comic != null && DownloadPop.anime() != null) manager.notify(ID_COMIC, build(comic)) else manager.cancel(ID_COMIC)
    }

    private fun main(): Notification = build(DownloadPop.anime() ?: KomikPop.now())

    private fun build(s: DlSnap?): Notification {
        val comic = s?.comic == true
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("push_kind", if (comic) OPEN_COMIC else OPEN_ANIME)
        val open = PendingIntent.getActivity(this, if (comic) 1 else 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_ninonime).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS).setShowWhen(false)
        if (s == null) return b.setContentTitle("Unduhan").setContentText("Menyiapkan…").setProgress(0, 0, true).build()
        val known = s.total > 0 || comic
        val more = if (comic) KomikDownloads.pending.size else DownloadPop.animeLive().size - 1
        return b.setContentTitle(s.title)
            .setContentText(DlText.line(if (known) s.percentText else "", s.speedText, if (s.done > 0) s.sizeText else ""))
            .setSubText(DlText.line(s.detail, if (more > 0) "+$more antrean" else ""))
            .setProgress(100, (s.fraction * 100).toInt(), !known).build()
    }

    companion object {
        /** Isi `push_kind`: ketuk notifikasi membuka halaman Unduhan. */
        const val OPEN_ANIME = "unduhan"
        const val OPEN_COMIC = "unduhan-komik"
        private const val CHANNEL = "nn_download"
        private const val ID = 4107
        private const val ID_COMIC = 4108
    }
}
