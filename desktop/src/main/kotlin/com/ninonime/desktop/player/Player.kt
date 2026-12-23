package com.ninonime.desktop.player

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.WatchSync
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.ui.player.serverDisplayName
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.mpv.MpvEngine
import com.ninonime.desktop.player.mpv.MpvEvent
import com.ninonime.desktop.player.net.DnsProxy
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.detail.DetailModel
import com.ninonime.desktop.ui.detail.EpisodeList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

sealed interface Phase {
    data object Idle : Phase
    data class Preparing(val note: String) : Phase
    data object Playing : Phase
    /** Episode selesai dan tidak dilanjutkan otomatis. */
    data object Finished : Phase
    data class Failed(val why: String) : Phase
}

/**
 * Tontonan yang sedang dibuka: episode, server, posisi, dan riwayatnya. Satu untuk seluruh aplikasi, dijalankan di utas tampilan;
 * hanya pembicaraan dengan mpv ([MpvEngine]) yang memakai utas [worker].
 */
object Player {
    internal var source: StreamSource = LiveStreams
    internal var extraArgs: List<String> = emptyList()      // hanya untuk uji

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "pemutar").apply { isDaemon = true } }.asCoroutineDispatcher()

    var model by mutableStateOf<DetailModel?>(null); private set
    var episode by mutableIntStateOf(0); private set
    /** Server yang bisa diputar di PC. [hidden] = jumlah server lain yang hanya bisa di HP. */
    var streams by mutableStateOf<List<VideoStream>>(emptyList()); private set
    var hidden by mutableIntStateOf(0); private set
    var server by mutableIntStateOf(-1); private set
    var variant by mutableIntStateOf(-1); private set
    var failed by mutableStateOf<Set<Int>>(emptySet()); private set
    var phase by mutableStateOf<Phase>(Phase.Idle); private set
    var posMs by mutableLongStateOf(0L); private set
    var durMs by mutableLongStateOf(0L); private set
    var autoNext by mutableStateOf(true); private set
    var panel by mutableStateOf(true); private set
    /** false = kontrol di video sudah hilang, kursornya ikut disembunyikan. */
    var cursor by mutableStateOf(true); private set

    val open get() = model != null
    val episodes: EpisodeList? by derivedStateOf { model?.let { EpisodeList(it.anime, it.episodes.orEmpty()) } }
    val nextEpisode: Int? get() = episodes?.all?.let { l -> l.getOrNull(l.indexOf(episode).takeIf { it >= 0 }?.plus(1) ?: -1) }

    private var window = CompletableDeferred<Long>()
    private var engine: MpvEngine? = null
    @Volatile private var turn = 0          // kejadian dari mpv yang sudah diganti diabaikan
    private var proxy: DnsProxy? = null
    private var job: Job? = null            // menyiapkan episode
    private var guard: Job? = null          // server yang tidak menjawab
    private var after: Job? = null          // lanjut otomatis
    private var skip: SkipButton? = null
    private var skipText = ""
    private var tried = HashSet<Int>()
    private var chosen: String? = null      // server pilihan pengguna; disimpan setelah terbukti jalan
    private var speed = 1f
    private var volume = 100
    private var subOff = false
    private var savedAt = 0L

    private fun prefs() = Supa.prefs()

    // ---------------------------------------------------------------- buka dan tutup

    /** [n] null = lanjutkan episode terakhir, atau mulai dari yang pertama. */
    fun watch(a: Anime, n: Int? = null) {
        if (a.category == ContentCategory.MATURE) return
        save()
        prefs().let { p ->
            speed = p.getFloat("player_speed", 1f); autoNext = p.getBoolean("player_autonext", true); subOff = p.getBoolean("player_sub_off", false)
            volume = p.getInt("pc_volume", 100).coerceIn(5, 100); panel = p.getBoolean("pc_panel", true)
        }
        model = DetailModel.of(a).also { it.load() }
        begin(n)
    }

    fun openEpisode(n: Int) { if (open && (n != episode || phase !is Phase.Playing)) { save(); begin(n) } }

    private fun begin(n: Int?) {
        val m = model ?: return
        listOf(job, guard, after).forEach { it?.cancel() }
        talk { stop() }
        streams = emptyList(); hidden = 0; server = -1; variant = -1; failed = emptySet(); tried = HashSet(); chosen = null; posMs = 0; durMs = 0; skip = null; setSkip("")
        episode = n ?: 0
        phase = Phase.Preparing("Mencari video…")
        job = scope.launch {
            val ep = n ?: startEpisode(m) ?: run { phase = Phase.Failed("Belum ada episode yang bisa ditonton."); return@launch }
            episode = ep
            val a = m.anime; val info = m.episodes?.firstOrNull { it.n == ep }
            val start = resumeAt(a.id, ep)
            WatchHistory.record(a, ep, start, WatchHistory.entries.firstOrNull { it.animeId == a.id && it.episode == ep }?.durMs ?: 0)
            val all = try { withContext(Dispatchers.IO) { source.streams(a, ep, info) } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            streams = all.filter(Servers::playable); hidden = all.size - streams.size
            if (streams.isNotEmpty()) play(Servers.first(streams, a, prefs().getString("player_server", null)), start)
            val more = try { withContext(Dispatchers.IO) { source.more(a, ep, info) } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            val known = streams.mapTo(HashSet()) { it.url }; val from = streams.size
            val extra = more.filter { it.url !in known }
            streams = streams + extra.filter(Servers::playable); hidden += extra.count { !Servers.playable(it) }
            if (streams.size > from && (phase is Phase.Failed || server < 0)) play(from, start)
            if (streams.isEmpty()) phase = Phase.Failed(if (hidden > 0) "Episode ini hanya punya server WEB, yang baru bisa diputar di aplikasi HP." else "Belum ada server untuk episode ini. Coba lagi sebentar lagi.")
        }
    }

    /** Episode terakhir di riwayat (atau sesudahnya bila sudah tamat ditonton), selain itu yang pertama. */
    private suspend fun startEpisode(m: DetailModel): Int? {
        val last = WatchHistory.entries.firstOrNull { it.animeId == m.anime.id }
        if (last != null && (last.durMs <= 0 || last.posMs < last.durMs * .95)) return last.episode
        for (i in 0 until 80) { if (m.episodes != null || m.error != null) break; delay(200) }
        val all = EpisodeList(m.anime, m.episodes.orEmpty()).all
        return last?.let { l -> all.firstOrNull { it > l.episode } ?: l.episode } ?: all.firstOrNull() ?: 1.takeIf { m.anime.category != ContentCategory.DRAMA }
    }

    private fun resumeAt(id: Int, ep: Int): Long {
        val e = WatchHistory.entries.firstOrNull { it.animeId == id && it.episode == ep } ?: return 0
        return if (e.posMs > 3_000 && (e.durMs <= 0 || e.posMs < e.durMs * .95)) e.posMs else 0
    }

    fun close() {
        if (!open) return
        save(); WatchSync.flushNow()
        listOf(job, guard, after).forEach { it?.cancel() }
        prefs().edit().putInt("pc_volume", volume).apply()
        model = null; phase = Phase.Idle; streams = emptyList(); server = -1
        WindowControl.full = false; WindowControl.pinned = false
        drop(); window = CompletableDeferred()
    }

    /** Aplikasi ditutup: posisi terakhir disimpan dan mpv dihentikan sebelum jendelanya hilang. */
    fun shutdown() { save(); engine?.close(); engine = null }

    private fun drop() {
        val e = engine; val p = proxy
        engine = null; proxy = null; turn++
        scope.launch(worker) { e?.close(); p?.close() }
    }

    // ---------------------------------------------------------------- server

    /** Dipilih pengguna di panel; posisinya dibawa. */
    fun openServer(i: Int) {
        val s = streams.getOrNull(i) ?: return
        if (i == server && phase is Phase.Playing) return
        tried = HashSet(); failed = failed - i; chosen = s.serverName
        play(i, here())
    }

    fun openVariant(i: Int) { if (i != variant && streams.getOrNull(server)?.variants?.getOrNull(i) != null) { val at = here(); variant = i; load(at) } }

    fun retry() { if (streams.isEmpty() || server < 0) begin(episode.takeIf { it > 0 }) else { tried = HashSet(); failed = emptySet(); play(server, here()) } }

    fun replay() { posMs = 0; play(server.coerceAtLeast(0), 0) }

    private fun here() = if (posMs > 0) posMs else resumeAt(model?.anime?.id ?: 0, episode)

    private fun play(i: Int, from: Long) { server = i; tried.add(i); variant = Servers.firstVariant(streams[i]); load(from) }

    private fun load(from: Long) {
        val m = model ?: return; val s = streams.getOrNull(server) ?: return; val ep = episode; val i = server
        listOf(guard, after).forEach { it?.cancel() }
        phase = Phase.Preparing("Menyiapkan ${serverDisplayName(s.serverName)}…")
        durMs = 0; savedAt = 0
        val media = Servers.media(s, variant, if (episodes?.single == true) m.anime.title else "${m.anime.title} · ${EpCode.label(m.anime.category, ep)}", from)
        guard = scope.launch {
            try {
                val e = engine()
                withContext(worker) { e.load(media, speed, subOff) }
                delay(ANSWER_MS)
                if (server == i) failover("tidak merespons")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { phase = Phase.Failed(if (PlayerFiles.mpv == null) "Berkas pemutarnya tidak ditemukan. Pasang ulang NinoNime." else "Pemutarnya tidak bisa dibuka. Coba lagi.") }
        }
    }

    private fun failover(why: String) {
        failed = failed + server
        val next = Servers.next(streams.size, server, tried)
        if (next == null) { talk { stop() }; phase = Phase.Failed("Semua server episode ini $why. Coba lagi, atau pilih server lain."); return }
        Toasts.show("${serverDisplayName(streams[server].serverName)} $why, pindah ke ${serverDisplayName(streams[next].serverName)}")
        play(next, here())
    }

    // ---------------------------------------------------------------- mpv

    /** Permukaan video siap ([handle] = HWND). Berganti = pemutarnya dibuka ulang di tempat baru. */
    internal fun attach(handle: Long) {
        if (window.isCompleted) { val again = open && phase !is Phase.Idle && server >= 0; val at = here(); drop(); window = CompletableDeferred(handle); if (again) load(at) } else window.complete(handle)
    }

    private suspend fun engine(): MpvEngine {
        engine?.let { return it }
        val handle = window.await(); val vol = volume; val id = turn
        val e = withContext(worker) {
            val bin = PlayerFiles.mpv ?: error("mpv tidak ada")
            val net = DnsProxy { SourceHttp.client.dns.lookup(it) }.also { proxy = it }
            MpvEngine(bin, handle, PlayerFiles.work, net.address, vol, extraArgs) { if (id == turn) event(id, it) }
        }
        engine = e
        pushWindow(); pushEpisodes()
        return e
    }

    /** Mengirim perintah tanpa menunggu; diabaikan bila mpv belum atau tidak lagi berjalan. */
    private fun talk(block: MpvEngine.() -> Unit) { val e = engine ?: return; scope.launch(worker) { runCatching { e.block() } } }

    @Volatile private var lastPos = 0L
    private fun event(id: Int, e: MpvEvent) {
        if (e is MpvEvent.Prop && e.name == "time-pos") {      // puluhan kali per detik: diteruskan tiap setengah detik saja
            val ms = ((e.value.jsonPrimitive.doubleOrNull ?: return) * 1000).toLong()
            if (kotlin.math.abs(ms - lastPos) < 500) return
            lastPos = ms
        }
        scope.launch { if (id == turn) handle(e) }
    }

    private fun handle(e: MpvEvent) {
        if (!open) return
        when (e) {
            is MpvEvent.Prop -> property(e)
            MpvEvent.Opened -> guard?.cancel()
            MpvEvent.Picture -> started()
            MpvEvent.Ended -> ended()
            is MpvEvent.Failed -> failover(if (e.http > 0) "menolak videonya" else "gagal diputar")
            is MpvEvent.Message -> message(e.args)
            MpvEvent.Gone -> { drop(); phase = Phase.Failed("Pemutarnya tertutup. Coba lagi.") }
        }
    }

    private fun started() {
        phase = Phase.Playing; cursor = true
        chosen?.let { prefs().edit().putString("player_server", it).apply(); chosen = null }
        pushEpisodes()
        val a = model?.anime ?: return
        val s = SkipButton(a, episode).also { skip = it }
        scope.launch { s.load(durMs) }
    }

    private fun property(e: MpvEvent.Prop) {
        val v = e.value.jsonPrimitive
        when (e.name) {
            "time-pos" -> if (phase is Phase.Playing) { posMs = lastPos; setSkip(skip?.label(posMs, durMs, episodes?.single == true).orEmpty()); if (kotlin.math.abs(posMs - savedAt) >= 5_000) save() }
            "duration" -> v.doubleOrNull?.let { durMs = (it * 1000).toLong() }
            "pause" -> if (v.booleanOrNull == true && phase is Phase.Playing) save()
            "volume" -> v.doubleOrNull?.let { volume = it.toInt() }
            "speed" -> if (phase is Phase.Playing) v.doubleOrNull?.toFloat()?.let { if (it != speed) { speed = it; prefs().edit().putFloat("player_speed", it).apply() } }
        }
    }

    private fun ended() {
        save(finished = true)
        phase = Phase.Finished
        val next = nextEpisode ?: return
        if (autoNext) after = scope.launch { delay(1_500); openEpisode(next) }
    }

    private fun message(args: List<String>) {
        if (args.firstOrNull() == "ninonime-episode") { args.getOrNull(1)?.toIntOrNull()?.takeIf { it in episodes?.all.orEmpty() }?.let(::openEpisode); return }
        if (args.firstOrNull() != "ninonime-app") return
        when (args.getOrNull(1)) {
            "penuh" -> toggleFull()
            "keluar", "kembali" -> back()
            "semat" -> { WindowControl.pinned = !WindowControl.pinned; pushWindow() }
            "panel" -> togglePanel()
            "lewati" -> skipNow()
            "kursor" -> cursor = args.getOrNull(2) != "hilang"
            "subtitle" -> { subOff = args.getOrNull(2) == "mati"; prefs().edit().putBoolean("player_sub_off", subOff).apply() }
        }
    }

    // ---------------------------------------------------------------- kendali

    /** Keluar dari layar penuh dulu, baru menutup pemutar. */
    fun back(): Boolean { if (WindowControl.full) toggleFull() else close(); return true }
    fun toggleFull() { WindowControl.full = !WindowControl.full; pushWindow() }
    fun togglePanel() { panel = !panel; prefs().edit().putBoolean("pc_panel", panel).apply(); pushWindow() }
    fun chooseAuto(on: Boolean) { autoNext = on; prefs().edit().putBoolean("player_autonext", on).apply() }
    /** Tombol papan ketik diteruskan apa adanya; artinya ditentukan di pemutar.lua. */
    fun key(name: String) = talk { tryRun("keypress", name) }

    @Volatile private var spot = 0 to 0
    private val moving = AtomicBoolean()
    /** Gerakan yang datang beruntun digabung: hanya letak terakhir yang dikirim. */
    fun point(x: Int, y: Int) { spot = x to y; if (moving.compareAndSet(false, true)) { val e = engine; if (e == null) moving.set(false) else scope.launch(worker) { moving.set(false); val (a, b) = spot; e.tryRun("mouse", a, b) } } }
    fun click(x: Int, y: Int, down: Boolean) = talk { tryRun("mouse", x, y); tryRun(if (down) "keydown" else "keyup", "MBTN_LEFT") }

    private fun skipNow() {
        val s = skip?.takeIf { skipText.isNotEmpty() } ?: return
        val to = s.target(posMs, durMs, nextEpisode != null)
        setSkip("")
        if (to == null) nextEpisode?.let { save(finished = true); begin(it) } else { posMs = to; talk { tryRun("seek", to / 1000.0, "absolute+exact") } }
    }

    private fun setSkip(text: String) { if (text != skipText) { skipText = text; talk { set("user-data/ninonime/lewati", text) } } }

    private fun pushWindow() { val f = WindowControl.full; val p = WindowControl.pinned; val s = panel; talk { set("user-data/ninonime/penuh", f); set("user-data/ninonime/disematkan", p); set("user-data/ninonime/panel", s) } }

    /** Daftar episode untuk tombol berikutnya dan menu di dalam video. */
    internal fun pushEpisodes() {
        val a = model?.anime ?: return; val l = episodes ?: return; val now = episode
        val items = if (l.single) emptyList() else l.all.takeLast(3_000).map { c ->
            buildMap<String, Any> { put("code", c); put("label", EpCode.short(a.category, c)); if (a.category == ContentCategory.DRAMA && EpCode.season(c) > 0) { put("season", EpCode.season(c)); put("no", EpCode.no(c)) } }
        }
        talk { set("user-data/ninonime/episode", mapOf("now" to now, "items" to items)) }
    }

    private fun save(finished: Boolean = false) {
        val a = model?.anime ?: return
        if (durMs <= 0 || episode <= 0 || !finished && phase !is Phase.Playing) return
        savedAt = posMs
        WatchHistory.record(a, episode, if (finished) durMs else posMs, durMs, finished)
    }

    private const val ANSWER_MS = 20_000L
}
