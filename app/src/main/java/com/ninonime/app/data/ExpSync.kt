package com.ninonime.app.data

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * Pengirim EXP menonton: online langsung ke server seperti biasa; tidak ada internet atau gagal kirim → [ExpQueue] di HP, lalu dikirim
 * sendiri saat internet kembali, aplikasi dibuka, atau akunnya masuk lagi. Antrean terpisah per akun.
 * Bila SQL (supabase/nn-exp-offline.sql) belum dijalankan, antrean hanya menunggu; EXP online tidak terpengaruh.
 */
object ExpSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var queue: ExpQueue? = null
    private var forUser: String? = null
    /**
     * HP tersambung ke suatu jaringan. Sengaja bukan "lolos uji internet" milik Android: uji itu bisa gagal di jaringan yang sebenarnya
     * jalan (DNS khusus, uji Google diblokir), dan EXP di sana harus tetap terkirim. Kalau ternyata buntu, menitnya masuk antrean.
     */
    @Volatile private var online = true
    private fun clock() = System.currentTimeMillis() / 1000

    @Synchronized private fun q(): ExpQueue? {
        val uid = Supa.session?.userId?.ifEmpty { null } ?: return null
        if (forUser != uid) { queue = ExpQueue(PrefsExpStore("exp_queue_$uid"), SupaExpApi(uid), ::clock, { UUID.randomUUID().toString() }); forUser = uid }
        return queue
    }

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        (app as? Application)?.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = flush()
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            online = cm.activeNetwork != null
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                private var usable = false
                override fun onAvailable(network: Network) { online = true; usable = false }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    if (ok && !usable) flush()
                    usable = ok
                }
                override fun onLost(network: Network) { online = false }
            })
        }
    }

    private fun what(a: Anime, ep: Int) = ExpEpisode(a.id, ep, a.title, a.cover.takeIf { it.startsWith("http") }.orEmpty(), a.genres.joinToString(","))

    /** Satu menit putar nyata. */
    fun minute(a: Anime, ep: Int) {
        val q = q() ?: return
        val at = clock(); val w = what(a, ep)
        scope.launch {
            // masih ada antrean: menit ini ikut mengantre supaya urutannya terjaga, lalu semuanya dikirim
            if (!online || q.size > 0 && !q.paused) { q.addMinute(w, at); send(q); return@launch }
            if (failed { Exp.watchTick(a, ep) }) q.addMinute(w, at)
        }
    }

    /** Episode selesai ditonton (syaratnya sudah dicek pemutar; server memeriksa ulang). */
    fun done(a: Anime, ep: Int, durSec: Int, posSec: Int) {
        val q = q() ?: return
        val w = what(a, ep)
        scope.launch {
            if (!online || q.waiting(w)) { q.addDone(w, durSec, posSec); send(q); return@launch }
            if (failed { val (exp, coin) = Exp.episodeDone(a, ep, durSec, posSec); gained(ExpGain(exp, coin), "Selesai menonton") }) q.addDone(w, durSec, posSec)
        }
    }

    /** Kirim antrean akun yang sedang masuk, bila ada. */
    fun flush() { val q = q() ?: return; if (q.size > 0) scope.launch { send(q) } }

    private suspend fun send(q: ExpQueue) {
        if (!online) return
        gained(q.flush(), "Tontonan offline tercatat")
    }

    /** EXP: profil dimuat ulang → pil "+EXP" (ExpGainHost) menampilkan tambahannya; koin lewat toast. */
    private suspend fun gained(g: ExpGain, label: String) = withContext(Dispatchers.Main) {
        if (g.exp > 0) runCatching { Account.refreshProfile() }
        if (g.coins > 0) { runCatching { Wallet.refresh() }; com.ninonime.app.ui.common.NnToast.show("$label · +${g.coins} koin") }
    }

    /** true = gagal karena jaringan/server, jadi perlu dicoba lagi nanti. Ditolak aturan server = false. */
    private suspend fun failed(block: suspend () -> Unit): Boolean = try { block(); false }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: ApiError) { ExpQueue.retryable(e.status) }
        catch (e: Exception) { true }      // mis. halaman login Wi-Fi menjawab HTML
}

private class PrefsExpStore(private val key: String) : ExpStore {
    override fun load(): String? = Supa.prefs().getString(key, null)
    override fun save(s: String) { Supa.prefs().edit().putString(key, s).apply() }
}

/** Antrean satu akun hanya boleh terkirim memakai sesi akun itu. */
private class SupaExpApi(private val uid: String) : ExpApi {
    private fun check() { if (Supa.session?.userId != uid) error("akun berganti") }
    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0

    override suspend fun minutes(items: List<ExpMinutes>, now: Long): Int {
        check()
        val list = buildJsonArray {
            items.forEach { m ->
                add(buildJsonObject {
                    put("id", m.id); put("a", m.what.animeId); put("e", m.what.episode); put("t", m.what.title); put("c", m.what.cover); put("g", m.what.genres)
                    put("at", buildJsonArray { m.at.forEach { add(it) } })
                })
            }
        }
        val o = try { Supa.rpc("nn_watch_offline", buildJsonObject { put("p_items", list); put("p_now", now) }) as? JsonObject } catch (e: ApiError) {
            // fungsi belum dipasang di server / ditolak: jeda lama. Selebihnya dicoba lagi pada kesempatan berikutnya
            throw if (ExpQueue.retryable(e.status)) e else SyncBackoff(3_600_000L)
        }
        return o?.i("gained") ?: error("jawaban kosong")
    }

    override suspend fun done(d: ExpDone): ExpGain {
        check()
        val o = try {
            Supa.rpc("nn_episode_done", buildJsonObject {
                put("p_anime", d.what.animeId.toLong()); put("p_episode", d.what.episode); put("p_title", d.what.title); put("p_cover", d.what.cover); put("p_genres", d.what.genres)
                put("p_duration_sec", d.durSec); put("p_pos_sec", d.posSec)
            }) as? JsonObject
        } catch (e: ApiError) { if (ExpQueue.retryable(e.status)) throw e else null }
        return ExpGain(o?.i("gained") ?: 0, o?.i("coins") ?: 0)
    }
}
