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
 * EXP dari menonton: tiap 60 detik putar NYATA (video berjalan, bukan dijeda/buffer) → nn_watch_tick (+5 EXP, maks 90 menit/hari; menit tetap dicatat setelahnya);
 * posisi ≥ 85% durasi → nn_episode_done (hadiah berjenjang menurut durasi) sekali per episode. Batas & anti-curang dicek server (nn-exp.sql).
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
                if (dur > 0 && PlayerHost.posMs >= dur * 0.85 && (ticks[k] ?: 0) * 60_000L >= dur * 0.7 && done.add(k)) {
                    val durSec = (dur / 1000).toInt(); val posSec = (PlayerHost.posMs / 1000).toInt()
                    launch {
                        runCatching { Exp.episodeDone(a, ep, durSec, posSec) }.onSuccess { (exp, coin) ->
                            // EXP: profil dimuat ulang → pil "+EXP" (ExpGainHost) menampilkan total tambahan sejak pembaruan terakhir (menit tonton + selesai); koin tetap lewat toast
                            if (exp > 0) runCatching { com.ninonime.app.data.Account.refreshProfile() }
                            if (coin > 0) { runCatching { com.ninonime.app.data.Wallet.refresh() }; com.ninonime.app.ui.common.NnToast.show("Selesai menonton · +$coin koin") }
                        }
                    }
                }
            }
        }
    }
}
