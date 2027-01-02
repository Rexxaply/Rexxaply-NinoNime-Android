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
import com.ninonime.app.NinoActivity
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
 * { title, body, kind, anime_id, episode, cover }. Aplikasi menampilkan notifikasinya sendiri, jadi tampil sama baik saat aplikasi terbuka maupun tertutup.
 * Token perangkat disimpan di nn_push_tokens (supabase/nn-push.sql). Nilai Firebase kosong → semua fungsi di sini diam (push mati).
 */
object PushOpen {
    /** Halaman yang dituju notifikasi yang diketuk (pop-up HP lewat MainActivity, atau kotak lonceng). App membukanya sekali lalu mengosongkan. */
    val link = androidx.compose.runtime.mutableStateOf<NotifLink?>(null)
    /** Kode bagikan profil dari tautan (https://ninokuu.id/ninonime/u/<kode> atau ninonime://u/<kode>); kosong = tidak ada. */
    val profile = androidx.compose.runtime.mutableStateOf("")
    /** Chapter komik dari tautan (https://ninokuu.id/c/<token> atau ninonime://c/<token>). Bertahan sampai pengguna selesai masuk akun, lalu dibuka App sekali. */
    val chapter = androidx.compose.runtime.mutableStateOf<com.ninonime.app.data.komik.ComicTarget?>(null)
    /** Kode pendek dari tautan chapter (https://ninokuu.id/c/<kode>): App menanyakan isinya ke server lalu mengisi [chapter]. */
    val chapterCode = androidx.compose.runtime.mutableStateOf<String?>(null)
    /** Kenapa tautan chapter tidak bisa dibuka; App menampilkannya begitu layarnya siap. */
    val chapterNote = androidx.compose.runtime.mutableStateOf<String?>(null)
    const val BAD_CHAPTER = "Tautan chapter ini rusak atau tidak lengkap. Minta pengirimnya membagikan ulang."
    /** Halaman Info dari tautan (https://ninokuu.id/i/<kode>): kodenya ditanyakan App ke server, lalu tujuannya mengisi [title]. */
    val titleCode = androidx.compose.runtime.mutableStateOf<String?>(null)
    val title = androidx.compose.runtime.mutableStateOf<TitleTarget?>(null)
    const val BAD_TITLE = "Tautan ini rusak atau tidak lengkap. Minta pengirimnya membagikan ulang."
    /** true = notifikasi Radio anime diketuk: App membuka layar Radio. */
    val radio = androidx.compose.runtime.mutableStateOf(false)
    /** true = komik di notifikasi Ninokuu tidak ditemukan: Beranda membuka kotak lonceng. */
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

    /** Pemberitahuan pembaruan memakai id tetap: rilis berikutnya menggantikan yang lama, dan hilang sendiri setelah aplikasi dibuka. */
    const val UPDATE_ID = 7_310_002

    /**
     * Tampilkan notifikasi. [cover] = alamat sampul: teksnya tampil dulu, lalu notifikasi yang sama dilengkapi gambarnya, jadi unduhan yang
     * lambat atau gagal tidak pernah menahan pemberitahuannya. Dengan [cover], panggil bukan dari utas utama (menunggu gambarnya sebentar).
     */
    internal fun show(ctx: Context, title: String, body: String, animeId: Int, kind: String, notifyId: Int? = null, cover: String = "", comic: ComicAsk? = null) {
        if (!canPost(ctx)) return
        channel(ctx)
        val open = Intent(ctx, NinoActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("push_anime", animeId); putExtra("push_title", comic?.title ?: title); putExtra("push_kind", kind)
            if (comic != null) { putExtra("push_source", comic.src); putExtra("push_comic", comic.id); putExtra("push_link", comic.link); putExtra("push_body", comic.body) }
        }
        val id = notifyId ?: System.currentTimeMillis().toInt()
        // kodenya harus beda tiap notifikasi: dengan kode yang sama, isi notifikasi terbaru menimpa tujuan semua yang lama
        val pi = PendingIntent.getActivity(ctx, animeId.takeIf { it != 0 } ?: id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, if (kind == "update") CHANNEL_UPDATE else CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ninonime).setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true).setContentIntent(pi).setPriority(NotificationCompat.PRIORITY_HIGH)
        runCatching { NotificationManagerCompat.from(ctx).notify(id, b.build()) }
        if (cover.isBlank()) return
        val job = art.submit { addCover(ctx, b, id, kind, body, cover) }
        // pesan push diproses satu per satu: cukup menunggu sebentar supaya episode berikutnya tidak tertahan gambar yang lambat
        runCatching { job.get(2500, java.util.concurrent.TimeUnit.MILLISECONDS) }
    }

    private val art by lazy { java.util.concurrent.Executors.newFixedThreadPool(3) }

    private fun addCover(ctx: Context, b: NotificationCompat.Builder, id: Int, kind: String, body: String, cover: String) {
        runCatching {
            val nm = NotificationManagerCompat.from(ctx)
            val art = PushImage.load(cover) ?: return
            // sudah digeser atau diketuk selagi gambarnya diunduh: jangan dimunculkan lagi (diperiksa dua kali, pencatatannya bisa terlambat sedikit)
            val sys = ctx.getSystemService(NotificationManager::class.java)
            fun shown() = sys.activeNotifications.any { it.id == id }
            if (!shown()) { Thread.sleep(400); if (!shown()) return }
            b.setLargeIcon(PushImage.square(art)).setOnlyAlertOnce(true)
            if (kind == "episode" || kind == "ninokuu" || kind == "soon") b.setStyle(NotificationCompat.BigPictureStyle().bigPicture(PushImage.wide(art)).bigLargeIcon(null as android.graphics.Bitmap?).setSummaryText(body))
            nm.notify(id, b.build())
        }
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
        val cover = d["cover"].orEmpty()
        if (kind == "update") {
            // hanya jika versi di pesan LEBIH BARU dari yang terpasang (perbandingan angka, bukan string)
            val v = d["version"].orEmpty()
            if (v.isBlank() || !Updater.newer(v, BuildConfig.VERSION_NAME)) return
            // `url` (halaman web) hanya dibaca versi lama yang belum bisa memperbarui dirinya; versi ini membuka penawaran pembaruannya sendiri
            Push.show(applicationContext, title, body, 0, kind, notifyId = Push.UPDATE_ID)
            return
        }
        if (kind == "ninokuu") {
            // notifikasi Ninokuu (id server negatif): id sistem sendiri; ketukannya membuka halaman komiknya
            val sid = d["id"]?.toLongOrNull() ?: d["notif_id"]?.toLongOrNull()
            val t = if (title.startsWith("Ninokuu", ignoreCase = true)) title else "Ninokuu · $title"
            Push.show(applicationContext, t, body, 0, kind, notifyId = sid?.let { NotifLogic.systemId(it) }, cover = cover,
                comic = ComicAsk(d["source"].orEmpty(), d["comic_id"].orEmpty(), d["link"].orEmpty(), title, body))
            return
        }
        Push.show(applicationContext, title, body, d["anime_id"]?.toIntOrNull() ?: 0, kind, cover = cover)
    }
}
