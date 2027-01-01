package com.ninonime.desktop.layar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Adaptation
import com.ninonime.app.data.BirthdayChar
import com.ninonime.app.data.BirthdayPick
import com.ninonime.app.data.CastPerson
import com.ninonime.app.data.Chime
import com.ninonime.app.data.Finish
import com.ninonime.app.data.FinishRules
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.LeaderRules
import com.ninonime.app.data.Mascot
import com.ninonime.app.data.PersonPage
import com.ninonime.app.data.PersonShow
import com.ninonime.app.data.Supa
import com.ninonime.app.data.VoiceActor
import com.ninonime.app.ui.common.BirthdayShelf
import com.ninonime.app.ui.common.PersonTaps
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.music.ChimeBox
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.auth.ReconnectScreen
import com.ninonime.desktop.ui.common.MascotArt
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.leader.LeaderContent
import com.ninonime.desktop.ui.party.BirthdaySection
import com.ninonime.desktop.ui.party.FinishContent
import com.ninonime.desktop.ui.party.PersonContent
import java.nio.file.Files
import javax.sound.sampled.AudioSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Before

/** Maskot, perayaan tamat, ulang tahun karakter, tanda naik turun peringkat, dan suaranya. */
class PartyTest {
    @Before fun siap() { val d = Files.createTempDirectory("pesta").toFile(); ImageStore.fetch = Sample.images; Supa.init(android.content.Context(d, d)) }

    /** Semua gambar dan suaranya ikut terpasang; yang hilang baru ketahuan saat dipakai. */
    @Test fun semuaAsetnyaIkut() {
        for (m in Mascot.entries) assertEquals(384, Art.mascot(m).width, m.file)
        for (c in Chime.entries) if (c.file != null) assertNotNull(javaClass.getResourceAsStream("/nada/${c.file}.wav"), c.file).buffered().use { assertTrue(AudioSystem.getAudioInputStream(it).frameLength > 5_000, c.file) }
    }

    @Test fun volumeSuara() {
        fun pcm(vararg v: Int) = v.flatMap { listOf(it.toByte(), (it shr 8).toByte()) }.toByteArray()
        assertEquals(pcm(500, -500, 16_383, -16_384, 0).toList(), ChimeBox.soften(pcm(1_000, -1_000, 32_767, -32_768, 1), .5f).toList())
        assertEquals(pcm(-7, 9).toList(), ChimeBox.soften(pcm(-7, 9), 1f).toList())
    }

    @Test fun tamat() {
        for ((w, h) in listOf(1360 to 820, 700 to 560, 420 to 760)) Screen("tamat-$w", w, h) {
            FinishContent(Finish(Sample.anime(1), FinishRules.line(12, 9)), {}) {}
        }.run(150).use { it.shoot() }
    }

    @Test fun naikTurun() {
        val moves = Sample.board.items.associate { it.uid to listOf(1, -1, 0, 4, LeaderRules.NEW, -3, 12, 0, -25, 2)[it.rank - 1] } + ("saya" to 2)
        for (w in listOf(1440, 900, 420)) Screen("peringkat-minggu-$w", w, 860) {
            CompositionLocalProvider(LocalNavigator provides Navigator()) { LeaderContent(Sample.board, Sample.worn, LeaderPeriod.Week, {}, moves = moves) {} }
        }.run(30).use { it.shoot(); it.scroll(9f).shoot("gulir") }
    }

    @Test fun pesanKosongDanGagal() {
        Screen("maskot-pesan", 1400, 760) {
            Column(Modifier.fillMaxSize().background(Nn.Bg)) {
                Row(Modifier.weight(1f)) { Box(Modifier.weight(1f)) { Notice("Tidak ada hasil", "Coba judul lain, atau ganti kategorinya di atas.", icon = "search") }; Box(Modifier.weight(1f)) { Notice("Beranda belum bisa dimuat", "Cek internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi") }; Box(Modifier.weight(1f)) { Notice("Belum ada pesan", "Sapa duluan, yuk.", icon = "msg") } }
                Row(Modifier.weight(1f)) { Box(Modifier.weight(1f)) { Notice("Belum ada riwayat tontonan", "Episode yang kamu tonton di HP atau PC muncul di sini.", icon = "history", action = "Cari tontonan") }; Box(Modifier.weight(1f)) { Notice("New Update belum bisa dimuat", "Sumbernya tidak menjawab. Coba lagi sebentar lagi.", icon = "refresh", action = "Coba lagi") }; Box(Modifier.weight(1f)) { Notice("Belum ada yang disimpan", "Tekan Simpan di halaman Info, nanti muncul di sini.", icon = "favorite") } }
            }
        }.run(90).use { it.shoot() }
        Screen("maskot-sambung", 900, 640) { ReconnectScreen {} }.run(60).use { it.shoot() }
    }

