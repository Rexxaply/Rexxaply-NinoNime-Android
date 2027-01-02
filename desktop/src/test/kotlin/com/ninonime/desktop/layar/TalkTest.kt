package com.ninonime.desktop.layar

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import com.ninonime.desktop.ui.chat.ChatComposer
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.app.ui.common.featBubble
import com.ninonime.app.ui.common.ShareCard
import com.ninonime.app.data.BubbleFeat
import com.ninonime.app.data.ChatShare
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.ChatFlow
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.DayItem
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.MsgItem
import com.ninonime.app.data.Supa
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.images.ImageFetch
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.shell.chatWidth
import com.ninonime.desktop.social.ChatDraft
import com.ninonime.desktop.social.ChatRoom
import com.ninonime.desktop.social.CommentRoom
import com.ninonime.desktop.social.Photos
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.chat.BubbleDots
import com.ninonime.desktop.ui.chat.BubbleEvents
import com.ninonime.desktop.ui.chat.ChatContent
import com.ninonime.desktop.ui.chat.Hint
import com.ninonime.app.data.ChatWall
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.desktop.ui.chat.WallPicker
import com.ninonime.desktop.ui.chat.accept
import com.ninonime.desktop.ui.chat.bubbleFile
import com.ninonime.desktop.ui.chat.lines
import com.ninonime.desktop.ui.chat.rememberChatScroll
import com.ninonime.desktop.ui.comment.CommentBody
import com.ninonime.desktop.ui.comment.DiscussList
import com.ninonime.desktop.ui.comment.ThreadContent
import com.ninonime.desktop.ui.home.HomeContent
import com.ninonime.desktop.ui.leader.LeaderCard
import com.ninonime.desktop.ui.notice.NoticeList
import com.ninonime.desktop.ui.talk.DropHint
import com.ninonime.desktop.ui.talk.typed
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before

/** Chat Publik, komentar, diskusi, dan notifikasi. */
class TalkTest {
    @Before fun siap() {
        val sticker = javaClass.getResourceAsStream("/uji/plat2.webp")!!.readBytes(); val d = Files.createTempDirectory("ob").toFile()
        ImageStore.fetch = ImageFetch { url -> if (url.endsWith("uji.webp")) sticker else Sample.images.bytes(url) }
        Supa.init(android.content.Context(d, d)); Looks.equipped = Equipped(); Talk.clear()
    }
    @After fun rapikan() { Talk.clear() }
    private fun room() = ChatRoom().apply { msgs.addAll(TalkSample.chat); loading = false; newFrom = 8; unread = 2 }

    @Test fun chat() {
        for (w in listOf(1440, 420)) {
            Talk.chat = true; val r = room(); val d = ChatDraft()
            Screen("chat-$w", w, 900) {
                val nav = remember { Navigator().apply { open(Tab.HOME) } }
                CompositionLocalProvider(LocalNavigator provides nav) {
                    ShellFrame(nav, { close -> ChatContent(r, d, rememberChatScroll(r), 14, close) }) { PageRoom(nav.current) { HomeContent(Sample.home, Sample.history, {}, {}, {}, {}, {}) { LeaderCard(Sample.board, Sample.worn, 0, {}, {}) {} } } }
                }
            }.run(26).use { s ->
                s.shoot()
                if (w == 1440) {
                    // pesan paling bawah milik sendiri: tombolnya muncul saat didekati
                    s.point(1300f, 780f).shoot("sorot"); s.rightClick(1300f, 780f).shoot("klik-kanan"); s.click(1100f, 300f); d.reply = r.msgs[2]; d.input = TextFieldValue("/", TextRange(1)); s.run().shoot("balas"); s.scroll(-9f).shoot("atas")
                }
            }
        }
        assertEquals(0f, chatWidth(1000f)); assertTrue(chatWidth(1920f) in 400f..470f)
        for (l in "fox") for (i in (if (l == 'f') 0 else 3)..27) assertNotNull(javaClass.getResource("/" + bubbleFile(l, i)), bubbleFile(l, i))
    }

