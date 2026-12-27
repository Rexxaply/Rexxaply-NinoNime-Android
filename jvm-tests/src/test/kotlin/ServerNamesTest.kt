import com.ninonime.app.data.ContentCategory
import com.ninonime.app.ui.player.listedServers
import com.ninonime.app.ui.player.serverDisplayName
import com.ninonime.app.ui.player.serverOrder
import com.ninonime.app.ui.player.serverPrefKey
import com.ninonime.app.ui.player.startServer
import kotlin.test.Test
import kotlin.test.assertEquals

class ServerNamesTest {
    private val web = listOf(false, false, true, true)

    @Test fun label() {
        assertEquals("NinoNime 1", serverDisplayName("Filedon"))
        assertEquals("NinoNime 2 #2", serverDisplayName("PixelDrain #2"))
        assertEquals("NinoNime 1 (HLS)", serverDisplayName("Filedon (HLS)"))
        assertEquals("NinoNime VIP", serverDisplayName("NinoNime VIP"))
        assertEquals("NinoNime 5", serverDisplayName("NinoNime 5"))
        assertEquals("Blogger", serverDisplayName("Blogger"))
    }

    @Test fun dramaKeepsItsOwnDefaultServer() {
        assertEquals("player_server_drama", serverPrefKey(ContentCategory.DRAMA))
        for (c in listOf(ContentCategory.ANIME, ContentCategory.DONGHUA, null)) assertEquals("player_server", serverPrefKey(c))
    }

    @Test fun webHiddenForAnimeAndDonghua() {
        for (c in listOf(ContentCategory.ANIME, ContentCategory.DONGHUA))
            assertEquals(listOf(0, 1), listedServers(web, c, 0, emptySet(), emptySet()))
    }

    @Test fun webKeptForDramaAndMature() {
        for (c in listOf(ContentCategory.DRAMA, ContentCategory.MATURE))
            assertEquals(listOf(0, 1, 2, 3), listedServers(web, c, 0, emptySet(), emptySet()))
    }

    @Test fun webShownWhenNoDirectLeft() {
        assertEquals(listOf(2, 3), listedServers(web, ContentCategory.ANIME, 2, setOf(0, 1), emptySet()))
        assertEquals(listOf(0, 1), listedServers(listOf(true, true), ContentCategory.DONGHUA, 0, emptySet(), emptySet()))
    }

    @Test fun playingWebStaysListed() {
        assertEquals(listOf(0, 1, 3), listedServers(web, ContentCategory.ANIME, 3, emptySet(), emptySet()))
    }

    // WEB tanpa pasangan Direct = satu-satunya jalan ke server itu: tetap tampil walau pernah gagal (cukup ditandai di lembar).
    @Test fun webTanpaPasanganTetapTampilWalauGagal() {
        assertEquals(listOf(0, 1), listedServers(listOf(false, true), ContentCategory.DRAMA, 0, setOf(1), emptySet()))
        assertEquals(listOf(1), listedServers(listOf(false, true), ContentCategory.ANIME, 0, setOf(0, 1), emptySet()))
    }

    // WEB yang punya pasangan Direct tetap disembunyikan setelah gagal: Direct pasangannya sudah mewakilinya.
    @Test fun webBerpasanganDisembunyikanSetelahGagal() {
        assertEquals(listOf(0), listedServers(listOf(false, true), ContentCategory.DRAMA, 0, setOf(1), emptySet(), setOf(1)))
        assertEquals(listOf(0), listedServers(listOf(false, true), ContentCategory.DRAMA, 0, emptySet(), setOf(1), setOf(1)))
    }

    @Test fun savedWebChoiceIgnoredWhenDirectExists() {
        val names = listOf("Filedon", "PixelDrain", "Mega", "Filedon Web")
        assertEquals(1, startServer(names, web, ContentCategory.ANIME, "PixelDrain"))
        assertEquals(0, startServer(names, web, ContentCategory.ANIME, "Mega"))
        assertEquals(2, startServer(names, web, ContentCategory.DRAMA, "Mega"))
        assertEquals(0, startServer(names, web, ContentCategory.ANIME, null))
    }

