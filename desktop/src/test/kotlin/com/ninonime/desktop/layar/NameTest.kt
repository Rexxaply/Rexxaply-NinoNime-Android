package com.ninonime.desktop.layar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.ChatWall
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.NameFont
import com.ninonime.app.data.NameFx
import com.ninonime.app.data.NameLook
import com.ninonime.app.data.NameLooks
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.app.ui.common.NameText
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.images.ImageFetch
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.social.ChatDraft
import com.ninonime.desktop.social.ChatRoom
import com.ninonime.desktop.social.CommentRoom
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.LooksContent
import com.ninonime.desktop.ui.chat.ChatContent
import com.ninonime.desktop.ui.chat.ChatOptions
import com.ninonime.desktop.ui.chat.rememberChatScroll
import com.ninonime.desktop.ui.comment.CommentBody
import com.ninonime.desktop.ui.leader.LeaderContent
import org.junit.After
import org.junit.Before
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Gaya nama di semua tempat namanya tampil, dan pengaturannya. */
class NameTest {
    private val pairs = listOf(NameFont.BOLD to NameFx.GLITCH, NameFont.SWEET to NameFx.SAKURA, NameFont.COMIC to NameFx.WAVE, NameFont.CLASSIC to NameFx.ICE, NameFont.COMIC to NameFx.FIRE, NameFont.BRUSH to NameFx.GHOST, NameFont.POSTER to NameFx.HOLO,
        NameFont.CODE to NameFx.MATRIX, NameFont.BOLD to NameFx.THUNDER, NameFont.CLASSIC to NameFx.GOLD, NameFont.MARKER to NameFx.GALAXY, NameFont.COMIC to NameFx.DEMON, NameFont.PLAIN to NameFx.PLAIN, NameFont.SWEET to NameFx.GRADIENT, NameFont.PLAIN to NameFx.NEON,
        NameFont.COMIC to NameFx.TOON, NameFont.BOLD to NameFx.POP, NameFont.PLAIN to NameFx.FLOW, NameFont.PLAIN to NameFx.SHINE, NameFont.COMIC to NameFx.RAINBOW)
    private fun look(i: Int) = pairs[i % pairs.size].let { (f, x) -> if (i / pairs.size % 2 == 0) NameLook(f, x) else NameLook(f, x, x.ready[3]) }
    private fun mine(l: NameLook?) { Supa.prefs().edit().putString("name_look:-", l?.code).apply(); NameLooks.load() }

    @Before fun siap() {
        val d = Files.createTempDirectory("nama").toFile(); val sticker = javaClass.getResourceAsStream("/uji/plat2.webp")!!.readBytes()
        ImageStore.fetch = ImageFetch { url -> if (url.endsWith("uji.webp")) sticker else Sample.images.bytes(url) }
        Supa.init(android.content.Context(d, d)); Looks.equipped = Equipped(); Talk.clear()
        assertEquals(pairs.map { it.second }.toSet(), NameFx.entries.toSet())
    }
    @After fun rapikan() { mine(null); NameLooks.clear(); Talk.clear(); ChatWalls.pick(ChatWall.DOODLE) }

