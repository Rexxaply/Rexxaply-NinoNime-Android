package com.ninonime.desktop.layar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ItunesTrack
import com.ninonime.app.data.MusicConfig
import com.ninonime.app.data.ProfileSong
import com.ninonime.app.data.Supa
import com.ninonime.desktop.account.ProfileFeed
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.music.rememberSongPlayer
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.ui.music.Found
import com.ninonime.desktop.ui.music.MusicContent
import com.ninonime.desktop.ui.profile.ProfileView
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before

/** Halaman Musik Profil dan kartu lagunya di profil. */
class MusicTest {
    private val real = SongFiles.fetch
    private val tracks = listOf("Garis Finis" to "Rara", "Kota Hujan" to "Bayu Senja", "Laut di Atas Awan" to "Kirana Putri Maharani Lestari dan Orkestra Malam", "Pulang" to "Tegar", "Senin Lagi" to "dito").mapIndexed { i, (t, a) -> ItunesTrack(t, a, "https://contoh/${i + 20}.png", "https://audio-ssl.itunes.apple.com/uji/$i.m4a") }
    private val itunes = ProfileSong(tracks[1].previewUrl, "Kota Hujan", "Bayu Senja", "https://contoh/21.png")
    private val own = ProfileSong("${MusicConfig.PUBLIC_BASE}/m/u/uji.mp3", "Rekaman kamar", "Rexxa", "", 12_000)

    @Before fun siap() { val d = Files.createTempDirectory("musik").toFile(); Supa.init(android.content.Context(d, d)); ImageStore.fetch = Sample.images; SongFiles.fetch = { throw ApiError("tanpa internet") } }
    @After fun rapikan() { SongFiles.fetch = real }

    @Test fun halaman() {
        for (w in listOf(1300, 420)) for ((tag, song) in listOf("itunes" to itunes, "sendiri" to own, "kosong" to null)) {
            if (w == 420 && tag != "itunes") continue
            var asked = ""
            Screen("musik-$tag-$w", w, 900) {
                val nav = remember { Navigator().apply { open(Tab.ACCOUNT); go(Route.Settings(SettingPage.PROFILE)) } }
                var q by remember { mutableStateOf("") }
                CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { MusicContent(song, false, rememberSongPlayer(), q, { q = it }, Found(tracks)) { done, _ -> asked = done } } } }
            }.use { s -> s.run(24).shoot(); assertEquals("", asked) }
        }
    }

    @Test fun kartuDiProfil() {
        for ((w, song) in listOf(1300 to itunes, 420 to own)) Screen("musik-profil-$w", w, 900) {
            val nav = remember { Navigator() }
            CompositionLocalProvider(LocalNavigator provides nav) { Box(Modifier.fillMaxSize().padding(if (w < 640) 10.dp else 28.dp), Alignment.Center) { ProfileView(Sample.people[1], ProfileInfo("Lagunya diputar otomatis.", "https://contoh/5004.png", null, null, true, true, "2025-08-17", 3, song = song), remember { ProfileFeed() }, emptyList(), emptyList(), nav) } }
        }.use { it.run(24).shoot() }
    }
}
