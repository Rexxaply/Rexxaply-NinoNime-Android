import com.ninonime.app.data.source.alqanime.AlqanimeHosters
import com.ninonime.app.data.source.alqanime.extractAceDirect
import com.ninonime.app.data.source.alqanime.extractKrakenDirect
import com.ninonime.app.data.source.alqanime.extractRelativeMediaUrl
import com.ninonime.app.data.source.alqanime.parseGoFileContents
import com.ninonime.app.data.source.alqanime.parseGoFileToken
import com.ninonime.app.data.source.alqanime.parsePixelDrainList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlqanimeHostersTest {
    @Test fun `nama server NinoNime 5 dan urutan prioritas hoster`() {
        assertEquals("NinoNime 5", AlqanimeHosters.SERVER_NAME)
        assertEquals(
            listOf("MEDIAFIRE", "PIXELDRAIN", "GOFILE", "ACEFILE", "KRAKENFILES", "GDRIVE"),
            AlqanimeHosters.Hoster.entries.sortedBy { it.priority }.map { it.name },
        )
        assertEquals("MediaFire", AlqanimeHosters.Hoster.MEDIAFIRE.label)
    }

    @Test fun `pengenalan hoster tautan dan id`() {
        assertEquals("pixeldrain.com", AlqanimeHosters.bareHost("https://www.pixeldrain.com/u/abc"))
        assertEquals(AlqanimeHosters.Hoster.MEDIAFIRE, AlqanimeHosters.hosterOf("https://download123.mediafire.com/x/a.mp4"))
        assertEquals(AlqanimeHosters.Hoster.PIXELDRAIN, AlqanimeHosters.hosterOf("https://pixeldrain.dev/u/abc"))
        assertEquals(AlqanimeHosters.Hoster.GOFILE, AlqanimeHosters.hosterOf("https://gofile.io/d/xyz"))
        assertEquals(AlqanimeHosters.Hoster.ACEFILE, AlqanimeHosters.hosterOf("https://acefile.com/f/1/x"))
        assertEquals(AlqanimeHosters.Hoster.KRAKENFILES, AlqanimeHosters.hosterOf("https://krakenfiles.com/view/abc/file.html"))
        assertNull(AlqanimeHosters.hosterOf("https://contoh.com/x"))

        assertTrue(AlqanimeHosters.isOuo("https://ouo.io/AbC"))
        assertTrue(AlqanimeHosters.isOuo("https://ouo.press/AbC"))
        assertTrue(AlqanimeHosters.isOuoHost("www.ouo.io"))
        assertFalse(AlqanimeHosters.isOuo("https://ouo.io.evil.com/AbC"))

        for (h in listOf("archivd.com", "www.archivd.net", "1024terabox.com", "terabox.app", "mega.nz", "mega.io")) {
            assertTrue(AlqanimeHosters.isIgnoredHost(h), h)
        }
        assertFalse(AlqanimeHosters.isIgnoredHost("mediafire.com"))

        assertEquals("abc123", AlqanimeHosters.mediaFireFolderKey("https://www.mediafire.com/folder/abc123/Judul"))
        assertEquals("abc123", AlqanimeHosters.mediaFireFolderKey("https://www.mediafire.com/?folderkey=abc123"))
        assertEquals("list42", AlqanimeHosters.pixelDrainListId("https://pixeldrain.com/l/list42"))
        assertEquals("f1", AlqanimeHosters.pixelDrainFileId("https://pixeldrain.com/u/f1"))
        assertEquals("f2", AlqanimeHosters.pixelDrainFileId("https://pixeldrain.com/api/file/f2"))
        assertEquals("https://pixeldrain.com/api/file/f1", AlqanimeHosters.pixelDrainDirect("f1"))
        assertEquals("xyz", AlqanimeHosters.goFileId("https://gofile.io/d/xyz"))
        assertEquals("9", AlqanimeHosters.aceFileId("https://acefile.co/f/9/slug-mp4"))
        assertEquals("https://acefile.co/player/9", AlqanimeHosters.aceFilePlayer("9"))
        assertEquals("kk1", AlqanimeHosters.krakenId("https://krakenfiles.com/view/kk1/file.html"))
        assertEquals("https://krakenfiles.com/embed-video/kk1", AlqanimeHosters.krakenEmbed("https://krakenfiles.com/view/kk1/file.html"))
        assertTrue(AlqanimeHosters.isHlsUrl("https://cdn.example.com/a/index.m3u8?token=1"))
        assertFalse(AlqanimeHosters.isHlsUrl("https://cdn.example.com/a/video.mp4"))
    }

    @Test fun `prioritas batch dan alamat arsip langsung`() {
        assertEquals(
            listOf("MEDIAFIRE", "PIXELDRAIN", "GOFILE", "KRAKENFILES", "GDRIVE", "ACEFILE"),
            AlqanimeHosters.Hoster.entries.sortedBy { AlqanimeHosters.batchPriority(it) }.map { it.name },
        )
        // Google Drive: dua bentuk tautan Kusonime + tautan /file/d/ -> alamat unduh langsung ber-confirm=t
        assertEquals("1ybcT04epAEUPK4oLcKzpPT7sTAJQzOEm", AlqanimeHosters.gdriveId("https://drive.google.com/uc?export=download&id=1ybcT04epAEUPK4oLcKzpPT7sTAJQzOEm"))
        assertEquals("1qxlfbZNSdSfbUMUHVtFPmeqaWh7FG12E", AlqanimeHosters.gdriveId("https://drive.usercontent.google.com/download?id=1qxlfbZNSdSfbUMUHVtFPmeqaWh7FG12E&export=download&authuser=0"))
        assertEquals("abcDEF", AlqanimeHosters.gdriveId("https://drive.google.com/file/d/abcDEF/view?usp=sharing"))
        assertNull(AlqanimeHosters.gdriveId("https://pixeldrain.com/u/abc"))
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1abc_-&export=download&confirm=t",
            AlqanimeHosters.gdriveDirect("1abc_-"),
        )
        assertEquals(AlqanimeHosters.Hoster.GDRIVE, AlqanimeHosters.hosterOf("https://drive.google.com/uc?id=1"))
        assertEquals(AlqanimeHosters.Hoster.GDRIVE, AlqanimeHosters.hosterOf("https://drive.usercontent.google.com/download?id=1"))
        assertTrue(AlqanimeHosters.gdriveHeaders["User-Agent"].orEmpty().contains("Windows NT"))
        assertEquals(AlqanimeHosters.Hoster.GDRIVE, AlqanimeHosters.hosterOf("https://docs.google.com/uc?id=1"))
        val html = """<script>const url="https:\/\/cdn.acefile.co\/arsip\/Alqanime_BD_720p.zip?t=1&amp;e=2";</script>"""
        assertEquals("https://cdn.acefile.co/arsip/Alqanime_BD_720p.zip?t=1&e=2", com.ninonime.app.data.source.alqanime.extractArchiveDirect(html))
        assertEquals("https://cdn.krakenfiles.com/a/b.rar", com.ninonime.app.data.source.alqanime.extractArchiveDirect("""file = "//cdn.krakenfiles.com/a/b.rar";"""))
        assertNull(com.ninonime.app.data.source.alqanime.extractArchiveDirect("""<video src="https://cdn.example.com/a.mp4"></video>"""))
        // halaman AceFile modern: id Google Drive dari `code` base64 dan nama berkas dari `var filename`
        val aceJs = """var DUAR={"AceFile":[{"direct":"\/service\/redirect\/94326259\/1\/abc","code":"MWlmTDdHc2Z5V3JsQ29QVDFoWUNFdUQzUlFRTXo4TzJG"}]};var filename="[Kusonime] Labirin Bercocok Tanam BD Font+Subs.rar";"""
        assertEquals("1ifL7GsfyWrlCoPT1hYCEuD3RQQMz8O2F", AlqanimeHosters.aceFileDriveId(aceJs))
        assertEquals("[Kusonime] Labirin Bercocok Tanam BD Font+Subs.rar", AlqanimeHosters.aceFileFileName(aceJs))
        assertEquals("https://acefile.co/service/redirect/94326259/1/abc", AlqanimeHosters.aceFileRedirect(aceJs))
        assertNull(AlqanimeHosters.aceFileRedirect("tidak ada redirect"))
        assertNull(AlqanimeHosters.aceFileDriveId("tidak ada data"))
    }

    @Test fun `pengenalan arsip`() {
        assertTrue(AlqanimeHosters.isArchiveName("Alqanime_BD_360p.zip"))
        assertTrue(AlqanimeHosters.isArchiveName("arsip.rar"))
        assertTrue(AlqanimeHosters.isArchiveName("x.7z"))
        assertTrue(AlqanimeHosters.isArchiveName("skkmn-zip"))
        assertFalse(AlqanimeHosters.isArchiveName("Alqanime_01_720p.mp4"))
        assertFalse(AlqanimeHosters.isArchiveName(""))
        assertTrue(AlqanimeHosters.isArchiveUrl("https://dl.example.com/Alqanime_BD_360p.zip?x=1"))
        assertTrue(AlqanimeHosters.isArchiveUrl("https://acefile.co/f/1/skkmn-zip"))
        assertFalse(AlqanimeHosters.isArchiveUrl("https://dl.example.com/Alqanime_01_720p.mp4"))
    }

    @Test fun `parsePixelDrainList membaca daftar file`() {
        val json = """
            {"success":true,"files":[
              {"id":"f1","name":"Alqanime_Show_01_720p.mp4","mime_type":"video/mp4","size":12345},
              {"id":"f2","filename":"Alqanime_Show_02_720p.mp4","url":"https://pixeldrain.com/api/file/f2?download=1"}
            ]}
        """.trimIndent()
        val files = parsePixelDrainList(json)
        assertEquals(2, files.size)
        assertEquals("Alqanime_Show_01_720p.mp4", files[0].name)
        assertEquals("https://pixeldrain.com/api/file/f1", files[0].url)
        assertEquals("f1", files[0].id)
        assertEquals("video/mp4", files[0].mime)
        assertEquals(12345L, files[0].size)
        assertEquals("Alqanime_Show_02_720p.mp4", files[1].name)
        assertEquals("https://pixeldrain.com/api/file/f2?download=1", files[1].url)

        val arr = parsePixelDrainList("""[{"id":"f3","name":"a.mp4"}]""")
        assertEquals(1, arr.size)
        assertEquals("https://pixeldrain.com/api/file/f3", arr[0].url)

        val nested = parsePixelDrainList("""{"data":{"files":[{"id":"f4","name":"b.mp4"}]}}""")
        assertEquals(1, nested.size)

        assertTrue(parsePixelDrainList("bukan json").isEmpty())
        assertTrue(parsePixelDrainList("""{"success":false}""").isEmpty())
    }

    @Test fun `parseGoFileToken dan parseGoFileContents`() {
        assertEquals("tok123", parseGoFileToken("""{"status":"ok","data":{"token":"tok123"}}"""))
        assertEquals("tok456", parseGoFileToken("""{"token":"tok456"}"""))
        assertNull(parseGoFileToken("""{"status":"ok","data":{}}"""))
        assertNull(parseGoFileToken("bukan json"))

        val folder = """
            {"status":"ok","data":{"id":"abc","type":"folder","children":{
              "file1":{"id":"file1","name":"Alqanime_Show_01_720p.mp4","type":"file","link":"https://store.gofile.io/download/file1/one.mp4","mimetype":"video/mp4","size":999},
              "file2":{"id":"file2","name":"Alqanime_Show_02_720p.mp4","type":"file","downloadPage":"https://gofile.io/d/file2"}
            }}}
        """.trimIndent()
        val files = parseGoFileContents(folder)
        assertEquals(2, files.size)
        assertEquals("Alqanime_Show_01_720p.mp4", files[0].name)
        assertEquals("https://store.gofile.io/download/file1/one.mp4", files[0].url)
        assertEquals("file1", files[0].id)
        assertEquals("video/mp4", files[0].mime)
        assertEquals(999L, files[0].size)
        assertEquals("https://gofile.io/d/file2", files[1].url)

        val single = parseGoFileContents("""{"data":{"id":"f9","name":"movie.mp4","type":"file","link":"https://direct.example/f9.mp4","size":55}}""")
        assertEquals(1, single.size)
        assertEquals("https://direct.example/f9.mp4", single[0].url)
        assertEquals(55L, single[0].size)

        val fallback = parseGoFileContents("""{"data":{"id":"f10","name":"tanpa link.mp4","type":"file"}}""")
        assertEquals(1, fallback.size)
        assertTrue(fallback[0].url.startsWith("https://store.gofile.io/download/f10/"))

        val arr = parseGoFileContents("""{"data":[{"id":"a1","name":"a.mp4","link":"https://x/a.mp4"}]}""")
        assertEquals(1, arr.size)

        assertTrue(parseGoFileContents("bukan json").isEmpty())
        assertTrue(parseGoFileContents("""{"status":"error"}""").isEmpty())
    }

    @Test fun `ekstraksi alamat media dari halaman pemutar`() {
        val ace = """<html><script>const src="https:\/\/cdn.acefile.co\/video\/movie.mp4?token=abc&amp;exp=1";</script></html>"""
        assertEquals("https://cdn.acefile.co/video/movie.mp4?token=abc&exp=1", extractAceDirect(ace))
        val aceHls = """<video><source src="https:\/\/cdn.acefile.co\u002Fhls\u002Fmaster.m3u8"></video>"""
        assertEquals("https://cdn.acefile.co/hls/master.m3u8", extractAceDirect(aceHls))
        assertNull(extractAceDirect("<html>tidak ada media</html>"))

        val kraken = """<html><script>file = "//cdn.krakenfiles.com/uploads/abc/video.mp4";</script></html>"""
        assertEquals("https://cdn.krakenfiles.com/uploads/abc/video.mp4", extractKrakenDirect(kraken))
        assertNull(extractKrakenDirect(""))

        val rel = """<video src="/streams/abc/video.mp4?t=1"></video>"""
        assertEquals("/streams/abc/video.mp4?t=1", extractRelativeMediaUrl(rel))
        assertNull(extractRelativeMediaUrl("""<video src="https://cdn.example.com/a.mp4"></video>"""))
    }
}
