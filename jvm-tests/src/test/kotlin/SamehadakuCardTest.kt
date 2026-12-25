import com.ninonime.app.data.source.samehadaku.SearchLogic
import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Kartu hasil cari Samehadaku: satu tautan membungkus seluruh kartu. */
class SamehadakuCardTest {
    private fun card(href: String, title: String) = SearchLogic.cardPath(
        Jsoup.parse("<article class=animepost><div><a href=\"https://contoh.id$href\"><div><img src=x.jpg></div><div><h2>$title</h2></div></a></div></article>").selectFirst("article")!!,
    )

    @Test fun bdPostIsKeptWithItsOrigin() {
        val c = card("/jujutsu-kaisen-0-bd/", "Jujutsu Kaisen 0 BD")!!
        assertEquals("/anime/jujutsu-kaisen-0-bd/", c.path); assertEquals("/jujutsu-kaisen-0-bd/", c.origin)
        assertEquals("/sora-no-aosa-wo-shiru-hito-yo-subindo/", card("/sora-no-aosa-wo-shiru-hito-yo-subindo/", "Sora no Aosa wo Shiru Hito yo [BD]")!!.origin)
    }

    @Test fun otherCardsAreUnchanged() {
        assertEquals("/anime/mugen-gacha/", card("/anime/mugen-gacha/", "Mugen Gacha")!!.path)
        assertEquals("", card("/anime/oshi-no-ko-bd/", "Oshi no Ko BD")!!.origin)
        assertEquals("/anime/jujutsu-kaisen-season-3/", card("/jujutsu-kaisen-season-3-episode-11/", "Jujutsu Kaisen Season 3 Episode 11")!!.path)
        assertNull(card("/pengumuman-situs/", "Pengumuman Situs"), "postingan biasa tetap bukan kartu anime")
    }
}
