package com.ninonime.app.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * Pop-up sistem untuk notifikasi Ninokuu yang masuk selagi aplikasi tidak terbuka. Dipanggil saat aplikasi kembali ke depan (MainActivity.onStart):
 * membaca nn_notifs (satu panggilan RPC yang sudah ada, tanpa polling di latar belakang), lalu memunculkan yang belum pernah dimunculkan.
 * Pop-up saat aplikasi tertutup sepenuhnya = push FCM dari server (kind "ninokuu" ditangani [PushService]).
 */
object NinokuuPopup {
    private const val KEY = "nk_popup_seen"
    private const val MIN_GAP_MS = 60_000L                                   // aturan egress: paling cepat tiap 60 dtk
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val busy = Mutex()
    private var lastAt = 0L

    fun check(ctx: Context) {
        val app = ctx.applicationContext
        if (Supa.session == null || !Push.canPost(app)) return
        val now = SystemClock.elapsedRealtime()
        if (lastAt != 0L && now - lastAt < MIN_GAP_MS) return
        lastAt = now
        scope.launch {
            if (!busy.tryLock()) return@launch
            try {
                val items = Social.notifs()
                val sp = Supa.prefs()
                val raw = sp.getString(KEY, null)
                val seen = NotifLogic.decodeSeen(raw)
                for (n in NotifLogic.popupCandidates(items, seen, firstRun = raw == null)) {
                    Push.show(app, NotifLogic.popupTitle(n), n.body, 0, "ninokuu", notifyId = NotifLogic.systemId(n.id), cover = n.cover, comic = ComicAsk(n.source, n.comicId, n.link, n.title, n.body))
                }
                sp.edit().putString(KEY, NotifLogic.encodeSeen(NotifLogic.nextSeen(items, seen))).apply()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (_: Exception) { lastAt = 0L                              // gagal (offline dll.): coba lagi di kesempatan berikut
            } finally { busy.unlock() }
        }
    }
}
