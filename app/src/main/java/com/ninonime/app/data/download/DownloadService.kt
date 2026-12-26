package com.ninonime.app.data.download

import com.ninonime.app.data.EpCode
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Foreground service yang menjaga unduhan tetap hidup saat aplikasi di latar belakang dan menampilkan progres di notifikasi.
 * Mesin unduhnya sendiri ada di [Downloads]; service ini hanya memantau dan berhenti sendiri saat antrean kosong.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val n = build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        if (loop?.isActive != true) loop = scope.launch {
            var idle = 0
            while (true) {
                delay(800)
                if (Downloads.busy()) { idle = 0; notify(build()) } else if (++idle >= 2) break
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Unduhan episode", NotificationManager.IMPORTANCE_LOW).apply { description = "Progres unduhan episode" })
    }

    private fun notify(n: Notification) = runCatching { getSystemService(NotificationManager::class.java).notify(ID, n) }

    private fun build(): Notification {
        val j = Downloads.jobs.firstOrNull { it.state == Downloads.St.RUNNING } ?: Downloads.jobs.firstOrNull { it.state == Downloads.St.QUEUED }
        val waiting = Downloads.jobs.count { it.state == Downloads.St.QUEUED || it.state == Downloads.St.RUNNING }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_ninonime).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
        if (j == null) {
            // tidak ada unduhan episode: mungkin ada Batch Offline Alqanime yang sedang berjalan
            val bj = BatchDownload.jobs.firstOrNull { it.state == BatchDownload.St.RUNNING } ?: BatchDownload.jobs.firstOrNull { it.state == BatchDownload.St.QUEUED }
            if (bj == null) return b.setContentTitle("Unduhan").setContentText("Menyiapkan…").build()
            val pct = (bj.fraction * 100).toInt()
            val sp = if (bj.speed > 0) " · %.1f MB/s".format(Locale.US, bj.speed / 1048576.0) else ""
            b.setContentTitle("${bj.title} · Batch ${bj.quality}")
            if (bj.total > 0) b.setProgress(100, pct, false) else b.setProgress(0, 0, true)
            return b.setContentText("${bj.statusText.ifBlank { "Mengunduh arsip" }} · ${if (bj.total > 0) "$pct%" else "menunggu"}$sp").build()
        }
        val pct = (j.fraction * 100).toInt()
        val sp = if (j.speed > 0) " · %.1f MB/s".format(Locale.US, j.speed / 1048576.0) else ""
        val bp = Downloads.batchPos(j)
        b.setContentTitle(if (bp != null) "Mengunduh ${EpCode.eps(j.category, j.episode)} (${bp.first}/${bp.second})" else "${j.title} · ${EpCode.eps(j.category, j.episode)}")
            .setContentText((if (bp != null) "${j.title} · " else "") + "${j.resolution.ifBlank { "…" }} · ${if (j.total > 0) "$pct%" else "menunggu"}$sp" + if (waiting > 1) " · +${waiting - 1} antrean" else "")
        if (j.total > 0) b.setProgress(100, pct, false) else b.setProgress(0, 0, true)
        return b.build()
    }

    private companion object { const val CHANNEL = "nn_download"; const val ID = 4107 }
}
