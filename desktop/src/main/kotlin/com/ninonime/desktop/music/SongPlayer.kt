package com.ninonime.desktop.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Spectrum
import com.ninonime.desktop.platform.Idle
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Memutar satu potong lagu lewat pengeras suara bawaan. Hidup selama layar yang membuatnya tampil ([scope]); hanya satu lagu yang berbunyi
 * di seluruh aplikasi, dan berhenti sementara selagi jendelanya dikecilkan.
 */
class SongPlayer(private val scope: CoroutineScope) {
    /** Lagu yang sedang dipegang, dengan tanda pengenal dari pemanggilnya. */
    var id by mutableStateOf<String?>(null); private set
    /** Benar-benar sedang berbunyi, bukan dijeda atau dimuat. */
    var playing by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    private val held = MutableStateFlow(false)
    private var job: Job? = null
    @Volatile private var line: SourceDataLine? = null
    @Volatile private var pcm: ByteArray? = null
    private val spectrum = Spectrum(SongFiles.RATE)

    /** Memutar [load] dari awal. [onFail] menerima alasannya bila tidak bisa. */
    fun play(id: String, loop: Boolean = true, onFail: (String) -> Unit = {}, load: suspend () -> ByteArray) {
        now?.takeIf { it !== this }?.stop(); now = this; ThemePlayer.stop()
        job?.cancel(); this.id = id; held.value = false; playing = false; loading = true
        job = scope.launch {
            try {
                val b = load(); loading = false; playing = true
                withContext(Dispatchers.IO) { sound(b, loop) }
            } catch (e: CancellationException) { throw e } catch (e: ApiError) { onFail(e.message ?: "Lagu tidak bisa diputar.") } catch (e: Exception) { onFail("Lagu tidak bisa diputar. Periksa perangkat suara PC-mu.") }
            loading = false; playing = false; this@SongPlayer.id = null
        }
    }

    /** Jeda atau lanjut. */
    fun toggle() { if (loading) return; held.value = !held.value; playing = !held.value }
    fun pause() { if (playing) toggle() }
    fun stop() { job?.cancel(); job = null; id = null; playing = false; loading = false }

    private suspend fun sound(b: ByteArray, loop: Boolean) {
        val out = AudioSystem.getSourceDataLine(FORMAT)
        try {
            out.open(FORMAT, SongFiles.RATE / 5 * SongFiles.FRAME); out.start()
            pcm = b; line = out
            var at = 0; var fresh = true
            while (true) {
                coroutineContext.ensureActive()
                if (held.value || Idle.on) { out.stop(); held.first { !it }; Idle.awake(); out.start() }
                val n = minOf(CHUNK, b.size - at)
                if (fresh && at < FADE) out.write(soften(b, at, n), 0, n) else out.write(b, at, n)
                at += n
                if (at >= b.size) { if (!loop) { out.drain(); return }; at = 0; fresh = false }
            }
        } finally { line = null; pcm = null; runCatching { out.stop(); out.flush() }; out.close() }
    }

    /** Suaranya naik perlahan di awal supaya tidak mengagetkan. */
    private fun soften(b: ByteArray, at: Int, n: Int) = ByteArray(n).also { o ->
        for (i in 0 until n - 1 step 2) { val v = (short(b, at + i) * ((at + i).toFloat() / FADE).coerceAtMost(1f)).toInt(); o[i] = v.toByte(); o[i + 1] = (v shr 8).toByte() }
    }

    /** Spektrum yang sedang terdengar; null = tidak ada suara. */
    fun bands(): FloatArray? {
        val b = pcm ?: return null; val l = line ?: return null
        if (!playing) return null
        val frames = b.size / SongFiles.FRAME; val end = l.longFramePosition
        if (end < Spectrum.N) return null
        return spectrum.of { i -> val f = ((end - Spectrum.N + i) % frames).toInt() * SongFiles.FRAME; (short(b, f) + short(b, f + 2)) / 65536f }
    }

    companion object {
        /** Lagu lain akan berbunyi: Musik Profil berhenti dulu. */
        fun hush() { now?.stop() }
        private val FORMAT = AudioFormat(SongFiles.RATE.toFloat(), 16, 2, true, false)
        private const val CHUNK = 4096 * SongFiles.FRAME
        private const val FADE = SongFiles.RATE * SongFiles.FRAME / 2       // setengah detik
        private var now: SongPlayer? = null
        private fun short(b: ByteArray, i: Int) = (b[i].toInt() and 255) or (b[i + 1].toInt() shl 8)
    }
}

/** Pemutar yang berhenti sendiri begitu layarnya ditinggalkan. */
@Composable
internal fun rememberSongPlayer(): SongPlayer { val scope = rememberCoroutineScope(); return remember { SongPlayer(scope) } }
