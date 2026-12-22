import com.ninonime.app.data.komik.KomikStorageLogic
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KomikStorageLogicTest {
    @Test fun naturalSortOrdersPagesNumerically() {
        val raw = listOf(
            "page_10.jpg",
            "page_2.jpg",
            "page_1.jpg",
            "page_20.webp",
            "page_3.png",
            "__MACOSX/._page_1.jpg",
            ".DS_Store",
            "Thumbs.db",
            "ComicInfo.xml",
        )
        assertEquals(
            listOf("page_1.jpg", "page_2.jpg", "page_3.png", "page_10.jpg", "page_20.webp"),
            KomikStorageLogic.sortImageEntries(raw),
        )
    }

    @Test fun naturalSortHandlesSubfoldersAndLeadingZeros() {
        val raw = listOf(
            "vol2/001.jpg",
            "vol1/10.jpeg",
            "vol1/2.jpg",
            "vol1/01.png",
            "00_cover.webp",
        )
        assertEquals(
            listOf("00_cover.webp", "vol1/01.png", "vol1/2.jpg", "vol1/10.jpeg", "vol2/001.jpg"),
            KomikStorageLogic.sortImageEntries(raw),
        )
    }

    @Test fun mangaOnlyPublicFolderMapping() {
        assertEquals("Ninokuu", KomikStorageLogic.ROOT_DIR_NAME)
        assertEquals("Ninokuu Manga", KomikStorageLogic.MANGA_SUBFOLDER)

        assertEquals(
            "Internal / Documents / Ninokuu / Ninokuu Manga",
            KomikStorageLogic.displayMangaPath(""),
        )
        assertEquals(
            "Internal / Documents / Ninokuu / Ninokuu Manga",
            KomikStorageLogic.displayMangaPath("Internal / Documents / Ninokuu"),
        )
        assertEquals(
            "Internal / Documents / Ninokuu / Ninokuu Manga",
            KomikStorageLogic.displayMangaPath("Internal / Documents / Ninokuu / Ninokuu Manga"),
        )

        assertEquals(
            "Documents/Ninokuu/Ninokuu Manga/",
            KomikStorageLogic.mediaStoreMangaRelativePath(),
        )
        assertEquals(
            "Documents/Ninokuu/Ninokuu Manga/Solo Leveling/",
            KomikStorageLogic.mediaStoreMangaRelativePath(seriesDir = "Solo Leveling"),
        )

        // SAF tree folder plan khusus Manga: Documents -> Ninokuu/Ninokuu Manga; Ninokuu -> Ninokuu Manga
        assertEquals(listOf("Ninokuu", "Ninokuu Manga"), KomikStorageLogic.resolveTreeMangaPlan("Documents"))
        assertEquals(listOf("Ninokuu Manga"), KomikStorageLogic.resolveTreeMangaPlan("Ninokuu"))
        assertEquals(emptyList(), KomikStorageLogic.resolveTreeMangaPlan("Ninokuu Manga"))
        assertEquals(
            "Internal / Documents / Ninokuu",
            KomikStorageLogic.formatTreeRootLabel("primary:Documents/Ninokuu", "Ninokuu"),
        )
    }

    @Test fun listZipImagesReadsStreamAndFileInNaturalOrder() {
        val entriesToWrite = listOf(
            "ch01/" to ByteArray(0),
            "ch01/10.jpg" to byteArrayOf(1, 2, 3),
            "ch01/2.png" to byteArrayOf(4, 5, 6),
            "ch01/1.webp" to byteArrayOf(7, 8, 9),
            "ch01/11.JPEG" to byteArrayOf(10, 11),
            "__MACOSX/ch01/._1.webp" to byteArrayOf(0),
            "ch01/.hidden.jpg" to byteArrayOf(0),
            "ComicInfo.xml" to "<ComicInfo/>".toByteArray(),
        )

        val zipBytes = ByteArrayOutputStream().use { bos ->
            ZipOutputStream(bos).use { zos ->
                for ((name, data) in entriesToWrite) {
                    zos.putNextEntry(ZipEntry(name))
                    if (data.isNotEmpty()) zos.write(data)
                    zos.closeEntry()
                }
            }
            bos.toByteArray()
        }

        val expected = listOf("ch01/1.webp", "ch01/2.png", "ch01/10.jpg", "ch01/11.JPEG")

        // 1. Uji pembacaan via InputStream
        assertEquals(expected, KomikStorageLogic.listZipImages(ByteArrayInputStream(zipBytes)))

        // 2. Uji pembacaan via ZipFile di disk
        val tmp = Files.createTempFile("ninokuu_test_", ".cbz").toFile()
        try {
            tmp.writeBytes(zipBytes)
            assertTrue(KomikStorageLogic.isArchiveName(tmp.name))
            assertFalse(KomikStorageLogic.isArchiveName("bukan_komik.pdf"))
            assertEquals(expected, KomikStorageLogic.listZipImages(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test fun guessTitleAndChapterParsesCommonNames() {
        assertEquals("One Piece" to "1105", KomikStorageLogic.guessTitleAndChapter("One Piece - Chapter 1105.cbz"))
        assertEquals("Solo Leveling" to "12.5", KomikStorageLogic.guessTitleAndChapter("Chapter 12.5.cbz", parentDirName = "Solo Leveling"))
        assertEquals("Dandadan" to "42", KomikStorageLogic.guessTitleAndChapter("Ch. 042.zip", parentDirName = "Dandadan"))
    }

    @Test fun cleanDisplayChapterStripsPathsAndExtensions() {
        assertEquals("1.1", KomikStorageLogic.cleanDisplayChapter("/storage/emulated/0/Documents/Ninokuu/Ninokuu Manga/Judul/Chapter 1.1.cbz"))
        assertEquals("12", KomikStorageLogic.cleanDisplayChapter("content://com.android.externalstorage.documents/document/primary%3ADocuments%2FNinokuu%2FChapter%2012.zip"))
        assertEquals("…", KomikStorageLogic.cleanDisplayChapter("__resume__"))
        assertEquals("1.1", KomikStorageLogic.cleanDisplayChapter("1.1"))
    }
}