    @Test fun semuaEfek() {
        val names = listOf("Rexxaply", "Sakura", "Reza", "Ninokuu")
        Screen("nama-efek", 1200, 800, 1.5f) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.SpaceBetween) {
                pairs.indices.chunked(4).forEach { row -> Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { row.forEach { i -> Column(Modifier.weight(1f), Arrangement.spacedBy(20.dp)) { NameText(names[i % 4], look(i), 40f, Nn.Tx); NameText(names[i % 4], look(i), 14f, Nn.Tx) } } } }
            }
        }.run(20).use { a ->
            a.shoot(); val one = a.pixels(); a.run(6).shoot("nanti"); val two = a.pixels()
            assertTrue(one.indices.count { one[it] != two[it] } > 4_000, "efeknya tidak bergerak")
        }
    }

    /** Isi hurufnya benar-benar tergambar di tiap efek, bukan hanya tepi dan percikannya. */
    @Test fun hurufnyaTerlihat() {
        val plain = Screen("nama-polos", 260, 90) { Box(Modifier.fillMaxSize(), Alignment.Center) { NameText("Rexxaply", NameLook(NameFont.BOLD, NameFx.PLAIN, 0xFFFFFF, 0xFFFFFF), 40f, Nn.Tx) } }.run(4).use { it.bright() }
        for (fx in NameFx.entries) Screen("nama-${fx.id}", 260, 90) { Box(Modifier.fillMaxSize(), Alignment.Center) { NameText("Rexxaply", NameLook(NameFont.BOLD, fx), 40f, Nn.Tx, still = true) } }.run(4).use {
            val n = it.bright(); assertTrue(n > plain * (if (fx == NameFx.GALAXY) .25f else if (fx == NameFx.DEMON) .5f else .62f), "${fx.title}: $n dari $plain")
        }
    }

    /** Emoji, nama yang kepanjangan, huruf Arab dan Jepang, serta nama satu huruf tidak merusak apa pun. */
    @Test fun namaAneh() {
        Screen("nama-aneh", 900, 700) {
            Row(Modifier.fillMaxSize().padding(20.dp), Arrangement.spacedBy(20.dp)) {
                for (fx in listOf(NameFx.WAVE, NameFx.FIRE, NameFx.DEMON, NameFx.GOLD)) Column(Modifier.weight(1f), Arrangement.spacedBy(28.dp)) {
                    for (n in listOf("Reza 🔥 Pro", "Kirana Putri Maharani Lestari Dewi", "محمد", "さくら", "A", " ")) NameText(n, NameLook(NameFont.BOLD, fx), 26f, Nn.Tx)
                    NameText("Nama agak panjang", NameLook(NameFont.PLAIN, fx), 30f, Nn.Tx, min = 12f)
                }
            }
        }.run(16).use { it.shoot() }
    }

    @Test fun diSemuaTempat() {
        mine(NameLook(NameFont.COMIC, NameFx.DEMON))
        NameLooks.learn("name", mapOf("bayu.senj" to look(4), "rara" to look(1), "kirana.pu" to look(3), "nadhif" to look(8), "tegar" to look(10)))
        NameLooks.learn("comment", mapOf("1" to look(1), "3" to look(6), "11" to look(4), "12" to look(1)))
        NameLooks.learn("user", (0..9).associate { "u$it" to look(it + 1) })
        ChatWalls.pick(ChatWall.DOODLE); Talk.chat = true
        val r = ChatRoom().apply { msgs.addAll(TalkSample.chat); loading = false }; val d = ChatDraft()
        Screen("nama-chat", 440, 860, 1.5f) { CompositionLocalProvider(LocalNavigator provides remember { Navigator() }) { ChatContent(r, d, rememberChatScroll(r), 14) {} } }.run(24).use { it.shoot(); it.scroll(-9f).shoot("atas") }
        val room = CommentRoom(Sample.anime(0), 0).apply { items = TalkSample.comments; counts = mapOf(0 to 3); threads = mapOf(1L to TalkSample.replies); opened = setOf(1L) }
        Screen("nama-komentar", 760, 760) { Box(Modifier.fillMaxSize().background(Nn.Bg).padding(20.dp)) { CommentBody(room, listOf(1, 2), false) } }.run(20).use { it.shoot() }
        Screen("nama-peringkat", 1300, 900) { CompositionLocalProvider(LocalNavigator provides remember { Navigator() }) { LeaderContent(Sample.board, Sample.worn, LeaderPeriod.All, {}) {} } }.run(24).use { it.shoot() }
    }

    /** Semua huruf termuat dari berkasnya: tidak ada dua yang gambarnya sama, dan tidak ada yang kembali ke huruf aplikasi. */
    @Test fun semuaHuruf() {
        Screen("nama-huruf", 1000, 720) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.SpaceBetween) {
                NameFont.entries.chunked(4).forEach { row -> Row(Modifier.weight(1f)) { row.forEach { f -> Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { NameText(f.title, NameLook(f, NameFx.PLAIN), 34f, Nn.Tx); NameText("Rexxaply Ninokuu 27", NameLook(f, NameFx.SHINE), 14f, Nn.Tx) } } } }
            }
        }.run(8).use { it.shoot() }
        val seen = NameFont.entries.map { f -> Screen("huruf-${f.id}", 320, 90) { Box(Modifier.fillMaxSize(), Alignment.Center) { NameText("Rexxaply", NameLook(f, NameFx.PLAIN), 40f, Nn.Tx) } }.run(4).use { it.pixels().toList() } }
        assertEquals(seen.size, seen.toSet().size)
    }

    @Test fun warnanyaBebas() {
        Screen("nama-warna", 1000, 1300) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.SpaceBetween) {
                pairs.filter { it.second.special }.forEach { (f, x) -> Row(Modifier.weight(1f)) { for (k in listOf(0, 2, 4, 6)) Box(Modifier.weight(1f)) { NameText("Rexxaply", NameLook(f, x, x.ready[k]), 34f, Nn.Tx) } } }
            }
        }.run(16).use { it.shoot() }
    }

    @Test fun pengaturan() {
        mine(NameLook(NameFont.SWEET, NameFx.SHINE, 0xFFD36B, 0xFF5FA8))
        for (w in listOf(1440, 420)) Screen("nama-atur-$w", w, 900) { CompositionLocalProvider(LocalNavigator provides remember { Navigator() }) { LooksContent {} } }.run(20).use { s ->
            if (w == 1440) s.click(759f, 29f).run(20).shoot() else s.click(304f, 586f).run(20).shoot()
        }
        Screen("nama-atur-chat", 420, 760) { Box(Modifier.fillMaxSize().background(Color(0xFF0B1018)).padding(10.dp), Alignment.TopCenter) { ChatOptions() } }.run(16).use { it.shoot(); it.click(200f, 130f).run(20).shoot("nama"); it.click(160f, 282f).run(20).shoot("efek"); it.click(232f, 282f).run(20).shoot("warna") }
    }
}
