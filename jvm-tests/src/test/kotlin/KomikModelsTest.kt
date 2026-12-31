import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikModels
import com.ninonime.app.data.komik.KomikRoute
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KomikModelsTest {
    private fun j(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun browseParsesItemsAndSkipsBroken() {
        val r = KomikModels.parseBrowse("kiryuu", j("""{"ok":true,"items":[{"id":"a","title":"A","cover":"https://x/c.jpg","type":"manhwa","score":8.5},{"title":"tanpa id"}],"hasNext":true}"""))
        assertEquals(1, r.items.size); assertEquals("kiryuu", r.items[0].src); assertEquals("8.5", r.items[0].score); assertTrue(r.hasNext)
    }
    @Test fun errorIsThrownWithBlockedFlag() {
        val e = assertFailsWith<KomikError> { KomikModels.parseBrowse("komiku", j("""{"error":"diblokir","blocked":true}""")) }
        assertTrue(e.blocked); assertEquals("diblokir", e.message)
        assertFalse(assertFailsWith<KomikError> { KomikModels.parseBrowse("komiku", j("""{"error":"x"}""")) }.blocked)
    }
    @Test fun detailParsesChaptersTagsAndMore() {
        val d = KomikModels.parseDetail("kiryuu", "id1", j("""{"manga":{"id":"id1","title":"T","cover":"c","desc":"d","status":"ongoing","tags":["Aksi",{"name":"Drama"}],"author":"Z","views":120,"score":"7.1","url":"u"},
            "chapters":[{"id":"c1","ch":"1","title":"","at":"2026-01-01","url":"u1"},{"ch":"2"}],"more":{"offset":50}}"""))
        assertEquals(listOf("Aksi", "Drama"), d.tags); assertEquals(1, d.chapters.size); assertEquals(50, d.moreOffset); assertEquals("120", d.views)
    }
    @Test fun detailWithoutMangaFails() { assertFailsWith<KomikError> { KomikModels.parseDetail("k", "i", j("""{"ok":true}""")) } }
    @Test fun proxyUrlIsUnwrapped() {
        val p = "https://ocersqyrztzegwzjvvoh.supabase.co/functions/v1/ninokuu-api?img=https%3A%2F%2Fcdn.x%2Fa.jpg&ref=https%3A%2F%2Fx%2F&sig=abc"
        assertEquals("https://cdn.x/a.jpg", KomikImg.direct(p)); assertEquals("https://x/", KomikImg.parts(p).second)
        assertEquals("https://cdn.x/a.jpg", KomikImg.direct("https://cdn.x/a.jpg"))
        assertEquals("https://cdn.x/", KomikImg.originOf("https://cdn.x/a/b.jpg"))
        // Kiryuu pindah domain: sampul & Referer lama dialihkan, domain lain tidak disentuh
        assertEquals("https://v8.kiryuu.to/wp-content/a.jpg", KomikImg.parts("https://v7.kiryuu.to/wp-content/a.jpg").first)
        assertEquals("https://v8.kiryuu.to/", KomikImg.liveKiryuu("https://v7.kiryuu.to/"))
        assertEquals("https://v8.kiryuu.to", KomikImg.liveKiryuu("https://kiryuu.net"))
        assertEquals("https://cdn.kiryuu.io/a.jpg", KomikImg.liveKiryuu("https://cdn.kiryuu.io/a.jpg"))
        try { KomikImg.kiryuuSite = "https://v9.kiryuu.to"; assertEquals("https://v9.kiryuu.to/a.jpg", KomikImg.direct("https://v8.kiryuu.to/a.jpg")) } finally { KomikImg.kiryuuSite = "https://v8.kiryuu.to" }
        assertEquals("https://cdn.x/a.jpg", KomikImg.liveKiryuu("https://cdn.x/a.jpg"))
        assertEquals("https://v7.kiryuu.to.evil.com/a.jpg", KomikImg.liveKiryuu("https://v7.kiryuu.to.evil.com/a.jpg"))
    }
    @Test fun routeRoundTripsUrlIds() {
        val id = "https://komiku.org/manga/one-piece/?x=1&y=2"
        assertEquals("komiku" to id, KomikRoute.dec(KomikRoute.enc("komiku", id)))
        assertNull(KomikRoute.dec("%%%"))
    }

    @Test fun relativeTime() {
        val now = java.time.Instant.parse("2026-12-11T00:00:00Z").toEpochMilli()
        assertEquals("4 mnt lalu", com.ninonime.app.data.komik.KomikTime.ago("2026-12-10T23:56:00Z", now))
        assertEquals("3 jam lalu", com.ninonime.app.data.komik.KomikTime.ago("2026-12-10T21:00:00Z", now))
        assertEquals("2 hari lalu", com.ninonime.app.data.komik.KomikTime.ago("2026-12-09", now))
        assertEquals("", com.ninonime.app.data.komik.KomikTime.ago("bukan tanggal", now))
        assertTrue(com.ninonime.app.data.komik.KomikTime.isNew("2026-12-09T00:00:00Z", now))
        assertFalse(com.ninonime.app.data.komik.KomikTime.isNew("2026-11-01T00:00:00Z", now))
    }

    @Test fun filtersAreGroupedLikeNinokuu() {
        val d = com.ninonime.app.data.komik.KomikFilters.parse(j("""{"genres":[{"id":"1","name":"Action"},{"id":"2","name":"Isekai"},{"id":"3","name":"Seinen"},{"id":"4","name":"Ecchi"},{"id":"5","name":"Manhwa"},{"name":"tanpa id"}],"maxGenres":5}"""))
        assertEquals(5, d.maxGenres); assertEquals(listOf("ongoing", "completed"), d.status)
        val g = com.ninonime.app.data.komik.KomikFilters.group(d.genres)
        assertEquals(listOf("Action"), g["genre"]!!.map { it.name }); assertEquals(listOf("Isekai"), g["tema"]!!.map { it.name })
        assertEquals(listOf("Seinen"), g["demo"]!!.map { it.name }); assertEquals(listOf("Ecchi"), g["konten"]!!.map { it.name })
    }
    @Test fun detailTypeFallsBackToTags() {
        val d = KomikModels.parseDetail("kiryuu", "x", j("""{"manga":{"title":"T","tags":["Action","Manhwa"],"publisher":"Naver"},"chapters":[]}"""))
        assertEquals("manhwa", d.type); assertEquals("Naver", d.publisher)
    }

    @Test fun previewChaptersIsDescendingWithLastReadAtBottom() {
        val list = (21 downTo 1).map { n -> com.ninonime.app.data.komik.KomikChapter("c$n", "$n", "", "", "") }
        // 3 terbaru di atas (21, 20, 19) + TERAKHIR DIBACA (4) di paling bawah
        assertEquals(listOf("21", "20", "19", "4"), KomikModels.previewChapters(list, "c4").map { it.ch })
        // jika TERAKHIR DIBACA sudah di dalam 3 terbaru, tidak diduplikasi (maks 4 item menurun)
        assertEquals(listOf("21", "20", "19", "18"), KomikModels.previewChapters(list, "c20").map { it.ch })
        assertEquals(listOf("21", "20", "19", "18"), KomikModels.previewChapters(list, "c21").map { it.ch })
        // tanpa riwayat baca: 4 terbaru menurun
        assertEquals(listOf("21", "20", "19", "18"), KomikModels.previewChapters(list, null).map { it.ch })
    }

    @Test fun shownGenresSkipFormatLabelsAndTwins() {
        assertEquals(listOf("Action", "Supernatural"), com.ninonime.app.data.komik.KomikFilters.shown(listOf("Manhwa", "Action", "Long Strip", "Supernatural", "supernatural", " ")))
    }
}
