package com.ninonime.desktop.music

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.desktop.player.PlayerFiles
import com.ninonime.desktop.player.mpv.Media
import com.ninonime.desktop.player.mpv.MpvEngine
import com.ninonime.desktop.player.mpv.MpvEvent
import com.ninonime.desktop.player.mpv.MpvPlace
import com.ninonime.desktop.player.net.DnsProxy
import com.ninonime.desktop.ui.common.Toasts
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.Executors
import kotlin.math.pow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Pemutar lagu pembuka dan penutup di tab Soundtrack: satu mpv tanpa jendela, terpisah dari pemutar episode. Aturannya sama dengan di HP:
 * sumber dicoba berurutan; yang gagal dicoba sekali lagi dengan tautan baru lalu diganti sumber berikutnya. Dipanggil dari utas tampilan.
 */
object ThemePlayer {
    /** [id] = penanda rekaman: tautan pengganti dengan id yang sama melanjutkan dari posisi terakhir. [onFail] = tautannya gagal diputar. */
    class Audio(val url: String, val headers: Map<String, String> = emptyMap(), val hls: Boolean = false, val id: String = "", val onFail: (() -> Unit)? = null)
    /** Sumbernya tidak punya lagu ini; [message] ditampilkan bila sumber lain juga tidak punya. */
    class NoAudio(message: String) : Exception(message)
    /** Satu calon sumber; [note] = keterangan bila bukan lagu penuh. */
    class Source(val note: String = "", val find: suspend () -> Audio?) { internal var again = true }

