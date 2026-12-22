import com.ninonime.app.data.komik.BackupHistRow
import com.ninonime.app.data.komik.BackupLibRow
import com.ninonime.app.data.komik.BkMatchStatus
import com.ninonime.app.data.komik.KomikBackup
import com.ninonime.app.data.komik.ParsedBackup
import com.ninonime.app.data.komik.SearchCandidate
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KomikBackupTest {

    @Test
    fun parsesBkPortableBackupFavoritesAndLatestHistory() {
        val raw = """
            {
              "format": "bk.portable.backup",
              "schemaVersion": 3,
              "sourceAppId": "com.bkkomiklitenew.newversialter",
              "data": {
                "favorites": [
                  {
                    "comicId": "solo-leveling",
                    "title": "Solo Leveling",
                    "type": "Manhwa",
                    "comicUrl": "https://bacakomik.my/komik/solo-leveling/",
                    "imageUrl": "https://cdn.example.com/solo.jpg",
                    "score": "8.9",
                    "readingStatus": "Reading"
                  },
                  {
                    "comicId": "9981",
                    "title": "One Piece",
                    "type": "Manga",
                    "comicUrl": "https://bacakomik.my/komik/one-piece/",
                    "imageUrl": "https://cdn.example.com/op.jpg",
                    "score": "9.5",
                    "readingStatus": "Reading"
                  }
                ],
                "history": [
                  {
                    "chapterId": "ch-10",
                    "title": "Solo Leveling",
                    "type": "Manhwa",
                    "chapterUrl": "https://bacakomik.my/ch/solo-leveling-chapter-10/",
                    "imageUrl": "https://cdn.example.com/solo.jpg",
                    "chapterLabel": "Chapter 10",
                    "lastReadAt": "2026-12-10 08:00:00"
                  },
                  {
                    "chapterId": "ch-124",
                    "title": "Solo Leveling!",
                    "type": "Manhwa",
                    "chapterUrl": "https://bacakomik.my/ch/solo-leveling-chapter-124/",
                    "imageUrl": "https://cdn.example.com/solo.jpg",
                    "chapterLabel": "Chapter 124 Bahasa Indonesia",
                    "lastReadAt": "2026-12-14 21:30:00"
                  },
                  {
                    "chapterId": "np-45",
                    "title": "Nano Machine",
                    "type": "Manhwa",
                    "chapterUrl": "https://bacakomik.my/ch/nano-machine-chapter-45-5/",
                    "imageUrl": "https://cdn.example.com/nano.jpg",
                    "chapterLabel": "Ch. 45.5",
                    "lastReadAt": "2026-12-12 10:00:00"
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = KomikBackup.parseBackupFile(raw)
        assertTrue(parsed is ParsedBackup.BkPortable)
        assertEquals(3, parsed.schemaVersion)
        assertEquals("com.bkkomiklitenew.newversialter", parsed.sourceAppId)
        assertEquals(3, parsed.entries.size) // Solo Leveling (digabung fav + 2 hist), Nano Machine (hist), One Piece (fav)

        // Diurutkan dari lastReadAt terbaru: Solo Leveling -> Nano Machine -> One Piece
        val solo = parsed.entries[0]
        assertEquals("Solo Leveling", solo.title)
        assertTrue(solo.fav)
        assertEquals("manhwa", solo.type)
        assertEquals("124", solo.chapter) // mengambil chapter terbaru (14 Des > 10 Des)
        assertEquals("2026-12-14T14:30:00Z", solo.readAtIso) // 21:30 WIB = 14:30 UTC
        assertEquals("solo-leveling", solo.bkSlug)

        val nano = parsed.entries[1]
        assertEquals("Nano Machine", nano.title)
        assertEquals(false, nano.fav)
        assertEquals("45.5", nano.chapter)
        assertEquals("nano-machine", nano.bkSlug) // diekstrak dari chapterUrl

        val op = parsed.entries[2]
        assertEquals("One Piece", op.title)
        assertTrue(op.fav)
        assertEquals("", op.chapter)
        assertEquals("one-piece", op.bkSlug)
    }

    @Test
    fun prioritizesBacaKomikFirstAndFallsBackToOtherSourcesByName() = runBlocking {
        val parsed = KomikBackup.parseBackupFile(
            """
            {
              "schemaVersion": 3,
              "sourceAppId": "com.bkkomiklitenew.newversialter",
              "data": {
                "favorites": [
                  { "title": "Solo Leveling", "comicUrl": "https://bacakomik.my/komik/solo-leveling/" },
                  { "title": "Omniscient Reader's Viewpoint", "comicUrl": "" },
                  { "title": "Judul Langka Tak Ada Di Mana Pun", "comicUrl": "" }
                ],
                "history": []
              }
            }
            """.trimIndent(),
        ) as ParsedBackup.BkPortable

        val queriedSources = ArrayList<String>()

        // 1. Tersedia di BacaKomik maupun Komiku -> wajib memilih BacaKomik lebih dulu tanpa perlu jatuh ke sumber lain
        val soloEntry = parsed.entries.first { it.title == "Solo Leveling" }
        val r1 = KomikBackup.resolveBkEntry(
            entry = soloEntry,
            sources = listOf("bacakomik", "komiku", "kiryuu"),
            search = { src, _ ->
                queriedSources.add(src)
                when (src) {
                    "bacakomik" -> listOf(SearchCandidate("bacakomik", "solo-leveling", "Solo Leveling"))
                    "komiku" -> listOf(SearchCandidate("komiku", "solo-lvl", "Solo Leveling"))
                    else -> emptyList()
                }
            },
        )
        assertEquals(BkMatchStatus.MATCHED, r1.status)
        assertEquals("bacakomik", r1.hit?.src)
        assertEquals(listOf("bacakomik"), queriedSources)

        // 2. Tidak ketemu / gagal di BacaKomik -> otomatis fallback by name ke sumber aktif berikutnya (Kiryuu)
        val orvEntry = parsed.entries.first { it.title.startsWith("Omniscient") }
        val r2 = KomikBackup.resolveBkEntry(
            entry = orvEntry,
            sources = listOf("bacakomik", "komiku", "kiryuu"),
            search = { src, _ ->
                when (src) {
                    "bacakomik" -> error("server BacaKomik timeout")
                    "komiku" -> listOf(SearchCandidate("komiku", "other", "Komik Lain Sama Sekali"))
                    "kiryuu" -> listOf(SearchCandidate("kiryuu", "orv-id", "Omniscient Readers Viewpoint"))
                    else -> emptyList()
                }
            },
        )
        assertEquals(BkMatchStatus.MATCHED, r2.status)
        assertEquals("kiryuu", r2.hit?.src)
        assertEquals("orv-id", r2.hit?.id)

        // 3. Sudah ada di koleksi pengguna -> langsung EXISTING tanpa duplikasi
        val rExisting = KomikBackup.resolveBkEntry(
            entry = soloEntry,
            existingLib = listOf(SearchCandidate("shinigami", "sl-shini", "Solo Leveling")),
            search = { _, _ -> error("tidak boleh memanggil search bila sudah ada di koleksi") },
        )
        assertEquals(BkMatchStatus.EXISTING, rExisting.status)
        assertEquals("shinigami", rExisting.hit?.src)

        // 4. Tidak ditemukan di semua sumber -> NOT_FOUND
        val unknownEntry = parsed.entries.first { it.title.startsWith("Judul Langka") }
        val rNone = KomikBackup.resolveBkEntry(
            entry = unknownEntry,
            sources = listOf("bacakomik", "komiku"),
            search = { _, _ -> emptyList() },
        )
        assertEquals(BkMatchStatus.NOT_FOUND, rNone.status)
    }

    @Test
    fun roundTripsNativeNinokuuAndNinoNimeBackups() {
        val nkJson = KomikBackup.buildNinokuuJson(
            lib = listOf(BackupLibRow("kiryuu", "eleceed", "Eleceed", "https://img/e.jpg", notify = true, shelf = "Aksi", addedAt = "2026-12-14T10:00:00Z")),
            hist = listOf(BackupHistRow("kiryuu", "eleceed", "Eleceed", "https://img/e.jpg", chapter = "310", page = 12, readAt = "2026-12-14T11:00:00Z")),
            settings = mapOf("mode" to "scroll", "saver" to "true"),
            readChs = mapOf("kiryuu|eleceed" to listOf("ch-309", "ch-310")),
            atIso = "2026-12-14T12:00:00Z",
        )
        val parsedNk = KomikBackup.parseBackupFile(nkJson.toString())
        assertTrue(parsedNk is ParsedBackup.Ninokuu)
        assertEquals(1, parsedNk.lib.size)
        assertEquals("Aksi", parsedNk.lib[0].shelf)
        assertEquals(true, parsedNk.lib[0].notify)
        assertEquals("310", parsedNk.hist[0].chapter)
        assertEquals(12, parsedNk.hist[0].page)
        assertEquals("scroll", parsedNk.settings["mode"])
        assertEquals(listOf("ch-309", "ch-310"), parsedNk.readChs["kiryuu|eleceed"])

        val nnRaw = """{"kind":"ninonime-backup","version":2,"favorites":[],"komik":$nkJson}"""
        val parsedNn = KomikBackup.parseBackupFile(nnRaw)
        assertTrue(parsedNn is ParsedBackup.NinoNime)
        assertNotNull(parsedNn.komik)
        assertEquals("eleceed", parsedNn.komik?.lib?.firstOrNull()?.id)
    }
}
