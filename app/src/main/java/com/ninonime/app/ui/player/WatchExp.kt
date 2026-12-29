package com.ninonime.app.ui.player

import android.content.Context
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.ExpSync
import com.ninonime.app.data.Supa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * EXP dari menonton: tiap 60 detik putar NYATA (video berjalan, bukan dijeda/buffer) → nn_watch_tick (+5 EXP, maks 90 menit/hari; menit tetap dicatat setelahnya);
 * posisi ≥ 85% durasi → nn_episode_done (hadiah berjenjang menurut durasi) sekali per episode. Batas & anti-curang dicek server (nn-exp.sql).
 * Tanpa internet (mis. menonton dari Unduhan) atau gagal kirim: hitungannya sama, disimpan di HP lalu dikirim belakangan ([ExpSync]).
 * Stream embed (WebView) tidak terhitung karena aplikasi tidak bisa membaca apakah videonya benar-benar diputar. 18+ tidak dicatat.
 */
internal object WatchExp {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var key = ""
    private var secs = 0
    private val done = HashSet<String>()
    /** Menit nyata yang sudah dikirim per episode (sesi ini); selesai baru dikirim setelah ≥ 70% durasi (pra-cek; server memeriksa ulang dari semua sesi). */
    private val ticks = HashMap<String, Int>()

    fun start(ctx: Context) {
        if (started) return
        started = true
        ExpSync.start(ctx)
        var user: String? = null
        scope.launch {
            while (isActive) {
                delay(1000)
                val now = Supa.session?.userId
                if (now != user) { user = now; ExpSync.flush() }      // baru masuk / berganti akun: kirim antrean miliknya
                val a = PlayerHost.anime ?: continue
                if (Supa.session == null || a.category == ContentCategory.MATURE || PlayerHost.isEmbed || PlayerHost.isLocal) continue      // Folder Lokal: tanpa EXP/nn_watch_tick
                val ep = PlayerHost.episode
                val k = "${a.id}:$ep"
                if (k != key) { key = k; secs = 0 }
                if (PlayerHost.playing && !PlayerHost.buffering && PlayerHost.mode != PlayerHost.Mode.HIDDEN) {
                    secs++
                    if (secs >= 60) { secs = 0; ticks[k] = (ticks[k] ?: 0) + 1; ExpSync.minute(a, ep) }
                }
                val dur = PlayerHost.durMs
                if (dur > 0 && PlayerHost.posMs >= dur * 0.85 && (ticks[k] ?: 0) * 60_000L >= dur * 0.7 && done.add(k)) {
                    ExpSync.done(a, ep, (dur / 1000).toInt(), (PlayerHost.posMs / 1000).toInt())
                }
            }
        }
    }
}
