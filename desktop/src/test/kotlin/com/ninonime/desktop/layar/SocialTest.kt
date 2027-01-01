package com.ninonime.desktop.layar

import com.ninonime.app.ui.common.Paper
import java.awt.image.BufferedImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.material3.Text
import com.ninonime.desktop.ui.chat.ChatOptions
import com.ninonime.app.ui.common.ChatBackdrop
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.app.ui.common.WallEditor
import com.ninonime.app.ui.common.featBubble
import com.ninonime.app.ui.common.BubblePicker
import com.ninonime.app.data.OwnWall
import com.ninonime.app.data.BubbleFeat
import com.ninonime.app.data.Bubbles
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.EnterFx
import com.ninonime.app.data.Entrance
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Flashback
import com.ninonime.app.data.Mascot
import com.ninonime.app.data.MonthStats
import com.ninonime.app.data.RecapDuel
import com.ninonime.app.data.RoadItem
import com.ninonime.app.data.RoadState
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.common.EnterCard
import com.ninonime.app.ui.common.EnterPicker
import com.ninonime.app.ui.common.FlashCard
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.RecapReadyCard
import com.ninonime.app.ui.common.RoadmapView
import com.ninonime.app.ui.common.TesterCard
import com.ninonime.app.ui.common.TesterPill
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.MascotArt
import com.ninonime.desktop.ui.party.QrContent
import com.ninonime.desktop.ui.party.RecapContent
import com.ninonime.desktop.ui.party.RoundFace
import java.nio.file.Files
import java.time.YearMonth
import kotlin.test.Test
import org.junit.Before

/** Efek masuk chat, lencana tester, kartu QR, kilas balik, rekap bulanan, dan peta jalan. */
class SocialTest {
    @Before fun siap() { val d = Files.createTempDirectory("sosial").toFile(); ImageStore.fetch = Sample.images; Supa.init(android.content.Context(d, d)) }

    @Test fun bubbleCapaian() {
        Bubbles.put(mapOf("episode" to 34, "hour" to 11, "title" to 15, "chapter" to 64, "streak" to 9, "like" to 3, "comment" to 10), setOf(28, 31, 32, 34, 37, 38, 39))
        Screen("bubble-pilihan", 400, 2000) { Box(Modifier.fillMaxSize().background(Nn.S2).padding(16.dp)) { BubblePicker(true) } }.run(20).use { it.shoot(); it.click(110f, 290f).run(20).shoot("contoh") }
        Screen("bubble-pesan", 460, 1500) {
            Column(Modifier.fillMaxSize().background(Nn.Bg).padding(18.dp), Arrangement.spacedBy(22.dp)) {
                BubbleFeat.entries.forEachIndexed { i, f -> Box(Modifier.featBubble(f).padding(horizontal = 14.dp, vertical = 9.dp)) { Text(listOf("Oke", "Episode tadi seru banget, nangis aku", "Halo semua, baru pulang nih. Ada yang mau nonton bareng malam ini?")[i % 3], color = if (f.paper) Paper.INK else Color.White, fontSize = 14.sp) } }
            }
        }.run(20).use { it.shoot(); it.run(60).shoot("lanjut") }
    }

    @Test fun latarSendiri() {
        ChatWalls.load()
        Screen("latar-buat", 400, 900) { Box(Modifier.fillMaxSize().background(Nn.S2).padding(16.dp)) { WallEditor(OwnWall.parse(ChatWalls.draft.code)!!, true) {} } }.run(40).use { it.shoot() }
        Screen("latar-tab", 420, 760) { Box(Modifier.fillMaxSize().background(Nn.Bg).padding(10.dp)) { ChatOptions() } }.run(20).use { it.shoot() }
        val b = BufferedImage(600, 900, BufferedImage.TYPE_INT_RGB).apply { createGraphics().run { paint = java.awt.GradientPaint(0f, 0f, java.awt.Color(0xF2B33D), 600f, 900f, java.awt.Color(0x3A7BD5)); fillRect(0, 0, 600, 900); dispose() } }
        ChatWalls.usePhoto(b.toComposeImageBitmap())
        Screen("latar-foto", 420, 760) { Box(Modifier.fillMaxSize()) { ChatBackdrop(false, Modifier.fillMaxSize()); Box(Modifier.padding(10.dp)) { ChatOptions() } } }.run(20).use { it.shoot() }
        ChatWalls.dropPhoto()
    }

