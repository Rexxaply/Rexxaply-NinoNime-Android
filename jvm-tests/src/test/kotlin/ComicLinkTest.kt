import com.ninonime.app.data.komik.ChapterRef
import com.ninonime.app.data.komik.ComicLink
import com.ninonime.app.data.komik.ComicShare
import com.ninonime.app.data.komik.ComicTarget
import com.ninonime.app.data.komik.KomikChapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicLinkTest {
    private val sources = setOf("komiku", "kiryuu", "shinigami", "westmanga", "bacakomik")
    private val base = "https://ninokuu.id/c/"
    private fun ch(n: String, id: String = "id-$n") = KomikChapter(id, n, "", "", "")
    private fun url(src: String, id: String, c: KomikChapter, all: List<KomikChapter> = listOf(c)) = ComicLink.share(src, id, c, all, sources)?.let(ComicLink::tokenUrl)
    private fun parse(u: String?) = ComicLink.parse(u, sources)
    private val sample = url("kiryuu", "one-piece", ch("1120"))!!

    @Test fun `tautan halaman Info bukan tautan chapter, dan sebaliknya`() {
        for (u in listOf("https://ninokuu.id/i/a7K9mP2x", "ninonime://i/a7K9mP2x")) { assertFalse(ComicLink.isLink(u)); assertNull(ComicLink.code(u)); assertNull(parse(u)) }
        for (u in listOf("https://ninokuu.id/c/a7K9mP2x", "ninonime://c/a7K9mP2x", sample)) { assertTrue(ComicLink.isLink(u)); assertFalse(com.ninonime.app.data.TitleLink.isLink(u)); assertNull(com.ninonime.app.data.TitleLink.code(u)) }
    }

    @Test fun `tautan tidak menampilkan sumber, judul, maupun nomor`() {
        val u = url("komiku", "https://komiku.org/manga/tonikaku-kawaii/", ch("300"))!!
        assertTrue(Regex("^https://ninokuu\\.id/c/[A-Za-z0-9_-]+$").matches(u), u)
        for (s in listOf("komiku", "tonikaku", "kawaii", "300", "=")) assertFalse(s in u, u)
        // token komik yang sama tidak berawalan mirip, jadi dua chapter pun tidak terlihat berhubungan
        val v = url("komiku", "https://komiku.org/manga/tonikaku-kawaii/", ch("301"))!!
        assertTrue(u.removePrefix(base).commonPrefixWith(v.removePrefix(base)).length < 6, "$u $v")
    }

    @Test fun `chapter yang sama selalu menghasilkan tautan yang sama dan cukup pendek`() {
        assertEquals(sample, url("kiryuu", "one-piece", ch("1120"))); assertNotEquals(sample, url("kiryuu", "one-piece", ch("1121"))); assertNotEquals(sample, url("westmanga", "one-piece", ch("1120")))
        assertTrue(sample.length < 65, sample)
    }

    /** Token yang sudah beredar harus tetap terbuka di versi berikutnya. Bila uji ini gagal, SEED / CODES / susunan isinya berubah: kembalikan. */
    @Test fun `tautan lama tetap terbuka`() {
        val u = "https://ninokuu.id/c/4xxxjUUXzzvAUYZ2llRdBaa1hZwvtH4y4nNkfVw9dVde"
        assertEquals(ComicTarget("komiku", "https://komiku.org/manga/tonikaku-kawaii/", ChapterRef("300")), parse(u)); assertEquals(u, url("komiku", "https://komiku.org/manga/tonikaku-kawaii/", ch("300")))
    }

    @Test fun `bolak balik kembali ke komik dan chapter yang sama`() {
        val ids = listOf(
            "komiku" to "https://komiku.org/manga/from-goblin-to-goblin-god/", "komiku" to "https://komiku.org/manga/caf%c3%a9-latte/", "kiryuu" to "tonari-no-neko-to-koi-shirazu", "kiryuu" to "233",
            "bacakomik" to "335350-the-heavenly-demon-cant-live-a-normal-life", "westmanga" to "judul.dengan.titik", "bacakomik" to "cerita-é-百", "westmanga" to "akhir-strip-", "shinigami" to "3f1a0c8e-1b2c-4d5e-8f90-a1b2c3d4e5f6",
            "westmanga" to "a".repeat(300),
        )
        val chapters = listOf(ch("42.2"), ch("42"), ch("1"), ch("Extra 3", "https://x/extra?a=1&b=2"), ch("", "tanpa-nomor"), ch("7", "tujuh-a"), ch("7", "tujuh-b"), ch("07", "tujuh-c"))
        for ((s, i) in ids) for (c in chapters) {
            val u = assertNotNull(url(s, i, c, chapters), "$s $i ${c.id}"); val token = u.removePrefix(base)
            assertTrue(token.first().isLetterOrDigit() && token.last().isLetterOrDigit(), u)       // ujungnya tidak terpotong aplikasi chat
            val t = assertNotNull(parse(u), u)
            assertEquals(s to i, t.src to t.id); assertEquals(c.id, ComicLink.find(chapters, t.chapter)?.id, u)
            assertEquals(t, parse("ninonime://c/$token"))
        }
    }

    @Test fun `alamat Komiku bentuk lain menuju komik yang sama`() {
        assertEquals("https://komiku.org/manga/one-piece/", parse(url("komiku", "https://komiku.to/manga/one-piece", ch("1")))?.id)
    }

    @Test fun `tambahan dari aplikasi chat atau browser tidak mengganggu`() {
        val t = ComicTarget("kiryuu", "one-piece", ChapterRef("1120")); val k = sample.removePrefix(base)
        for (u in listOf(sample, "$sample/", "$sample?fbclid=abc/def", "$sample#atas", "$sample.", "$sample)", "HTTPS://NINOKUU.ID/c/$k", "ninonime://c/$k", "NinoNime://c/$k")) { assertTrue(ComicLink.isLink(u), u); assertEquals(t, parse(u), u) }
    }

    @Test fun `token yang diubah satu huruf pun ditolak`() {
        val k = sample.removePrefix(base); val abc = ('A'..'Z') + ('a'..'z') + ('0'..'9') + listOf('-', '_')
        for (i in k.indices) for (c in abc) if (c != k[i]) assertNull(parse(base + k.substring(0, i) + c + k.substring(i + 1)), "huruf $i jadi $c")
        for (n in 0 until k.length) { assertNull(parse(base + k.take(n))); assertNull(parse(base + k.drop(k.length - n))) }
        for (x in listOf("A", "AA", "0", "_", "-", k)) { assertNull(parse(base + k + x)); assertNull(parse(base + x + k)) }
        assertNull(parse(base + k.reversed())); assertNull(parse(base + k.lowercase())); assertNull(parse("$sample%3D")); assertNull(parse("$sample="))
        val other = url("kiryuu", "one-piece", ch("1121"))!!.removePrefix(base)
        assertNull(parse(base + k.take(13) + other.drop(13)))                    // segel satu token dipasang ke isi token lain
    }

    @Test fun `bukan tautan chapter`() {
        val k = sample.removePrefix(base)
        for (u in listOf(null, "", "https://ninokuu.id/", "https://ninokuu.id/ninonime/u/0123456789ab", "ninonime://u/0123456789ab", "ninonime-dev://auth-callback", "http://ninokuu.id/c/$k",
            "https://ninokuu.id.jahat.com/c/$k", "https://jahat.com/c/$k", "https://a@jahat.com/ninokuu.id/c/$k", "https://ninokuuxid/c/$k")) { assertFalse(ComicLink.isLink(u), "$u"); assertNull(parse(u), "$u") }
    }

    @Test fun `bentuk lama dan sampah ditolak`() {
        for (u in listOf(base, base + "x", base + "a7K9mP2x", base + "kiryuu/one-piece/1120", base + "komiku/tonikaku-kawaii-panjang-sekali/300", base + "a".repeat(40), base + "a".repeat(5000), base + "%2e%2e%2f".repeat(5), base + "<script>alert(1)</script>")) { assertTrue(ComicLink.isLink(u)); assertNull(parse(u), u.take(80)) }
    }

    /** Kunci ada di kode publik: token bersegel sah tetapi isinya jahat harus tetap ditolak. */
    @Test fun `token sah dengan isi janggal tetap ditolak`() {
        assertNotNull(parse(ComicLink.forge("r", "x", "1", ""))); assertNotNull(parse(ComicLink.forge("kiryuu", "x", "1", "")))
        for (f in listOf(
            listOf("doujindesu", "x", "1", ""), listOf("local", "x", "1", ""), listOf("asing", "x", "1", ""), listOf("", "x", "1", ""), listOf("w", "https://jahat.com/a", "1", ""), listOf("k", "https://jahat.com/manga/a/", "1", ""),
            listOf("k", "https://komiku.org/manga/a/", "1", ""), listOf("s", "a/../../b", "1", ""), listOf("s", "a?x=1", "1", ""), listOf("r", "..", "1", ""), listOf("r", "a..b", "1", ""), listOf("r", "", "1", ""),
            listOf("r", "x", "", ""), listOf("r", "x", "", " "), listOf("r", "x", "1..2", ""), listOf("r", "x", "<b>", ""), listOf("r", "x", "1".repeat(41), ""), listOf("r", "x", "1", "a\u0000b"), listOf("r", "x", "1", "a".repeat(601)),
            listOf("r", "x", "1"), listOf("r", "x", "1", "", ""), listOf("r"), listOf("r", "a".repeat(400), "1", ""),
        )) assertNull(parse(ComicLink.forge(*f.toTypedArray())), f.toString().take(120))
    }

    @Test fun `sumber tertutup tidak punya tautan`() {
        assertNull(url("doujindesu", "x", ch("1"))); assertNull(url("local", "x", ch("1"))); assertNull(url("", "x", ch("1"))); assertNull(url("westmanga", "https://jahat.com/x", ch("1")))
        assertNull(url("kiryuu", "x", ch("Extra 3", "")))                      // unduhan tanpa nomor yang aman
        assertEquals(ChapterRef("12"), parse(url("kiryuu", "x", ch("12", ""), emptyList()))?.chapter)      // unduhan: cukup nomornya
    }

    @Test fun `kode pendek dan token dibedakan dari bentuknya`() {
        for (k in listOf("a7K9mP2x", "ABCDEFGHI", "0123456789")) for (u in listOf(base + k, "$base$k/", "$base$k?fbclid=1", "$base$k#x", "$base$k.", "ninonime://c/$k", "HTTPS://Ninokuu.ID/c/$k")) {
            assertEquals(k, ComicLink.code(u), u); assertTrue(ComicLink.isLink(u)); assertNull(parse(u), u)
        }
        for (u in listOf(null, base, base + "a7K9mP2", base + "a7K9mP2x123", base + "a7K9-P2x", base + "a7K9mP2x/3", base + "a7K9 mP2", "https://jahat.com/c/a7K9mP2x", "https://ninokuu.id/ninonime/u/a7K9mP2x", sample)) assertNull(ComicLink.code(u), "$u")
        for (n in 1..60) assertTrue(url("kiryuu", "x", ch("$n"))!!.removePrefix(base).length >= 16)      // token terpendek pun tidak bisa dikira kode
    }

    @Test fun `tautan berkode pendek hanya dari kode yang sah`() {
        assertEquals("https://ninokuu.id/c/a7K9mP2x", ComicLink.codeUrl("a7K9mP2x"))
        for (k in listOf(null, "", "pendek", "a7K9mP2x123", "a7K9mP2x\n", "../../a1", "a7K9_P2x")) assertNull(ComicLink.codeUrl(k), "$k")
    }

    @Test fun `isi kode pendek dari server diperiksa seperti token`() {
        val s = ComicLink.share("komiku", "https://komiku.org/manga/tonikaku-kawaii/", ch("300"), listOf(ch("300")), sources)!!
        assertEquals(ComicShare("komiku", "tonikaku-kawaii", "300", ""), s)
        assertEquals(ComicTarget("komiku", "https://komiku.org/manga/tonikaku-kawaii/", ChapterRef("300")), ComicLink.target(s, sources))
        assertEquals("tujuh-b", ComicLink.share("kiryuu", "x", ch("7", "tujuh-b"), listOf(ch("7", "tujuh-a"), ch("7", "tujuh-b")), sources)?.chapterId)
        for (x in listOf(ComicShare("doujindesu", "x", "1", ""), ComicShare("", "x", "1", ""), ComicShare("westmanga", "https://jahat.com/a", "1", ""), ComicShare("kiryuu", "a/../b", "1", ""), ComicShare("kiryuu", "x", "", ""), ComicShare("kiryuu", "x", "<b>", "")))
            assertNull(ComicLink.target(x, sources), "$x")
    }

    @Test fun `mencari chapter yang dimaksud`() {
        val all = listOf(ch("12", "b"), ch("12", "a"), ch("11.50"), ch("01"), ch("Extra"))
        assertEquals("a", ComicLink.find(all, ChapterRef("12", "a"))?.id)
        assertEquals("b", ComicLink.find(all, ChapterRef("12", "sudah-dihapus"))?.id)
        assertEquals("id-01", ComicLink.find(all, ChapterRef("1"))?.id); assertEquals("id-11.50", ComicLink.find(all, ChapterRef("11.5"))?.id); assertEquals("id-Extra", ComicLink.find(all, ChapterRef("Extra"))?.id)
        assertNull(ComicLink.find(all, ChapterRef("13"))); assertNull(ComicLink.find(all, ChapterRef("", "hilang"))); assertNull(ComicLink.find(emptyList(), ChapterRef("1")))
    }

    @Test fun `teks yang dibagikan`() {
        assertEquals("One Piece · Ch. 1120\n$sample", ComicLink.text(" One Piece ", "1120", sample))
        assertEquals("One Piece · Ch. 1120", ComicLink.text("One Piece", "1120", null)); assertEquals("One Piece", ComicLink.text("One Piece", "", null))
    }
}