    /** Latar chat: semua pilihan tergambar, dan yang diklik langsung terpasang. */
    @Test fun latarChat() {
        assertEquals(ChatWall.DOODLE, ChatWalls.now)
        Screen("latar-pilihan", 380, 720) { Box(Modifier.fillMaxSize().padding(16.dp)) { WallPicker(ChatWalls.now, {}, ChatWalls::pick) } }.run().use { s ->
            s.shoot(); s.click(290f, 245f); assertEquals(ChatWall.LANTERN, ChatWalls.now); s.shoot("dipilih")
        }
        for (w in listOf(ChatWall.SAKURA, ChatWall.LANTERN, ChatWall.CITY, ChatWall.WAVE)) {
            ChatWalls.pick(w); Talk.chat = true; val r = room(); val d = ChatDraft()
            Screen("latar-${w.id}", 440, 860) { CompositionLocalProvider(LocalNavigator provides remember { Navigator() }) { ChatContent(r, d, rememberChatScroll(r), 14) {} } }.run(20).use { it.shoot(); if (w == ChatWall.SAKURA) it.click(372f, 24f).shoot("pilihan") }
        }
        ChatWalls.pick(ChatWall.DOODLE)
    }

    /** Kartu anime di berbagai bubble, yang akan dikirim, dan isi pesan yang hanya berupa kartu. */
    @Test fun kartuAnime() {
        val art: @Composable (String, String, Modifier) -> Unit = { url, title, m -> Cover(url, title, 50f, m) }
        Screen("kartu-anime", 340, 560) { Column(Modifier.fillMaxSize().padding(20.dp), Arrangement.spacedBy(22.dp)) {
            for ((i, f) in listOf(BubbleFeat.MANGA, BubbleFeat.OWL, BubbleFeat.LETTER).withIndex()) Box(Modifier.featBubble(f).padding(13.dp)) { ShareCard(TalkSample.card(if (i == 1) 12 else 0), f.paper, art, Modifier.width(260.dp), {}) {} }
        } }.run(20).use { it.shoot() }
        val d = ChatDraft().apply { share = TalkSample.card(0) }
        Screen("kartu-dikirim", 440, 200) { Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { ChatComposer(d, remember { FocusRequester() }, false, {}, null, {}, {}) {} } }.run(20).use { it.shoot() }
        val m = TalkSample.chat[7]; assertEquals("Coba tonton ini", m.text); assertEquals("", m.copy(body = "#" + m.share!!.title).text)
        assertEquals(m.share, ChatShare.parse(m.share!!.json)); assertNull(ChatShare.parse(m.share!!.copy(source = "nekopoi").json)); assertNull(ChatShare.parse(m.share!!.copy(source = "samehadaku", key = "x").json))
    }

    /** Mengarahkan tetikus ke ⋯ membuka menunya, dan pilihannya bisa diklik. */
    @Test fun menuPesan() {
        val m = TalkSample.chat.last(); var balas = 0; var hapus = 0
        val on = object : BubbleEvents {
            override fun reply(m: ChatMsg) { balas++ }
            override fun copy(m: ChatMsg) {}
            override fun delete(m: ChatMsg) { hapus++ }
            override fun jump(id: Long) {}
            override fun sticker(key: String) {}
            override fun tag(t: AnimeTag) {}
            override fun share(s: ChatShare, play: Boolean) {}
        }
        Screen("menu-pesan", 320, 240) { Box(Modifier.fillMaxSize().padding(20.dp)) { BubbleDots(true, true, on.lines(m), Modifier.align(Alignment.BottomEnd)) } }.run().use { s ->
            s.shoot(); s.point(284f, 204f).shoot("terbuka")
            s.point(284f, 185f)          // berhenti di antara ⋯ dan menunya
            s.click(218f, 82f); assertEquals(1, balas); s.shoot("dipilih")
            s.point(10f, 10f); s.point(284f, 204f); s.click(218f, 158f); assertEquals(1, hapus); assertEquals(1, balas)
        }
        Screen("lepas-foto", 400, 700) { Box(Modifier.fillMaxSize()) { DropHint(true) } }.run().use { it.shoot() }
    }