    @Test fun efekMasuk() {
        Screen("efek-masuk", 420, 760) {
            Column(Modifier.fillMaxSize().background(Nn.Bg).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                EnterFx.entries.drop(1).forEachIndexed { i, f -> val n = listOf("Rara", "Tegar Wicaksana", "Nadhif", "Putri Ketujuh dari Menara Senja")[i % 4]; EnterCard(Entrance("$i", n, "", f), false, face = { RoundFace(n, if (i % 2 == 0) "https://contoh/${i + 40}.png" else "", 36f) }) { NameText(n, null, 16f, Color.White) } }
            }
        }.run(110).use { it.shoot(); it.run(40).shoot("lanjut") }
        Screen("efek-pilihan", 380, 420) { Box(Modifier.fillMaxSize().background(Nn.S2).padding(16.dp)) { EnterPicker(EnterFx.PORTAL, sample = { EnterCard(Entrance("", "Rexxa", "", EnterFx.PORTAL), false, face = { RoundFace("Rexxa", "", 36f) }) { NameText("Rexxa", null, 16f, Color.White) } }) {} } }.run(60).use { it.shoot() }
    }

    @Test fun kartuQrDanLencana() {
        val who = Person("u", false, "Rexxa", "rexxa", "https://contoh/41.png", "rank", 4_000, "user")
        Screen("kartu-qr", 860, 680) {
            Row(Modifier.fillMaxSize().background(Nn.Bg).padding(20.dp), Arrangement.spacedBy(20.dp)) {
                QrContent(who, "https://ninokuu.id/ninonime/u/0a1b2c3d4e5f", null, null) {}
                Column(Modifier.width(380.dp), Arrangement.spacedBy(14.dp)) { TesterPill(); TesterPill(big = true); TesterCard { MascotArt(Mascot.TROPHY, Modifier.fillMaxSize()) }; RecapReadyCard(YearMonth.of(2026, 12), {}) { MascotArt(Mascot.POPCORN, Modifier.fillMaxSize()) }
                    FlashCard(Flashback("Sebulan lalu, 5 Desember", "Kamu maraton 4 episode dalam sehari", 5, "Penjaga Lonceng di Kota yang Selalu Hujan", "https://contoh/13.png", "Episode 1 sampai 4 · 1 jam 32 menit"), {}, mascot = { MascotArt(Mascot.READ, Modifier.fillMaxSize()) }) { Cover("https://contoh/13.png", null, 62f, Modifier.fillMaxSize()) } }
            }
        }.run(40).use { it.shoot() }
    }

    private val recap = Exp.Recap("month", 2_537, 96, 14, 27, 40, 12, 5_300, emptyList(), List(4) { Exp.TopAnime(it.toLong(), Sample.anime(it + 1).title, "https://contoh/${it + 10}.png", 300 - it * 40, 12 - it) }, month = YearMonth.of(2026, 12))
    private val duel = RecapDuel(YearMonth.of(2026, 12), "Tegar Wicaksana Putra", "tegar", "https://contoh/44.png", MonthStats(2_537, 96, 14, 27), MonthStats(1_871, 71, 19, 27), 5, List(5) { "Judul $it" to "https://contoh/${it + 20}.png" })

    @Test fun rekapDanBanding() {
        for (w in listOf(1280, 420)) { val nav = Navigator().apply { go(Route.Recap("tegar")) }; Screen("rekap-bulan-$w", w, 860) {
            CompositionLocalProvider(LocalNavigator provides nav) { Box(Modifier.fillMaxSize().background(Nn.Bg)) { RecapContent(YearMonth.of(2026, 12), YearMonth.of(2027, 1), {}, recap, null, {}, "tegar", duel, null) {} } }
        }.run(90).use { it.shoot(); it.scroll(9f).run(40).shoot("gulir") } }
        Screen("rekap-pilih-teman", 900, 700) { CompositionLocalProvider(LocalNavigator provides Navigator()) { Box(Modifier.fillMaxSize().background(Nn.Bg)) { RecapContent(YearMonth.of(2027, 1), YearMonth.of(2027, 1), {}, null, "Belum ada rekap di bulan ini.", {}, "", null, null) {} } } }.run(20).use { it.shoot() }
    }

    @Test fun petaJalan() {
        val l = listOf(RoadItem(1, "Koleksi anime sendiri", "Kelompokkan anime ke daftar buatanmu", RoadState.DOING, "", 18, true), RoadItem(2, "Cari anime dari gambar", "Kirim tangkapan layar, dapat judul dan episodenya", RoadState.PLAN, "", 131, false), RoadItem(3, "Radio anime", "Lagu pembuka tetap jalan saat layar mati", RoadState.PLAN, "", 0, false), RoadItem(4, "Ulang tahun karakter", "Karakter yang berulang tahun hari ini, lengkap dengan pengisi suaranya", RoadState.DONE, "2027-01-01", 0, false))
        Screen("peta-jalan", 420, 760) { Column(Modifier.fillMaxSize().background(Nn.Bg).verticalScroll(rememberScrollState()).padding(16.dp)) { RoadmapView(l, {}, {}) { MascotArt(Mascot.POINT, Modifier.fillMaxSize()) } } }.run(20).use { it.shoot() }
    }
}
