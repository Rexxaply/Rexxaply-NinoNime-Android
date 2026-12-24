package com.ninonime.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.ninonime.app.BuildConfig
import com.ninonime.app.MainActivity
import com.ninonime.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Notifikasi push (FCM). Server (Rexxa Bot, supabase/nn-bot-notif.sql) membaca nn_notifications yang belum terkirim lalu mengirim pesan data:
 * { title, body, kind, anime_id, episode }. Aplikasi menampilkan notifikasinya sendiri, jadi tampil sama baik saat aplikasi terbuka maupun tertutup.
 * Token perangkat disimpan di nn_push_tokens (supabase/nn-push.sql). Nilai Firebase kosong → semua fungsi di sini diam (push mati).
 */
/** Anime yang dibuka dari ketukan notifikasi (0 = tidak ada). MainActivity mengisinya, App membukanya sekali lalu mengosongkan. */
object PushOpen {
    val anime = androidx.compose.runtime.mutableIntStateOf(0)
    /** Judul di notifikasi [anime]: dipakai mencari halamannya di sumbernya bila judul itu tidak ada di riwayat/favorit HP ini. */
    var animeTitle = ""
    /** Kode bagikan profil dari tautan (https://ninokuu.site/ninonime/u/<kode> atau ninonime://u/<kode>); kosong = tidak ada. */
    val profile = androidx.compose.runtime.mutableStateOf("")
    /** true = ketukan notifikasi Ninokuu: Beranda membuka kotak lonceng (bukan halaman anime). */
    val notifs = androidx.compose.runtime.mutableStateOf(false)
}

object Push {
    /** Saluran tingkat TINGGI (pop-up melayang). Id baru karena Android tidak mengizinkan menaikkan tingkat saluran yang sudah dibuat ("nn_default"/"nn_update" lama dihapus). */
    const val CHANNEL = "nn_notif_hi"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var ready = false

    val configured get() = BuildConfig.FCM_APP_ID.isNotBlank() && BuildConfig.FCM_API_KEY.isNotBlank() && BuildConfig.FCM_PROJECT_ID.isNotBlank()

    fun init(ctx: Context) {
        channel(ctx)
        if (!configured || ready) return
        runCatching {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                FirebaseApp.initializeApp(
                    ctx, FirebaseOptions.Builder().setApplicationId(BuildConfig.FCM_APP_ID).setApiKey(BuildConfig.FCM_API_KEY)
                        .setProjectId(BuildConfig.FCM_PROJECT_ID).setGcmSenderId(BuildConfig.FCM_SENDER_ID).build(),
                )
            }
            FirebaseMessaging.getInstance().isAutoInitEnabled = true
            ready = true
            // pemberitahuan pembaruan aplikasi: topic terpisah untuk build dev & global (dikirim dari CI saat rilis main)
            FirebaseMessaging.getInstance().subscribeToTopic(if (BuildConfig.DEV) "ninonime_dev_updates" else "ninonime_updates")
        }
    }

    private suspend fun fcmToken(): String = suspendCancellableCoroutine { c ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { t ->
            if (t.isSuccessful) c.resume(t.result) else c.resumeWithException(t.exception ?: IllegalStateException("token FCM gagal"))
        }
    }

    const val CHANNEL_UPDATE = "nn_update_hi"

    private fun channel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // saluran lama (tingkat DEFAULT, tanpa pop-up) diganti saluran baru bertingkat HIGH
        listOf("nn_default", "nn_update").forEach { runCatching { nm.deleteNotificationChannel(it) } }
        if (nm.getNotificationChannel(CHANNEL_UPDATE) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATE, "Pembaruan aplikasi", NotificationManager.IMPORTANCE_HIGH).apply { description = "Versi baru NinoNime tersedia" },
        )
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Pemberitahuan NinoNime", NotificationManager.IMPORTANCE_HIGH).apply { description = "Episode baru, balasan, dan pengumuman" },
        )
    }

    fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Daftarkan token perangkat ke akun yang sedang masuk. Aman dipanggil berulang. */
    fun register() {
        if (!ready || Supa.session == null) return
        scope.launch {
            runCatching {
                val t = fcmToken()
                Supa.rpc("nn_push_register", buildJsonObject { put("p_token", t) })
            }
        }
    }

    /** Lepas token dari akun (dipanggil sebelum keluar akun, selagi sesi masih ada). */
    suspend fun unregister() {
        if (!ready) return
        runCatching {
            val t = fcmToken()
            Supa.rpc("nn_push_unregister", buildJsonObject { put("p_token", t) })
        }
    }

    /** Hanya tautan https ke ninokuu.site (host persis, tanpa userinfo/port lain) yang boleh dibuka dari notifikasi. */
    internal fun safeUrl(raw: String): android.net.Uri? {
        val u = runCatching { android.net.Uri.parse(raw.trim()) }.getOrNull() ?: return null
        val ok = u.scheme == "https" && u.host == "ninokuu.site" && u.userInfo == null && (u.port == -1 || u.port == 443) && (u.path ?: "").startsWith("/")
        return if (ok) u else null
    }

    internal fun show(ctx: Context, title: String, body: String, animeId: Int, kind: String, url: String = "", notifyId: Int? = null) {
        if (!canPost(ctx)) return
        channel(ctx)
        val link = if (url.isNotBlank()) safeUrl(url) else null
        if (kind == "update" && link == null) return                       // pembaruan tanpa tautan sah: abaikan
        val open = if (link != null) Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra("push_anime", animeId); putExtra("push_title", title); putExtra("push_kind", kind) }
        val pi = PendingIntent.getActivity(ctx, (animeId.takeIf { it != 0 } ?: kind.hashCode()), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, if (link != null) CHANNEL_UPDATE else CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ninonime).setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true).setContentIntent(pi).setPriority(NotificationCompat.PRIORITY_HIGH).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(notifyId ?: System.currentTimeMillis().toInt(), n) }
    }
}

/** Menerima token baru & pesan push dari FCM. */
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) { runCatching { Supa.init(applicationContext) }; Push.register() }

    override fun onMessageReceived(m: RemoteMessage) {
        val d = m.data
        val title = d["title"] ?: m.notification?.title ?: return
        val body = d["body"] ?: m.notification?.body.orEmpty()
        val kind = d["kind"].orEmpty()
        if (kind == "update") {
            // hanya jika versi di pesan LEBIH BARU dari yang terpasang (perbandingan angka, bukan string)
            val v = d["version"].orEmpty()
            if (v.isBlank() || !Updater.newer(v, BuildConfig.VERSION_NAME)) return
            Push.show(applicationContext, title, body, 0, kind, d["url"].orEmpty())
            return
        }
        if (kind == "ninokuu") {
            // notifikasi Ninokuu (id server negatif): id sistem sendiri; tidak membawa anime_id → ketukan membuka kotak lonceng
            val sid = d["id"]?.toLongOrNull() ?: d["notif_id"]?.toLongOrNull()
            val t = if (title.startsWith("Ninokuu", ignoreCase = true)) title else "Ninokuu · $title"
            Push.show(applicationContext, t, body, 0, kind, notifyId = sid?.let { NotifLogic.systemId(it) })
            return
        }
        Push.show(applicationContext, title, body, d["anime_id"]?.toIntOrNull() ?: 0, kind)
    }
}