    @Test fun aturanChat() {
        val rows = ChatFlow.items(TalkSample.chat, 8)
        assertEquals(1, rows.count { it is DayItem }); assertEquals(listOf(true, false, true, true, true, false, true, true, true, true), rows.filterIsInstance<MsgItem>().map { it.head })
        assertEquals("@", ChatFlow.token("halo @", 6, emptyList())?.kind?.toString()); assertNull(ChatFlow.token("surel a@b.com", 13, emptyList()))
        assertEquals("kota hu", ChatFlow.token("nonton #kota hu", 15, emptyList())?.query); assertTrue(ChatFlow.mentions("hai @Rexxa.", "rexxa"))
        val d = ChatDraft(); d.input = TextFieldValue("nonton #kota", TextRange(12)); val t = d.token!!
        d.accept(Hint.Title(Anime(3, "Kota Hujan")), t)
        assertEquals("nonton #Kota Hujan ", d.input.text); assertEquals(listOf(3), d.tags.map { it.id }); assertNull(d.token)
        assertEquals("ab\ncd", TextFieldValue("abcd", TextRange(2)).typed("\n")!!.text); assertNull(TextFieldValue("x".repeat(300), TextRange(300)).typed("y"))
        val r = room(); assertEquals(1, r.merge(TalkSample.chat + TalkSample.chat[0].copy(id = 99)).size); assertTrue(99L in r.fresh)
    }

    @Test fun komentar() {
        fun isi() = CommentRoom(Sample.anime(0), 0).apply { items = TalkSample.comments; counts = mapOf(0 to 3, 4 to 2); threads = mapOf(1L to TalkSample.replies); opened = setOf(1L); replying = TalkSample.replies[0] }
        for (w in listOf(1000, 420)) Screen("komentar-$w", w, 1100) { val r = remember { isi() }; Box(Modifier.fillMaxSize().background(Nn.Bg).padding(20.dp)) { CommentBody(r, (1..12).toList(), false) } }.run().use { it.shoot() }
        fun nav() = Navigator().apply { open(Tab.HOME); go(Route.Discuss) }
        Screen("diskusi", 1300, 900) { val nav = remember { nav() }; CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { DiscussList(TalkSample.talks, null, false, {}, {}) {} } } } }.run().use { it.shoot() }
        Screen("diskusi-utas", 1300, 900) { val nav = remember { nav() }; val r = remember { isi().apply { items = TalkSample.comments.take(1); replying = null } }; CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { ThreadContent(TalkSample.talks[0], r) {} } } } }.run().use { it.shoot() }
        Screen("notifikasi", 460, 380) { Box(Modifier.fillMaxSize().padding(20.dp), Alignment.TopCenter) { NoticeList(TalkSample.notices, null, 380f, 500f, {}) {} } }.run().use { it.shoot() }
    }

    /** Foto besar dikecilkan sampai batas server, dan hasilnya bisa dibuka lagi. */
    @Test fun foto() = runBlocking<Unit> {
        val noise = java.awt.image.BufferedImage(3000, 2000, java.awt.image.BufferedImage.TYPE_INT_RGB).also { b -> val r = java.util.Random(7); for (y in 0 until 2000 step 4) for (x in 0 until 3000 step 4) { val c = r.nextInt(0xFFFFFF); for (j in 0..3) for (i in 0..3) b.setRGB(x + i, y + j, c) } }
        val png = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(noise, "png", it) }.toByteArray()
        val p = Photos.pack(png); assertTrue(p.webp.size <= 550_000, "${p.webp.size}"); assertTrue(maxOf(p.w, p.h) in 800..1600); assertEquals(1.5f, p.w.toFloat() / p.h, .02f)
        assertTrue(runCatching { Photos.pack(ByteArray(40)) }.isFailure)
    }
}
