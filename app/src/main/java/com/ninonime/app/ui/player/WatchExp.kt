package com.ninonime.app.ui.player

import android.content.Context
import android.widget.Toast
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Supa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * EXP dari menonton: tiap 60 detik putar NYATA (video berjalan, bukan dijeda/buffer) → nn_watch_tick (+5 EXP);
 * posisi ≥ 90% durasi → nn_episode_done (+10 EXP, +5 koin) sekali per episode. Batas & anti-curang dicek server (nn-exp.sql).
 * Stream embed (WebView) tidak terhitung karena aplikasi tidak bisa membaca apakah videonya benar-benar diputar. 18+ tidak dicatat.
 */
internal object WatchExp {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var key = ""
    private var secs = 0
    private val done = HashSet<String>()
    /** Menit nyata yang sudah dikirim per episode (sesi ini); selesai baru dikirim setelah ≥ 3 menit, sama dengan syarat server. */
    private val ticks = HashMap<String, Int>()

    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        scope.launch {
            while (isActive) {
                delay(1000)
                val a = PlayerHost.anime ?: continue
                if (Supa.session == null || a.category == ContentCategory.MATURE || PlayerHost.isEmbed || PlayerHost.isLocal) continue      // Folder Lokal: tanpa EXP/nn_watch_tick
                val ep = PlayerHost.episode
                val k = "${a.id}:$ep"
                if (k != key) { key = k; secs = 0 }
                if (PlayerHost.playing && !PlayerHost.buffering && PlayerHost.mode != PlayerHost.Mode.HIDDEN) {
                    secs++
                    if (secs >= 60) { secs = 0; ticks[k] = (ticks[k] ?: 0) + 1; launch { runCatching { Exp.watchTick(a, ep) } } }
                }
                val dur = PlayerHost.durMs
                if (dur > 0 && PlayerHost.posMs >= dur * 0.9 && (ticks[k] ?: 0) >= 3 && done.add(k)) {
                    launch {
                        runCatching { Exp.episodeDone(a, ep) }.onSuccess { (exp, coin) ->
                            if (exp > 0) com.ninonime.app.ui.common.NnToast.show("Episode selesai · +$exp EXP" + if (coin > 0) " · +$coin koin" else "")
                        }
                    }
                }
            }
        }
    }
}
