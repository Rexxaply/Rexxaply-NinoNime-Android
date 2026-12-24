package com.ninonime.desktop.music

import androidx.compose.runtime.Stable
import com.ninonime.app.data.AnimeExtras
import com.ninonime.app.data.AnimeExtrasLogic
import com.ninonime.app.data.ThemeMeta
import com.ninonime.app.data.ThemeSong
import com.ninonime.app.data.YouTubeAudio
import com.ninonime.desktop.platform.Browser
import com.ninonime.desktop.ui.common.Toasts
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Pengenal satu lagu di halamannya. */
val ThemeSong.key: String get() = "${kind.name}$no:$title"

/** Pemutar menurut tab Soundtrack: apa yang sedang diputar, dan apa yang bisa dilakukan dengannya. */
@Stable
interface SongDeck {
    val key: String?
    val playing: Boolean
    val loading: Boolean
    val note: String
    val posMs: Long
    val durMs: Long
    val volume: Int
    val level: Float
    fun press(t: ThemeSong)
    fun seek(ms: Long)
    fun loud(v: Int)
    fun stop()
    fun youtube(t: ThemeSong)
    suspend fun meta(t: ThemeSong): ThemeMeta?
}

/** Lagu sungguhan: audio langsung dari YouTube, lalu versi TV dari AnimeThemes, lalu cuplikan iTunes. */
class LiveDeck(private val scope: CoroutineScope) : SongDeck {
    override val key get() = ThemePlayer.key
    override val playing get() = ThemePlayer.playing
    override val loading get() = ThemePlayer.loading
    override val note get() = ThemePlayer.note
    override val posMs get() = ThemePlayer.posMs
    override val durMs get() = ThemePlayer.durMs
    override val volume get() = ThemePlayer.volume
    override val level get() = ThemePlayer.level
    override fun press(t: ThemeSong) = ThemePlayer.press(t.key, t.title, sources(t))
    override fun seek(ms: Long) = ThemePlayer.seek(ms)
    override fun loud(v: Int) = ThemePlayer.loud(v)
    override fun stop() = ThemePlayer.stop()
    override suspend fun meta(t: ThemeSong): ThemeMeta? = AnimeExtras.themeMeta(t.title, t.artist)

    /** Videonya dibuka di browser; tanpa video yang pasti, hasil pencariannya. Lagu di sini dijeda supaya tidak bertumpuk. */
    override fun youtube(t: ThemeSong) {
        scope.launch {
            val ask = async(Dispatchers.IO) { runCatching { YouTubeAudio.video(t.title, t.artist, 0) }.getOrNull() }
            val id = withTimeoutOrNull(6_000) { ask.await() }; ask.cancel()
            val url = if (id != null) "https://www.youtube.com/watch?v=$id" else searchUrl(t)
            if (withContext(Dispatchers.IO) { Browser.open(url) }) ThemePlayer.pause() else Toasts.show("Browser-nya tidak bisa dibuka.")
        }
    }

    companion object {
        internal fun searchUrl(t: ThemeSong) = "https://www.youtube.com/results?search_query=" + URLEncoder.encode("${AnimeExtrasLogic.songQuery(t.title)} ${AnimeExtrasLogic.performer(t.artist)}".trim(), "UTF-8")

        internal fun sources(t: ThemeSong): List<ThemePlayer.Source> = listOf(
            ThemePlayer.Source {
                when (val r = YouTubeAudio.resolve(t.title, t.artist)) {
                    // googlevideo menolak pemutar yang User-Agent-nya beda dengan yang meminta tautannya
                    is YouTubeAudio.Found -> r.stream.let { s -> ThemePlayer.Audio(s.url, mapOf("User-Agent" to s.userAgent), s.isHls, s.id) { YouTubeAudio.failed(s) } }
                    is YouTubeAudio.Missing -> throw ThemePlayer.NoAudio(
                        when (r.why) {
                            YouTubeAudio.Why.NOT_FOUND -> "Lagu ini belum ada di YouTube maupun iTunes."
                            YouTubeAudio.Why.REFUSED -> "YouTube menolak audio lagu ini. Coba lagi nanti, atau buka di YouTube."
                            YouTubeAudio.Why.OFFLINE -> "Tidak bisa menghubungi YouTube. Periksa internet, lalu coba lagi."
                        },
                    )
                }
            },
            ThemePlayer.Source("Versi TV") { t.audio.takeIf { it.isNotBlank() }?.let { ThemePlayer.Audio(it) } },
            ThemePlayer.Source("Cuplikan 30 dtk") { AnimeExtras.themeMeta(t.title, t.artist)?.preview?.takeIf { it.isNotEmpty() }?.let { ThemePlayer.Audio(it) } },
        )
    }
}