    internal var extraArgs: List<String> = emptyList()      // hanya untuk uji
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "lagu").apply { isDaemon = true } }.asCoroutineDispatcher()

    /** Lagu yang sedang dipegang; null = tidak ada. */
    var key by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    /** Benar-benar sedang berbunyi. */
    var playing by mutableStateOf(false); private set
    var note by mutableStateOf(""); private set
    var posMs by mutableLongStateOf(0L); private set
    var durMs by mutableLongStateOf(0L); private set
    var volume by mutableIntStateOf(80); private set
    /** Keras suara yang sedang terdengar, 0..1. Dibaca saat menggambar, jadi bukan state. */
    @Volatile var level = 0f; private set

    private var engine: MpvEngine? = null
    private var proxy: DnsProxy? = null
    @Volatile private var turn = 0
    private var job: Job? = null
    private var meter: Job? = null
    private var rest: Job? = null
    private val queue = ArrayDeque<Source>()
    private var source: Source? = null
    private var audio: Audio? = null
    private var title = ""
    private var started = false
    private var paused = false
    private var buffering = false
    private var resumeMs = 0L
    private var why = ""

    val ready get() = PlayerFiles.mpv != null

    /** Putar, jeda, atau lanjutkan [k]; lagu lain menggantikan yang sedang berjalan. */
    fun press(k: String, name: String, sources: List<Source>) {
        if (key == k) { if (!started) stop() else { paused = !paused; val p = paused; talk { set("pause", p) }; sync() }; return }
        stop(); SongPlayer.hush()
        volume = Supa.prefs().getInt("pc_song_volume", 80).coerceIn(0, 100)
        key = k; title = name; queue.addAll(sources); next()
    }

    fun seek(ms: Long) {
        if (key == null || !started || durMs <= 0) return
        val to = ms.coerceIn(0L, durMs); posMs = to
        talk { run("seek", to / 1000.0, "absolute") }
    }

    fun loud(v: Int) { volume = v.coerceIn(0, 100); val n = volume; Supa.prefs().edit().putInt("pc_song_volume", n).apply(); talk { set("volume", n) } }

    fun pause() { if (key != null && started && !paused) { paused = true; talk { set("pause", true) }; sync() } }

    fun stop() {
        job?.cancel(); job = null; queue.clear(); meter?.cancel(); meter = null; level = 0f
        if (key != null) talk { stop() }
        key = null; note = ""; source = null; audio = null; started = false; paused = false; buffering = false; resumeMs = 0; posMs = 0; durMs = 0; why = ""
        sync()
        // mpv yang menganggur ditutup, supaya tidak tertinggal di memori setelah halamannya ditinggalkan
        rest?.cancel(); if (engine != null) rest = scope.launch { delay(REST_MS); if (key == null) drop() }
    }

    fun shutdown() { engine?.close(); engine = null; proxy?.close(); proxy = null }

    private fun sync() { loading = key != null && (!started || buffering && !paused); playing = started && !paused && !buffering }

    private fun next() {
        val k = key ?: return
        job?.cancel(); started = false; meter?.cancel(); level = 0f; sync()
        job = scope.launch {
            while (true) {
                val s = queue.removeFirstOrNull() ?: run { val m = why.ifEmpty { "Audio lagu ini tidak tersedia." }; stop(); Toasts.show(m); return@launch }
                val a = try { withContext(Dispatchers.IO) { s.find() } } catch (e: CancellationException) { throw e }
                    catch (e: NoAudio) { if (why.isEmpty()) why = e.message.orEmpty(); null } catch (_: Exception) { null }
                if (key != k) return@launch
                if (a == null || a.url.isEmpty()) continue
                val from = if (a.id.isNotEmpty() && a.id == audio?.id) resumeMs else 0L
                source = s; audio = a; note = s.note; resumeMs = 0; paused = false; buffering = false; posMs = from; durMs = 0
                try { val e = engine(); val n = volume; withContext(worker) { e.set("volume", n); e.load(Media(a.url, a.headers, title, a.hls, startMs = from), 1f, true) } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { why = if (ready) "Pemutar lagunya tidak bisa dibuka." else "Pemutar lagunya tidak ditemukan. Pasang ulang NinoNime."; drop(); continue }
                return@launch
            }
        }
    }

    private suspend fun engine(): MpvEngine {
        rest?.cancel(); engine?.let { return it }
        val id = ++turn; val vol = volume
        val (e, net) = withContext(worker) {
            val bin = PlayerFiles.mpv ?: error("mpv tidak ada")
            val net = DnsProxy(lookup = ::lookup)
            try { MpvEngine(bin, MpvPlace.Sound, PlayerFiles.work, net.address, vol, extraArgs) { if (id == turn) event(id, it) } to net } catch (x: Exception) { net.close(); throw x }
        }
        engine = e; proxy = net
        return e
    }

    /** Tautan audio YouTube terikat ke alamat IP yang memintanya, jadi jalurnya harus sama dengan YouTubeAudio: DNS sistem, IPv4 dulu. */
    private fun lookup(host: String): List<InetAddress> =
        if (host.endsWith(".googlevideo.com") || host.endsWith(".youtube.com")) InetAddress.getAllByName(host).sortedBy { it is Inet6Address } else SourceHttp.client.dns.lookup(host)

    private fun drop() { val e = engine; val p = proxy; engine = null; proxy = null; turn++; scope.launch(worker) { e?.close(); p?.close() } }

    private fun talk(block: MpvEngine.() -> Unit) { val e = engine ?: return; scope.launch(worker) { runCatching { e.block() } } }

    @Volatile private var lastPos = -1L
    private fun event(id: Int, e: MpvEvent) {
        if (e is MpvEvent.Prop && e.name == "time-pos") {
            val ms = ((((e.value as? JsonPrimitive)?.doubleOrNull) ?: return) * 1000).toLong()
            if (kotlin.math.abs(ms - lastPos) < 200) return
            lastPos = ms
        }
        scope.launch { if (id == turn && key != null) handle(e) }
    }

    private fun handle(e: MpvEvent) {
        when (e) {
            is MpvEvent.Prop -> {
                val v = e.value as? JsonPrimitive
                when (e.name) {
                    "time-pos" -> if (started) v?.doubleOrNull?.let { posMs = (it * 1000).toLong() }
                    "duration" -> v?.doubleOrNull?.let { durMs = (it * 1000).toLong() }
                    "paused-for-cache" -> { buffering = v?.booleanOrNull == true; sync() }
                }
            }
            MpvEvent.Picture -> { started = true; sync(); listen() }
            MpvEvent.Ended -> stop()
            is MpvEvent.Failed -> failed(e.http)
            MpvEvent.Gone -> { drop(); failed(0) }
            else -> Unit
        }
    }

    private fun failed(http: Int) {
        val a = audio; val s = source
        if (why.isEmpty()) why = if (http > 0) "Server menolak audio lagu ini. Coba lagi sebentar lagi." else "Audio lagu terputus. Periksa internet, lalu coba lagi."
        resumeMs = posMs
        a?.onFail?.invoke()
        if (a?.onFail != null && s != null && s.again) { s.again = false; queue.addFirst(s) }
        next()
    }

    /** Mengukur keras suara lewat penyaring mpv untuk batang di samping judulnya. Tanpa penyaring itu lagunya tetap berbunyi. */
    private fun listen() {
        meter?.cancel()
        meter = scope.launch(worker) {
            val e = engine ?: return@launch
            e.tryRun("af", "add", "@ukur:lavfi=[astats=metadata=1:reset=3:measure_perchannel=none:measure_overall=RMS_level]")
            while (isActive) {
                val db = runCatching { (e.run("get_property", "af-metadata/ukur") as? JsonObject)?.get("lavfi.astats.Overall.RMS_level") }.getOrNull()
                level = if (playing) loudness((db as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()) else 0f
                delay(70)
            }
        }
    }

    /** -45 dB ke bawah = diam, -9 dB ke atas = penuh. */
    internal fun loudness(db: Double?): Float = if (db == null || db.isNaN() || db.isInfinite()) 0f else (((db + 45) / 36).coerceIn(0.0, 1.0)).pow(1.3).toFloat()

    private const val REST_MS = 45_000L
}
