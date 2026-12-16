package com.ninonime.app.ui.player

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.ninonime.app.data.SpectrumTap
import com.ninonime.app.ui.common.NnToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Pemutar audio mini untuk lagu OP/ED di tab Soundtrack. Satu lagu sekali putar, terpisah dari pemutar episode:
 * dihentikan saat episode dibuka ([PlayerHost.open]), saat tab/halaman ditinggalkan, dan dijeda saat aplikasi ke latar belakang.
 * Sumber audio per lagu berurutan (dicari malas saat Play): (1) lagu penuh dari YouTube (InnerTube, [YouTubeAudio]),
 * (2) audio AnimeThemes bila ada, (3) cuplikan 30 dtk resmi dari iTunes. Sumber YouTube diputar dengan User-Agent yang
 * sama dengan klien InnerTube-nya (lewat [DefaultHttpDataSource.Factory] + [ProgressiveMediaSource]) agar tidak kena 403.
 * Bila sumber gagal diputar, otomatis lanjut ke sumber berikutnya. Semua dipanggil dari thread utama.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object ThemeAudio {
    private const val TAG = "ThemeAudio"

    /** Hasil resolusi sumber: URL audio + User-Agent opsional (wajib sama dengan klien InnerTube untuk URL YouTube) + [isHls]. */
    class Audio(val url: String, val userAgent: String? = null, val isHls: Boolean = false)

    /** Satu calon sumber audio untuk tombol Play: [resolve] dipanggil berurutan; [preview] = cuplikan 30 dtk iTunes. */
    class TrackSource(val preview: Boolean = false, val resolve: suspend () -> Audio?)

    /** Kunci lagu yang sedang dimuat/diputar/dijeda; null = tidak ada. */
    var key by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    /** Menyiapkan sumber (mencari lagu/URL / buffering). */
    var loading by mutableStateOf(false); private set
    /** true = yang diputar cuplikan 30 dtk iTunes, bukan lagu penuh (YouTube/AnimeThemes). */
    var preview by mutableStateOf(false); private set

    /** Penyadap spektrum lagu yang sedang diputar (untuk equalizer di kartu); null bila tidak ada pemutar. */
    var tap by mutableStateOf<SpectrumTap?>(null); private set

    private var appCtx: Context? = null
    private var player: ExoPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val queue = ArrayDeque<TrackSource>()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        override fun onPlaybackStateChanged(state: Int) {
            loading = state == Player.STATE_BUFFERING
            if (state == Player.STATE_ENDED) stop()
        }
        override fun onPlayerError(error: PlaybackException) {
            val c = error.cause
            val http = if (c is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) " HTTP=${c.responseCode}" else ""
            Log.d(TAG, "player error: code=${error.errorCode}$http ${c?.javaClass?.simpleName}: ${c?.message ?: error.message}")
            next()          // sumber ini gagal → coba sumber berikutnya
        }
    }

    /**
     * Ketuk tombol di kartu lagu: putar, jeda, atau lanjutkan; lagu lain menggantikan yang sedang berjalan.
     * [sources] = calon sumber berurutan (YouTube → AnimeThemes → cuplikan iTunes); yang pertama menghasilkan URL diputar.
     */
    fun toggle(ctx: Context, k: String, vararg sources: TrackSource) {
        val p = player
        if (key == k && p != null) { if (p.isPlaying || p.playWhenReady) p.pause() else p.play(); return }
        stop()
        appCtx = ctx.applicationContext
        key = k; loading = true; playing = false; preview = false
        queue.clear(); queue.addAll(sources)
        next()
    }

    private fun fail() { stop(); NnToast.show("Audio lagu tidak bisa diputar.") }

    /** Coba sumber berikutnya dalam antrean (dicari malas); habis → gagal. */
    private fun next() {
        val k = key ?: return
        job?.cancel()
        job = scope.launch {
            loading = true
            while (true) {
                val src = queue.removeFirstOrNull() ?: run { Log.d(TAG, "semua sumber habis"); fail(); return@launch }
                Log.d(TAG, "mencoba sumber preview=${src.preview} sisa=${queue.size}")
                val audio = try { src.resolve() }
                    catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e }
                    catch (e: Exception) { Log.d(TAG, "resolve error: ${e.javaClass.simpleName}: ${e.message}"); null }
                if (key != k) return@launch                                  // sudah diganti/dihentikan selagi mencari
                if (audio == null || audio.url.isEmpty()) { Log.d(TAG, "sumber kosong, lanjut berikutnya"); continue }
                start(audio, src.preview); return@launch
            }
        }
    }

    private fun start(a: Audio, isPreview: Boolean) {
        val ctx = appCtx ?: return
        val exo = player ?: run {
            val t = SpectrumTap()
            // jalur audio disadap (TeeAudioProcessor) supaya FFT-nya bisa menggerakkan equalizer, sama seperti Musik Profil
            val factory = object : DefaultRenderersFactory(ctx) {
                override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(TeeAudioProcessor(t.sink))).build()
            }
            ExoPlayer.Builder(ctx, factory)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
                .setHandleAudioBecomingNoisy(true).build().also { it.addListener(listener); player = it; tap = t }
        }
        preview = isPreview; loading = true
        val ua = a.userAgent?.takeIf { it.isNotBlank() }
        Log.d(TAG, "start preview=$isPreview customUa=${ua != null} hls=${a.isHls} url=${a.url.take(64)}")
        if (a.isHls || ua != null) {
            // googlevideo menolak (403) bila User-Agent beda dengan klien InnerTube yang menerbitkan URL
            val http = DefaultHttpDataSource.Factory()
            if (ua != null) http.setUserAgent(ua)
            val item = MediaItem.fromUri(a.url)
            val source = if (a.isHls) HlsMediaSource.Factory(http).createMediaSource(item)
            else ProgressiveMediaSource.Factory(http).createMediaSource(item)
            exo.setMediaSource(source)
        } else {
            exo.setMediaItem(MediaItem.fromUri(a.url))
        }
        exo.prepare(); exo.playWhenReady = true
    }

    /** Posisi & durasi (ms) untuk seekbar; 0 bila belum diketahui. */
    fun positionMs(): Long = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
    fun durationMs(): Long = player?.duration?.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L
    fun seekTo(ms: Long) { player?.seekTo(ms.coerceAtLeast(0L)) }

    fun pause() { player?.pause() }

    fun stop() {
        job?.cancel(); job = null; queue.clear()
        player?.let { it.removeListener(listener); it.release() }
        player = null; tap = null; key = null; playing = false; loading = false; preview = false
    }
}