    private val names = listOf("Penjaga Lonceng", "Putri Ketujuh dari Menara Senja", "Raka", "Mira Amamiya", "Tuan Hujan", "Sora", "Ren Kurosawa Fujimoto", "Bayu", "Kaito", "Haruka", "Nadhif", "Lintang")
    private val line = names.mapIndexed { i, n -> BirthdayPick(BirthdayChar(i + 1, n, "https://contoh/${if (i % 5 == 4) i + 21 else i + 10}.png", 900, listOf(listOf("Kota Hujan")), 1 to 1), if (i % 2 == 0) "Kota Hujan" else "Akademi Langit Ketujuh", if (i == 0) 5 else null) }

    @Test fun ulangTahun() {
        for (w in listOf(1360, 800, 420)) Screen("ulang-tahun-$w", w, 460) {
            CompositionLocalProvider(LocalNavigator provides Navigator()) { Box(Modifier.fillMaxSize().background(Nn.Bg).padding(vertical = 14.dp)) { BirthdaySection(line) } }
        }.run(150).use { it.shoot() }
        Screen("ulang-tahun-hadiah", 380, 330) {
            BirthdayShelf("Ulang tahun hari ini", "Jumat, 1 Januari 2027", 20, false, {}, Modifier.padding(14.dp), mascot = { MascotArt(Mascot.BIRTHDAY, Modifier.fillMaxSize()) }) {}
        }.run(20).use { it.shoot() }
    }

    private fun face(i: Int) = CastPerson(i, names[i % names.size], if (i == 3) "" else "https://contoh/${i + 70}.png")
    private val shows = List(11) { i -> PersonShow(Adaptation(900 + i, listOf(Sample.anime(i).title), emptyList(), if (i == 2) "MOVIE" else "TV", "FINISHED", 0), "https://contoh/${i + 30}.png", "https://contoh/${5000 + i}.png", 2014 + i, 12, if (i < 3) "Karakter utama" else "Karakter pendukung", listOf(face(i)) + if (i == 1) listOf(face(6)) else emptyList()) }
    private val about = List(7) { "Ia menjaga menara lonceng di tepi kota sejak hujan pertama turun, dan tidak pernah bercerita mengapa." }.joinToString(" ")

    /** Halaman karakter dan pengisi suara di tiga lebar jendela, lalu digulir ke daftar animenya. */
    @Test fun karakterDanPengisiSuara() {
        val char = PersonPage(1, "Edward Wong Hau Pepelu Tivrusky IV", "鐘の番人", "Maito Gai, Si Lonceng", "https://contoh/13.png", 2399, java.time.LocalDate.now().let { it.monthValue to it.dayOfMonth },
            listOf("Tanggal lahir" to "1 Januari", "Umur" to "26-31 tahun", "Jenis kelamin" to "Laki-laki", "Golongan darah" to "B", "Tinggi badan" to "184 cm", "Berat badan" to "76 kg"), about,
            listOf(VoiceActor(face(1), "Japanese"), VoiceActor(face(3), "English"), VoiceActor(face(5), "German")), shows, false)
        val actor = PersonPage(2, "Haruka Amamiya", "雨宮 遥", "", "https://contoh/17.png", 4208, 8 to 24, listOf("Tanggal lahir" to "24 Agustus 1993", "Umur" to "33 tahun", "Jenis kelamin" to "Perempuan", "Asal" to "Saga, Japan", "Tahun aktif" to "Sejak 2014"), "Pengisi suara dari Saga.", emptyList(), shows, true)
        val taps = PersonTaps({}, {}, {}, {})
        for (w in listOf(1360, 820, 420)) for ((name, p) in listOf("karakter" to char, "suara" to actor)) { val nav = Navigator().apply { go(Route.Person(p === actor, p.id)) }; Screen("$name-$w", w, 860) {
            CompositionLocalProvider(LocalNavigator provides nav) { Box(Modifier.fillMaxSize().background(Nn.Bg)) { PersonContent(p, p === actor, 902, false, false, taps) {} } }
        }.run(60).use { it.shoot(); it.scroll(9f).shoot("gulir") } }
        Screen("karakter-muat", 700, 560) { CompositionLocalProvider(LocalNavigator provides Navigator()) { Box(Modifier.fillMaxSize().background(Nn.Bg)) { PersonContent(null, false, 0, false, false, taps) {} } } }.run(20).use { it.shoot() }
    }
}
