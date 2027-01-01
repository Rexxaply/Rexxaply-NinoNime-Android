package com.ninonime.app.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ninonime.app.NinoActivity
import com.ninonime.app.R
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Ikon yang berubah sendiri dan sapaan saat lama tidak dibuka; aturannya di [IconMood]. Semuanya di HP, lewat satu alarm yang selalu dipasang untuk
 * perubahan berikutnya. Ikon tidak pernah diganti selama aplikasinya terbuka (lihat [AppIcons]).
 */
object AppMood {
    private const val AUTO = "mood_auto"; private const val CALL = "mood_call"
    private const val LAST = "mood_last"; private const val SENT = "mood_sent"; private const val SHOW = "mood_show"; private const val EP = "mood_ep"
    private const val CHANNEL = "nn_sapaan"; private const val NOTIFY = 7_310_011; private const val ALARM = 7_310_012

    /** Ikonnya berubah sendiri. */
    var auto by mutableStateOf(true); private set
    /** Nino boleh mengirim sapaan. */
    var calls by mutableStateOf(true); private set
    @Volatile private var open = false

    fun load() { val p = Supa.prefs(); auto = p.getBoolean(AUTO, true); calls = p.getBoolean(CALL, true) }
    fun chooseAuto(on: Boolean) { auto = on; Supa.prefs().edit().putBoolean(AUTO, on).apply() }
    fun chooseCalls(on: Boolean) { calls = on; Supa.prefs().edit().putBoolean(CALL, on).apply() }

    private fun last(): LocalDateTime? = Supa.prefs().getLong(LAST, 0L).takeIf { it > 0 }?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }

    /** Ikon yang seharusnya tampil sekarang. */
    fun icon(): AppIcon = (if (auto) IconMood.of(LocalDateTime.now(), last())?.let { id -> AppIcon.entries.firstOrNull { it.id == id } } else null) ?: AppIcons.now

    /** Aplikasi dibuka: hitungannya mulai lagi dari nol, dan sapaan yang masih terpampang dihapus. */
    fun entered(ctx: Context) {
        open = true
        Supa.prefs().edit().putLong(LAST, System.currentTimeMillis()).putInt(SENT, 0).apply()
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIFY) }
    }

    /** Aplikasi ditinggalkan. Tontonan terakhirnya dicatat untuk sapaan; judul 18+ tidak pernah ikut karena tampil di layar kunci. */
    fun left(ctx: Context) {
        open = false
        val e = WatchHistory.entries.firstOrNull { it.category != ContentCategory.MATURE }
        Supa.prefs().edit().putLong(LAST, System.currentTimeMillis()).putInt(SENT, 0).putString(SHOW, e?.title.orEmpty()).putInt(EP, e?.episode ?: 0).apply()
        AppIcons.apply(ctx, icon()); plan(ctx)
    }

    /** Alarmnya berbunyi, HP baru dinyalakan, zona waktunya berganti, atau aplikasinya baru diperbarui. */
    fun check(ctx: Context) {
        val now = LocalDateTime.now(); val l = last(); val p = Supa.prefs()
        if (!open) {
            if (calls && l != null) IconMood.due(now, l, p.getInt(SENT, 0))?.let { n -> p.edit().putInt(SENT, n + 1).commit(); call(ctx, n) }
            AppIcons.apply(ctx, icon())
        }
        plan(ctx)
    }

    private fun plan(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, ALARM, Intent(ctx, MoodReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val now = LocalDateTime.now(); val sent = Supa.prefs().getInt(SENT, 0)
        val at = IconMood.next(now, last(), sent, auto, calls)
        if (at == null) { am.cancel(pi); return }
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // pergantian ikon cukup menunggu HP-nya dipakai lagi; hanya sapaan yang membangunkannya
        val wake = at == IconMood.next(now, last(), sent, icons = false, calls = calls)
        runCatching { if (wake) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) else am.set(AlarmManager.RTC, ms, pi) }
    }

    /** Sapaan ke-[n]. Salurannya sendiri, jadi bisa dimatikan dari Android tanpa kehilangan kabar episode baru. */
    fun call(ctx: Context, n: Int) {
        if (!Push.canPost(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Sapaan Nino", NotificationManager.IMPORTANCE_HIGH).apply { description = "Nino memanggil kalau kamu lama tidak membuka aplikasinya" },
        )
        val p = Supa.prefs()
        val (title, body) = IconMood.words(n, p.getString(SHOW, "").orEmpty(), p.getInt(EP, 0), (System.currentTimeMillis() / 1000).toInt())
        val tap = PendingIntent.getActivity(
            ctx, NOTIFY, Intent(ctx, NinoActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val face = face(ctx, AppIcon.entries.first { it.id == IconMood.face(n) }.art)
        runCatching {
            NotificationManagerCompat.from(ctx).notify(
                NOTIFY,
                NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_ninonime).setContentTitle(title).setContentText(body).setLargeIcon(face)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(tap).setPriority(NotificationCompat.PRIORITY_HIGH).build(),
            )
        }
    }

    /** Bagian gambar ikon yang memang terlihat: 72 dari 108 di tengahnya. */
    private fun face(ctx: Context, art: Int): Bitmap? = runCatching {
        val b = BitmapFactory.decodeResource(ctx.resources, art, BitmapFactory.Options().apply { inScaled = false }); val s = b.width * 2 / 3
        Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s)
    }.getOrNull()
}

class MoodReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val app = ctx.applicationContext; val done = goAsync()
        Thread { try { runCatching { Supa.init(app); AppIcons.load(); AppMood.load(); AppMood.check(app) } } finally { done.finish() } }.start()
    }
}
