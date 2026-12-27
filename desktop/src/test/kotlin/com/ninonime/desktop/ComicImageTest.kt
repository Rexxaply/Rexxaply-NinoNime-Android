package com.ninonime.desktop

import com.ninonime.app.data.komik.KomikImg
import com.ninonime.desktop.komik.ComicFetch
import com.ninonime.desktop.ui.account.movedSites
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Gambar chapter Kiryuu dan Komiku ditolak situsnya bila permintaannya membawa Referer. */
class ComicImageTest {
    private val plain = mapOf(KomikImg.NO_REF_HEADER to "1")
    private val image = ByteArray(100)

    /** Menjalankan [ComicFetch.page] dengan jawaban [answer]; hasilnya beserta urutan permintaannya. */
    private fun page(url: String, answer: (String, Map<String, String>) -> ByteArray?): Pair<ByteArray?, List<Pair<String, Map<String, String>>>> {
        val real = ComicFetch.ask; val asked = ArrayList<Pair<String, Map<String, String>>>()
        ComicFetch.ask = { u, h -> asked += u to h; answer(u, h) }
        try { return ComicFetch.page(url) to asked } finally { ComicFetch.ask = real }
    }

    @Test fun `halaman Kiryuu diminta ke penyimpanan aslinya tanpa Referer`() {
        val dead = "https://sv1.edgerelay.cc/komikdesu/images/baca/judul/1/01.jpg"; val live = "https://direct-stor.berkasdrive.com/komikcast_info/gambar_komik/judul/1/01.jpg"
        ComicFetch.note(dead, "https://kiryuu.net/")
        val (got, asked) = page(dead) { _, h -> image.takeIf { h == plain } }
        assertContentEquals(image, got); assertEquals(listOf(live to plain), asked)
        assertEquals(plain, ComicFetch.headers("https://image2.komiku.to/a/1.jpg"))
    }

    @Test fun `host lain memakai Referer dulu lalu tanpa Referer`() {
        val u = "https://gambar.contoh/uji/1.jpg"; val ref = mapOf("Referer" to "https://situs.contoh/")
        ComicFetch.note(u, "https://situs.contoh/")
        val (none, first) = page(u) { _, _ -> null }; assertNull(none); assertEquals(listOf(u to ref, u to plain), first)
        val (got, _) = page(u) { _, h -> image.takeIf { h == plain } }; assertContentEquals(image, got)
        assertEquals(listOf(u to plain), page(u) { _, _ -> image }.second)      // cara yang berhasil diingat untuk halaman berikutnya
    }

    @Test fun `domain baru hanya mengganti domain pertama`() {
        assertEquals("https://b.id", movedSites("https://a.id", "https://b.id"))
        assertEquals("https://c.id,https://b.id", movedSites("https://a.id, https://b.id", "https://c.id")); assertEquals("https://b.id", movedSites("https://a.id,https://b.id", "https://b.id"))
    }
}
