package com.ninonime.desktop.layar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ThemeKind
import com.ninonime.app.data.ThemeMeta
import com.ninonime.app.data.ThemeSong
import com.ninonime.desktop.music.SongDeck
import com.ninonime.desktop.music.key
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.social.CommentRoom
import com.ninonime.desktop.ui.comment.CommentBody
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.detail.DetailActions
import com.ninonime.desktop.ui.detail.DetailContent
import com.ninonime.desktop.ui.detail.DetailData
import com.ninonime.desktop.ui.detail.DetailMore
import com.ninonime.desktop.ui.detail.InfoTab

/** Pemutar lagu karangan: [press] langsung "berbunyi" di menit 1:23. */
class SampleDeck(song: ThemeSong? = null) : SongDeck {
    override var key by mutableStateOf(song?.key); private set
    override var playing by mutableStateOf(song != null); private set
    override var loading by mutableStateOf(false)
    override var note by mutableStateOf("")
    override var posMs by mutableStateOf(83_000L); private set
    override val durMs = 253_000L
    override var volume by mutableStateOf(80); private set
    override val level = .8f
    override fun press(t: ThemeSong) { if (key == t.key) playing = !playing else { key = t.key; playing = true } }
    override fun seek(ms: Long) { posMs = ms }
    override fun loud(v: Int) { volume = v }
    override fun stop() { key = null; playing = false }
    override fun youtube(t: ThemeSong) {}
    override suspend fun meta(t: ThemeSong) = if (t.no == 2) null else ThemeMeta("https://contoh/${60 + t.no}.png", "")

    companion object {
        val songs = listOf(
            ThemeSong(ThemeKind.OP, 1, "Lonceng Terakhir", "Sora Tachibana", "1-12"), ThemeSong(ThemeKind.OP, 2, "Menara yang Tidak Pernah Tidur Walau Hujan Turun", "Haruka Amamiya feat. Ren", ""),
            ThemeSong(ThemeKind.ED, 1, "Senja", "Kaito Mizuno", "eps 1-6"), ThemeSong(ThemeKind.ED, 2, "Everlasting", "Mira", "eps 7-12"), ThemeSong(ThemeKind.ED, 3, "Pulang", "", ""),
        )
    }
}

/** Halaman Info contoh lewat rutenya yang asli, jadi letaknya terhadap bilah atas dan menu sama dengan di aplikasi. [short] = dua episode dan tanpa judul serupa. */
@Composable
internal fun InfoSample(tab: InfoTab? = null, drama: Boolean = false, more: DetailMore = Sample.more, deck: SampleDeck = remember { SampleDeck() }, short: Boolean = false) {
    val nav = LocalNavigator.current; val a = Sample.anime(0).let { if (short) it.copy(eps = 2) else it }
    remember { nav.open(Sample.anime(0)) }
    val talk = remember { CommentRoom(a, 0).apply { items = TalkSample.comments; counts = mapOf(0 to 3, 4 to 2) } }
    ShellFrame(nav) { PageRoom(nav.current) {
        DetailContent(
            if (drama) DetailData(Sample.drama, Sample.dramaEpisodes, emptyMap(), Sample.related, null, null)
            else DetailData(a, if (short) Sample.episodes.take(2) else Sample.episodes, mapOf(12 to "https://contoh/4.png"), if (short) emptyList() else Sample.related, null, Sample.history[0]),
            {}, DetailActions(), if (drama) DetailMore() else more, tab, deck, comments = { CommentBody(talk, (1..12).toList(), false) },
        ) { GhostButton("Simpan", icon = "heart") {} }
    } }
}