    @Test fun priorityRules() {
        val names = listOf("A", "B", "C", "B Web")
        val w = listOf(false, false, false, true)
        val table = mapOf("drama" to listOf("C"), "drama:drakor" to listOf("b", "c"))
        assertEquals(emptyList(), com.ninonime.app.ui.player.ServerPolicy.rules(ContentCategory.DRAMA, emptyList(), emptyMap()))
        assertEquals(listOf("C"), com.ninonime.app.ui.player.ServerPolicy.rules(ContentCategory.DRAMA, listOf("Action"), table))
        assertEquals(listOf("b", "c"), com.ninonime.app.ui.player.ServerPolicy.rules(ContentCategory.DRAMA, listOf("Korea"), table))
        assertEquals(1, startServer(names, w, ContentCategory.DRAMA, null, listOf("b", "c")))        // aturan menentukan server awal
        assertEquals(2, startServer(names, w, ContentCategory.DRAMA, "C", listOf("b")))              // pilihan sah pengguna tetap menang
        assertEquals(0, startServer(names, w, ContentCategory.DRAMA, null, listOf("zzz")))           // tak cocok → server pertama
        assertEquals(0, startServer(names, w, ContentCategory.DRAMA, null))                          // tanpa aturan = perilaku lama
        // tabel bawaan: semua Drama & Film, termasuk Drakor, mulai dari NinoNime 1
        for (g in listOf("Korea", "Action"))
            assertEquals(
                listOf("NinoNime 1", "NinoNime Play", "NinoNime DK", "NinoNime VIP", "NinoNime 2", "NinoNime HD", "BlurayUFR"),
                com.ninonime.app.ui.player.ServerPolicy.rules(ContentCategory.DRAMA, listOf(g)),
            )
        val drakor = com.ninonime.app.ui.player.ServerPolicy.rules(ContentCategory.DRAMA, listOf("Korea"))
        assertEquals(1, startServer(listOf("NinoNime DK", "NinoNime 1"), listOf(false, false), ContentCategory.DRAMA, null, drakor))
    }

    // Server susulan ditambahkan di ujung daftar; lembar Server dan perpindahan otomatis tetap memakai urutan prioritas.
    @Test fun serverOrderSortsDramaOnly() {
        val names = listOf("NinoNime 1", "NinoNime 2 Web", "NinoNime Play · Vip", "NinoNime VIP", "NinoNime DK")
        val w = listOf(false, true, false, false, false)
        assertEquals(listOf(0, 2, 4, 3, 1), serverOrder(names.indices.toList(), names, w, ContentCategory.DRAMA))
        assertEquals(listOf(2, 1), serverOrder(listOf(1, 2), names, w, ContentCategory.DRAMA))
        assertEquals(names.indices.toList(), serverOrder(names.indices.toList(), names, w, ContentCategory.ANIME))
    }

    // Daftar pertama hanya berisi server web Tap2Play, lalu MovieBox menyusul di ujung (indeks lama tidak bergeser).
    @Test fun spareWebHiddenOnceDirectArrives() {
        val names = listOf("NinoNime Play (Web) · Vip", "NinoNime Play (Web) · Keepfast", "NinoNime 2", "NinoNime 1")
        val w = listOf(true, true, true, false)
        val drama = ContentCategory.DRAMA
        assertEquals(emptySet(), com.ninonime.app.ui.player.spareWebServers(names.take(3), w.take(3), drama, emptySet()))
        val hidden = com.ninonime.app.ui.player.spareWebServers(names, w, drama, emptySet())
        assertEquals(setOf(0, 1), hidden)
        assertEquals(listOf(2, 3), listedServers(w, drama, 3, emptySet(), hidden))
        assertEquals(listOf(0, 2, 3), listedServers(w, drama, 0, emptySet(), hidden))      // yang sedang diputar tetap tampil
        assertEquals(emptySet(), com.ninonime.app.ui.player.spareWebServers(names, w, drama, setOf(3)))      // Direct-nya mati: muncul lagi
        assertEquals(emptySet(), com.ninonime.app.ui.player.spareWebServers(names, w, ContentCategory.ANIME, emptySet()))
    }
}
