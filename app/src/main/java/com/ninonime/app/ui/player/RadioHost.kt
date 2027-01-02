package com.ninonime.app.ui.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.ninonime.app.data.Radio
import com.ninonime.app.data.RadioSong
import com.ninonime.app.data.RadioStation
import com.ninonime.app.data.SpectrumTap
import com.ninonime.app.data.source.SourceHttp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pemutar Radio anime: lagu disambung terus, juga saat layar mati atau aplikasinya ditinggalkan ([RadioService] menjaganya tetap hidup dan
 * menampilkan kontrolnya). Mengalah begitu video, lagu di tab Soundtrack, atau aplikasi lain berbunyi. Semua dipanggil dari thread utama.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object RadioHost {
    private const val AHEAD = 3
    private const val FADE_MS = 6_000L

    var station by mutableStateOf<RadioStation?>(null); private set
    var songs by mutableStateOf<List<RadioSong>>(emptyList()); private set
    var at by mutableIntStateOf(0); private set
    val now: RadioSong? get() = songs.getOrNull(at)
    /** Benar-benar sedang berbunyi. */
    var playing by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Waktu radio berhenti sendiri; 0 = tidak dipasang. */
    var sleepAt by mutableLongStateOf(0L); private set
    var tap by mutableStateOf<SpectrumTap?>(null); private set
    /** Dihentikan pengguna atau timer: notifikasinya ditutup, antreannya tetap ada. */
    var parked by mutableStateOf(true); private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var exo: ExoPlayer? = null
    private var app: Context? = null
    private var job: Job? = null
    private var retry: Job? = null
    private var timer: Job? = null
    private var guard: Job? = null
    private val played = LinkedHashSet<Int>()
    private var fails = 0
    private var fetching = false

    private val http by lazy { SourceHttp.client.newBuilder().callTimeout(0, TimeUnit.MILLISECONDS).build() }

    private val listener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) = sync()
        override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) { fails = 0; error = null } }
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) { at = exo?.currentMediaItemIndex ?: 0; now?.let { played += it.id }; refill() }
        override fun onPlayerError(e: PlaybackException) = broken(e)
    }

    private fun sync() {
        val p = exo
        playing = p?.isPlaying == true
        loading = fetching && (p == null || p.mediaItemCount == 0 || p.playbackState == Player.STATE_ENDED) ||
            p != null && p.playWhenReady && p.playbackState == Player.STATE_BUFFERING || retry?.isActive == true
    }

    private fun engine(ctx: Context): ExoPlayer = exo ?: run {
        val t = SpectrumTap()
        val factory = object : DefaultRenderersFactory(ctx) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context).setEnableFloatOutput(false).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(TeeAudioProcessor(t.sink))).build()
        }
        ExoPlayer.Builder(ctx, factory).setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(http)))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).build().also { it.addListener(listener); exo = it; tap = t }
    }

    /** Pindah ke stasiun [s] dan langsung putar. */
    fun tune(ctx: Context, s: RadioStation) {
        app = ctx.applicationContext
        job?.cancel(); retry?.cancel(); fetching = false; fails = 0
        station = s; songs = emptyList(); at = 0; error = null
        engine(ctx.applicationContext).clearMediaItems()
        wake()
        refill()
    }

    /** Putar atau jeda; belum ada lagunya = mulai dari [first]. */
    fun toggle(ctx: Context, first: RadioStation) {
        val p = exo
        if (songs.isEmpty() || p == null) { if (fetching) stop() else tune(ctx, station ?: first); return }
        if (p.playWhenReady && error == null) { pause(); return }
        app = ctx.applicationContext; play()
    }

    fun play() {
        val p = exo ?: return
        if (songs.isEmpty()) return
        error = null; wake()
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        if (p.playbackState == Player.STATE_ENDED) { if (p.hasNextMediaItem()) p.seekToNextMediaItem() else refill() }
        if (p.playWhenReady) p.pause()      // tertahan aplikasi lain: minta giliran suara lagi
        p.play(); sync()
    }

    fun pause() { retry?.cancel(); exo?.pause(); sync() }
    fun next() { val p = exo ?: return; if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); play() } else refill() }
    /** Di awal lagu: lagu sebelumnya. Sudah berjalan: ulang dari awal. */
    fun prev() { val p = exo ?: return; if (p.currentPosition < 4_000 && p.hasPreviousMediaItem()) p.seekToPreviousMediaItem() else p.seekTo(0); play() }
    fun jump(i: Int) { val p = exo ?: return; if (i in 0 until p.mediaItemCount) { p.seekTo(i, 0); play() } }
    fun seekTo(ms: Long) { exo?.seekTo(ms.coerceAtLeast(0)) }
    fun positionMs(): Long = exo?.currentPosition?.coerceAtLeast(0) ?: 0L
    fun durationMs(): Long = exo?.duration?.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L

    /** Hentikan dan tutup notifikasinya. Antreannya tetap ada selama aplikasinya hidup. */
    fun stop() {
        job?.cancel(); retry?.cancel(); fetching = false; parked = true; setSleep(0)
        guard?.cancel(); guard = null
        exo?.pause(); exo?.stop(); sync()      // pengurai audionya dilepas; antrean dan posisinya tetap
    }

    /** Berhenti sendiri [min] menit lagi, suaranya mengecil pelan dulu. 0 = batal. */
    fun setSleep(min: Int) {
        timer?.cancel(); timer = null; exo?.volume = 1f
        sleepAt = if (min <= 0) 0L else System.currentTimeMillis() + min * 60_000L
        if (min > 0) timer = scope.launch {
            delay(min * 60_000L - FADE_MS)
            for (i in 19 downTo 0) { exo?.volume = i / 20f; delay(FADE_MS / 20) }
            timer = null; stop()
        }
    }

    /** Radio mulai berbunyi: yang lain berhenti, dan radio mengalah begitu videonya diputar. */
    private fun wake() {
        parked = false
        ThemeAudio.stop()
        if (!PlayerHost.casting && PlayerHost.playing) PlayerHost.pause()
        if (guard?.isActive != true) guard = scope.launch { snapshotFlow { PlayerHost.playing && !PlayerHost.casting }.collect { if (it && exo?.playWhenReady == true) { delay(300); if (PlayerHost.playing) pause() } } }
        app?.let { RadioService.start(it) }
    }

    /** Tambah antrean bila sisa lagunya tinggal sedikit. Internet putus sebentar: dicoba lagi sendiri selama radio belum dihentikan. */
    private fun refill() {
        val s = station ?: return
        if (fetching || parked || songs.size - at > AHEAD) return
        fetching = true; sync()
        job = scope.launch {
            var wait = 4_000L
            while (true) {
                val got = try { Radio.more(s, played) } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { if (songs.isEmpty()) { fetching = false; error = e.message; parked = true; sync(); return@launch }; null }
                if (got != null) {
                    fetching = false
                    if (got.isEmpty()) { if (songs.isEmpty()) { error = "Belum ada lagu untuk pilihan ini."; parked = true }; played.clear(); sync(); return@launch }
                    add(got); return@launch
                }
                delay(wait); wait = (wait * 2).coerceAtMost(60_000)
                if (parked) { fetching = false; sync(); return@launch }
            }
        }
    }

    private fun add(l: List<RadioSong>) {
        val p = exo ?: return
        val first = songs.isEmpty(); val ended = p.playbackState == Player.STATE_ENDED
        if (played.size > 600) { val keep = played.toList().takeLast(200); played.clear(); played += keep }
        songs = songs + l
        p.addMediaItems(l.map { MediaItem.fromUri(it.audio) })
        if (first) { at = 0; now?.let { played += it.id }; p.seekTo(0, 0); p.prepare(); p.play() }
        else if (ended && p.hasNextMediaItem()) p.seekToNextMediaItem()
        sync()
    }

    /** Internetnya putus: lagu yang sama dicoba lagi. Berkasnya yang bermasalah: lanjut ke lagu berikutnya. */
    private fun broken(e: PlaybackException) {
        val p = exo ?: return
        val net = e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        if (++fails > if (net) 8 else 4) { p.pause(); error = if (net) "Internetnya terputus. Ketuk putar untuk mencoba lagi." else "Lagunya belum bisa diputar. Coba lagi nanti."; fails = 0; sync(); return }
        if (!p.playWhenReady) { sync(); return }
        retry?.cancel()
        retry = scope.launch {
            if (net) delay((2_000L * fails).coerceAtMost(15_000)) else if (p.hasNextMediaItem()) p.seekToNextMediaItem()
            retry = null; p.prepare(); sync()
        }
        sync()
    }
}
