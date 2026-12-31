package com.ninonime.app.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import com.ninonime.app.data.source.SourceRanges

/**
 * Pengingat tayang perdana, sepenuhnya di HP: bot notifikasi hanya mengenal judul yang sudah ada di sumber streaming. Alarmnya tidak perlu tepat ke menit,
 * jadi tidak butuh izin alarm khusus. Dipasang ulang saat aplikasi dibuka, HP dinyalakan ulang, dan aplikasi diperbarui.
 */
object SoonReminder {
    /** [at] = waktu berbunyi; 0 = tanggalnya belum diumumkan (diisi [refresh] begitu diketahui). [uid] = akun yang memasangnya. */
    private class Row(val title: String, val cover: String, val at: Long, val uid: String)

    private var app: Context? = null
    private var sp: SharedPreferences? = null
    private val rows = mutableStateMapOf<Int, Row>()

    fun init(ctx: Context) {
        if (sp != null) return
        app = ctx.applicationContext
        val p = ctx.applicationContext.getSharedPreferences("nn_soon_remind", Context.MODE_PRIVATE); sp = p
        for ((k, v) in p.all) {
            val f = (v as? String)?.split('\t')?.takeIf { it.size == 4 } ?: continue
            rows[k.toIntOrNull() ?: continue] = Row(f[2], f[3], f[0].toLongOrNull() ?: 0L, f[1])
        }
        rows.forEach { (id, r) -> schedule(id, r) }
    }

    fun has(id: Int) = id in rows
    fun isOn(id: Int): Boolean = rows[id]?.let { it.uid == Supa.session?.userId } == true

    /** Menyalakan pengingat; false = tanggalnya belum diumumkan, jadi alarmnya menyusul. */
    fun on(s: SoonAnime): Boolean {
        val at = SoonLogic.remindAt(s, System.currentTimeMillis()) ?: 0L
        put(s.id, Row(s.title, s.cover, at, Supa.session?.userId.orEmpty()))
        return at > 0
    }
    fun off(id: Int) {
        rows.remove(id) ?: return
        sp?.edit()?.remove("$id")?.apply()
        app?.let { c -> pending(c, id, PendingIntent.FLAG_NO_CREATE)?.let { p -> c.getSystemService(AlarmManager::class.java)?.cancel(p); p.cancel() } }
    }
    /** Tanggal di data terbaru berubah atau baru diumumkan: alarmnya ikut. */
    fun refresh(l: List<SoonAnime>) {
        for (s in l) {
            val old = rows[s.id] ?: continue
            val at = SoonLogic.remindAt(s, System.currentTimeMillis()) ?: continue
            if (at != old.at) put(s.id, Row(s.title, s.cover, at, old.uid))
        }
    }

    private fun put(id: Int, r: Row) {
        fun c(s: String) = s.replace('\t', ' ')
        rows[id] = r
        sp?.edit()?.putString("$id", listOf("${r.at}", r.uid, c(r.title), c(r.cover)).joinToString("\t"))?.apply()
        schedule(id, r)
    }
    private fun schedule(id: Int, r: Row) {
        val c = app ?: return
        if (r.at <= System.currentTimeMillis()) return
        runCatching { c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pending(c, id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return) }
    }
    private fun pending(c: Context, id: Int, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(c, id, Intent(c, SoonReminderReceiver::class.java).putExtra(ID, id), flag or PendingIntent.FLAG_IMMUTABLE)

    internal const val ID = "soon_id"

    /** Waktunya tiba. Barisnya tetap disimpan (tanpa alarm) supaya ketukan notifikasinya membuka halaman yang benar. */
    internal fun fire(ctx: Context, id: Int) {
        val r = rows[id] ?: return
        if (id !in 1 until SourceRanges.KISSKH || r.at <= 0 || r.at > System.currentTimeMillis() + 60_000) return      // tanggalnya baru saja dimundurkan
        Push.show(ctx, r.title, "Tayang perdana hari ini. Episodenya biasanya muncul di aplikasi beberapa jam setelah tayang di Jepang.", id, "soon", notifyId = id, cover = r.cover)
    }
}

/** Alarm pengingat, dan pemasangan ulang setelah HP dinyalakan atau aplikasi diperbarui (cukup [SoonReminder.init]). */
class SoonReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.getIntExtra(SoonReminder.ID, 0)
        val done = goAsync()
        Thread {
            try { runCatching { Supa.init(ctx.applicationContext); SoonReminder.init(ctx); if (id > 0) SoonReminder.fire(ctx.applicationContext, id) } } finally { done.finish() }
        }.start()
    }
}
